package com.xcadey.sdk;

import com.xcadey.sdk.internal.Wire;

/** Optional events protected by the rider's live-data permission. All callbacks use Android's main thread. */
public interface LiveRideListener {
    enum Event {
        METRICS(Wire.RIDE_METRICS),
        LAP(Wire.RIDE_LAP),
        PAGE(Wire.RIDE_PAGE);

        final int id;

        Event(int id) {
            this.id = id;
        }
    }

    default void onAccess(boolean granted) {}

    /** An idle snapshot has no metric values. */
    default void onMetrics(RideMetrics metrics) {}

    /** Occurs once per observed lap, without replaying past laps. */
    default void onLap(RideLap lap) {}

    /** The current riding page, or null when no ride is running. */
    default void onPage(RidePage page) {}
}
