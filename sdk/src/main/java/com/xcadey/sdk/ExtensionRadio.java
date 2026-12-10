package com.xcadey.sdk;

import com.xcadey.sdk.internal.Wire;

/** A shared radio available through the host. */
public enum ExtensionRadio {
    BLUETOOTH(Wire.RADIO_BLUETOOTH), ANT(Wire.RADIO_ANT);

    final int id;

    ExtensionRadio(int id) { this.id = id; }
}
