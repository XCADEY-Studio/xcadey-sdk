package com.xcadey.sdk.host;

import android.os.Bundle;

import com.xcadey.sdk.OperationResult.Status;

import java.util.function.BiConsumer;

/** Optional bounded HTTP transport provided by a verified Connect phone. */
public interface ExtensionHttpRelay {
    boolean isReady();

    Runnable start(Bundle request, long remainingMillis, BiConsumer<Status, Bundle> complete);
}
