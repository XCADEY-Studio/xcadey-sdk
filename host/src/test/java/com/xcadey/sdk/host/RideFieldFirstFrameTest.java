package com.xcadey.sdk.host;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.res.XmlResourceParser;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.RemoteViews;

import com.xcadey.sdk.FieldValue;
import com.xcadey.sdk.FieldViewConfig;
import com.xcadey.sdk.RideMetrics;
import com.xcadey.sdk.XcadeyExtension;
import com.xcadey.sdk.internal.Wire;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE, shadows = RideFieldFirstFrameTest.CatalogShadow.class)
public final class RideFieldFirstFrameTest {
    private static final String SLOT = "ride-page:0";

    private final List<ServiceConnection> bindings = new ArrayList<>();
    private final List<RemoteViews> frames = new ArrayList<>();
    private final List<Map<String, Object>> results = new ArrayList<>();
    private FieldRuntime runtime;
    private FieldSpec field;
    private ComponentName serviceComponent;
    private boolean enabled = true;

    @Before public void configureRuntime() {
        Context context = new ContextWrapper(RuntimeEnvironment.getApplication()) {
            @Override public boolean bindService(Intent intent, ServiceConnection connection, int flags) {
                bindings.add(connection);
                return true;
            }

            @Override public void unbindService(ServiceConnection connection) {}
        };
        String packageName = context.getPackageName();
        serviceComponent = new ComponentName(packageName, "Dashboard");
        Map<String, String> attributes = Map.of("id", "page", "label", "Dashboard", "inputs", "elapsedSeconds");
        XmlResourceParser xml = (XmlResourceParser) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {XmlResourceParser.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getAttributeValue": return attributes.get(args[1]);
                        case "getAttributeResourceValue":
                        case "getAttributeIntValue": return args[2];
                        case "getAttributeBooleanValue": return "graphical".equals(args[1]) || (Boolean) args[2];
                        default: throw new AssertionError(method.getName());
                    }
                });
        field = FieldSpec.read(xml, context.getResources(), packageName + "/demo/");
        CatalogShadow.entry = new ExtensionCatalog.Entry(serviceComponent, Binder.getCallingUid(), "demo",
                "Dashboard", "install", Map.of(field.key, field));
        runtime = new FieldRuntime(context, new Handler(Looper.getMainLooper()), new ExtensionCatalog(context),
                entry -> enabled, FieldRuntime.Purpose.RIDE_VIEW);
        runtime.observe(SLOT, frames::add);
    }

    @Test public void handshakeDrawsImmediatelyUsingLatestSampleAndMeasuredSize() {
        measure(10);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(800));
        assertTrue(results.isEmpty());
        assertNull(frames.get(0));

        measure(23);
        assertEquals(List.of(Map.of(SLOT, "searching")), results);
        runtime.resize(SLOT, 480, 752, 60, 60);
        Dashboard service = connect(bindings.get(0));

        assertEquals(List.of(23.0), service.samples);
        assertEquals(480, service.config.widthPx());
        assertEquals(60, service.config.gridRows());
        assertEquals(2, frames.size());
        assertSame(service.view, frames.get(1));
        assertEquals(2, results.size());
    }

    @Test public void previousBindingsCannotRenderAfterLeavingOrRevokingThePage() {
        measure(10);
        runtime.clear();
        measure(20);
        assertTrue(connect(bindings.get(0)).samples.isEmpty());

        enabled = false;
        runtime.revoke(serviceComponent.getPackageName());
        assertTrue(connect(bindings.get(1)).samples.isEmpty());
        assertEquals(Map.of(SLOT, "unavailable"), results.get(1));
        assertEquals(1, frames.size());

        enabled = true;
        measure(30);
        Dashboard service = connect(bindings.get(2));
        assertEquals(List.of(30.0), service.samples);
        assertSame(service.view, frames.get(1));
    }

    @Test public void unansweredHandshakeFinishesWithoutDrawing() {
        measure(10);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertEquals(List.of(Map.of(SLOT, "unavailable")), results);
        assertTrue(connect(bindings.get(0)).samples.isEmpty());
        assertEquals(1, frames.size());
    }

    private void measure(double elapsedSeconds) {
        Bundle metrics = new Bundle();
        metrics.putDouble("elapsedSeconds", elapsedSeconds);
        runtime.measure(Map.of(SLOT, field.key), metrics, results::add);
    }

    private Dashboard connect(ServiceConnection binding) {
        Dashboard service = new Dashboard(serviceComponent.getPackageName());
        assertEquals(serviceComponent.getPackageName(), service.view.getPackage());
        binding.onServiceConnected(serviceComponent, service.onBind(new Intent(Wire.EXTENSION_ACTION)));
        shadowOf(Looper.getMainLooper()).idle();
        return service;
    }

    private static final class Dashboard extends XcadeyExtension {
        final RemoteViews view;
        final List<Double> samples = new ArrayList<>();
        FieldViewConfig config;

        Dashboard(String packageName) {
            view = new RemoteViews(packageName, android.R.layout.simple_list_item_1);
        }

        @Override protected String extensionId() { return "demo"; }

        @Override protected FieldValue evaluateField(String fieldId, RideMetrics metrics, FieldViewConfig config) {
            this.config = config;
            samples.add(metrics.get(RideMetrics.Metric.ELAPSED_SECONDS));
            return FieldValue.graphic(view);
        }
    }

    @Implements(value = ExtensionCatalog.class, isInAndroidSdk = false)
    public static class CatalogShadow {
        static ExtensionCatalog.Entry entry;

        @Implementation protected ExtensionCatalog.Entry find(String packageName) {
            return entry.packageName().equals(packageName) ? entry : null;
        }
    }
}
