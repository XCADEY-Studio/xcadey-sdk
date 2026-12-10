package com.xcadey.sdk;

/** WGS 84 latitude and longitude in decimal degrees. */
public final class MapCoordinate {
    private final double latitude;
    private final double longitude;

    public MapCoordinate(double latitude, double longitude) {
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
            throw new IllegalArgumentException("Invalid map coordinate");
        }
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public double latitude() { return latitude; }
    public double longitude() { return longitude; }
}
