package com.xcadey.sdk.host;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;

import com.xcadey.sdk.RideState;
import com.xcadey.sdk.internal.Wire;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ExtensionMapStyleTest {
    @Test
    public void classifiedPinRequiresAnExplicitKnownCategoryAndMapGrant() {
        int operation = Wire.LAUNCH_CLASSIFIED_PIN_DROP;
        Bundle pin = new Bundle();
        pin.putDoubleArray("coordinates", new double[] {23.1291, 113.2644});
        assertEquals(Wire.PERMISSION_MAP, ExtensionOperations.permission(operation));
        assertTrue(ExtensionOperations.validMapPayload(Wire.LAUNCH_PIN_DROP, pin));
        assertFalse(ExtensionOperations.validMapPayload(operation, pin));
        pin.putString("poiCategory", "UNKNOWN");
        assertFalse(ExtensionOperations.validMapPayload(operation, pin));
        pin.putString("poiCategory", "COFFEE");
        assertTrue(ExtensionOperations.validMapPayload(operation, pin));
    }

    @Test
    public void focusWithZoomRequiresMapControlAndNoOverlayPayload() {
        int operation = Wire.SHOW_MAP_PAGE_WITH_ZOOM;
        assertEquals(Wire.PERMISSION_MAP, ExtensionOperations.permission(operation));
        assertTrue(ExtensionOperations.validMapPayload(operation, Bundle.EMPTY));
    }

    @Test
    public void batchRequiresUniqueIdsSupportedItemsAndBoundedPayload() {
        Bundle symbol = mapChange(Wire.SET_MAP_SYMBOL, "dot");
        Bundle removal = mapChange(Wire.REMOVE_MAP_OVERLAY, "old");
        Bundle icon = mapIcon("icon");
        Bundle batch = mapBatch(symbol, removal, icon);
        assertTrue(ExtensionOperations.validMapPayload(Wire.UPDATE_MAP_OVERLAYS, batch));
        assertFalse(ExtensionOperations.validMapPayload(Wire.UPDATE_MAP_OVERLAYS, mapBatch()));
        assertFalse(ExtensionOperations.validMapPayload(Wire.UPDATE_MAP_OVERLAYS, mapBatch(symbol, symbol)));
        assertFalse(ExtensionOperations.validMapPayload(Wire.UPDATE_MAP_OVERLAYS,
                mapBatch(removal, mapChange(Wire.ZOOM_MAP, "zoom"))));
        assertFalse(ExtensionOperations.validMapPayload(Wire.UPDATE_MAP_OVERLAYS,
                mapBatch(icon, mapIcon("second"), mapIcon("third"))));
        symbol.putDoubleArray("coordinates", new double[] {91, 113});
        assertFalse(ExtensionOperations.validMapPayload(Wire.UPDATE_MAP_OVERLAYS, batch));
        assertEquals(Wire.PERMISSION_MAP, ExtensionOperations.permission(Wire.UPDATE_MAP_OVERLAYS));
        assertFalse(ExtensionOperations.rideAllows(Wire.UPDATE_MAP_OVERLAYS, RideState.IDLE));
        assertTrue(ExtensionOperations.rideAllows(Wire.UPDATE_MAP_OVERLAYS, RideState.RECORDING));
    }

    @Test
    public void acceptsStyledLinesInBatchesOnlyWithValidCoordinatesAndWidth() {
        Bundle line = mapChange(Wire.SET_STYLED_MAP_POLYLINE, "line");
        line.putDoubleArray("coordinates", new double[] {23.13, 113.27, 23.14, 113.28});
        Bundle mixed = mapBatch(mapChange(Wire.SET_MAP_SYMBOL, "dot"), line);
        assertFalse(ExtensionOperations.validMapPayload(Wire.UPDATE_MAP_OVERLAYS, mixed));
        line.putDouble("widthDp", 8);
        assertTrue(ExtensionOperations.validMapPayload(Wire.UPDATE_MAP_OVERLAYS, mixed));
        line.putDouble("widthDp", 25);
        assertFalse(ExtensionOperations.validMapPayload(Wire.UPDATE_MAP_OVERLAYS, mixed));
        assertEquals(0, ExtensionOperations.permission(Wire.PUBLISH_MAP_LAYER));
    }

    private static Bundle mapBatch(Bundle... changes) {
        Bundle batch = new Bundle();
        batch.putParcelableArrayList("mapChanges", new ArrayList<>(Arrays.asList(changes)));
        return batch;
    }

    private static Bundle mapChange(int operation, String id) {
        Bundle change = new Bundle();
        change.putInt("operation", operation);
        change.putString("id", id);
        change.putInt("color", 0xff1762a3);
        change.putDoubleArray("coordinates", new double[] {23.13, 113.27});
        return change;
    }

    private static Bundle mapIcon(String id) {
        Bundle icon = mapChange(Wire.SET_MAP_ICON, id);
        icon.putDouble("bearingDegrees", 90);
        icon.putByteArray("iconPng", new byte[Wire.MAX_MAP_ICON_BYTES]);
        return icon;
    }

    @Test
    public void iconsRequireBoundedDataAndANormalizedBearing() {
        Bundle icon = new Bundle();
        icon.putString("id", "heading-icon");
        icon.putDoubleArray("coordinates", new double[] {23.13, 113.27});
        icon.putByteArray("iconPng", new byte[] {1});
        assertFalse(ExtensionOperations.validMapPayload(Wire.SET_MAP_ICON, icon));
        icon.putDouble("bearingDegrees", 90);
        assertTrue(ExtensionOperations.validMapPayload(Wire.SET_MAP_ICON, icon));
        icon.putDouble("bearingDegrees", 360);
        assertFalse(ExtensionOperations.validMapPayload(Wire.SET_MAP_ICON, icon));
        icon.putDouble("bearingDegrees", 90);
        icon.putByteArray("iconPng", new byte[Wire.MAX_MAP_ICON_BYTES + 1]);
        assertFalse(ExtensionOperations.validMapPayload(Wire.SET_MAP_ICON, icon));
    }

    @Test
    public void styledLinesValidateWidthAndKeepExistingMapPermissionAndGeometry() {
        Bundle line = new Bundle();
        line.putString("id", "track");
        line.putDoubleArray("coordinates", new double[] {23.13, 113.27, 23.14, 113.28});
        line.putInt("color", 0xffff6218);
        assertTrue(ExtensionOperations.validMapPayload(Wire.SET_MAP_POLYLINE, line));
        assertFalse(ExtensionOperations.validMapPayload(Wire.SET_STYLED_MAP_POLYLINE, line));
        line.putDouble("widthDp", 2.5);
        assertTrue(ExtensionOperations.validMapPayload(Wire.SET_STYLED_MAP_POLYLINE, line));
        line.putDouble("widthDp", 25);
        assertFalse(ExtensionOperations.validMapPayload(Wire.SET_STYLED_MAP_POLYLINE, line));
        assertEquals(Wire.PERMISSION_MAP, ExtensionOperations.permission(Wire.SET_MAP_ICON));
        assertEquals(Wire.PERMISSION_MAP, ExtensionOperations.permission(Wire.SET_STYLED_MAP_POLYLINE));
        assertFalse(ExtensionOperations.rideAllows(Wire.SET_MAP_ICON, RideState.IDLE));
        assertTrue(ExtensionOperations.rideAllows(Wire.SET_STYLED_MAP_POLYLINE, RideState.RECORDING));
    }

    @Test
    public void classifiedPoisRequireKnownCategoryAndIncreasingCumulativeDistances() {
        Bundle poi = new Bundle();
        poi.putString("id", "water");
        poi.putString("title", "Water stop");
        poi.putInt("color", 0xff1762a3);
        poi.putDoubleArray("coordinates", new double[] {23.13, 113.27});
        assertTrue(ExtensionOperations.validMapPayload(Wire.SET_MAP_POI, poi));
        assertFalse(ExtensionOperations.validMapPayload(Wire.SET_CLASSIFIED_MAP_POI, poi));
        poi.putString("poiCategory", "WATER");
        poi.putDoubleArray("poiDistances", new double[] {0, 401.2});
        assertTrue(ExtensionOperations.validMapPayload(Wire.SET_CLASSIFIED_MAP_POI, poi));
        poi.putDoubleArray("poiDistances", new double[] {401.2, 401.2});
        assertFalse(ExtensionOperations.validMapPayload(Wire.SET_CLASSIFIED_MAP_POI, poi));
        poi.putDoubleArray("poiDistances", new double[] {Double.POSITIVE_INFINITY});
        assertFalse(ExtensionOperations.validMapPayload(Wire.SET_CLASSIFIED_MAP_POI, poi));
        assertEquals(Wire.PERMISSION_MAP, ExtensionOperations.permission(Wire.SET_CLASSIFIED_MAP_POI));
        assertFalse(ExtensionOperations.rideAllows(Wire.SET_CLASSIFIED_MAP_POI, RideState.IDLE));
    }
}
