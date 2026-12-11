package com.xcadey.sdk.host;

import android.os.Bundle;

import com.xcadey.sdk.OperationResult.Status;

import java.util.function.Consumer;

/**
 * Optional bridge to the device ride and display controls, called on the main thread.
 * For Wire.IMPORT_COURSE the payload carries file (a GPX in the host cache), name, distanceMeters,
 * ascentMeters, points and waypoints: show them, copy the file to Courses if the rider saves it, and complete
 * with OK or CANCELLED. The host deletes the file after completion, or when the extension's request times
 * out after two minutes; then dismiss the prompt.
 */
public interface ExtensionOperationUi {
    void perform(int operation, String owner, String label, Bundle payload, Consumer<Status> complete);

    default void clearReminders(String owner) {}

    default void clearMapOverlays(String owner) {}

    default void clearMapLayer(String owner) {}
}
