package com.xcadey.sdk.internal;

oneway interface IRideStateListener {
    void onStatus(int status, int protocolMajor, int protocolMinor);
    void onRideState(int state);
}
