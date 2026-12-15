package com.xcadey.sdk.host;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Resources;
import android.os.Bundle;
import android.util.Xml;

import com.xcadey.sdk.ConfigurationListener.Scope;
import com.xcadey.sdk.host.ExtensionManagement.Permission;
import com.xcadey.sdk.internal.Wire;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;
import org.xmlpull.v1.XmlPullParser;

import java.io.StringReader;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ExtensionPermissionDeclarationTest {
    @Test
    public void explicitPermissionListIgnoresUnknownAndNestedIdsAndDeduplicates() throws Exception {
        XmlPullParser xml = Xml.newPullParser();
        xml.setInput(new StringReader("<permissions><permission id='FIT'/>"
                + "<permission id='FUTURE'/><group><permission id='NETWORK'/></group>"
                + "<permission id='FIT'/></permissions>"));
        xml.nextTag();
        assertEquals(EnumSet.of(Permission.FIT), ExtensionCatalog.readPermissions(xml));
        assertEquals(XmlPullParser.END_TAG, xml.getEventType());
        assertEquals("permissions", xml.getName());
    }

    @Test
    public void adoptingDeclarationsKeepsMatchingGrantsAndRemovingPermissionsClearsThem() {
        Context app = RuntimeEnvironment.getApplication();
        Resources base = app.getResources();
        Resources capabilities = new Resources(base.getAssets(), base.getDisplayMetrics(),
                base.getConfiguration()) {
            @Override public boolean getBoolean(int id) {
                if (id == R.bool.xcadey_host_extension_sensors_enabled) return false;
                return super.getBoolean(id);
            }
        };
        Context host = new ContextWrapper(app) {
            @Override public Context getApplicationContext() { return this; }
            @Override public Resources getResources() { return capabilities; }
        };
        ExtensionRuntime runtime = ReflectionHelpers.callConstructor(ExtensionRuntime.class,
                ClassParameter.from(Context.class, host));
        ExtensionCatalog.Entry legacy = entry(null);
        app.getSharedPreferences("xcadey_extension_grants_v1", Context.MODE_PRIVATE)
                .edit().putString(legacy.packageName(), legacy.grantKey()).apply();
        runtime.setOperationAccess(legacy, Wire.PERMISSION_FIT, true);
        runtime.setLiveRideEnabled(legacy, true);
        runtime.setConfigurationAccess(legacy, Scope.RIDE_NAVIGATION, true);
        assertTrue(runtime.hasOperationAccess(legacy, Wire.PERMISSION_FIT));
        assertTrue(runtime.hasConfigurationAccess(legacy, Scope.RIDE_ROUTE));

        ExtensionCatalog.Entry declared = entry(EnumSet.of(Permission.FIT, Permission.NETWORK,
                Permission.EXTENSION_SENSORS));
        assertTrue(Permission.FIT.appliesTo(runtime, declared));
        assertFalse(Permission.LIVE_RIDE.appliesTo(runtime, declared));
        assertFalse(runtime.isLiveRideEnabled(declared));
        assertFalse(runtime.hasConfigurationAccess(declared, Scope.RIDE_ROUTE));
        runtime.clearUndeclaredGrants(declared);

        Bundle states = ExtensionManagement.permissionStates(runtime, declared).getBundle("states");
        assertEquals(Permission.values().length, states.size());
        assertEquals(Wire.PERMISSION_GRANTED, states.getInt("FIT"));
        assertEquals(Wire.PERMISSION_DENIED, states.getInt("NETWORK"));
        assertEquals(Wire.PERMISSION_NOT_DECLARED, states.getInt("NAVIGATION"));
        assertEquals(Wire.PERMISSION_UNSUPPORTED, states.getInt("EXTENSION_SENSORS"));

        ExtensionCatalog.Entry empty = entry(EnumSet.noneOf(Permission.class));
        assertFalse(runtime.hasOperationAccess(empty, Wire.PERMISSION_FIT));
        runtime.clearUndeclaredGrants(empty);
        assertFalse(runtime.hasOperationAccess(declared, Wire.PERMISSION_FIT));
        assertFalse(runtime.isLiveRideEnabled(legacy));
        assertFalse(runtime.hasConfigurationAccess(legacy, Scope.RIDE_ROUTE));
    }

    private static ExtensionCatalog.Entry entry(Set<Permission> permissions) {
        return new ExtensionCatalog.Entry(new ComponentName("test.permissions", "test.permissions.Service"),
                20_001, "permissions", "Permissions", "installed", Collections.emptyMap(),
                Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap(),
                false, false, Collections.emptyMap(), permissions);
    }
}
