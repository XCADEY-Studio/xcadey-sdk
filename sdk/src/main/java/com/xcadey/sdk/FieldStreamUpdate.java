package com.xcadey.sdk;

import com.xcadey.sdk.internal.Wire;

/** A scalar value or a status change for a field shared by another extension. */
public final class FieldStreamUpdate {
    public enum State {
        IDLE, SEARCHING, STREAMING, NO_VALUE, SOURCE_UNAVAILABLE, DENIED, BUSY, UNAVAILABLE
    }

    private final State state;
    private final Double value;
    private final long sampledAtMillis;

    FieldStreamUpdate(State state, Double value, long sampledAtMillis) {
        this.state = state;
        this.value = value;
        this.sampledAtMillis = sampledAtMillis;
    }

    public State state() { return state; }

    /** The producer's numeric value when streaming, otherwise null. */
    public Double value() { return value; }

    /** UTC epoch milliseconds for a value, otherwise zero. */
    public long sampledAtMillis() { return sampledAtMillis; }

    static FieldStreamUpdate fromWire(int state, double value, long sampledAtMillis) {
        if (state == Wire.FIELD_STREAM_VALUE && Double.isFinite(value) && sampledAtMillis > 0) {
            return new FieldStreamUpdate(State.STREAMING, value, sampledAtMillis);
        }
        return new FieldStreamUpdate(statusFromWire(state), null, 0);
    }

    static State statusFromWire(int state) {
        switch (state) {
            case Wire.FIELD_STREAM_IDLE: return State.IDLE;
            case Wire.FIELD_STREAM_SEARCHING: return State.SEARCHING;
            case Wire.FIELD_STREAM_NO_VALUE: return State.NO_VALUE;
            case Wire.FIELD_STREAM_SOURCE_UNAVAILABLE: return State.SOURCE_UNAVAILABLE;
            case Wire.FIELD_STREAM_DENIED: return State.DENIED;
            case Wire.FIELD_STREAM_BUSY: return State.BUSY;
            default: return State.UNAVAILABLE;
        }
    }
}
