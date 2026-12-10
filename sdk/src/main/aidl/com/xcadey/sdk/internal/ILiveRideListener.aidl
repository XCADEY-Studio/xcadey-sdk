package com.xcadey.sdk.internal;

import android.os.Bundle;

oneway interface ILiveRideListener {
    void onAccess(boolean granted);
    void onEvent(int kind, long sequence, in Bundle payload);
}
