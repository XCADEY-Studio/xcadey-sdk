package com.xcadey.sdk;

/** Categories for route points, saved places, and extension-owned map markers. */
public enum PoiCategory {
    GENERIC, AID_STATION, ATM, BAR, BIKE_PARKING, BIKE_SHARE, BIKE_SHOP, CAMPING, CAUTION,
    COFFEE, CONTROL, CONVENIENCE_STORE, FERRY, FIRST_AID, FOOD, GAS_STATION, GEOCACHE, HOME,
    HOSPITAL, LIBRARY, LODGING, MONUMENT, PARK, PARKING, REST_STOP, RESTROOM, SHOPPING, SHOWER,
    SUMMIT, SWIMMING, TRAILHEAD, TRANSIT_CENTER, VIEWPOINT, WATER, WINERY;

    static PoiCategory fromWire(String value) {
        if (value == null) return GENERIC;
        try {
            return valueOf(value);
        } catch (IllegalArgumentException unknown) {
            return GENERIC;
        }
    }
}
