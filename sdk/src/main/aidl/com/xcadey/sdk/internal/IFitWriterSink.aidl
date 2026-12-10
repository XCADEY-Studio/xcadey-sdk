package com.xcadey.sdk.internal;

import android.os.Bundle;
import com.xcadey.sdk.internal.IOperationResult;

oneway interface IFitWriterSink {
    void write(int operation, in Bundle payload, IOperationResult result);
}
