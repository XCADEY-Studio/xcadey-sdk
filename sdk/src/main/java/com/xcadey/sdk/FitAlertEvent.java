package com.xcadey.sdk;

/** Standard FIT Event markers that an extension can attach to a recording. */
public enum FitAlertEvent {
    POWER_HIGH_ALERT(19, 1),
    POWER_LOW_ALERT(20, 1),
    TIME_DURATION_ALERT(23, 1000),
    DISTANCE_DURATION_ALERT(24, 100),
    CALORIE_DURATION_ALERT(25, 1);

    final int code;
    final int scale;

    FitAlertEvent(int code, int scale) {
        this.code = code;
        this.scale = scale;
    }
}
