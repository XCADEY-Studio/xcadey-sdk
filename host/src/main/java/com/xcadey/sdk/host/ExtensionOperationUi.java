package com.xcadey.sdk.host;

import android.os.Bundle;

import com.xcadey.sdk.OperationResult.Status;

import java.util.function.Consumer;

/** Optional bridge to the device ride and display controls, called on the main thread. */
public interface ExtensionOperationUi {
    void perform(int operation, String owner, String label, Bundle payload, Consumer<Status> complete);

    default void clearReminders(String owner) {}

    default void clearMapOverlays(String owner) {}

    default void clearMapLayer(String owner) {}
}
