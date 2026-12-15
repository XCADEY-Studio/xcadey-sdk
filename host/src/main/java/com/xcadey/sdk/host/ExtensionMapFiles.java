package com.xcadey.sdk.host;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.Xml;

import com.xcadey.sdk.OperationResult.Status;
import com.xcadey.sdk.internal.Wire;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * Stores the Mapsforge overlays that extensions install with SET_MAP_OVERLAY_FILE, one folder per overlay:
 * {@code files/extension-map-overlays/PACKAGE/ID/{overlay.map,theme.xml,label}}. The host app draws them
 * through {@link ExtensionRuntime#mapOverlayFiles()}.
 */
final class ExtensionMapFiles {
    static final String MAP = "overlay.map";
    static final String THEME = "theme.xml";
    private static final String LABEL = "label";
    private static final byte[] MAGIC = "mapsforge binary OSM".getBytes(StandardCharsets.US_ASCII);
    private static final long MAX_INSTALLED_BYTES = 512L * 1024 * 1024;
    private final File root;
    private final Executor io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Runnable observer;

    ExtensionMapFiles(Context context) {
        root = new File(context.getFilesDir(), "extension-map-overlays");
        recoverInterruptedReplacements();
    }

    /** Restore the previous version if the process stopped between the two renames. */
    private void recoverInterruptedReplacements() {
        File[] owners = root.listFiles(File::isDirectory);
        if (owners == null) return;
        for (File owner : owners) {
            if (owner.getName().startsWith(".")) {
                io.execute(() -> delete(owner));
                continue;
            }
            File[] abandoned = owner.listFiles(file -> file.isDirectory() && file.getName().startsWith("."));
            if (abandoned == null) continue;
            for (File file : abandoned) {
                String name = file.getName();
                if (name.endsWith(".previous")) {
                    int nonce = name.lastIndexOf('.', name.length() - ".previous".length() - 1);
                    if (nonce > 1) {
                        File target = new File(owner, name.substring(1, nonce));
                        if (!target.exists() && file.renameTo(target)) continue;
                        if (!target.exists()) continue;
                    }
                }
                io.execute(() -> delete(file));
            }
        }
    }

    static boolean validRequest(int kind, Bundle payload) {
        switch (kind) {
            case Wire.SET_MAP_OVERLAY_FILE:
                return Wire.validMapOverlayId(payload.getString("id")) && validText(payload.getString("label"), 64)
                        && readableFile(payload.get("map"))
                        && readableFile(payload.get("theme"));
            case Wire.REMOVE_MAP_OVERLAY_FILE:
                return Wire.validMapOverlayId(payload.getString("id"));
            case Wire.LIST_MAP_OVERLAY_FILES:
                return true;
            case Wire.IMPORT_COURSE:
                return validText(payload.getString("name"), 80)
                        && readableFile(payload.get("course"));
            default:
                return false;
        }
    }

    private static boolean readableFile(Object value) {
        if (!(value instanceof ParcelFileDescriptor)) return false;
        ParcelFileDescriptor descriptor = (ParcelFileDescriptor) value;
        try {
            return descriptor.getStatSize() >= 0;
        } catch (IllegalStateException invalid) {
            return false;
        }
    }

    private static boolean validText(String text, int max) {
        return text == null || text.length() <= max && text.chars().noneMatch(Character::isISOControl);
    }

    void observe(Runnable changed) { observer = changed; }

    void unobserve(Runnable changed) {
        if (observer == changed) observer = null;
    }

    private void changed() {
        main.post(() -> {
            if (observer != null) observer.run();
        });
    }

    /**
     * Copies and checks both files off the main thread into a private staging folder. The overlay doesn't change
     * until {@link #commit} runs on the main thread; {@link #discard} drops the copy and keeps any previous
     * overlay with that ID.
     */
    void stage(String owner, Bundle payload, BiPredicate<File, File> validate, BiConsumer<Status, Staged> done) {
        String id = payload.getString("id");
        String label = payload.getString("label");
        ParcelFileDescriptor map = payload.getParcelable("map");
        ParcelFileDescriptor theme = payload.getParcelable("theme");
        payload.remove("map");
        payload.remove("theme");
        io.execute(() -> {
            File folder = new File(root, owner);
            File staging = new File(folder, "." + id + "." + System.nanoTime() + ".staging");
            Status status = Status.FAILED;
            Staged staged = null;
            try {
                if (count(folder, id) >= Wire.MAX_MAP_OVERLAY_FILES) {
                    status = Status.TOO_LARGE;
                    return;
                }
                if (!staging.mkdirs()) return;
                File mapFile = new File(staging, MAP);
                File themeFile = new File(staging, THEME);
                long size = copy(map, mapFile, Wire.MAX_MAP_OVERLAY_FILE_BYTES);
                long themeSize = copy(theme, themeFile, Wire.MAX_MAP_THEME_BYTES);
                if (size < 0 || themeSize < 0) {
                    status = Status.TOO_LARGE;
                    return;
                }
                if (!mapsforgeFile(mapFile) || !safeTheme(themeFile) || !validate.test(mapFile, themeFile)) {
                    status = Status.INVALID_REQUEST;
                    return;
                }
                write(new File(staging, LABEL), label == null || label.trim().isEmpty() ? id : label.trim());
                write(new File(staging, "revision"), staging.getName());
                staged = new Staged(owner, id, staging, size);
                status = Status.OK;
            } catch (IOException failed) {
                status = Status.FAILED;
            } finally {
                close(map);
                close(theme);
                if (staged == null) delete(staging);
                done.accept(status, staged);
            }
        });
    }

    /** Main thread: swaps a staged overlay in, replacing the same ID. Returns OK, TOO_LARGE or FAILED. */
    Status commit(Staged staged) {
        File folder = new File(root, staged.owner);
        if (!withinDeviceQuota(staged)) {
            discard(staged);
            return Status.TOO_LARGE;
        }
        File target = new File(folder, staged.id);
        File previous = new File(folder, "." + staged.id + "." + System.nanoTime() + ".previous");
        boolean replacing = target.exists();
        if (replacing && !target.renameTo(previous)) {
            discard(staged);
            return Status.FAILED;
        }
        if (!staged.folder.renameTo(target)) {
            if (replacing) previous.renameTo(target);
            discard(staged);
            return Status.FAILED;
        }
        if (replacing) io.execute(() -> delete(previous));
        changed();
        return Status.OK;
    }

    private boolean withinDeviceQuota(Staged staged) {
        File[] owners = root.listFiles(File::isDirectory);
        long bytes = staged.bytes + new File(staged.folder, THEME).length();
        int count = 1;
        if (owners != null) for (File owner : owners) {
            if (owner.getName().startsWith(".")) continue;
            for (File overlay : overlays(owner)) {
                if (owner.getName().equals(staged.owner) && overlay.getName().equals(staged.id)) continue;
                count++;
                bytes += new File(overlay, MAP).length() + new File(overlay, THEME).length();
            }
        }
        return count <= Wire.MAX_MAP_OVERLAY_FILES && bytes <= MAX_INSTALLED_BYTES;
    }

    /** Drops a staged copy that won't be used, for example after its request timed out. */
    void discard(Staged staged) {
        io.execute(() -> delete(staged.folder));
    }

    static final class Staged {
        final String owner;
        final String id;
        final File folder;
        final long bytes;

        Staged(String owner, String id, File folder, long bytes) {
            this.owner = owner;
            this.id = id;
            this.folder = folder;
            this.bytes = bytes;
        }
    }

    /** Removes one overlay; returns whether it existed. Main thread. */
    boolean remove(String owner, String id) {
        File target = new File(new File(root, owner), id);
        if (!new File(target, MAP).isFile()) return false;
        File retired = new File(root, "." + owner + "." + System.nanoTime() + ".retired");
        if (!target.renameTo(retired)) return false;
        io.execute(() -> delete(retired));
        changed();
        return true;
    }

    /** Removes every overlay of an extension that lost the offline overlay grant or was uninstalled. */
    void clear(String owner) {
        File folder = new File(root, owner);
        if (!folder.exists()) return;
        File retired = new File(root, "." + owner + "." + System.nanoTime() + ".retired");
        if (folder.renameTo(retired)) io.execute(() -> delete(retired));
        changed();
    }

    Bundle list(String owner) {
        List<File> overlays = overlays(new File(root, owner));
        int count = overlays.size();
        String[] ids = new String[count];
        String[] labels = new String[count];
        long[] sizes = new long[count];
        long[] updated = new long[count];
        for (int index = 0; index < count; index++) {
            File overlay = overlays.get(index);
            File map = new File(overlay, MAP);
            ids[index] = overlay.getName();
            labels[index] = read(new File(overlay, LABEL), overlay.getName());
            sizes[index] = map.length();
            updated[index] = map.lastModified();
        }
        Bundle result = new Bundle();
        result.putStringArray("ids", ids);
        result.putStringArray("labels", labels);
        result.putLongArray("bytes", sizes);
        result.putLongArray("updated", updated);
        return result;
    }

    /** Overlays of owners the predicate accepts, in a stable order, for the host app's map. */
    List<Map<String, Object>> describe(Predicate<String> allowed) {
        List<Map<String, Object>> described = new ArrayList<>();
        File[] owners = root.listFiles(File::isDirectory);
        if (owners == null) return described;
        Arrays.sort(owners);
        for (File owner : owners) {
            if (owner.getName().startsWith(".") || !allowed.test(owner.getName())) continue;
            for (File overlay : overlays(owner)) {
                Map<String, Object> item = new HashMap<>();
                item.put("owner", owner.getName());
                item.put("id", overlay.getName());
                item.put("label", read(new File(overlay, LABEL), overlay.getName()));
                item.put("mapPath", new File(overlay, MAP).getAbsolutePath());
                item.put("themePath", new File(overlay, THEME).getAbsolutePath());
                item.put("updatedMillis", new File(overlay, MAP).lastModified());
                item.put("revision", read(new File(overlay, "revision"), ""));
                described.add(item);
            }
        }
        return described;
    }

    private static List<File> overlays(File folder) {
        List<File> overlays = new ArrayList<>();
        File[] children = folder.listFiles();
        if (children == null) return overlays;
        Arrays.sort(children);
        for (File child : children) {
            if (!child.getName().startsWith(".") && new File(child, MAP).isFile()
                    && new File(child, THEME).isFile()) overlays.add(child);
        }
        return overlays;
    }

    private static int count(File folder, String replacing) {
        int count = 0;
        for (File overlay : overlays(folder)) if (!overlay.getName().equals(replacing)) count++;
        return count;
    }

    /** Mapsforge binary map header: magic, header size, file version 3-5 and a matching file size. */
    static boolean mapsforgeFile(File file) throws IOException {
        try (DataInputStream input = new DataInputStream(new FileInputStream(file))) {
            byte[] magic = new byte[MAGIC.length];
            input.readFully(magic);
            int headerSize = input.readInt();
            int version = input.readInt();
            long size = input.readLong();
            return Arrays.equals(magic, MAGIC) && headerSize >= 70 && headerSize <= 1_000_000
                    && version >= 3 && version <= 5 && size == file.length();
        } catch (EOFException truncated) {
            return false;
        }
    }

    /** A render theme with no DOCTYPE or entities that loads symbols only from the host's own resources. */
    static boolean safeTheme(File file) throws IOException {
        try (InputStream input = new FileInputStream(file)) {
            XmlPullParser parser = Xml.newPullParser();
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
            parser.setInput(input, null);
            boolean root = true;
            for (int token = parser.nextToken(); token != XmlPullParser.END_DOCUMENT; token = parser.nextToken()) {
                if (token == XmlPullParser.DOCDECL) return false;
                if (token == XmlPullParser.ENTITY_REF && !standardEscape(parser.getName())) return false;
                if (token != XmlPullParser.START_TAG) continue;
                if (root && !"rendertheme".equals(parser.getName())) return false;
                root = false;
                for (int index = 0; index < parser.getAttributeCount(); index++) {
                    String value = parser.getAttributeValue(index);
                    if ("src".equals(parser.getAttributeName(index))
                            && !value.startsWith("jar:") && !value.startsWith("assets:")) return false;
                }
            }
            return !root;
        } catch (XmlPullParserException invalid) {
            return false;
        }
    }

    /**
     * The five predefined XML entities and numeric character references. Any other entity would need a DTD,
     * which both readers refuse.
     */
    static boolean standardEscape(String name) {
        return name != null && (name.startsWith("#") || name.equals("amp") || name.equals("lt")
                || name.equals("gt") || name.equals("quot") || name.equals("apos"));
    }

    /** Copies at most {@code limit} bytes; returns the size, or -1 when the source is larger. */
    static long copy(ParcelFileDescriptor source, File target, long limit) throws IOException {
        long total = 0;
        try (InputStream input = new FileInputStream(source.getFileDescriptor());
                OutputStream output = new FileOutputStream(target)) {
            byte[] buffer = new byte[64 * 1024];
            for (int read; (read = input.read(buffer)) > 0; ) {
                total += read;
                if (total > limit) return -1;
                output.write(buffer, 0, read);
            }
        }
        return total;
    }

    private static void write(File file, String text) throws IOException {
        try (OutputStream output = new FileOutputStream(file)) {
            output.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String read(File file, String fallback) {
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[256];
            int length = input.read(buffer);
            return length <= 0 ? fallback : new String(buffer, 0, length, StandardCharsets.UTF_8);
        } catch (IOException missing) {
            return fallback;
        }
    }

    static void delete(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) delete(child);
        file.delete();
    }

    /** Closes descriptors still in a map file request that the host refused before reading them. */
    static void closeUnclaimed(int kind, Bundle payload) {
        if (payload == null || !Wire.isMapFileAction(kind)) return;
        for (String key : new String[] {"map", "theme", "course"}) {
            Object value = payload.get(key);
            if (value instanceof ParcelFileDescriptor) close((ParcelFileDescriptor) value);
            payload.remove(key);
        }
    }

    static void close(ParcelFileDescriptor descriptor) {
        if (descriptor == null) return;
        try {
            descriptor.close();
        } catch (IOException ignored) {
            // Already closed.
        }
    }
}
