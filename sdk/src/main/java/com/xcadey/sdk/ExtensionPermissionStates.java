package com.xcadey.sdk;

import android.os.Bundle;

import com.xcadey.sdk.internal.Wire;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/** Snapshot of the caller's effective permissions. Keys match the IDs in extension_info.xml. */
public final class ExtensionPermissionStates {
    public enum Status { OK, UNSUPPORTED, UNAVAILABLE, DENIED }
    public enum State { GRANTED, DENIED, NOT_DECLARED, UNSUPPORTED, UNKNOWN }

    private final Status status;
    private final boolean enabled;
    private final Map<String, State> states;

    ExtensionPermissionStates(Status status, Bundle payload) {
        this.status = status;
        enabled = payload != null && payload.getBoolean("enabled");
        Map<String, State> result = new TreeMap<>();
        Bundle values = payload == null ? null : payload.getBundle("states");
        if (values != null) {
            for (String id : values.keySet()) {
                switch (values.getInt(id, -1)) {
                    case Wire.PERMISSION_GRANTED: result.put(id, State.GRANTED); break;
                    case Wire.PERMISSION_DENIED: result.put(id, State.DENIED); break;
                    case Wire.PERMISSION_NOT_DECLARED: result.put(id, State.NOT_DECLARED); break;
                    case Wire.PERMISSION_UNSUPPORTED: result.put(id, State.UNSUPPORTED); break;
                    default: result.put(id, State.UNKNOWN);
                }
            }
        }
        states = Collections.unmodifiableMap(result);
    }

    public Status status() { return status; }
    public boolean isExtensionEnabled() { return enabled; }
    public Map<String, State> states() { return states; }
    public State state(String id) { return states.getOrDefault(id, State.UNKNOWN); }
}
