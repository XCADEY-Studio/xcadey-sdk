package com.xcadey.sdk;

import com.xcadey.sdk.internal.Wire;

/** Host-supported actions with no additional parameters. */
public enum RideAction {
    MARK_LAP(Wire.MARK_LAP),
    PAUSE(Wire.PAUSE_RIDE),
    RESUME(Wire.RESUME_RIDE),
    TURN_SCREEN_ON(Wire.SCREEN_ON),
    TURN_SCREEN_OFF(Wire.SCREEN_OFF),
    PREVIOUS_PAGE(Wire.PREVIOUS_RIDE_PAGE),
    NEXT_PAGE(Wire.NEXT_RIDE_PAGE),
    OPEN_QUICK_SETTINGS(Wire.OPEN_QUICK_SETTINGS),
    OPEN_RIDE_SHORTCUTS(Wire.OPEN_RIDE_SHORTCUTS),
    /** Dismiss the visible Quick Settings overlay or ride shortcuts sheet. */
    BACK_IN_RIDE_PANEL(Wire.BACK_IN_RIDE_PANEL),
    /** Advance to the next Quick Settings page, just like the panel's right key. */
    CONFIRM_IN_RIDE_PANEL(Wire.CONFIRM_IN_RIDE_PANEL);

    final int id;

    RideAction(int id) { this.id = id; }
}
