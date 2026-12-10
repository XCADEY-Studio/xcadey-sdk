package com.xcadey.sdk;

import android.os.Bundle;

/** The lap just completed, with canonical units and millisecond timestamps. */
public final class RideLap {
    public enum Trigger { MANUAL, DISTANCE, TIME, UNKNOWN }

    private final Bundle values;

    RideLap(Bundle values) {
        this.values = values;
    }

    public int number() { return values.getInt("number"); }
    public long startedAtMillis() { return values.getLong("startedAtMillis"); }
    public long durationMillis() { return values.getLong("durationMillis"); }
    public long elapsedMillis() { return values.getLong("elapsedMillis"); }
    public double distanceMeters() { return values.getDouble("distanceMeters"); }
    public Double averagePowerWatts() { return optional("averagePowerWatts"); }
    public Double averageHeartRateBpm() { return optional("averageHeartRateBpm"); }
    public Double averageCadenceRpm() { return optional("averageCadenceRpm"); }

    public Trigger trigger() {
        switch (values.getString("trigger", "")) {
            case "manual": return Trigger.MANUAL;
            case "distance": return Trigger.DISTANCE;
            case "time": return Trigger.TIME;
            default: return Trigger.UNKNOWN;
        }
    }

    private Double optional(String key) {
        double value = values.getDouble(key, Double.NaN);
        return Double.isFinite(value) ? value : null;
    }
}
