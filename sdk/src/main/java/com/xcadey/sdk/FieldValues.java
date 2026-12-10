package com.xcadey.sdk;

import java.util.Map;

/** Producer callbacks for streams declared as {@code field-stream} in extension metadata. */
public final class FieldValues {
    private FieldValues() {}

    /** Calls are safe from the producer's I/O thread. */
    public interface Emitter {
        /** Publishes one complete frame. Include every declared name and use its declared unit. */
        void publish(Map<String, Double> values);

        /** Marks the stream as temporarily without a value. */
        void unavailable();
    }
}
