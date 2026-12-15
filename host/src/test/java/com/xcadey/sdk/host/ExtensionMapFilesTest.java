package com.xcadey.sdk.host;

import static org.junit.Assert.assertEquals;
import static org.robolectric.Shadows.shadowOf;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;

import com.xcadey.sdk.OperationResult.Status;
import com.xcadey.sdk.RideState;
import com.xcadey.sdk.internal.IOperationResult;
import com.xcadey.sdk.internal.Wire;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Queue;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ExtensionMapFilesTest {
    private static final String THEME = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<rendertheme xmlns=\"http://mapsforge.org/renderTheme\" version=\"5\" map-background=\"#00000000\">"
            + "<rule e=\"way\" k=\"highway\" v=\"path\"><line stroke=\"#1e5bff\" stroke-width=\"2\"/></rule>"
            + "</rendertheme>";

    @Test
    public void acceptsOnlyMapsforgeMapsWithAMatchingHeader() throws Exception {
        assertTrue(ExtensionMapFiles.mapsforgeFile(map(5, 0)));
        assertTrue(ExtensionMapFiles.mapsforgeFile(map(3, 0)));
        assertFalse(ExtensionMapFiles.mapsforgeFile(map(6, 0)));
        assertFalse(ExtensionMapFiles.mapsforgeFile(map(5, 12)));
        assertFalse(ExtensionMapFiles.mapsforgeFile(file("<gpx/>")));
    }

    @Test
    public void refusesThemesWithEntitiesOrFileReferences() throws Exception {
        assertTrue(ExtensionMapFiles.safeTheme(file(THEME)));
        assertFalse(ExtensionMapFiles.safeTheme(file("<!DOCTYPE r [<!ENTITY x SYSTEM \"file:///etc/hosts\">]>"
                + "<rendertheme>&x;</rendertheme>")));
        assertFalse(ExtensionMapFiles.safeTheme(file("<rendertheme><rule e=\"node\" k=\"*\" v=\"*\">"
                + "<symbol src=\"file:/sdcard/icon.svg\"/></rule></rendertheme>")));
        assertFalse(ExtensionMapFiles.safeTheme(file("<gpx/>")));
        assertFalse(ExtensionMapFiles.safeTheme(file("not xml")));
    }

    @Test
    public void storesListsReplacesAndRemovesAnExtensionsOverlays() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        ExtensionMapFiles files = new ExtensionMapFiles(context);
        assertEquals(Status.OK, store(files, "example.trails", "spain", "Spain trails", map(5, 0)));
        assertEquals(Status.OK, store(files, "example.trails", "spain", "Spain trails v2", map(4, 0)));
        assertEquals(Status.INVALID_REQUEST, store(files, "example.trails", "bad", null, file("<gpx/>")));

        Bundle listed = files.list("example.trails");
        assertEquals(1, listed.getStringArray("ids").length);
        assertEquals("Spain trails v2", listed.getStringArray("labels")[0]);

        List<Map<String, Object>> drawn = files.describe(owner -> true);
        assertEquals(1, drawn.size());
        assertEquals("example.trails", drawn.get(0).get("owner"));
        assertTrue(new File((String) drawn.get(0).get("mapPath")).isFile());
        assertTrue(files.describe(owner -> false).isEmpty());

        assertTrue(files.remove("example.trails", "spain"));
        assertFalse(files.remove("example.trails", "spain"));
        assertEquals(0, files.list("example.trails").getStringArray("ids").length);
    }

    @Test
    public void limitsHowManyOverlaysOneExtensionKeeps() throws Exception {
        ExtensionMapFiles files = new ExtensionMapFiles(RuntimeEnvironment.getApplication());
        for (int index = 0; index < Wire.MAX_MAP_OVERLAY_FILES; index++) {
            assertEquals(Status.OK, store(files, "example.many", "overlay-" + index, null, map(5, 0)));
        }
        assertEquals(Status.TOO_LARGE, store(files, "example.many", "one-more", null, map(5, 0)));
        assertEquals(Status.OK, store(files, "example.many", "overlay-0", null, map(5, 0)));
    }

    @Test
    public void aDiscardedReplacementKeepsThePreviousOverlay() throws Exception {
        ExtensionMapFiles files = new ExtensionMapFiles(RuntimeEnvironment.getApplication());
        assertEquals(Status.OK, store(files, "example.timeout", "trails", "First", map(5, 0)));
        ExtensionMapFiles.Staged late = stage(files, "example.timeout", "trails", "Second", map(4, 0));
        files.discard(late);                                  // the request timed out before the copy finished
        Bundle listed = files.list("example.timeout");
        assertEquals(1, listed.getStringArray("ids").length);
        assertEquals("First", listed.getStringArray("labels")[0]);
        assertEquals(Status.OK, files.commit(stage(files, "example.timeout", "trails", "Third", map(4, 0))));
        assertEquals("Third", files.list("example.timeout").getStringArray("labels")[0]);
    }

    @Test
    public void validatesRequestsBeforeAnyFileIsRead() throws Exception {
        Bundle set = new Bundle();
        set.putString("id", "trails");
        assertFalse(ExtensionMapFiles.validRequest(Wire.SET_MAP_OVERLAY_FILE, set));
        set.putParcelable("map", open(map(5, 0)));
        set.putParcelable("theme", open(file(THEME)));
        assertTrue(ExtensionMapFiles.validRequest(Wire.SET_MAP_OVERLAY_FILE, set));
        set.putString("id", "../trails");
        assertFalse(ExtensionMapFiles.validRequest(Wire.SET_MAP_OVERLAY_FILE, set));
        Bundle course = new Bundle();
        assertFalse(ExtensionMapFiles.validRequest(Wire.IMPORT_COURSE, course));
        course.putParcelable("course", open(file("<gpx/>")));
        assertTrue(ExtensionMapFiles.validRequest(Wire.IMPORT_COURSE, course));
        assertTrue(ExtensionMapFiles.validRequest(Wire.LIST_MAP_OVERLAY_FILES, new Bundle()));
    }

    @Test
    public void readsCourseDistanceClimbAndWaypoints() throws Exception {
        String gpx = "<gpx xmlns=\"http://www.topografix.com/GPX/1/1\" version=\"1.1\">"
                + "<wpt lat=\"41.48\" lon=\"2.05\"><name>Fountain</name><type>water</type></wpt>"
                + "<trk><name>Collserola loop</name><trkseg>"
                + "<trkpt lat=\"41.4800\" lon=\"2.0500\"><ele>200</ele></trkpt>"
                + "<trkpt lat=\"41.4900\" lon=\"2.0500\"><ele>250</ele></trkpt>"
                + "<trkpt lat=\"41.5000\" lon=\"2.0500\"><ele>240</ele></trkpt>"
                + "</trkseg></trk></gpx>";
        ExtensionCourseImport.Course course = ExtensionCourseImport.read(stream(gpx), null);
        assertNotNull(course);
        assertEquals("Collserola loop", course.name);
        assertEquals(3, course.points);
        assertEquals(1, course.waypoints);
        assertEquals(2224, course.distanceMeters, 5);
        assertEquals(50, course.ascentMeters, 0.01);
        assertEquals("Suggested", ExtensionCourseImport.read(stream(gpx), " Suggested ").name);
    }

    @Test
    public void acceptsStandardXmlEscapesButNoOtherEntities() throws Exception {
        String track = "<trkseg><trkpt lat=\"41.48\" lon=\"2.05\"/><trkpt lat=\"41.49\" lon=\"2.05\"/></trkseg>";
        assertEquals("Hill & Valley", ExtensionCourseImport.read(stream("<gpx><trk><name>Hill &amp; Valley</name>"
                + track + "</trk></gpx>"), null).name);
        assertEquals("Hill & Valley <2>", ExtensionCourseImport.read(stream("<gpx><trk>"
                + "<name>Hill &#38; Valley &lt;2&gt;</name>" + track + "</trk></gpx>"), null).name);
        assertNull(ExtensionCourseImport.read(stream("<gpx><trk><name>&custom;</name>" + track + "</trk></gpx>"),
                null));
        assertTrue(ExtensionMapFiles.safeTheme(file("<rendertheme><rule e=\"way\" k=\"name\" v=\"A &amp; B\">"
                + "<line stroke=\"#000000\"/></rule></rendertheme>")));
    }

    @Test
    public void refusesFilesThatAreNotCourses() throws Exception {
        assertNull(ExtensionCourseImport.read(stream(THEME), null));
        assertNull(ExtensionCourseImport.read(stream("<gpx><trk><trkseg>"
                + "<trkpt lat=\"41\" lon=\"2\"/></trkseg></trk></gpx>"), null));
        assertNull(ExtensionCourseImport.read(stream("<gpx><trk><trkseg><trkpt lat=\"91\" lon=\"2\"/>"
                + "<trkpt lat=\"41\" lon=\"2\"/></trkseg></trk></gpx>"), null));
        assertNull(ExtensionCourseImport.read(stream("<!DOCTYPE gpx [<!ENTITY x \"y\">]><gpx/>"), null));
    }

    @Test
    public void aTimedOutOperationKeepsItsPreviouslyInstalledOverlay() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        Looper looper = Looper.getMainLooper();
        ExtensionOperations operations = new ExtensionOperations(context, new Handler(looper),
                (entry, permission) -> true, () -> null, () -> RideState.IDLE, () -> null, null);
        ExtensionCatalog.Entry owner = new ExtensionCatalog.Entry(
                new ComponentName("example.timeout", "Extension"), 42, "timeout",
                "Timeout", "certificate", Collections.emptyMap());
        assertEquals(Status.OK, store(operations.mapFiles, owner.packageName(), "trails", "Original", map(5, 0)));

        Queue<Runnable> queue = new ArrayDeque<>();
        Field io = ExtensionMapFiles.class.getDeclaredField("io");
        io.setAccessible(true);
        io.set(operations.mapFiles, (Executor) queue::add);
        Bundle replacement = new Bundle();
        replacement.putString("id", "trails");
        replacement.putString("label", "Replacement");
        replacement.putParcelable("map", open(map(4, 0)));
        replacement.putParcelable("theme", open(file(THEME)));
        AtomicReference<Integer> status = new AtomicReference<>();
        operations.perform(owner, Wire.SET_MAP_OVERLAY_FILE, replacement, new IOperationResult.Stub() {
            @Override public void onComplete(int result, Bundle data) { status.set(result); }
        });

        shadowOf(looper).idleFor(Duration.ofSeconds(32));
        assertEquals(Integer.valueOf(Status.TIMEOUT.wireValue()), status.get());
        queue.remove().run();
        shadowOf(looper).idle();
        queue.remove().run();
        assertEquals("Original", operations.mapFiles.list(owner.packageName()).getStringArray("labels")[0]);
    }

    private static Status store(ExtensionMapFiles files, String owner, String id, String label, File map)
            throws Exception {
        AtomicReference<Status> status = new AtomicReference<>();
        ExtensionMapFiles.Staged staged = stage(files, owner, id, label, map, status);
        return staged == null ? status.get() : files.commit(staged);
    }

    private static ExtensionMapFiles.Staged stage(ExtensionMapFiles files, String owner, String id, String label,
            File map) throws Exception {
        return stage(files, owner, id, label, map, new AtomicReference<>());
    }

    private static ExtensionMapFiles.Staged stage(ExtensionMapFiles files, String owner, String id, String label,
            File map, AtomicReference<Status> status) throws Exception {
        Bundle payload = new Bundle();
        payload.putString("id", id);
        payload.putString("label", label);
        payload.putParcelable("map", open(map));
        payload.putParcelable("theme", open(file(THEME)));
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<ExtensionMapFiles.Staged> result = new AtomicReference<>();
        files.stage(owner, payload, (mapFile, theme) -> true, (outcome, staged) -> {
            status.set(outcome);
            result.set(staged);
            done.countDown();
        });
        assertTrue(done.await(10, TimeUnit.SECONDS));
        return result.get();
    }

    /** A Mapsforge-shaped file: magic, header size, version and declared size (+ sizeError) padded to 128 bytes. */
    private static File map(int version, int sizeError) throws IOException {
        File file = File.createTempFile("overlay", ".map");
        try (DataOutputStream output = new DataOutputStream(new FileOutputStream(file))) {
            output.write("mapsforge binary OSM".getBytes(StandardCharsets.US_ASCII));
            output.writeInt(100);
            output.writeInt(version);
            output.writeLong(128 + sizeError);
            output.write(new byte[128 - 36]);
        }
        return file;
    }

    private static File file(String text) throws IOException {
        File file = File.createTempFile("extension", ".xml");
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return file;
    }

    private static ParcelFileDescriptor open(File file) throws IOException {
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    private static ByteArrayInputStream stream(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }
}
