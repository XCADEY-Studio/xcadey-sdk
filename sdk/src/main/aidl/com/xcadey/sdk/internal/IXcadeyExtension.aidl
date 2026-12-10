package com.xcadey.sdk.internal;

import android.os.Bundle;
import com.xcadey.sdk.internal.IExtensionProbe;
import com.xcadey.sdk.internal.IFieldResult;
import com.xcadey.sdk.internal.IExtensionSensorEvents;
import com.xcadey.sdk.internal.IOperationResult;
import com.xcadey.sdk.internal.IFieldValuesSink;
import com.xcadey.sdk.internal.IMapLayerSink;
import com.xcadey.sdk.internal.IFitWriterSink;

oneway interface IXcadeyExtension {
    void describe(IExtensionProbe probe);
    void evaluateField(String fieldId, in Bundle metrics, IFieldResult callback);
    void evaluateConfiguredField(String fieldId, in Bundle metrics, in Bundle config,
            IFieldResult callback);
    void startDeviceScan(IExtensionSensorEvents events);
    void connectDevice(String id, IExtensionSensorEvents events);
    void stopDeviceSession(IExtensionSensorEvents events);
    void runBonusAction(String actionId, IOperationResult result);
    void runMapPoiAction(String poiId, String actionId, IOperationResult result);
    void startFieldValues(String streamId, IFieldValuesSink sink);
    void stopFieldValues(IFieldValuesSink sink);
    void startMapLayer(IMapLayerSink sink);
    void stopMapLayer(IMapLayerSink sink);
    void startFitWriter(IFitWriterSink sink);
    void stopFitWriter(IFitWriterSink sink);
    void startFitWriterWithProtocol(IFitWriterSink sink, int hostMinor);
}
