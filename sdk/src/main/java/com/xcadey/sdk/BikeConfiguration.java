package com.xcadey.sdk;

import org.json.JSONObject;

/** Read-only configuration for one saved bike. */
public final class BikeConfiguration {
    private final JSONObject values;

    BikeConfiguration(JSONObject values) { this.values = values; }

    public String id() { return values.optString("id"); }
    public String name() { return values.optString("name"); }
    public int wheelCircumferenceMm() { return values.optInt("wheelCircumferenceMm"); }
    public double crankLengthMm() { return values.optDouble("crankLengthMm"); }
    public boolean isActive() { return values.optBoolean("isActive"); }

    /** Distance of saved and recovered rides assigned to this bike, in meters. */
    public Double odometerMeters() {
        return values.isNull("odometerMeters") ? null : values.optDouble("odometerMeters");
    }
}
