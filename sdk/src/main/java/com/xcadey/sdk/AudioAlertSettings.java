package com.xcadey.sdk;

import org.json.JSONObject;

/** The rider's audio alert setting and current Bluetooth audio connection. */
public final class AudioAlertSettings {
    private final boolean enabled;
    private final boolean headsetConnected;

    AudioAlertSettings(JSONObject values) {
        enabled = values.optBoolean("enabled");
        headsetConnected = values.optBoolean("headsetConnected");
    }

    public boolean enabled() { return enabled; }

    /** Includes a Bluetooth audio headset that is currently connecting. */
    public boolean headsetConnected() { return headsetConnected; }
}
