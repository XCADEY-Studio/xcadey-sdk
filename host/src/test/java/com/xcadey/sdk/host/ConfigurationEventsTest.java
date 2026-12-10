package com.xcadey.sdk.host;

import static org.junit.Assert.assertEquals;

import android.content.ComponentName;

import com.xcadey.sdk.ConfigurationListener.Scope;
import com.xcadey.sdk.internal.IConfigurationListener;
import com.xcadey.sdk.internal.Wire;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ConfigurationEventsTest {
    private final ExtensionCatalog.Entry extension = new ExtensionCatalog.Entry(
            new ComponentName("com.example.extension", "ExampleService"),
            10024, "example", "Example", "certificate", Collections.emptyMap());
    private final AtomicInteger grants = new AtomicInteger();
    private final ConfigurationEvents events = new ConfigurationEvents(ignored -> grants.get());
    private final Recording listener = new Recording();

    @Test
    public void lateGrantReplaysOnlyCurrentScopeAndRevocationStopsFurtherData() {
        events.publish(Scope.RIDER_PROFILE, "{\"ftpWatts\":200}");
        events.publish(Scope.BIKES, "[]");
        int oldScopes = Wire.RIDER_PROFILE | Wire.BIKES | Wire.SAVED_SENSORS | Wire.RIDING_LOCATION
                | Wire.RIDE_NAVIGATION | Wire.SAVED_POIS;
        events.subscribe(extension, oldScopes, listener);
        assertEquals(Arrays.asList("1:false", "2:false", "4:false", "8:false", "16:false", "32:false"), listener.access);
        assertEquals(Collections.emptyList(), listener.data);

        grants.set(Wire.BIKES);
        events.onGrantChanged(extension.packageName());
        events.publish(Scope.RIDER_PROFILE, "{\"ftpWatts\":210}");
        events.publish(Scope.BIKES, "[]");
        events.publish(Scope.BIKES, "[{\"id\":\"two\"}]");
        assertEquals(Arrays.asList("2:[]", "2:[{\"id\":\"two\"}]"), listener.data);

        grants.set(Wire.SAVED_SENSORS);
        events.onGrantChanged(extension.packageName());
        events.publish(Scope.BIKES, "[{\"id\":\"three\"}]");
        events.publish(Scope.SAVED_SENSORS, "[]");
        assertEquals(Arrays.asList("1:false", "2:false", "4:false", "8:false", "16:false", "32:false",
                "2:true", "2:false", "4:true"),
                listener.access);
        assertEquals(Arrays.asList("2:[]", "2:[{\"id\":\"two\"}]", "4:[]"), listener.data);
    }

    @Test
    public void navigationAccessDoesNotExposeLocation() {
        grants.set(Wire.RIDE_NAVIGATION);
        events.publish(Scope.RIDING_LOCATION, "{\"latitude\":23,\"longitude\":114}");
        events.publish(Scope.RIDE_NAVIGATION, "{\"zoomLevel\":13}");
        events.subscribe(extension, Wire.RIDING_LOCATION | Wire.RIDE_NAVIGATION, listener);
        assertEquals(Arrays.asList("8:false", "16:true"), listener.access);
        assertEquals(Collections.singletonList("16:{\"zoomLevel\":13}"), listener.data);
    }

    @Test
    public void mapZoomNeedsItsOwnGrantAndReplaysSameLevelAfterReturning() {
        String level = "{\"zoomLevel\":16}";
        events.publish(Scope.MAP_ZOOM, level);
        grants.set(Wire.RIDE_NAVIGATION);
        events.subscribe(extension, Wire.MAP_ZOOM, listener);
        assertEquals(Collections.singletonList("2048:false"), listener.access);
        assertEquals(Collections.emptyList(), listener.data);

        events.clear(Scope.MAP_ZOOM);
        grants.set(Wire.MAP_ZOOM);
        events.onGrantChanged(extension.packageName());
        assertEquals(Collections.emptyList(), listener.data);
        events.publish(Scope.MAP_ZOOM, level);
        events.publish(Scope.MAP_ZOOM, level);
        events.clear(Scope.MAP_ZOOM);
        events.publish(Scope.MAP_ZOOM, level);
        assertEquals(Arrays.asList("2048:" + level, "2048:" + level), listener.data);
    }

    @Test
    public void routePathsDerivedFromCurrentLocationAreRedactedOnRevocation() {
        String basic = "{\"kind\":\"destination\"}";
        String detailed = "{\"kind\":\"destination\",\"segments\":[[[23,114],[23.1,114]]]}";
        grants.set(Wire.RIDE_ROUTE);
        events.publishRoute(basic, detailed);
        events.subscribe(extension, Wire.RIDE_ROUTE, listener);
        assertEquals(Collections.singletonList("1024:" + basic), listener.data);

        grants.set(Wire.RIDE_ROUTE | Wire.RIDING_LOCATION);
        events.onGrantChanged(extension.packageName());
        grants.set(Wire.RIDE_ROUTE);
        events.onGrantChanged(extension.packageName());
        events.publishRoute("{}", null);
        assertEquals(Collections.singletonList("1024:true"), listener.access);
        assertEquals(Arrays.asList("1024:" + basic, "1024:" + detailed, "1024:" + basic, "1024:{}"),
                listener.data);
    }

    @Test
    public void savedPoiGrantReplaysOnlyThatSnapshotAndRevocationStopsChanges() {
        grants.set(Wire.RIDE_NAVIGATION);
        events.publish(Scope.SAVED_POIS, "[{\"id\":\"1\"}]");
        events.subscribe(extension, Wire.RIDE_NAVIGATION | Wire.SAVED_POIS, listener);
        assertEquals(Collections.emptyList(), listener.data);
        grants.set(Wire.SAVED_POIS);
        events.onGrantChanged(extension.packageName());
        assertEquals(Collections.singletonList("32:[{\"id\":\"1\"}]"), listener.data);
        grants.set(0);
        events.onGrantChanged(extension.packageName());
        events.publish(Scope.SAVED_POIS, "[]");
        assertEquals(Collections.singletonList("32:[{\"id\":\"1\"}]"), listener.data);
    }

    @Test
    public void subscriptionIsLimitedToRequestedScopesAndItsOwnUid() {
        grants.set(Wire.CONFIGURATION_MASK);
        events.subscribe(extension, Wire.SAVED_SENSORS, listener);
        events.unsubscribe(extension.uid + 1, listener);
        events.publish(Scope.RIDER_PROFILE, "{}");
        events.publish(Scope.SAVED_SENSORS, "[]");
        events.removePackage(extension.packageName());
        events.publish(Scope.SAVED_SENSORS, "[{\"id\":\"new\"}]");
        assertEquals(Arrays.asList("4:true", "4:false"), listener.access);
        assertEquals(Collections.singletonList("4:[]"), listener.data);
    }

    @Test
    public void productInfoAndRideProfileDoNotExposeTheHardwareSerial() {
        grants.set(Wire.DEVICE_INFO | Wire.ACTIVE_RIDE_PROFILE);
        events.publish(Scope.DEVICE_INFO, "{\"model\":\"Alpha800\"}");
        events.publish(Scope.DEVICE_SERIAL, "{\"serial\":\"example\"}");
        events.publish(Scope.ACTIVE_RIDE_PROFILE, "{\"index\":2}");
        events.subscribe(extension, Wire.DEVICE_INFO | Wire.DEVICE_SERIAL | Wire.ACTIVE_RIDE_PROFILE, listener);
        assertEquals(Arrays.asList("64:true", "128:false", "256:true"), listener.access);
        assertEquals(Arrays.asList("64:{\"model\":\"Alpha800\"}", "256:{\"index\":2}"), listener.data);

        grants.set(Wire.DEVICE_INFO | Wire.DEVICE_SERIAL);
        events.onGrantChanged(extension.packageName());
        events.publish(Scope.ACTIVE_RIDE_PROFILE, "{\"index\":0}");
        assertEquals(Arrays.asList("64:true", "128:false", "256:true", "128:true", "256:false"), listener.access);
        assertEquals(Arrays.asList("64:{\"model\":\"Alpha800\"}", "256:{\"index\":2}",
                "128:{\"serial\":\"example\"}"), listener.data);
    }

    private static final class Recording extends IConfigurationListener.Stub {
        final List<String> access = new ArrayList<>();
        final List<String> data = new ArrayList<>();

        @Override
        public void onAccess(int scope, boolean granted) { access.add(scope + ":" + granted); }

        @Override
        public void onSnapshot(int scope, String json) { data.add(scope + ":" + json); }
    }
}
