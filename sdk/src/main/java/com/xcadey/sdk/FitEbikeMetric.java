package com.xcadey.sdk;

import com.xcadey.sdk.internal.Wire;

/** Standard FIT Record metrics for an e-bike. All values are integers. */
public enum FitEbikeMetric {
    TRAVEL_RANGE_KM(Wire.FIT_EBIKE_TRAVEL_RANGE_FIELD),
    BATTERY_LEVEL_PERCENT(Wire.FIT_EBIKE_BATTERY_LEVEL_FIELD),
    ASSIST_MODE(Wire.FIT_EBIKE_ASSIST_MODE_FIELD),
    ASSIST_LEVEL_PERCENT(Wire.FIT_EBIKE_ASSIST_LEVEL_FIELD);

    private final int fieldNumber;

    FitEbikeMetric(int fieldNumber) { this.fieldNumber = fieldNumber; }

    int fieldNumber() { return fieldNumber; }
}
