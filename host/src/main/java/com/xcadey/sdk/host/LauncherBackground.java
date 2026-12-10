package com.xcadey.sdk.host;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import com.xcadey.sdk.OperationResult.Status;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Persists one approved extension image separately from the rider's wallpaper preference. */
final class LauncherBackground {
    private static final int MAX_DIMENSION = 2048;
    private final File directory;
    private final SharedPreferences preferences;
    private final Executor decode = Executors.newSingleThreadExecutor();
    private Consumer<String> listener;

    LauncherBackground(Context context) {
        directory = context.getFilesDir();
        preferences = context.getSharedPreferences("xcadey_extension_wallpaper", Context.MODE_PRIVATE);
    }

    String owner() { return preferences.getString("owner", null); }
    String identity() { return preferences.getString("identity", null); }

    private File image() {
        String name = preferences.getString("file", "");
        return name.matches("extension-wallpaper-[a-zA-Z0-9_-]+\\.jpg") ? new File(directory, name) : null;
    }

    String path() {
        File image = image();
        return image != null && image.isFile() ? image.getAbsolutePath() : null;
    }

    void register(Consumer<String> observer) { listener = observer; }

    void unregister(Consumer<String> observer) {
        if (listener == observer) listener = null;
    }

    void prepare(byte[] encoded, BiConsumer<Status, File> callback) {
        decode.execute(() -> {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(encoded, 0, encoded.length, bounds);
            if (!supported(bounds)) {
                callback.accept(Status.INVALID_REQUEST, null);
                return;
            }
            Bitmap bitmap = BitmapFactory.decodeByteArray(encoded, 0, encoded.length);
            if (bitmap == null) {
                callback.accept(Status.INVALID_REQUEST, null);
                return;
            }
            File stored = null;
            try {
                stored = File.createTempFile("extension-wallpaper-", ".jpg", directory);
                try (FileOutputStream output = new FileOutputStream(stored)) {
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)) {
                        throw new IOException("Unable to encode wallpaper");
                    }
                    output.getFD().sync();
                }
            } catch (IOException failed) {
                if (stored != null) stored.delete();
                stored = null;
            } finally {
                bitmap.recycle();
            }
            callback.accept(stored == null ? Status.FAILED : Status.OK, stored);
        });
    }

    private static boolean supported(BitmapFactory.Options bounds) {
        return bounds.outWidth > 0 && bounds.outWidth <= MAX_DIMENSION
                && bounds.outHeight > 0 && bounds.outHeight <= MAX_DIMENSION
                && ("image/jpeg".equals(bounds.outMimeType) || "image/png".equals(bounds.outMimeType));
    }

    Status apply(ExtensionCatalog.Entry owner, File image) {
        File old = image();
        if (!preferences.edit().putString("owner", owner.packageName())
                .putString("identity", owner.grantKey()).putString("file", image.getName()).commit()) {
            image.delete();
            return Status.FAILED;
        }
        if (listener != null) listener.accept(image.getAbsolutePath());
        if (old != null) old.delete();
        return Status.OK;
    }

    Status clear(String owner) {
        String current = owner();
        if (current == null) return Status.OK;
        if (owner != null && !owner.equals(current)) return Status.INVALID_STATE;
        File old = image();
        if (!preferences.edit().clear().commit()) return Status.FAILED;
        if (listener != null) listener.accept(null);
        if (old != null) old.delete();
        return Status.OK;
    }
}
