package com.xcadey.sdk;

import android.os.Bundle;

import com.xcadey.sdk.internal.Wire;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** A complete frame of named values from one extension, or a stream status change. */
public final class FieldValuesUpdate {
    private final FieldStreamUpdate.State state;
    private final Map<String, Double> values;
    private final Map<String, String> units;
    private final long sampledAtMillis;

    private FieldValuesUpdate(FieldStreamUpdate.State state, Map<String, Double> values,
            Map<String, String> units, long sampledAtMillis) {
        this.state = state;
        this.values = Collections.unmodifiableMap(values);
        this.units = Collections.unmodifiableMap(units);
        this.sampledAtMillis = sampledAtMillis;
    }

    public FieldStreamUpdate.State state() { return state; }

    /** All named values of a streaming frame. Status updates have an empty map. */
    public Map<String, Double> values() { return values; }

    /** The declared units for the exact names present in {@link #values()}. */
    public Map<String, String> units() { return units; }

    /** UTC epoch milliseconds when the host accepted the frame, otherwise zero. */
    public long sampledAtMillis() { return sampledAtMillis; }

    static FieldValuesUpdate status(FieldStreamUpdate.State state) {
        return new FieldValuesUpdate(state, Collections.emptyMap(), Collections.emptyMap(), 0);
    }

    static FieldValuesUpdate fromWire(int state, long time, Bundle values, Bundle units) {
        if (state != Wire.FIELD_STREAM_VALUE) return status(FieldStreamUpdate.statusFromWire(state));
        Map<String, Double> readValues = new LinkedHashMap<>();
        Map<String, String> readUnits = new LinkedHashMap<>();
        try {
            if (time > 0 && values != null && units != null && !units.isEmpty()
                    && units.size() <= Wire.MAX_NAMED_FIELD_VALUES && values.keySet().equals(units.keySet())) {
                for (String name : units.keySet()) {
                    double value = values.getDouble(name, Double.NaN);
                    String unit = units.getString(name);
                    if (!Double.isFinite(value) || unit == null) return status(FieldStreamUpdate.State.UNAVAILABLE);
                    readValues.put(name, value);
                    readUnits.put(name, unit);
                }
                return new FieldValuesUpdate(FieldStreamUpdate.State.STREAMING, readValues, readUnits, time);
            }
        } catch (RuntimeException malformed) {
            // Treat malformed payloads as unavailable.
        }
        return status(FieldStreamUpdate.State.UNAVAILABLE);
    }
}
