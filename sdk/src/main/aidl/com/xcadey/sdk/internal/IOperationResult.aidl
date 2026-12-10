package com.xcadey.sdk.internal;

import android.os.Bundle;

oneway interface IOperationResult {
    void onComplete(int status, in Bundle payload);
}
