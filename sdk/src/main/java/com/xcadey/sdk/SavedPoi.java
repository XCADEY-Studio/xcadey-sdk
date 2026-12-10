package com.xcadey.sdk;

import org.json.JSONException;
import org.json.JSONObject;

/** A rider's saved point of interest. */
public final class SavedPoi {
    private final String id;
    private final String name;
    private final MapCoordinate coordinate;
    private final long savedAtMillis;
    private final PoiCategory category;

    SavedPoi(JSONObject values) throws JSONException {
        id = values.getString("id");
        name = values.getString("name");
        coordinate = new MapCoordinate(values.getDouble("latitude"), values.getDouble("longitude"));
        savedAtMillis = values.getLong("savedAtMillis");
        category = PoiCategory.fromWire(values.optString("category"));
    }

    public String id() { return id; }
    public String name() { return name; }
    public MapCoordinate coordinate() { return coordinate; }
    public long savedAtMillis() { return savedAtMillis; }
    public PoiCategory category() { return category; }
}
