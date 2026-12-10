package com.xcadey.sdk;

import android.os.Bundle;

import com.xcadey.sdk.internal.Wire;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** An add, update, or removal in an extension's own map overlays. */
public final class MapOverlayChange {
    /** Publishes changes for the current map layer. Calls after cleanup have no effect. */
    public interface Emitter {
        void publish(List<MapOverlayChange> changes);
    }

    private final Bundle payload;
    private final int iconBytes;

    private MapOverlayChange(int operation, Bundle payload, int iconBytes) {
        this.payload = payload;
        this.payload.putInt("operation", operation);
        this.iconBytes = iconBytes;
    }

    /** Adds or updates a colored dot. */
    public static MapOverlayChange symbol(String id, MapCoordinate point, int argb) {
        Bundle payload = atPoint(id, point);
        payload.putInt("color", argb);
        return new MapOverlayChange(Wire.SET_MAP_SYMBOL, payload, 0);
    }

    /** Adds or updates a PNG icon. The bearing is clockwise from map north. */
    public static MapOverlayChange icon(String id, MapCoordinate point, byte[] png,
            double bearingDegrees) {
        if (!validIcon(png, bearingDegrees)) throw new IllegalArgumentException("Invalid map icon");
        return new MapOverlayChange(Wire.SET_MAP_ICON, iconPayload(id, point, png, bearingDegrees),
                png.length);
    }

    /** Adds or updates a point of interest, retaining its optional classification and action. */
    public static MapOverlayChange poi(MapPoi point) {
        Objects.requireNonNull(point);
        int operation = point.isClassified() ? Wire.SET_CLASSIFIED_MAP_POI : Wire.SET_MAP_POI;
        return new MapOverlayChange(operation, point.encode(), 0);
    }

    /** Adds or updates a line with 2–256 points and a width of 1–24 dp. Requires a 1.40 host. */
    public static MapOverlayChange polyline(String id, List<MapCoordinate> points, int argb,
            float widthDp) {
        if (points == null || points.size() < 2 || points.size() > Wire.MAX_MAP_POINTS
                || !Float.isFinite(widthDp) || widthDp < 1 || widthDp > Wire.MAX_MAP_LINE_WIDTH_DP) {
            throw new IllegalArgumentException("Invalid map polyline");
        }
        double[] coordinates = new double[points.size() * 2];
        int index = 0;
        for (MapCoordinate point : points) {
            coordinates[index++] = point.latitude();
            coordinates[index++] = point.longitude();
        }
        Bundle payload = new Bundle();
        payload.putString("id", id);
        payload.putDoubleArray("coordinates", coordinates);
        payload.putInt("color", argb);
        payload.putDouble("widthDp", widthDp);
        return new MapOverlayChange(Wire.SET_STYLED_MAP_POLYLINE, payload, 0);
    }

    /** Removes an overlay with this ID. Removing a missing ID is safe to repeat. */
    public static MapOverlayChange remove(String id) {
        Bundle payload = new Bundle();
        payload.putString("id", id);
        return new MapOverlayChange(Wire.REMOVE_MAP_OVERLAY, payload, 0);
    }

    static boolean validIcon(byte[] png, double bearingDegrees) {
        return png != null && png.length != 0 && png.length <= Wire.MAX_MAP_ICON_BYTES
                && Double.isFinite(bearingDegrees);
    }

    static Bundle iconPayload(String id, MapCoordinate point, byte[] png, double bearingDegrees) {
        double bearing = bearingDegrees % 360;
        if (bearing < 0) bearing += 360;
        Bundle payload = atPoint(id, point);
        payload.putByteArray("iconPng", png.clone());
        payload.putDouble("bearingDegrees", bearing == 360 ? 0 : bearing);
        return payload;
    }

    private static Bundle atPoint(String id, MapCoordinate point) {
        Bundle payload = new Bundle();
        payload.putString("id", id);
        payload.putDoubleArray("coordinates", new double[] {point.latitude(), point.longitude()});
        return payload;
    }

    static Bundle encodeBatch(List<MapOverlayChange> changes) {
        if (changes == null || changes.isEmpty() || changes.size() > Wire.MAX_MAP_OVERLAY_CHANGES) {
            return null;
        }
        ArrayList<Bundle> entries = new ArrayList<>(changes.size());
        int iconBytes = 0;
        boolean includesPolyline = false;
        for (MapOverlayChange change : changes) {
            if (change == null) return null;
            iconBytes += change.iconBytes;
            if (iconBytes > Wire.MAX_MAP_BATCH_ICON_BYTES) return null;
            entries.add(change.payload);
            includesPolyline |= change.payload.getInt("operation") == Wire.SET_STYLED_MAP_POLYLINE;
        }
        Bundle batch = new Bundle();
        batch.putParcelableArrayList("mapChanges", entries);
        batch.putBoolean("includesPolyline", includesPolyline);
        return batch;
    }
}
