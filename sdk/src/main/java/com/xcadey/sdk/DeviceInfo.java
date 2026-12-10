package com.xcadey.sdk;

import org.json.JSONObject;

/** Identifies the device model and installed software. Serial numbers have a separate scope. */
public final class DeviceInfo {
    private final JSONObject values;

    DeviceInfo(JSONObject values) { this.values = values; }

    public String model() { return values.optString("model"); }
    public String product() { return values.optString("product"); }
    public String manufacturer() { return values.optString("manufacturer"); }
    public String firmwareBuild() { return values.optString("firmwareBuild"); }
    public String androidVersion() { return values.optString("androidVersion"); }
    public int androidApiLevel() { return values.optInt("androidApiLevel"); }
    public String hostVersionName() { return values.optString("hostVersionName"); }
    public long hostVersionCode() { return values.optLong("hostVersionCode"); }
}
