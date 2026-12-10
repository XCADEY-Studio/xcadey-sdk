package com.xcadey.sdk;

import android.os.Bundle;

import com.xcadey.sdk.internal.Wire;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** An extension-owned point of interest, with an optional rider-triggered action. */
public final class MapPoi {
    private final String id;
    private final MapCoordinate point;
    private final int color;
    private final String name;
    private final String description;
    private final String actionLabel;
    private final String actionId;
    private final PoiCategory category;
    private final double[] distances;

    public MapPoi(String id, MapCoordinate point, int argb, String name, String description) {
        this(id, point, argb, name, description, null, null);
    }

    public MapPoi(String id, MapCoordinate point, int argb, String name, String description,
            String actionLabel, String actionId) {
        this(id, point, argb, name, description, actionLabel, actionId, PoiCategory.GENERIC,
                Collections.emptyList());
    }

    /** An explicitly categorized marker. Optional distances are cumulative metres in ascending order. */
    public MapPoi(String id, MapCoordinate point, int argb, String name, String description,
            String actionLabel, String actionId, PoiCategory category, List<Double> distancesAlongRouteMeters) {
        this.id = Objects.requireNonNull(id);
        this.point = Objects.requireNonNull(point);
        this.color = argb;
        this.name = Objects.requireNonNull(name);
        this.description = description;
        this.actionLabel = actionLabel;
        this.actionId = actionId;
        this.category = Objects.requireNonNull(category);
        Objects.requireNonNull(distancesAlongRouteMeters);
        if (distancesAlongRouteMeters.size() > Wire.MAX_POI_PASSES) {
            throw new IllegalArgumentException("Too many distances along route");
        }
        distances = new double[distancesAlongRouteMeters.size()];
        double previous = -1;
        int index = 0;
        for (double distance : distancesAlongRouteMeters) {
            if (!Double.isFinite(distance) || distance < 0 || distance <= previous) {
                throw new IllegalArgumentException("Distances must be finite, non-negative and strictly increasing");
            }
            distances[index++] = distance;
            previous = distance;
        }
    }

    boolean isClassified() { return category != PoiCategory.GENERIC || distances.length != 0; }

    Bundle encode() {
        Bundle payload = new Bundle();
        payload.putString("id", id);
        payload.putDoubleArray("coordinates", new double[] {point.latitude(), point.longitude()});
        payload.putInt("color", color);
        payload.putString("title", name);
        payload.putString("detail", description);
        payload.putString("actionLabel", actionLabel);
        payload.putString("actionId", actionId);
        if (isClassified()) {
            payload.putString("poiCategory", category.name());
            payload.putDoubleArray("poiDistances", distances.clone());
        }
        return payload;
    }
}
