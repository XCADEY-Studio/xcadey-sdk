package com.xcadey.sdk.host;

import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;

import com.xcadey.sdk.MapCoordinate;
import com.xcadey.sdk.MapOverlayChange;
import com.xcadey.sdk.XcadeyExtension;
import com.xcadey.sdk.internal.IMapLayerSink;
import com.xcadey.sdk.internal.IXcadeyExtension;
import com.xcadey.sdk.internal.Wire;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ExtensionMapSessionTest {
    private static final List<MapOverlayChange> ONE_MARKER = Collections.singletonList(
            MapOverlayChange.symbol("dot", new MapCoordinate(23, 113), 0xff16a0ac));

    @Test public void closesTheEmitterAndRunsCleanupOnceForEachLayer() throws Exception {
        TestExtension extension = Robolectric.buildService(TestExtension.class).create().get();
        IXcadeyExtension binder = IXcadeyExtension.Stub.asInterface(
                extension.onBind(new Intent(Wire.EXTENSION_ACTION)));
        CountingSink first = new CountingSink();
        binder.startMapLayer(first);
        binder.startMapLayer(first);
        shadowOf(Looper.getMainLooper()).idle();
        MapOverlayChange.Emitter old = extension.emitter;
        assertEquals(1, first.batches);
        binder.stopMapLayer(first);
        binder.stopMapLayer(first);
        shadowOf(Looper.getMainLooper()).idle();
        old.publish(ONE_MARKER);
        assertEquals(1, first.batches);
        assertEquals(1, extension.cleanups);

        CountingSink second = new CountingSink();
        binder.startMapLayer(second);
        shadowOf(Looper.getMainLooper()).idle();
        old.publish(ONE_MARKER);
        assertEquals(1, second.batches);
        extension.onDestroy();
        extension.emitter.publish(ONE_MARKER);
        assertEquals(1, second.batches);
        assertEquals(2, extension.cleanups);
    }

    public static final class TestExtension extends XcadeyExtension {
        MapOverlayChange.Emitter emitter;
        int cleanups;

        @Override protected String extensionId() { return "map-test"; }

        @Override protected Runnable startMap(MapOverlayChange.Emitter emitter) {
            this.emitter = emitter;
            emitter.publish(ONE_MARKER);
            return () -> cleanups++;
        }
    }

    private static final class CountingSink extends IMapLayerSink.Stub {
        int batches;

        @Override public void onChanges(Bundle changes) { batches++; }
    }
}
