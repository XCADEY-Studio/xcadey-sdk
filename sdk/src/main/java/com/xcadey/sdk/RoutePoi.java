package com.xcadey.sdk;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A named or unnamed waypoint matched to one or more places along a saved route. */
public final class RoutePoi {
    private final String id;
    private final String name;
    private final MapCoordinate coordinate;
    private final PoiCategory category;
    private final List<Double> distancesAlongRouteMeters;

    RoutePoi(JSONObject values) throws JSONException {
        id = values.getString("id");
        name = values.isNull("name") ? null : values.getString("name");
        coordinate = new MapCoordinate(values.getDouble("latitude"), values.getDouble("longitude"));
        category = PoiCategory.fromWire(values.optString("category"));
        JSONArray distances = values.getJSONArray("distancesAlongRouteMeters");
        if (distances.length() == 0) throw new JSONException("Missing POI distance");
        List<Double> passes = new ArrayList<>(distances.length());
        double previous = -1;
        for (int index = 0; index < distances.length(); index++) {
            double distance = distances.getDouble(index);
            if (!Double.isFinite(distance) || distance < 0 || distance <= previous) {
                throw new JSONException("Invalid POI distances");
            }
            passes.add(distance);
            previous = distance;
        }
        distancesAlongRouteMeters = Collections.unmodifiableList(passes);
    }

    /** Stable within the saved route, including when the route is selected again. */
    public String id() { return id; }
    public String name() { return name; }
    public MapCoordinate coordinate() { return coordinate; }
    public PoiCategory category() { return category; }
    /** Cumulative metres from the route start, in traversal order. */
    public List<Double> distancesAlongRouteMeters() { return distancesAlongRouteMeters; }
}
