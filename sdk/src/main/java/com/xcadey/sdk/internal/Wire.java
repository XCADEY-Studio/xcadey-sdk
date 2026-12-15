package com.xcadey.sdk.internal;

/** Stable identifiers used by the Android services on both sides of the SDK. */
public final class Wire {
    public static final int PROTOCOL_MAJOR = 1;
    public static final int PROTOCOL_MINOR = 60;
    public static final int PERMISSION_STATES_MINOR = 60;
    public static final int GET_PERMISSION_STATES = -1;
    public static final int PERMISSION_DENIED = 0;
    public static final int PERMISSION_GRANTED = 1;
    public static final int PERMISSION_NOT_DECLARED = 2;
    public static final int PERMISSION_UNSUPPORTED = 3;
    public static final String PERMISSION_SETTINGS_ACTION = "com.xcadey.sdk.action.PERMISSION_SETTINGS";
    public static final String PERMISSION_SETTINGS_ACTIVITY = "com.xcadey.sdk.host.RideExtensionSettings";
    public static final String EXTENSION_PACKAGE_EXTRA = "com.xcadey.sdk.extra.EXTENSION_PACKAGE";
    public static final int MAP_FILE_MINOR = 59;
    public static final int HEART_RATE_RESERVE_METRICS_MINOR = 58;
    public static final int SOLAR_RIDE_METRICS_MINOR = 54;
    public static final int LOCAL_CLOCK_MINOR = 53;
    public static final int RIDE_WORKOUT_MINOR = 52;
    public static final int FIT_DEVELOPER_INTEGER_TYPES_MINOR = 51;
    public static final int FIT_AVERAGE_PEDALING_MINOR = 50;
    public static final int RIDE_METRIC_STREAM_MINOR = 49;
    public static final int FIT_EBIKE_MINOR = 48;
    public static final int CLASSIFIED_PIN_DROP_MINOR = 47;
    public static final int FIT_WRITER_MINOR = 46;
    public static final int FIT_PEDALING_MINOR = 45;
    public static final int SHOW_MAP_ZOOM_MINOR = 44;
    public static final int PERSISTENT_RIDE_ALERT_MINOR = 43;
    public static final int FIT_PHYSIOLOGY_MINOR = 42;
    public static final int MAP_ZOOM_MINOR = 41;
    public static final int MAP_LAYER_MINOR = 40;
    public static final int SENSOR_DETAILS_MINOR = 39;
    public static final int MAP_OVERLAY_BATCH_MINOR = 38;
    public static final int EXTENDED_FIELD_FORMATS_MINOR = 36;
    public static final int FIT_ALERT_EVENT_MINOR = 35;
    public static final int FIT_NATIVE_RECORD_MAPPING_MINOR = 34;
    public static final int FIT_RECORD_PRESSURE_MINOR = 33;
    public static final int RIDE_ALERT_STYLE_MINOR = 32;
    public static final int FIT_WORKOUT_FEEL_MINOR = 30;
    public static final int MULTI_ROLE_DEVICE_MINOR = 29;
    public static final int RIDE_PANEL_MINOR = 28;
    public static final int ROUTE_POI_MINOR = 27;
    public static final int NOTIFICATION_STYLE_MINOR = 26;
    public static final int NAMED_FIELD_STREAM_MINOR = 25;
    public static final int NUMERIC_DISPLAY_MINOR = 24;
    public static final int GRAPHIC_DISPLAY_MINOR = 23;
    public static final int FIELD_STREAM_MINOR = 22;
    public static final int FIT_STANDARD_MINOR = 21;
    public static final int MAP_STYLE_MINOR = 20;
    public static final int FIELD_DISPLAY_MINOR = 19;
    public static final int RIDE_UI_MINOR = 18;
    public static final int MAP_POI_ACTION_MINOR = 17;
    public static final int BONUS_ACTION_MINOR = 16;
    public static final int RIDE_ROUTE_MINOR = 15;
    public static final int APPEARANCE_AUDIO_MINOR = 13;
    public static final int DEVICE_PROFILE_MINOR = 11;
    public static final int FIT_MINOR = 10;
    public static final int POI_MINOR = 9;
    public static final int RADIO_MINOR = 8;
    public static final int MAP_MINOR = 7;
    public static final int EXTENSION_DEVICE_MINOR = 7;
    public static final int EXTENSION_CYCLING_SENSOR_MINOR = 14;
    public static final int LIVE_RIDE_MINOR = 2;
    public static final int FIELD_VIEW_CONFIG_MINOR = 2;
    public static final int RIDE_METRICS = 1;
    public static final int RIDE_LAP = 2;
    public static final int RIDE_PAGE = 4;
    public static final int RIDE_METRIC_UNAVAILABLE = 8;
    public static final int LIVE_RIDE_MASK = RIDE_METRICS | RIDE_LAP | RIDE_PAGE;
    public static final int CONFIGURATION_MINOR = 3;
    public static final int RIDER_PROFILE = 1;
    public static final int BIKES = 2;
    public static final int SAVED_SENSORS = 4;
    public static final int RIDING_LOCATION = 8;
    public static final int RIDE_NAVIGATION = 16;
    public static final int SAVED_POIS = 32;
    public static final int DEVICE_INFO = 64;
    public static final int DEVICE_SERIAL = 128;
    public static final int ACTIVE_RIDE_PROFILE = 256;
    public static final int AUDIO_ALERT_SETTINGS = 512;
    public static final int RIDE_ROUTE = 1024;
    public static final int MAP_ZOOM = 2048;
    public static final int RIDE_WORKOUT = 4096;
    public static final int CONFIGURATION_MASK = RIDER_PROFILE | BIKES | SAVED_SENSORS
            | RIDING_LOCATION | RIDE_NAVIGATION | SAVED_POIS | DEVICE_INFO | DEVICE_SERIAL
            | ACTIVE_RIDE_PROFILE | AUDIO_ALERT_SETTINGS | RIDE_ROUTE | MAP_ZOOM | RIDE_WORKOUT;
    public static final int OPERATIONS_MINOR = 5;
    public static final int PERMISSION_RIDE_CONTROL = 1;
    public static final int PERMISSION_REMINDERS = 2;
    public static final int PERMISSION_NETWORK = 4;
    public static final int PERMISSION_MAP = 8;
    public static final int PERMISSION_EXTENSION_SENSORS = 16;
    public static final int PERMISSION_RADIOS = 32;
    public static final int PERMISSION_FIT = 64;
    public static final int PERMISSION_WALLPAPER = 128;
    public static final int PERMISSION_BONUS_ACTIONS = 256;
    public static final int PERMISSION_RIDE_UI = 512;
    public static final int PERMISSION_PUBLISH_FIELD_STREAMS = 1024;
    public static final int PERMISSION_READ_FIELD_STREAMS = 2048;
    public static final int PERMISSION_PUBLISH_NAMED_FIELDS = 4096;
    public static final int PERMISSION_READ_NAMED_FIELDS = 8192;
    public static final int PERMISSION_OFFLINE_OVERLAYS = 16384;
    public static final int PERMISSION_IMPORT_COURSE = 32768;
    public static final int MAX_NAMED_FIELD_VALUES = 8;
    public static final int NAMED_FIELD_INTERVAL_MS = 200;
    public static final String NAMED_FIELD_PATTERN = "[a-z][a-z0-9_-]{0,63}";
    public static final String NAMED_UNIT_PATTERN = "[a-zA-Z0-9%°µ²³/._-]{1,24}";
    public static final int FIELD_STREAM_IDLE = 0;
    public static final int FIELD_STREAM_SEARCHING = 1;
    public static final int FIELD_STREAM_VALUE = 2;
    public static final int FIELD_STREAM_NO_VALUE = 3;
    public static final int FIELD_STREAM_SOURCE_UNAVAILABLE = 4;
    public static final int FIELD_STREAM_DENIED = 5;
    public static final int FIELD_STREAM_BUSY = 6;
    public static final int RADIO_BLUETOOTH = 1;
    public static final int RADIO_ANT = 2;
    public static final int MARK_LAP = 1;
    public static final int PAUSE_RIDE = 2;
    public static final int RESUME_RIDE = 3;
    public static final int SCREEN_ON = 4;
    public static final int SCREEN_OFF = 5;
    public static final int PLAY_BEEP = 6;
    public static final int RIDE_ALERT = 7;
    public static final int SYSTEM_NOTIFICATION = 8;
    public static final int CLEAR_NOTIFICATION = 9;
    public static final int HTTP_REQUEST = 10;
    public static final int SHOW_MAP_PAGE = 11;
    public static final int ZOOM_MAP = 12;
    public static final int SET_MAP_SYMBOL = 13;
    public static final int SET_MAP_POLYLINE = 14;
    public static final int REMOVE_MAP_OVERLAY = 15;
    public static final int LAUNCH_PIN_DROP = 16;
    public static final int WRITE_FIT_RECORD = 17;
    public static final int WRITE_FIT_SESSION = 18;
    public static final int WRITE_FIT_EVENT = 19;
    public static final int APPLY_LAUNCHER_BACKGROUND = 20;
    public static final int SET_MAP_POI = 21;
    public static final int PREVIOUS_RIDE_PAGE = 22;
    public static final int NEXT_RIDE_PAGE = 23;
    public static final int OPEN_QUICK_SETTINGS = 24;
    public static final int OPEN_RIDE_SHORTCUTS = 25;
    public static final int SET_MAP_ICON = 26;
    public static final int SET_STYLED_MAP_POLYLINE = 27;
    public static final int WRITE_FIT_WORKOUT_RPE = 28;
    public static final int POST_STYLED_NOTIFICATION = 29;
    public static final int SET_CLASSIFIED_MAP_POI = 30;
    public static final int BACK_IN_RIDE_PANEL = 31;
    public static final int CONFIRM_IN_RIDE_PANEL = 32;
    public static final int WRITE_FIT_WORKOUT_FEEL = 33;
    public static final int SHOW_STYLED_RIDE_ALERT = 34;
    public static final int WRITE_FIT_ABSOLUTE_PRESSURE = 35;
    public static final int WRITE_FIT_ALERT_EVENT = 36;
    public static final int UPDATE_MAP_OVERLAYS = 37;
    // Host-internal map dispatch for a producer that has already passed its service handshake.
    public static final int PUBLISH_MAP_LAYER = 38;
    public static final int WRITE_FIT_PHYSIOLOGY = 39;
    public static final int SHOW_PERSISTENT_RIDE_ALERT = 40;
    public static final int CLEAR_RIDE_ALERT = 41;
    public static final int SHOW_MAP_PAGE_WITH_ZOOM = 42;
    public static final int WRITE_FIT_PEDALING_METRIC = 43;
    public static final int LAUNCH_CLASSIFIED_PIN_DROP = 44;
    public static final int WRITE_FIT_EBIKE_METRIC = 45;
    public static final int WRITE_FIT_AVERAGE_PEDALING_METRIC = 46;
    public static final int SET_MAP_OVERLAY_FILE = 47;
    public static final int REMOVE_MAP_OVERLAY_FILE = 48;
    public static final int LIST_MAP_OVERLAY_FILES = 49;
    public static final int IMPORT_COURSE = 50;

    public static final int FIT_LEFT_TORQUE_EFFECTIVENESS_FIELD = 43;
    public static final int FIT_RIGHT_TORQUE_EFFECTIVENESS_FIELD = 44;
    public static final int FIT_LEFT_PEDAL_SMOOTHNESS_FIELD = 45;
    public static final int FIT_RIGHT_PEDAL_SMOOTHNESS_FIELD = 46;
    public static final int FIT_AVG_LEFT_TORQUE_EFFECTIVENESS_FIELD = 101;
    public static final int FIT_AVG_RIGHT_TORQUE_EFFECTIVENESS_FIELD = 102;
    public static final int FIT_AVG_LEFT_PEDAL_SMOOTHNESS_FIELD = 103;
    public static final int FIT_AVG_RIGHT_PEDAL_SMOOTHNESS_FIELD = 104;
    public static final int MAX_FIT_PEDALING_RAW = 200;
    public static final int FIT_RESPIRATION_RATE_FIELD = 108;
    public static final int FIT_CORE_TEMPERATURE_FIELD = 139;
    public static final int FIT_EBIKE_TRAVEL_RANGE_FIELD = 117;
    public static final int FIT_EBIKE_BATTERY_LEVEL_FIELD = 118;
    public static final int FIT_EBIKE_ASSIST_MODE_FIELD = 119;
    public static final int FIT_EBIKE_ASSIST_LEVEL_FIELD = 120;
    public static final int MAX_FIT_PHYSIOLOGY_RAW = 0xfffe;
    public static final long MAX_FIT_ABSOLUTE_PRESSURE = 0xfffffffeL;

    public static final int MAX_RIDE_ALERT_ICON_BYTES = 64 * 1024;
    public static final int MAX_RIDE_ALERT_ICON_DIMENSION = 128;
    public static final int MAX_POI_PASSES = 32;
    public static final int MAX_WALLPAPER_BYTES = 192 * 1024;
    public static final int MAX_FIT_PACKET_FIELDS = 12;
    public static final int MAX_MAP_POINTS = 256;
    public static final int MAX_MAP_ICON_BYTES = 64 * 1024;
    public static final int MAX_MAP_OVERLAY_CHANGES = 16;
    public static final int MAX_MAP_BATCH_ICON_BYTES = 128 * 1024;
    public static final int MAX_MAP_LINE_WIDTH_DP = 24;
    public static final int MAX_HTTP_BYTES = 100 * 1024;
    public static final long MAX_MAP_OVERLAY_FILE_BYTES = 256L * 1024 * 1024;
    public static final int MAX_MAP_THEME_BYTES = 1024 * 1024;
    public static final int MAX_MAP_OVERLAY_FILES = 8;
    public static final int MAX_COURSE_BYTES = 5 * 1024 * 1024;
    public static final String HOST_PACKAGE = "com.xcadey.bike_computer";
    public static final String HOST_SERVICE = "com.xcadey.sdk.host.XcadeyHostService";
    public static final String HOST_ACTION = "com.xcadey.sdk.action.HOST";
    public static final String EXTENSION_ACTION = "com.xcadey.sdk.action.EXTENSION";
    public static final String EXTENSION_METADATA = "com.xcadey.sdk.EXTENSION_INFO";
    public static final String EXTENSION_PERMISSION_SUFFIX = ".permission.BIND_XCADEY_EXTENSION";
    public static final String FIELD_NUMBER = "number";
    public static final String FIELD_VIEWS = "views";
    public static final String FIELD_GRID_COLUMNS = "gridColumns";
    public static final String FIELD_GRID_ROWS = "gridRows";
    public static final String FIELD_GRAPHIC_DISPLAY = "graphicDisplay";
    public static final String FIELD_HEADER = "showHeader";
    public static final String FIELD_FORMAT = "formatDataTypeId";
    public static final String FIELD_EXTENDED_FORMATS = "extendedFormats";
    public static final String FIELD_NUMERIC_DISPLAY = "numericDisplay";
    public static final String FIELD_STATUS_MESSAGE = "statusMessage";
    public static final String FIELD_STATUS_COLOR = "statusColor";
    public static final int MAX_FIELD_STATUS_LENGTH = 64;
    public static final int MAX_FIELD_BYTES = 65_536;

    public static final int READY = 0;
    public static final int NOT_ENABLED = 1;
    public static final int INCOMPATIBLE = 2;
    public static final int BUSY = 3;

    public static final int IDLE = 0;
    public static final int RECORDING = 1;
    public static final int PAUSED_MANUALLY = 2;
    public static final int PAUSED_AUTOMATICALLY = 3;

    public static boolean isRideUiAction(int operation) {
        return (operation >= PREVIOUS_RIDE_PAGE && operation <= OPEN_RIDE_SHORTCUTS)
                || isRidePanelAction(operation);
    }

    public static boolean isRidePanelAction(int operation) {
        return operation == BACK_IN_RIDE_PANEL || operation == CONFIRM_IN_RIDE_PANEL;
    }

    public static boolean isMapFileAction(int operation) {
        return operation >= SET_MAP_OVERLAY_FILE && operation <= IMPORT_COURSE;
    }

    /** Overlay IDs are file-name safe so the host can store each overlay under its own folder. */
    public static boolean validMapOverlayId(String id) {
        return id != null && id.matches("[A-Za-z0-9._-]{1,64}") && !id.startsWith(".");
    }

    public static boolean isStyledRideAlert(int operation) {
        return operation == SHOW_STYLED_RIDE_ALERT || operation == SHOW_PERSISTENT_RIDE_ALERT;
    }

    public static int maxFitEbikeRaw(int field) {
        switch (field) {
            case FIT_EBIKE_TRAVEL_RANGE_FIELD: return 0xfffe;
            case FIT_EBIKE_BATTERY_LEVEL_FIELD:
            case FIT_EBIKE_ASSIST_LEVEL_FIELD: return 100;
            case FIT_EBIKE_ASSIST_MODE_FIELD: return 0xfe;
            default: return -1;
        }
    }

    public static boolean validFitAlertEvent(int event, long rawValue) {
        if (rawValue < 0) return false;
        switch (event) {
            case 19: // power_high_alert
            case 20: // power_low_alert
                return rawValue <= 0xfffeL;
            case 23: // time_duration_alert
            case 24: // distance_duration_alert
            case 25: // calorie_duration_alert
                return rawValue <= 0xfffffffeL;
            default:
                return false;
        }
    }

    private Wire() {}
}
