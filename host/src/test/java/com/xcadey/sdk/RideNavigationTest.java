package com.xcadey.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(manifest = Config.NONE, sdk = 27)
public class RideNavigationTest {
    @Test public void olderHostSnapshotStillReportsDistanceAndPhase() throws Exception {
        RideNavigation navigation = new RideNavigation(new JSONObject()
                .put("phase", "followingRoute").put("distanceToNextTurnMeters", 40));
        assertEquals(RideNavigation.Phase.FOLLOWING_ROUTE, navigation.phase());
        assertEquals(Double.valueOf(40), navigation.distanceToNextTurnMeters());
        assertNull(navigation.nextTurnType());
        assertFalse(navigation.arrived());
        assertNull(navigation.remainingAscentMeters());
        assertNull(navigation.estimatedTimeToDestinationSeconds());
        assertNull(navigation.estimatedArrivalLocalSeconds());
    }

    @Test public void readsOptionalCourseEstimatesIncludingZero() throws Exception {
        RideNavigation navigation = new RideNavigation(new JSONObject()
                .put("remainingAscentMeters", 0.0)
                .put("estimatedTimeToDestinationSeconds", 52.5)
                .put("estimatedArrivalLocalSeconds", 0.0));
        assertEquals(Double.valueOf(0), navigation.remainingAscentMeters());
        assertEquals(Double.valueOf(52.5), navigation.estimatedTimeToDestinationSeconds());
        assertEquals(Double.valueOf(0), navigation.estimatedArrivalLocalSeconds());
    }

    @Test public void publishesTurnDirectionAndExplicitArrival() throws Exception {
        RideNavigation turning = new RideNavigation(new JSONObject()
                .put("nextTurnType", "slightLeft"));
        assertEquals(RideNavigation.TurnType.SLIGHT_LEFT, turning.nextTurnType());
        RideNavigation arrival = new RideNavigation(new JSONObject()
                .put("phase", "idle").put("arrived", true));
        assertEquals(RideNavigation.Phase.IDLE, arrival.phase());
        assertTrue(arrival.arrived());
        assertNull(arrival.distanceToNextTurnMeters());
    }
}
