package com.xcadey.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import android.os.RemoteException;
import android.widget.RemoteViews;

import com.xcadey.sdk.internal.IFieldResult;
import com.xcadey.sdk.internal.IFieldValuesSink;
import com.xcadey.sdk.internal.IXcadeyExtension;
import com.xcadey.sdk.internal.Wire;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Map;
import java.time.Duration;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ConfiguredFieldTest {
    @Test public void namedProducerCleanupRunsOnceAndStopsFurtherEmission() throws RemoteException {
        CapturingExtension extension = new CapturingExtension();
        IXcadeyExtension service = bind(extension);
        int[] deliveries = {0};
        IFieldValuesSink sink = new IFieldValuesSink.Stub() {
            @Override public void onValues(Bundle values) { deliveries[0]++; }
        };
        service.startFieldValues("timer-pair", sink);
        shadowOf(Looper.getMainLooper()).idle();
        extension.emitter.publish(Map.of("elapsed", 1.0));
        assertEquals(1, deliveries[0]);
        service.stopFieldValues(sink);
        service.stopFieldValues(sink);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250));
        extension.emitter.publish(Map.of("elapsed", 2.0));
        assertEquals(1, deliveries[0]);
        assertEquals(1, extension.cleanups);
    }

    @Test
    public void configuredFieldGetsPreviewAndActualSlotDimensions() throws RemoteException {
        CapturingExtension extension = new CapturingExtension();
        IXcadeyExtension service = bind(extension);
        Result result = new Result();
        Bundle config = new Bundle();
        config.putBoolean("preview", true);
        config.putInt("widthPx", 260);
        config.putInt("heightPx", 130);
        config.putInt(Wire.FIELD_GRID_COLUMNS, 30);
        config.putInt(Wire.FIELD_GRID_ROWS, 12);

        service.evaluateConfiguredField("timer", Bundle.EMPTY, config, result);

        assertTrue(extension.config.isPreview());
        assertEquals(260, extension.config.widthPx());
        assertEquals(130, extension.config.heightPx());
        assertEquals(30, extension.config.gridColumns());
        assertEquals(12, extension.config.gridRows());
        assertNull(extension.metrics.get(RideMetrics.Metric.ELAPSED_SECONDS));
        assertEquals(42, result.value.getDouble(Wire.FIELD_NUMBER), 0);
    }

    @Test
    public void graphicFormatsAndHeaderAreIndependentWireUpdates() {
        RemoteViews views = new RemoteViews("android", android.R.layout.simple_list_item_1);
        Bundle formatOnly = FieldValue.graphic(views, 23.5,
                new GraphicFieldConfig(null, GraphicFieldConfig.Format.DURATION)).encode();
        assertEquals(23.5, formatOnly.getDouble(Wire.FIELD_NUMBER), 0);
        assertEquals("duration", formatOnly.getString(Wire.FIELD_FORMAT));
        assertNull(formatOnly.get(Wire.FIELD_HEADER));
        Bundle headerOnly = FieldValue.graphic(views, null, new GraphicFieldConfig(false, null)).encode();
        assertEquals(Boolean.FALSE, headerOnly.get(Wire.FIELD_HEADER));
        assertNull(headerOnly.get(Wire.FIELD_FORMAT));
        assertNull(headerOnly.get(Wire.FIELD_NUMBER));
    }

    @Test
    public void olderFieldImplementationsKeepTheirLiveCallback() throws RemoteException {
        LegacyExtension extension = new LegacyExtension();
        IXcadeyExtension service = bind(extension);
        Result result = new Result();
        Bundle metrics = new Bundle();
        metrics.putDouble("elapsedSeconds", 17);
        service.evaluateConfiguredField("legacy", metrics, Bundle.EMPTY, result);
        assertEquals(17, result.value.getDouble(Wire.FIELD_NUMBER), 0);

        Bundle preview = new Bundle();
        preview.putBoolean("preview", true);
        service.evaluateConfiguredField("legacy", Bundle.EMPTY, preview, result);
        assertTrue(result.value.isEmpty());
    }

    private static IXcadeyExtension bind(XcadeyExtension extension) {
        return IXcadeyExtension.Stub.asInterface(extension.onBind(new Intent(Wire.EXTENSION_ACTION)));
    }

    private static final class CapturingExtension extends XcadeyExtension {
        FieldViewConfig config;
        RideMetrics metrics;
        FieldValues.Emitter emitter;
        int cleanups;

        @Override protected Runnable startFieldValues(String id, FieldValues.Emitter producer) {
            emitter = producer;
            return () -> cleanups++;
        }

        @Override
        protected String extensionId() { return "capture"; }

        @Override
        protected FieldValue evaluateField(String fieldId, RideMetrics sample, FieldViewConfig slot) {
            metrics = sample;
            config = slot;
            return FieldValue.number(42);
        }
    }

    private static final class LegacyExtension extends XcadeyExtension {
        @Override
        protected String extensionId() { return "legacy"; }

        @Override
        protected FieldValue evaluateField(String fieldId, RideMetrics metrics) {
            return FieldValue.number(metrics.get(RideMetrics.Metric.ELAPSED_SECONDS));
        }
    }

    private static final class Result extends IFieldResult.Stub {
        Bundle value;

        @Override
        public void onResult(Bundle result) {
            value = result;
        }
    }
}
