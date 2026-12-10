package com.xcadey.sdk;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Read-only rider settings in canonical metric units. */
public final class RiderProfile {
    public enum UnitSystem { METRIC, IMPERIAL }

    private final JSONObject values;

    RiderProfile(JSONObject values) { this.values = values; }

    /** Weight in kilograms, or null when unavailable. */
    public Double weightKg() {
        return values.isNull("weightKg") ? null : values.optDouble("weightKg");
    }

    public int maxHeartRateBpm() { return values.optInt("maxHeartRateBpm"); }
    public int restingHeartRateBpm() { return values.optInt("restingHeartRateBpm"); }
    public int ftpWatts() { return values.optInt("ftpWatts"); }
    public UnitSystem distanceUnit() { return unit("distanceUnit"); }
    public UnitSystem elevationUnit() { return unit("elevationUnit"); }
    public UnitSystem temperatureUnit() { return unit("temperatureUnit"); }
    public UnitSystem weightUnit() { return unit("weightUnit"); }
    public List<Zone> heartRateZones() { return zones("heartRateZones"); }
    public List<Zone> powerZones() { return zones("powerZones"); }

    private UnitSystem unit(String key) {
        return values.optBoolean(key) ? UnitSystem.IMPERIAL : UnitSystem.METRIC;
    }

    private List<Zone> zones(String key) {
        JSONArray array = values.optJSONArray(key);
        if (array == null) return Collections.emptyList();
        List<Zone> zones = new ArrayList<>(array.length());
        for (int i = 0; i < array.length(); i++) {
            JSONObject zone = array.optJSONObject(i);
            if (zone != null) zones.add(new Zone(zone));
        }
        return Collections.unmodifiableList(zones);
    }

    /** A lower-inclusive, upper-exclusive interval in bpm or watts. */
    public static final class Zone {
        private final JSONObject values;

        private Zone(JSONObject values) { this.values = values; }

        public double minimum() { return values.optDouble("minimum"); }

        /** Returns null for the highest, unbounded zone. */
        public Double maximum() {
            return values.isNull("maximum") ? null : values.optDouble("maximum");
        }
    }
}
