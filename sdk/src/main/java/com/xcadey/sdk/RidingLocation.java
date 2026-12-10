package com.xcadey.sdk;

import org.json.JSONException;
import org.json.JSONObject;

/** A fresh position reported during an active ride. */
public final class RidingLocation {
    private final JSONObject values;
    private final MapCoordinate coordinate;

    RidingLocation(JSONObject values) throws JSONException {
        this.values = values;
        coordinate = new MapCoordinate(values.getDouble("latitude"), values.getDouble("longitude"));
    }

    public MapCoordinate coordinate() { return coordinate; }
    public long timestampMillis() { return values.optLong("timestampMillis"); }

    /** Nullable when the fix has no horizontal accuracy estimate. */
    public Double accuracyMeters() {
        double accuracy = values.optDouble("accuracyMeters");
        return Double.isFinite(accuracy) && accuracy >= 0 ? accuracy : null;
    }

    /** GPS course over ground, clockwise from true north, or null without a reliable heading. */
    public Double headingDegrees() {
        double heading = values.optDouble("headingDegrees");
        return heading >= 0 && heading < 360 ? heading : null;
    }

    /** Speed from this GPS fix in metres per second, when the receiver reports a usable value. */
    public Double gpsSpeedMetersPerSecond() {
        double speed = values.optDouble("gpsSpeedMetersPerSecond");
        return Double.isFinite(speed) && speed >= 0 ? speed : null;
    }

    /** GPS height in metres above the WGS84 ellipsoid, when that reference is known. */
    public Double ellipsoidAltitudeMeters() {
        double altitude = values.optDouble("ellipsoidAltitudeMeters");
        return Double.isFinite(altitude) ? altitude : null;
    }

    /** Estimated vertical accuracy in metres for the reported ellipsoid height. */
    public Double verticalAccuracyMeters() {
        if (ellipsoidAltitudeMeters() == null) return null;
        double accuracy = values.optDouble("verticalAccuracyMeters");
        return Double.isFinite(accuracy) && accuracy > 0 ? accuracy : null;
    }
}
