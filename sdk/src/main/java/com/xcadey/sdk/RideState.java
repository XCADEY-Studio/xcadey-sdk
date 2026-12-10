package com.xcadey.sdk;

import com.xcadey.sdk.internal.Wire;

/** Current recording state on the bike computer. */
public enum RideState {
    IDLE(Wire.IDLE),
    RECORDING(Wire.RECORDING),
    PAUSED_MANUALLY(Wire.PAUSED_MANUALLY),
    PAUSED_AUTOMATICALLY(Wire.PAUSED_AUTOMATICALLY);

    private final int wireValue;

    RideState(int wireValue) {
        this.wireValue = wireValue;
    }

    /** Used when crossing the SDK protocol boundary. */
    public int wireValue() {
        return wireValue;
    }

    static RideState fromWireValue(int value) {
        switch (value) {
            case Wire.IDLE: return IDLE;
            case Wire.RECORDING: return RECORDING;
            case Wire.PAUSED_MANUALLY: return PAUSED_MANUALLY;
            case Wire.PAUSED_AUTOMATICALLY: return PAUSED_AUTOMATICALLY;
            default: return null;
        }
    }
}
