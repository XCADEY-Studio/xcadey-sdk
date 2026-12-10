package com.xcadey.sdk.internal;

oneway interface IFieldStreamListener {
    void onUpdate(int state, long sequence, double value, long sampledAtMillis);
}
