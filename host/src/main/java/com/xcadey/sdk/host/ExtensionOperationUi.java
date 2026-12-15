package com.xcadey.sdk.host;

import android.os.Bundle;

import com.xcadey.sdk.OperationResult.Status;

import java.io.File;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Optional bridge to the device ride and display controls, called on the main thread.
 */
public interface ExtensionOperationUi {
    void perform(int operation, String owner, String label, Bundle payload, Consumer<Status> complete);

    default boolean supportsOfflineOverlays() { return false; }

    /** Called on a background thread before an overlay can replace an installed version. */
    default boolean validateOfflineOverlay(File map, File theme) { return true; }

    default boolean supportsCourseImport() { return false; }

    /**
     * Shows the course offer. The app stages its files before supplying a lightweight final commit
     * on the main thread. The host runs the commit only while the request is valid and the ride is idle.
     * The returned action dismisses the offer and invalidates any preparation still in progress.
     */
    default Runnable offerCourse(String owner, String label, Bundle payload, Consumer<Supplier<Status>> decide) {
        decide.accept(() -> Status.UNAVAILABLE);
        return () -> {};
    }

    default void clearReminders(String owner) {}

    default void clearMapOverlays(String owner) {}

    default void clearMapLayer(String owner) {}
}
