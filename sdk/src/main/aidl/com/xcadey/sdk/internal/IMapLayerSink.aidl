package com.xcadey.sdk.internal;

import android.os.Bundle;

oneway interface IMapLayerSink {
    void onChanges(in Bundle changes);
}
