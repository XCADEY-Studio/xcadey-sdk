package com.xcadey.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class RoutePoiTest {
    @Test
    public void decodesOnePoiWithTwoPassesAndPreservesLegacyRoutes() throws Exception {
        RideRoute legacy = new RideRoute(new JSONObject("{\"kind\":\"savedRoute\"}"));
        assertTrue(legacy.pois().isEmpty());
        assertFalse(legacy.poisTruncated());
        RideRoute route = new RideRoute(new JSONObject("{\"poisTruncated\":true,\"pois\":["
                + "{\"id\":\"bad\",\"latitude\":23,\"longitude\":113,\"distancesAlongRouteMeters\":[4,2]},"
                + "{\"id\":\"wpt-2\",\"name\":\"Water stop\",\"latitude\":23,\"longitude\":113,"
                + "\"category\":\"WATER\",\"distancesAlongRouteMeters\":[111.2,556.0]}]}"));
        List<RoutePoi> points = route.pois();
        assertEquals(1, points.size());
        RoutePoi water = points.get(0);
        assertEquals("wpt-2", water.id());
        assertEquals("Water stop", water.name());
        assertEquals(PoiCategory.WATER, water.category());
        assertEquals(Arrays.asList(111.2, 556.0), water.distancesAlongRouteMeters());
        assertTrue(route.poisTruncated());
    }
}
