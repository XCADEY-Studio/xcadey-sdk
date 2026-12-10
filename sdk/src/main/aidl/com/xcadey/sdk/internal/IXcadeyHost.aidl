package com.xcadey.sdk.internal;

import android.os.Bundle;
import com.xcadey.sdk.internal.IRideStateListener;
import com.xcadey.sdk.internal.ILiveRideListener;
import com.xcadey.sdk.internal.IConfigurationListener;
import com.xcadey.sdk.internal.IOperationResult;
import com.xcadey.sdk.internal.IFieldStreamListener;
import com.xcadey.sdk.internal.IFieldValuesListener;

oneway interface IXcadeyHost {
    void subscribeRideState(String packageName, int protocolMajor, int protocolMinor,
            IRideStateListener listener);
    void unsubscribeRideState(IRideStateListener listener);
    void subscribeLiveRide(String packageName, int events, ILiveRideListener listener);
    void acknowledgeRideMetrics(long sequence, ILiveRideListener listener);
    void unsubscribeLiveRide(ILiveRideListener listener);
    void subscribeConfiguration(String packageName, int scopes, IConfigurationListener listener);
    void unsubscribeConfiguration(IConfigurationListener listener);
    void performOperation(String packageName, int operation, in Bundle payload, IOperationResult result);
    void cancelOperation(IOperationResult result);
    void changeRadio(String packageName, IRideStateListener session, int radio, String resourceId,
            boolean acquire, IOperationResult result);
    void subscribeFieldStream(String packageName, IRideStateListener session, String fieldKey,
            IFieldStreamListener listener);
    void unsubscribeFieldStream(IFieldStreamListener listener);
    void acknowledgeFieldStream(long sequence, IFieldStreamListener listener);
    void subscribeFieldValues(String packageName, IRideStateListener session, String streamKey,
            IFieldValuesListener listener);
    void unsubscribeFieldValues(IFieldValuesListener listener);
    void acknowledgeFieldValues(long sequence, IFieldValuesListener listener);
    void subscribeRideMetric(String packageName, String metricId, ILiveRideListener listener);
}
