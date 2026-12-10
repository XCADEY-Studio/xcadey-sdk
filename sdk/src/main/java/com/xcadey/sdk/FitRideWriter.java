package com.xcadey.sdk;

import java.util.List;
import java.util.function.Consumer;

/**
 * FIT developer field writer for a single ride, provided by
 * {@link XcadeyExtension#startFit(FitRideWriter)}. Call on the main thread.
 */
public interface FitRideWriter {
    /** Updates the latest native sample while the ride is recording. */
    void writeRecord(List<FitField.Value> values, Consumer<OperationResult> callback);

    /** Sets the developer values for the ride's Session summary. */
    void writeSession(List<FitField.Value> values, Consumer<OperationResult> callback);

    /** Appends a user-marker Event with a host timestamp and developer values. */
    void writeEvent(List<FitField.Value> values, Consumer<OperationResult> callback);
}
