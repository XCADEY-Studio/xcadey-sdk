package com.xcadey.sdk.host;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.SystemClock;

import com.xcadey.sdk.OperationResult.Status;
import com.xcadey.sdk.PoiCategory;
import com.xcadey.sdk.RideState;
import com.xcadey.sdk.internal.IOperationResult;
import com.xcadey.sdk.internal.Wire;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Supplier;

/** Authorizes dispatch on the main thread and owns the lifetime of in-flight operations. */
final class ExtensionOperations {
    private static final int MAX_OPERATIONS = 8;
    private static final int MAX_PER_APPLICATION = 2;
    private final Handler main;
    private final BiPredicate<ExtensionCatalog.Entry, Integer> authorized;
    private final Supplier<ExtensionOperationUi> ui;
    private final Supplier<RideState> rideState;
    private final ExtensionHttp http;
    private final ExtensionNotifications notifications;
    final LauncherBackground background;
    final ExtensionMapFiles mapFiles;
    private final ExtensionCourseImport courses;
    private boolean beepAllowed = true;
    private final Map<IBinder, Pending> pending = new HashMap<>();
    private final Map<String, Long> lastReminder = new HashMap<>();
    private final Map<String, AudioTrack> beeps = new HashMap<>();

    ExtensionOperations(Context context, Handler main,
            BiPredicate<ExtensionCatalog.Entry, Integer> authorized,
            Supplier<ExtensionOperationUi> ui, Supplier<RideState> rideState,
            Supplier<ExtensionHttpRelay> relay, ExtensionNotifications notifications) {
        this.main = main;
        this.authorized = authorized;
        this.ui = ui;
        this.rideState = rideState;
        this.http = new ExtensionHttp(context, relay);
        this.notifications = notifications;
        this.background = new LauncherBackground(context);
        this.mapFiles = new ExtensionMapFiles(context);
        this.courses = new ExtensionCourseImport(context);
    }

    static int permission(int operation) {
        if (Wire.isRideUiAction(operation)) return Wire.PERMISSION_RIDE_UI;
        switch (operation) {
            case Wire.MARK_LAP:
            case Wire.PAUSE_RIDE:
            case Wire.RESUME_RIDE:
            case Wire.SCREEN_ON:
            case Wire.SCREEN_OFF:
                return Wire.PERMISSION_RIDE_CONTROL;
            case Wire.RIDE_ALERT:
            case Wire.SHOW_STYLED_RIDE_ALERT:
            case Wire.SHOW_PERSISTENT_RIDE_ALERT:
            case Wire.CLEAR_RIDE_ALERT:
            case Wire.PLAY_BEEP:
            case Wire.SYSTEM_NOTIFICATION:
            case Wire.POST_STYLED_NOTIFICATION:
            case Wire.CLEAR_NOTIFICATION:
                return Wire.PERMISSION_REMINDERS;
            case Wire.HTTP_REQUEST:
                return Wire.PERMISSION_NETWORK;
            case Wire.SHOW_MAP_PAGE:
            case Wire.SHOW_MAP_PAGE_WITH_ZOOM:
            case Wire.ZOOM_MAP:
            case Wire.SET_MAP_SYMBOL:
            case Wire.SET_MAP_ICON:
            case Wire.SET_MAP_POI:
            case Wire.SET_CLASSIFIED_MAP_POI:
            case Wire.SET_MAP_POLYLINE:
            case Wire.SET_STYLED_MAP_POLYLINE:
            case Wire.REMOVE_MAP_OVERLAY:
            case Wire.UPDATE_MAP_OVERLAYS:
            case Wire.LAUNCH_PIN_DROP:
            case Wire.LAUNCH_CLASSIFIED_PIN_DROP:
                return Wire.PERMISSION_MAP;
            case Wire.SET_MAP_OVERLAY_FILE:
            case Wire.REMOVE_MAP_OVERLAY_FILE:
            case Wire.LIST_MAP_OVERLAY_FILES:
                return Wire.PERMISSION_OFFLINE_OVERLAYS;
            case Wire.IMPORT_COURSE:
                return Wire.PERMISSION_IMPORT_COURSE;
            case Wire.WRITE_FIT_RECORD:
            case Wire.WRITE_FIT_SESSION:
            case Wire.WRITE_FIT_EVENT:
            case Wire.WRITE_FIT_ALERT_EVENT:
            case Wire.WRITE_FIT_WORKOUT_RPE:
            case Wire.WRITE_FIT_WORKOUT_FEEL:
            case Wire.WRITE_FIT_ABSOLUTE_PRESSURE:
            case Wire.WRITE_FIT_PHYSIOLOGY:
            case Wire.WRITE_FIT_PEDALING_METRIC:
            case Wire.WRITE_FIT_AVERAGE_PEDALING_METRIC:
            case Wire.WRITE_FIT_EBIKE_METRIC:
                return Wire.PERMISSION_FIT;
            case Wire.APPLY_LAUNCHER_BACKGROUND:
                return Wire.PERMISSION_WALLPAPER;
            default:
                return 0;
        }
    }

    void perform(ExtensionCatalog.Entry identity, int kind, Bundle payload, IOperationResult callback) {
        int permission = permission(kind);
        if (permission == 0) {
            respond(callback, Status.INVALID_REQUEST, null);
            return;
        }
        if (!authorized.test(identity, permission)) {
            respond(callback, Status.DENIED, null);
            return;
        }
        if (!rideAllows(kind, rideState.get())) {
            respond(callback, Status.INVALID_STATE, null);
            return;
        }
        IBinder key = callback.asBinder();
        if (pending.containsKey(key)) return;
        long active = pending.values().stream()
                .filter(request -> request.identity.uid == identity.uid).count();
        if (pending.size() >= MAX_OPERATIONS || active >= MAX_PER_APPLICATION) {
            respond(callback, Status.BUSY, null);
            return;
        }
        Pending request = new Pending(identity, permission, callback);
        try {
            key.linkToDeath(request, 0);
        } catch (RemoteException gone) {
            return;
        }
        pending.put(key, request);
        request.deadline = () -> stop(request, Status.TIMEOUT);
        main.postDelayed(request.deadline, kind == Wire.IMPORT_COURSE ? 120_000
                : kind == Wire.HTTP_REQUEST || kind == Wire.SET_MAP_OVERLAY_FILE ? 31_000 : 4_000);

        try {
            if ((permission == Wire.PERMISSION_MAP || Wire.isMapFileAction(kind)) && !validMapPayload(kind, payload)) {
                finish(request, Status.INVALID_REQUEST, null);
                return;
            }
            if (Wire.isMapFileAction(kind)) {
                mapFile(request, kind, payload);
                return;
            }
            if ((kind == Wire.WRITE_FIT_WORKOUT_RPE || kind == Wire.WRITE_FIT_WORKOUT_FEEL)
                    && !validWorkoutRating(kind, payload)) {
                finish(request, Status.INVALID_REQUEST, null);
                return;
            }
            if (kind == Wire.WRITE_FIT_ABSOLUTE_PRESSURE && !validFitPressure(payload)) {
                finish(request, Status.INVALID_REQUEST, null);
                return;
            }
            if (kind == Wire.WRITE_FIT_PHYSIOLOGY && !validFitPhysiology(payload)) {
                finish(request, Status.INVALID_REQUEST, null);
                return;
            }
            if ((kind == Wire.WRITE_FIT_PEDALING_METRIC || kind == Wire.WRITE_FIT_AVERAGE_PEDALING_METRIC)
                    && !validFitPedalingMetric(kind, payload)) {
                finish(request, Status.INVALID_REQUEST, null);
                return;
            }
            if (kind == Wire.WRITE_FIT_EBIKE_METRIC && !validFitEbikeMetric(payload)) {
                finish(request, Status.INVALID_REQUEST, null);
                return;
            }
            if (kind == Wire.WRITE_FIT_ALERT_EVENT && !Wire.validFitAlertEvent(
                    payload.getInt("fitEvent", -1), payload.getLong("fitEventData", -1))) {
                finish(request, Status.INVALID_REQUEST, null);
                return;
            }
            if (kind == Wire.HTTP_REQUEST) {
                request.cancel = http.start(payload,
                        (status, value) -> main.post(() -> finish(request, status, value)));
                return;
            }
            if (kind == Wire.CLEAR_NOTIFICATION) {
                finish(request, notifications.clear(identity.packageName(), payload.getString("id")), null);
                return;
            }
            if (kind == Wire.CLEAR_RIDE_ALERT && !validMessageId(payload)) {
                finish(request, Status.INVALID_REQUEST, null);
                return;
            }
            if (permission == Wire.PERMISSION_REMINDERS && kind != Wire.CLEAR_RIDE_ALERT) {
                int reminderKind = kind == Wire.POST_STYLED_NOTIFICATION ? Wire.SYSTEM_NOTIFICATION
                        : Wire.isStyledRideAlert(kind) ? Wire.RIDE_ALERT : kind;
                String keyName = identity.packageName() + "/" + reminderKind;
                long now = SystemClock.elapsedRealtime();
                Long last = lastReminder.get(keyName);
                if (last != null && now - last < 1000) {
                    finish(request, Status.BUSY, null);
                    return;
                }
                lastReminder.put(keyName, now);
            }
            if (kind == Wire.APPLY_LAUNCHER_BACKGROUND) {
                wallpaper(request, payload);
            } else if (kind == Wire.PLAY_BEEP) {
                finish(request, beep(identity.packageName(), payload), null);
            } else if (kind == Wire.SYSTEM_NOTIFICATION || kind == Wire.POST_STYLED_NOTIFICATION) {
                finish(request, notifications.post(identity, payload, kind == Wire.POST_STYLED_NOTIFICATION), null);
            } else if (kind == Wire.RIDE_ALERT && !validAlert(payload)) {
                finish(request, Status.INVALID_REQUEST, null);
            } else if (kind == Wire.SHOW_STYLED_RIDE_ALERT && !validStyledAlert(payload)) {
                finish(request, Status.INVALID_REQUEST, null);
            } else if (kind == Wire.SHOW_PERSISTENT_RIDE_ALERT && !validPersistentAlert(payload)) {
                finish(request, Status.INVALID_REQUEST, null);
            } else {
                ExtensionOperationUi recipient = ui.get();
                if (recipient == null) finish(request, Status.INVALID_STATE, null);
                else recipient.perform(kind, identity.packageName(), identity.label, payload,
                        status -> finish(request, status, null));
            }
        } catch (RuntimeException invalid) {
            stop(request, Status.INVALID_REQUEST);
        }
    }

    void cancel(int uid, IOperationResult callback) {
        Pending request = pending.get(callback.asBinder());
        if (request != null && request.identity.uid == uid) stop(request, Status.CANCELLED);
    }

    static boolean rideAllows(int kind, RideState state) {
        if (Wire.isRideUiAction(kind)) return state == RideState.RECORDING;
        switch (kind) {
            case Wire.MARK_LAP:
            case Wire.PAUSE_RIDE:
            case Wire.WRITE_FIT_RECORD:
            case Wire.WRITE_FIT_ABSOLUTE_PRESSURE:
            case Wire.WRITE_FIT_PHYSIOLOGY:
            case Wire.WRITE_FIT_PEDALING_METRIC:
            case Wire.WRITE_FIT_EBIKE_METRIC:
                return state == RideState.RECORDING;
            case Wire.RESUME_RIDE:
                return state == RideState.PAUSED_MANUALLY;
            case Wire.SCREEN_ON:
            case Wire.SCREEN_OFF:
            case Wire.RIDE_ALERT:
            case Wire.SHOW_STYLED_RIDE_ALERT:
            case Wire.SHOW_PERSISTENT_RIDE_ALERT:
            case Wire.CLEAR_RIDE_ALERT:
            case Wire.SHOW_MAP_PAGE:
            case Wire.SHOW_MAP_PAGE_WITH_ZOOM:
            case Wire.ZOOM_MAP:
            case Wire.SET_MAP_SYMBOL:
            case Wire.SET_MAP_ICON:
            case Wire.SET_MAP_POI:
            case Wire.SET_CLASSIFIED_MAP_POI:
            case Wire.SET_MAP_POLYLINE:
            case Wire.SET_STYLED_MAP_POLYLINE:
            case Wire.REMOVE_MAP_OVERLAY:
            case Wire.UPDATE_MAP_OVERLAYS:
            case Wire.WRITE_FIT_SESSION:
            case Wire.WRITE_FIT_EVENT:
            case Wire.WRITE_FIT_ALERT_EVENT:
            case Wire.WRITE_FIT_WORKOUT_RPE:
            case Wire.WRITE_FIT_WORKOUT_FEEL:
            case Wire.WRITE_FIT_AVERAGE_PEDALING_METRIC:
                return state != RideState.IDLE;
            case Wire.APPLY_LAUNCHER_BACKGROUND:
            case Wire.IMPORT_COURSE:
                return state == RideState.IDLE;
            default:
                return true;
        }
    }

    private void wallpaper(Pending request, Bundle payload) {
        byte[] image = payload.getByteArray("image");
        if (payload.getBoolean("clear") && image == null) {
            finish(request, background.clear(request.identity.packageName()), null);
        } else if (image == null || image.length == 0 || payload.getBoolean("clear")) {
            finish(request, Status.INVALID_REQUEST, null);
        } else if (image.length > Wire.MAX_WALLPAPER_BYTES) {
            finish(request, Status.TOO_LARGE, null);
        } else {
            background.prepare(image, (status, file) -> main.post(() -> {
                if (pending.get(request.callback.asBinder()) != request
                        || !authorized.test(request.identity, request.permission)
                        || rideState.get() != RideState.IDLE) {
                    if (file != null) file.delete();
                    finish(request, Status.INVALID_STATE, null);
                    return;
                }
                finish(request, file == null ? status : background.apply(request.identity, file), null);
            }));
        }
    }

    private void mapFile(Pending request, int kind, Bundle payload) {
        String owner = request.identity.packageName();
        if (kind == Wire.SET_MAP_OVERLAY_FILE) {
            ExtensionOperationUi bridge = ui.get();
            mapFiles.stage(owner, payload, (map, theme) -> bridge == null || bridge.validateOfflineOverlay(map, theme),
                    (status, staged) -> main.post(() -> {
                if (staged == null) {
                    finish(request, status, null);
                } else if (pending.get(request.callback.asBinder()) != request) {
                    mapFiles.discard(staged);            // Timed out or cancelled: keep the previous overlay.
                } else if (!authorized.test(request.identity, request.permission)) {
                    mapFiles.discard(staged);
                    finish(request, Status.DENIED, null);
                } else {
                    Status committed = mapFiles.commit(staged);
                    Bundle result = null;
                    if (committed == Status.OK) {
                        result = new Bundle();
                        result.putString("id", staged.id);
                        result.putLong("bytes", staged.bytes);
                    }
                    finish(request, committed, result);
                }
            }));
        } else if (kind == Wire.REMOVE_MAP_OVERLAY_FILE) {
            Bundle result = new Bundle();
            result.putBoolean("removed", mapFiles.remove(owner, payload.getString("id")));
            finish(request, Status.OK, result);
        } else if (kind == Wire.LIST_MAP_OVERLAY_FILES) {
            finish(request, Status.OK, mapFiles.list(owner));
        } else {
            courses.prepare(payload, (status, course) -> main.post(() -> offerCourse(request, status, course)));
        }
    }

    private void offerCourse(Pending request, Status status, ExtensionCourseImport.Course course) {
        if (pending.get(request.callback.asBinder()) != request) {
            if (course != null) course.file.delete();
            return;
        }
        if (course == null) {
            finish(request, status, null);
            return;
        }
        ExtensionOperationUi recipient = ui.get();
        if (recipient == null || rideState.get() != RideState.IDLE) {
            course.file.delete();
            finish(request, Status.INVALID_STATE, null);
            return;
        }
        request.cancel = course.file::delete;
        try {
            Runnable dismiss = recipient.offerCourse(request.identity.packageName(), request.identity.label,
                    course.describe(), commit -> {
                        if (pending.get(request.callback.asBinder()) != request) return;
                        Status decision = Status.FAILED;
                        try {
                            if (!authorized.test(request.identity, request.permission)) decision = Status.DENIED;
                            else if (rideState.get() != RideState.IDLE) decision = Status.INVALID_STATE;
                            else decision = commit.get();
                        } catch (RuntimeException failed) {
                            // The application's final commit failed.
                        } finally {
                            course.file.delete();
                            finish(request, decision, null);
                        }
                    });
            request.cancel = () -> {
                try {
                    dismiss.run();
                } finally {
                    course.file.delete();
                }
            };
        } catch (RuntimeException failed) {
            stop(request, Status.FAILED);
        }
    }

    void cancelCourseImports() {
        for (Pending request : new ArrayList<>(pending.values())) {
            if (request.permission == Wire.PERMISSION_IMPORT_COURSE) stop(request, Status.INVALID_STATE);
        }
    }

    void setBeepAllowed(boolean allowed) {
        beepAllowed = allowed;
        if (allowed) return;
        for (AudioTrack track : beeps.values()) releaseBeep(track);
        beeps.clear();
    }

    boolean clearWallpaperForRider() {
        for (Pending request : new ArrayList<>(pending.values())) {
            if (request.permission == Wire.PERMISSION_WALLPAPER) stop(request, Status.CANCELLED);
        }
        return background.clear(null) == Status.OK;
    }

    static boolean validWorkoutRating(int operation, Bundle payload) {
        String key = operation == Wire.WRITE_FIT_WORKOUT_FEEL ? "workoutFeel" : "workoutRpe";
        int value = payload.getInt(key, -1);
        return value >= 0 && value <= 100;
    }

    static boolean validFitPressure(Bundle payload) {
        long value = payload.getLong("absolutePressure", -1);
        return value >= 0 && value <= Wire.MAX_FIT_ABSOLUTE_PRESSURE;
    }

    static boolean validFitPhysiology(Bundle payload) {
        int field = payload.getInt("recordField", -1);
        int raw = payload.getInt("rawValue", -1);
        return (field == Wire.FIT_CORE_TEMPERATURE_FIELD || field == Wire.FIT_RESPIRATION_RATE_FIELD)
                && raw >= 0 && raw <= Wire.MAX_FIT_PHYSIOLOGY_RAW;
    }

    static boolean validFitPedalingMetric(int operation, Bundle payload) {
        boolean average = operation == Wire.WRITE_FIT_AVERAGE_PEDALING_METRIC;
        int field = payload.getInt(average ? "sessionField" : "recordField", -1);
        int raw = payload.getInt("rawValue", -1);
        int first = average ? Wire.FIT_AVG_LEFT_TORQUE_EFFECTIVENESS_FIELD : Wire.FIT_LEFT_TORQUE_EFFECTIVENESS_FIELD;
        int last = average ? Wire.FIT_AVG_RIGHT_PEDAL_SMOOTHNESS_FIELD : Wire.FIT_RIGHT_PEDAL_SMOOTHNESS_FIELD;
        return field >= first && field <= last
                && raw >= 0 && raw <= Wire.MAX_FIT_PEDALING_RAW;
    }

    static boolean validFitEbikeMetric(Bundle payload) {
        int field = payload.getInt("recordField", -1);
        int raw = payload.getInt("rawValue", -1);
        return raw >= 0 && raw <= Wire.maxFitEbikeRaw(field);
    }

    static boolean validMapPayload(int kind, Bundle payload) {
        if (Wire.isMapFileAction(kind)) return ExtensionMapFiles.validRequest(kind, payload);
        if (kind == Wire.SHOW_MAP_PAGE || kind == Wire.SHOW_MAP_PAGE_WITH_ZOOM
                || kind == Wire.ZOOM_MAP) return true;
        if (kind == Wire.UPDATE_MAP_OVERLAYS) return validMapBatch(payload);
        if (kind == Wire.LAUNCH_PIN_DROP || kind == Wire.LAUNCH_CLASSIFIED_PIN_DROP) {
            String title = payload.getString("title");
            double[] coordinates = payload.getDoubleArray("coordinates");
            return (title == null || title.length() <= 80 && title.chars().noneMatch(Character::isISOControl))
                    && coordinates != null && coordinates.length == 2 && validCoordinates(coordinates)
                    && (kind == Wire.LAUNCH_PIN_DROP || validPoiCategory(payload.getString("poiCategory")));
        }
        String id = payload.getString("id");
        if (id == null || !id.matches("[A-Za-z0-9_.-]{1,64}")) return false;
        if (kind == Wire.REMOVE_MAP_OVERLAY) return true;
        double[] coordinates = payload.getDoubleArray("coordinates");
        if (coordinates == null || coordinates.length % 2 != 0
                || coordinates.length > Wire.MAX_MAP_POINTS * 2 || !validCoordinates(coordinates)) return false;
        boolean line = kind == Wire.SET_MAP_POLYLINE || kind == Wire.SET_STYLED_MAP_POLYLINE;
        if (line ? coordinates.length < 4 : coordinates.length != 2) return false;
        if (kind == Wire.SET_MAP_ICON) {
            byte[] png = payload.getByteArray("iconPng");
            double bearing = payload.getDouble("bearingDegrees", Double.NaN);
            return png != null && png.length > 0 && png.length <= Wire.MAX_MAP_ICON_BYTES
                    && bearing >= 0 && bearing < 360;
        }
        if (!payload.containsKey("color")) return false;
        if (kind == Wire.SET_STYLED_MAP_POLYLINE) {
            double width = payload.getDouble("widthDp", Double.NaN);
            return width >= 1 && width <= Wire.MAX_MAP_LINE_WIDTH_DP;
        }
        if (kind == Wire.SET_MAP_POI || kind == Wire.SET_CLASSIFIED_MAP_POI) {
            String name = payload.getString("title");
            String description = payload.getString("detail");
            String label = payload.getString("actionLabel");
            String action = payload.getString("actionId");
            if (!poiText(name, 80) || description != null && !poiText(description, 240)) return false;
            if (action != null || label != null) {
                if (!poiText(label, 48) || action == null || !action.matches("[A-Za-z0-9_.-]{1,64}")) return false;
            }
        }
        return kind != Wire.SET_CLASSIFIED_MAP_POI || validPoiClassification(payload);
    }

    private static boolean validMapBatch(Bundle payload) {
        ArrayList<Bundle> changes = payload.getParcelableArrayList("mapChanges");
        if (changes == null || changes.isEmpty() || changes.size() > Wire.MAX_MAP_OVERLAY_CHANGES) {
            return false;
        }
        Set<String> ids = new HashSet<>();
        int iconBytes = 0;
        for (Bundle change : changes) {
            if (change == null) return false;
            int operation = change.getInt("operation", -1);
            switch (operation) {
                case Wire.SET_MAP_SYMBOL:
                case Wire.SET_MAP_ICON:
                case Wire.SET_MAP_POI:
                case Wire.SET_CLASSIFIED_MAP_POI:
                case Wire.SET_STYLED_MAP_POLYLINE:
                case Wire.REMOVE_MAP_OVERLAY:
                    break;
                default:
                    return false;
            }
            if (!validMapPayload(operation, change) || !ids.add(change.getString("id"))) return false;
            if (operation == Wire.SET_MAP_ICON) {
                iconBytes += change.getByteArray("iconPng").length;
                if (iconBytes > Wire.MAX_MAP_BATCH_ICON_BYTES) return false;
            }
        }
        return true;
    }

    private static boolean validPoiClassification(Bundle payload) {
        String category = payload.getString("poiCategory");
        double[] distances = payload.getDoubleArray("poiDistances");
        if (!validPoiCategory(category) || distances == null || distances.length > Wire.MAX_POI_PASSES) return false;
        double previous = -1;
        for (double distance : distances) {
            if (!Double.isFinite(distance) || distance < 0 || distance <= previous) return false;
            previous = distance;
        }
        return true;
    }

    private static boolean validPoiCategory(String category) {
        if (category == null) return false;
        try {
            PoiCategory.valueOf(category);
            return true;
        } catch (IllegalArgumentException unknown) {
            return false;
        }
    }

    private static boolean poiText(String text, int maxLength) {
        return text != null && !text.trim().isEmpty() && text.length() <= maxLength
                && text.chars().noneMatch(Character::isISOControl);
    }

    private static boolean validCoordinates(double[] coordinates) {
        for (int index = 0; index < coordinates.length; index += 2) {
            double latitude = coordinates[index];
            double longitude = coordinates[index + 1];
            if (!Double.isFinite(latitude) || Math.abs(latitude) > 90
                    || !Double.isFinite(longitude) || Math.abs(longitude) > 180) return false;
        }
        return true;
    }

    void onGrantChanged(String packageName, boolean clearReminders) {
        for (Pending request : new ArrayList<>(pending.values())) {
            if (request.identity.packageName().equals(packageName)
                    && !authorized.test(request.identity, request.permission)) {
                stop(request, Status.DENIED);
            }
        }
        if (clearReminders) {
            ExtensionOperationUi recipient = ui.get();
            if (recipient != null) recipient.clearReminders(packageName);
            notifications.clearAll(packageName);
            releaseBeep(beeps.remove(packageName));
            lastReminder.keySet().removeIf(key -> key.startsWith(packageName + "/"));
        }
    }

    private void stop(Pending request, Status status) {
        if (!pending.containsKey(request.callback.asBinder())) return;
        if (request.cancel != null) request.cancel.run();
        finish(request, status, null);
    }

    private void finish(Pending request, Status status, Bundle payload) {
        if (!pending.remove(request.callback.asBinder(), request)) return;
        request.callback.asBinder().unlinkToDeath(request, 0);
        main.removeCallbacks(request.deadline);
        if (!authorized.test(request.identity, request.permission)) {
            respond(request.callback, Status.DENIED, null);
        } else {
            respond(request.callback, status, payload);
        }
    }

    static void respond(IOperationResult callback, Status status, Bundle payload) {
        try {
            callback.onComplete(status.wireValue(), payload);
        } catch (RemoteException gone) {
            // There is no recipient left.
        }
    }

    private static boolean validMessageId(Bundle payload) {
        String id = payload.getString("id");
        return id != null && !id.isEmpty() && id.length() <= 64;
    }

    private static boolean validMessage(Bundle payload) {
        String title = payload.getString("title");
        String detail = payload.getString("detail");
        return validMessageId(payload)
                && title != null && !title.trim().isEmpty() && title.length() <= 100
                && (detail == null || detail.length() <= 300);
    }

    private static boolean validAlert(Bundle payload) {
        int duration = payload.getInt("durationMillis");
        return validMessage(payload) && duration >= 1000 && duration <= 15_000;
    }

    static boolean validStyledAlert(Bundle payload) {
        return validAlert(payload) && validAlertStyle(payload);
    }

    static boolean validPersistentAlert(Bundle payload) {
        return !payload.containsKey("durationMillis") && validMessage(payload) && validAlertStyle(payload);
    }

    private static boolean validAlertStyle(Bundle payload) {
        if (!validAlertColor(payload, "textColor")
                || !validAlertColor(payload, "backgroundColor")) return false;
        if (!payload.containsKey("iconPng")) return true;
        byte[] png = payload.getByteArray("iconPng");
        if (png == null || png.length == 0 || png.length > Wire.MAX_RIDE_ALERT_ICON_BYTES) return false;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(png, 0, png.length, bounds);
        return "image/png".equals(bounds.outMimeType)
                && bounds.outWidth > 0 && bounds.outWidth <= Wire.MAX_RIDE_ALERT_ICON_DIMENSION
                && bounds.outHeight > 0 && bounds.outHeight <= Wire.MAX_RIDE_ALERT_ICON_DIMENSION;
    }

    private static boolean validAlertColor(Bundle payload, String key) {
        return !payload.containsKey(key) || (payload.getInt(key) >>> 24) == 255;
    }

    private Status beep(String packageName, Bundle payload) {
        int[] frequencies = payload.getIntArray("frequenciesHz");
        int[] durations = payload.getIntArray("durationMillis");
        if (frequencies == null || durations == null || frequencies.length != durations.length
                || durations.length == 0 || durations.length > 16) return Status.INVALID_REQUEST;
        int total = 0;
        for (int i = 0; i < durations.length; i++) {
            int frequency = frequencies[i];
            if (durations[i] < 10 || durations[i] > 3000
                    || (frequency != 0 && (frequency < 100 || frequency > 3500))) {
                return Status.INVALID_REQUEST;
            }
            total += durations[i];
        }
        if (total > 3000) return Status.INVALID_REQUEST;
        if (!beepAllowed) return Status.INVALID_STATE;
        if (!beeps.isEmpty()) return Status.BUSY;
        short[] pcm = new short[16 * total];
        int offset = 0;
        for (int i = 0; i < durations.length; i++) {
            int length = 16 * durations[i];
            if (frequencies[i] != 0) {
                for (int j = 0; j < length; j++) {
                    double fade = Math.min(1.0, Math.min(j, length - 1 - j) / 48.0);
                    pcm[offset + j] = (short) (8200 * fade
                            * Math.sin(2 * Math.PI * frequencies[i] * j / 16_000));
                }
            }
            offset += length;
        }
        try {
            AudioTrack track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(16_000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(pcm.length * 2)
                    .build();
            beeps.put(packageName, track);
            if (track.write(pcm, 0, pcm.length) != pcm.length) {
                releaseBeep(beeps.remove(packageName));
                return Status.FAILED;
            }
            track.play();
            main.postDelayed(() -> {
                if (beeps.remove(packageName, track)) releaseBeep(track);
            }, total + 300L);
            return Status.OK;
        } catch (RuntimeException unavailable) {
            releaseBeep(beeps.remove(packageName));
            return Status.FAILED;
        }
    }

    private static void releaseBeep(AudioTrack track) {
        if (track != null) track.release();
    }

    private final class Pending implements IBinder.DeathRecipient {
        final ExtensionCatalog.Entry identity;
        final int permission;
        final IOperationResult callback;
        Runnable cancel;
        Runnable deadline;

        Pending(ExtensionCatalog.Entry identity, int permission, IOperationResult callback) {
            this.identity = identity;
            this.permission = permission;
            this.callback = callback;
        }

        @Override public void binderDied() {
            main.post(() -> stop(this, Status.CANCELLED));
        }
    }
}
