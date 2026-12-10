package com.xcadey.sdk;

/** Latest state of one built-in metric, delivered by {@link XcadeySystem#subscribeRideMetric}. */
public final class RideMetricUpdate {
    public enum State {
        IDLE, SEARCHING, STREAMING, DENIED, UNAVAILABLE
    }

    private final RideMetrics.Metric metric;
    private final State state;
    private final Double value;
    private final long sampledAtMillis;
    private final RideMetrics.Source source;

    RideMetricUpdate(RideMetrics.Metric metric, State state) {
        this(metric, state, null, 0, RideMetrics.Source.UNKNOWN);
    }

    RideMetricUpdate(RideMetrics.Metric metric, State state, Double value, long sampledAtMillis,
            RideMetrics.Source source) {
        this.metric = metric;
        this.state = state;
        this.value = value;
        this.sampledAtMillis = sampledAtMillis;
        this.source = source;
    }

    public RideMetrics.Metric metric() { return metric; }
    public State state() { return state; }
    /** The value in {@link RideMetrics.Metric#unit()}, or null outside the streaming state. */
    public Double value() { return value; }
    /** Host sample time in UTC epoch milliseconds, or zero outside the streaming state. */
    public long sampledAtMillis() { return sampledAtMillis; }
    public RideMetrics.Source source() { return source; }
}
