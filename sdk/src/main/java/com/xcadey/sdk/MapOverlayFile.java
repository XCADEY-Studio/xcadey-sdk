package com.xcadey.sdk;

import android.os.Bundle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A Mapsforge overlay this extension installed on the host with {@code setMapOverlayFile}. */
public final class MapOverlayFile {
    private final String id;
    private final String label;
    private final long sizeBytes;
    private final long updatedMillis;

    MapOverlayFile(String id, String label, long sizeBytes, long updatedMillis) {
        this.id = id;
        this.label = label;
        this.sizeBytes = sizeBytes;
        this.updatedMillis = updatedMillis;
    }

    public String id() { return id; }
    public String label() { return label; }
    /** Size of the stored map file. */
    public long sizeBytes() { return sizeBytes; }
    /** When the host stored the current version, in epoch milliseconds. */
    public long updatedMillis() { return updatedMillis; }

    static List<MapOverlayFile> decode(Bundle payload) {
        String[] ids = payload.getStringArray("ids");
        String[] labels = payload.getStringArray("labels");
        long[] sizes = payload.getLongArray("bytes");
        long[] updated = payload.getLongArray("updated");
        if (ids == null || labels == null || sizes == null || updated == null) return Collections.emptyList();
        int count = Math.min(Math.min(ids.length, labels.length), Math.min(sizes.length, updated.length));
        List<MapOverlayFile> files = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            files.add(new MapOverlayFile(ids[index], labels[index], sizes[index], updated[index]));
        }
        return Collections.unmodifiableList(files);
    }
}
