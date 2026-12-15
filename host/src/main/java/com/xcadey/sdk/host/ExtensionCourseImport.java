package com.xcadey.sdk.host;

import android.content.Context;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.util.Xml;

import com.xcadey.sdk.OperationResult.Status;
import com.xcadey.sdk.internal.Wire;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;

/**
 * Prepares an IMPORT_COURSE request: copies the GPX into the host cache and reads what the rider needs to
 * decide. The host app receives {@link Course#describe()} through {@link ExtensionOperationUi#perform}, shows
 * it, saves the file to Courses when the rider accepts, and completes with OK or CANCELLED.
 */
final class ExtensionCourseImport {
    private final File cache;
    private final Executor io = Executors.newSingleThreadExecutor();

    ExtensionCourseImport(Context context) {
        cache = new File(context.getCacheDir(), "extension-courses");
    }

    void prepare(Bundle payload, BiConsumer<Status, Course> done) {
        String suggested = payload.getString("name");
        ParcelFileDescriptor source = payload.getParcelable("course");
        payload.remove("course");
        io.execute(() -> {
            File copy = null;
            try {
                if (!cache.isDirectory() && !cache.mkdirs()) throw new IOException("No course cache");
                copy = File.createTempFile("course-", ".gpx", cache);
                if (ExtensionMapFiles.copy(source, copy, Wire.MAX_COURSE_BYTES) < 0) {
                    copy.delete();
                    done.accept(Status.TOO_LARGE, null);
                    return;
                }
                Course course;
                try (InputStream input = new FileInputStream(copy)) {
                    course = read(input, suggested);
                }
                if (course == null) {
                    copy.delete();
                    done.accept(Status.INVALID_REQUEST, null);
                    return;
                }
                course.file = copy;
                course.suggestedName = suggested;
                done.accept(Status.OK, course);
            } catch (IOException failed) {
                if (copy != null) copy.delete();
                done.accept(Status.FAILED, null);
            } finally {
                ExtensionMapFiles.close(source);
            }
        });
    }

    /** Reads a GPX 1.0/1.1 track or route; null when it isn't one or has fewer than two points. */
    static Course read(InputStream input, String suggested) throws IOException {
        Course course = new Course();
        String ownName = null;
        try {
            XmlPullParser parser = Xml.newPullParser();
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
            parser.setInput(input, null);
            boolean root = true, inPath = false, inPoint = false;
            int paths = 0;
            double latitude = 0, longitude = 0, elevation = Double.NaN;
            double lastLatitude = Double.NaN, lastLongitude = Double.NaN, base = Double.NaN;
            StringBuilder text = new StringBuilder();
            for (int token = parser.nextToken(); token != XmlPullParser.END_DOCUMENT; token = parser.nextToken()) {
                if (token == XmlPullParser.DOCDECL) return null;
                if (token == XmlPullParser.ENTITY_REF) {               // &amp; &#38; ... in names and text
                    if (!ExtensionMapFiles.standardEscape(parser.getName()) || parser.getText() == null) return null;
                    text.append(parser.getText());
                    continue;
                }
                if (token == XmlPullParser.START_TAG) {
                    String name = parser.getName();
                    text.setLength(0);
                    if (root && !"gpx".equals(name)) return null;
                    root = false;
                    if ("trk".equals(name) || "rte".equals(name)) {
                        inPath = true;
                        paths++;
                    } else if ("trkseg".equals(name)) {
                        lastLatitude = Double.NaN;
                    } else if ("trkpt".equals(name) || "rtept".equals(name)) {
                        latitude = Double.parseDouble(parser.getAttributeValue(null, "lat"));
                        longitude = Double.parseDouble(parser.getAttributeValue(null, "lon"));
                        if (!(Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180)) return null;
                        inPoint = true;
                        elevation = Double.NaN;
                    } else if ("wpt".equals(name)) {
                        course.waypoints++;
                    }
                } else if (token == XmlPullParser.TEXT || token == XmlPullParser.CDSECT) {
                    text.append(parser.getText());
                } else if (token == XmlPullParser.END_TAG) {
                    String name = parser.getName();
                    if ("name".equals(name) && inPath && !inPoint && paths == 1 && ownName == null) {
                        ownName = text.toString().trim();
                    } else if ("ele".equals(name) && inPoint) {
                        try {
                            elevation = Double.parseDouble(text.toString().trim());
                        } catch (NumberFormatException ignored) {
                            elevation = Double.NaN;
                        }
                    } else if ("trkpt".equals(name) || "rtept".equals(name)) {
                        inPoint = false;
                        course.points++;
                        if (!Double.isNaN(lastLatitude)) {
                            course.distanceMeters += meters(lastLatitude, lastLongitude, latitude, longitude);
                        }
                        lastLatitude = latitude;
                        lastLongitude = longitude;
                        if (!Double.isNaN(elevation)) {           // 3 m hysteresis against elevation noise
                            if (Double.isNaN(base) || elevation < base) {
                                base = elevation;
                            } else if (elevation >= base + 3) {
                                course.ascentMeters += elevation - base;
                                base = elevation;
                            }
                        }
                    } else if ("trk".equals(name) || "rte".equals(name)) {
                        inPath = false;
                        lastLatitude = Double.NaN;
                    }
                    text.setLength(0);
                }
            }
        } catch (XmlPullParserException | NumberFormatException | NullPointerException invalid) {
            return null;
        }
        if (course.points < 2) return null;
        String trimmed = suggested == null ? "" : suggested.trim();
        course.name = !trimmed.isEmpty() ? trimmed : ownName != null && !ownName.isEmpty() ? ownName : "Course";
        return course;
    }

    private static double meters(double lat1, double lon1, double lat2, double lon2) {
        double phi1 = Math.toRadians(lat1), phi2 = Math.toRadians(lat2);
        double dPhi = phi2 - phi1, dLambda = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dPhi / 2) * Math.sin(dPhi / 2)
                + Math.cos(phi1) * Math.cos(phi2) * Math.sin(dLambda / 2) * Math.sin(dLambda / 2);
        return 2 * 6_371_008.8 * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    static final class Course {
        String name;
        String suggestedName;
        int points;
        int waypoints;
        double distanceMeters;
        double ascentMeters;
        File file;

        /** Payload for the host app: file, name, distanceMeters, ascentMeters, points, waypoints. */
        Bundle describe() {
            Bundle payload = new Bundle();
            payload.putString("file", file.getAbsolutePath());
            payload.putString("name", name);
            payload.putString("suggestedName", suggestedName);
            payload.putDouble("distanceMeters", distanceMeters);
            payload.putDouble("ascentMeters", ascentMeters);
            payload.putInt("points", points);
            payload.putInt("waypoints", waypoints);
            return payload;
        }
    }
}
