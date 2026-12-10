package com.xcadey.sdk.internal;

import android.os.Bundle;

oneway interface IFieldValuesListener {
    void onUpdate(int state, long sequence, long sampledAtMillis, in Bundle values, in Bundle units);
}
