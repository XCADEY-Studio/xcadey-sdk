package com.xcadey.sdk.host;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;

import com.xcadey.sdk.internal.IRideStateListener;
import com.xcadey.sdk.internal.IConfigurationListener;
import com.xcadey.sdk.internal.IOperationResult;
import com.xcadey.sdk.internal.ILiveRideListener;
import com.xcadey.sdk.internal.IFieldStreamListener;
import com.xcadey.sdk.internal.IFieldValuesListener;
import com.xcadey.sdk.internal.IXcadeyHost;
import com.xcadey.sdk.internal.Wire;

/** Entry point for installed extensions. Every subscription is authorized by the host runtime. */
public final class XcadeyHostService extends Service {
    private final IXcadeyHost.Stub binder = new IXcadeyHost.Stub() {
        @Override
        public void subscribeRideState(String packageName, int major, int minor,
                IRideStateListener listener) {
            int caller = Binder.getCallingUid();
            ExtensionRuntime.get(XcadeyHostService.this)
                    .subscribe(caller, packageName, major, minor, listener);
        }

        @Override
        public void unsubscribeRideState(IRideStateListener listener) {
            int caller = Binder.getCallingUid();
            ExtensionRuntime.get(XcadeyHostService.this).unsubscribe(caller, listener);
        }

        @Override
        public void subscribeLiveRide(String packageName, int events, ILiveRideListener listener) {
            int caller = Binder.getCallingUid();
            ExtensionRuntime.get(XcadeyHostService.this)
                    .subscribeLiveRide(caller, packageName, events, listener);
        }

        @Override
        public void subscribeRideMetric(String packageName, String metricId, ILiveRideListener listener) {
            ExtensionRuntime.get(XcadeyHostService.this)
                    .subscribeRideMetric(Binder.getCallingUid(), packageName, metricId, listener);
        }

        @Override
        public void acknowledgeRideMetrics(long sequence, ILiveRideListener listener) {
            int caller = Binder.getCallingUid();
            ExtensionRuntime.get(XcadeyHostService.this).acknowledgeMetrics(caller, sequence, listener);
        }

        @Override
        public void unsubscribeLiveRide(ILiveRideListener listener) {
            int caller = Binder.getCallingUid();
            ExtensionRuntime.get(XcadeyHostService.this).unsubscribeLiveRide(caller, listener);
        }

        @Override
        public void subscribeConfiguration(String packageName, int scopes, IConfigurationListener listener) {
            ExtensionRuntime.get(XcadeyHostService.this)
                    .subscribeConfiguration(Binder.getCallingUid(), packageName, scopes, listener);
        }

        @Override
        public void unsubscribeConfiguration(IConfigurationListener listener) {
            ExtensionRuntime.get(XcadeyHostService.this)
                    .unsubscribeConfiguration(Binder.getCallingUid(), listener);
        }

        @Override
        public void performOperation(String packageName, int operation, Bundle payload, IOperationResult result) {
            ExtensionRuntime.get(XcadeyHostService.this)
                    .performOperation(Binder.getCallingUid(), packageName, operation, payload, result);
        }

        @Override
        public void cancelOperation(IOperationResult result) {
            ExtensionRuntime.get(XcadeyHostService.this).cancelOperation(Binder.getCallingUid(), result);
        }

        @Override
        public void changeRadio(String packageName, IRideStateListener session, int radio,
                String resourceId, boolean acquire, IOperationResult result) {
            ExtensionRuntime.get(XcadeyHostService.this).changeRadio(Binder.getCallingUid(),
                    packageName, session, radio, resourceId, acquire, result);
        }

        @Override
        public void subscribeFieldStream(String packageName, IRideStateListener session, String fieldKey,
                IFieldStreamListener listener) {
            ExtensionRuntime.get(XcadeyHostService.this)
                    .subscribeFieldStream(Binder.getCallingUid(), packageName, session, fieldKey, listener);
        }

        @Override
        public void unsubscribeFieldStream(IFieldStreamListener listener) {
            ExtensionRuntime.get(XcadeyHostService.this).unsubscribeFieldStream(Binder.getCallingUid(), listener);
        }

        @Override
        public void acknowledgeFieldStream(long sequence, IFieldStreamListener listener) {
            ExtensionRuntime.get(XcadeyHostService.this)
                    .acknowledgeFieldStream(Binder.getCallingUid(), sequence, listener);
        }

        @Override public void subscribeFieldValues(String packageName, IRideStateListener session, String streamKey,
                IFieldValuesListener listener) {
            ExtensionRuntime.get(XcadeyHostService.this)
                    .subscribeFieldValues(Binder.getCallingUid(), packageName, session, streamKey, listener);
        }

        @Override public void unsubscribeFieldValues(IFieldValuesListener listener) {
            ExtensionRuntime.get(XcadeyHostService.this).unsubscribeFieldValues(Binder.getCallingUid(), listener);
        }

        @Override public void acknowledgeFieldValues(long sequence, IFieldValuesListener listener) {
            ExtensionRuntime.get(XcadeyHostService.this)
                    .acknowledgeFieldValues(Binder.getCallingUid(), sequence, listener);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return Wire.HOST_ACTION.equals(intent.getAction()) ? binder : null;
    }
}
