package com.xcadey.sdk.host;

import com.xcadey.sdk.OperationResult.Status;
import java.util.function.Consumer;

/** Host adapter for shared radio demand, called on the main thread. */
public interface ExtensionRadioPlatform {
    void setRequested(int radio, boolean requested, Consumer<Status> done);
}
