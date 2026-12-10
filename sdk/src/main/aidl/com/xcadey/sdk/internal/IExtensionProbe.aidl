package com.xcadey.sdk.internal;

oneway interface IExtensionProbe {
    void onDescriptor(String extensionId, int protocolMajor, int protocolMinor);
}
