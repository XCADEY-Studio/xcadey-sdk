package com.xcadey.sdk.internal;

oneway interface IConfigurationListener {
    void onAccess(int scope, boolean granted);
    void onSnapshot(int scope, String snapshot);
}
