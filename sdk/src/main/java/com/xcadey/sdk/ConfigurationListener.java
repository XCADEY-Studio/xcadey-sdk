package com.xcadey.sdk;

import com.xcadey.sdk.internal.Wire;

import java.util.List;

/** Receives the current value and subsequent changes to separately authorized settings. */
public interface ConfigurationListener {
    enum Scope {
        RIDER_PROFILE(Wire.RIDER_PROFILE),
        BIKES(Wire.BIKES),
        SAVED_SENSORS(Wire.SAVED_SENSORS),
        RIDING_LOCATION(Wire.RIDING_LOCATION),
        RIDE_NAVIGATION(Wire.RIDE_NAVIGATION),
        SAVED_POIS(Wire.SAVED_POIS),
        DEVICE_INFO(Wire.DEVICE_INFO),
        DEVICE_SERIAL(Wire.DEVICE_SERIAL),
        ACTIVE_RIDE_PROFILE(Wire.ACTIVE_RIDE_PROFILE),
        AUDIO_ALERT_SETTINGS(Wire.AUDIO_ALERT_SETTINGS),
        RIDE_ROUTE(Wire.RIDE_ROUTE),
        MAP_ZOOM(Wire.MAP_ZOOM),
        RIDE_WORKOUT(Wire.RIDE_WORKOUT);

        private final int id;

        Scope(int id) { this.id = id; }

        /** Stable identifier used by the host protocol. */
        public int wireValue() { return id; }

        static Scope fromWire(int id) {
            for (Scope scope : values()) {
                if (scope.id == id) return scope;
            }
            return null;
        }
    }

    enum Access { GRANTED, DENIED, UNAVAILABLE }

    /** Called on the main thread. Discard retained snapshots when access is lost. */
    default void onAccess(Scope scope, Access access) {}

    default void onRiderProfile(RiderProfile profile) {}

    /** A granted empty list means the rider has no saved bikes. */
    default void onBikes(List<BikeConfiguration> bikes) {}

    /** Includes saved sensors that are disconnected or have auto-connect disabled. */
    default void onSavedSensors(List<SavedSensor> sensors) {}

    /** Null means the active ride has no recent validated location fix. */
    default void onRidingLocation(RidingLocation location) {}

    default void onRideNavigation(RideNavigation navigation) {}

    /** First level on entering the foreground ride map and subsequent changes while visible. */
    default void onMapZoomLevel(int zoomLevel) {}

    /** The selected route or destination, including during preparation. Null means none is selected. */
    default void onRideRoute(RideRoute route) {}

    /** Null means there is no structured workout in the current ride. */
    default void onRideWorkout(RideWorkout workout) {}

    /** The rider's saved points of interest on this bike computer, including an empty list. */
    default void onSavedPois(List<SavedPoi> points) {}

    /** Model, firmware and host application version, without a device identifier. */
    default void onDeviceInfo(DeviceInfo info) {}

    /** The hardware serial, or null if the Android host cannot read it. */
    default void onDeviceSerial(String serial) {}

    /** Selected configuration when idle, current configuration during a ride, or null if too large. */
    default void onActiveRideProfile(ActiveRideProfile profile) {}

    /** Current sound preferences and subsequent changes to the Bluetooth audio connection. */
    default void onAudioAlertSettings(AudioAlertSettings settings) {}
}
