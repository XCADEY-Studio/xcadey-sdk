package com.xcadey.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class RidePageLayoutTest {
    @Test
    public void olderHostKeepsPageIdentityWithoutLayoutDetails() throws Exception {
        Bundle values = new Bundle();
        values.putString("id", "legacy-page");
        values.putInt("index", 1);
        RidePage page = new RidePage(values);
        assertEquals("legacy-page", page.id());
        assertEquals(1, page.index());
        assertNull(page.layoutDetails());

        ActiveRideProfile legacy = new ActiveRideProfile(new JSONObject(
                "{\"dataPages\":[{\"slots\":[{\"builtInFieldId\":\"power\"}]}]}"));
        ActiveRideProfile.Slot slot = legacy.dataPages().get(0).slots().get(0);
        assertEquals("power", slot.builtInFieldId());
        assertNull(slot.gridColumns());
        assertNull(slot.gridRows());
    }

    @Test
    public void visibleLayoutDecodesMapFlagAndOrderedFieldSpans() {
        Bundle values = new Bundle();
        values.putString("layoutDetails", "{\"id\":\"map\",\"layout\":\"l2Map\",\"mapPage\":true,"
                + "\"slots\":[{\"builtInFieldId\":\"speed\",\"gridColumns\":30,\"gridRows\":10},"
                + "{\"extensionFieldId\":\"com.example/demo/power\",\"gridColumns\":30,\"gridRows\":10}]}");

        ActiveRideProfile.Page layout = new RidePage(values).layoutDetails();
        assertEquals("map", layout.id());
        assertEquals("l2Map", layout.layout());
        assertTrue(layout.isMapPage());
        assertEquals("speed", layout.slots().get(0).builtInFieldId());
        assertEquals("com.example/demo/power", layout.slots().get(1).extensionFieldId());
        assertEquals(Integer.valueOf(30), layout.slots().get(0).gridColumns());
        assertEquals(Integer.valueOf(10), layout.slots().get(1).gridRows());
    }
}
