package com.xcadey.sdk;

import java.util.Objects;
import java.util.Set;

/** Callbacks for devices supplied by an extension. Calls are safe from a device I/O thread. */
public final class ExtensionSensors {
    private ExtensionSensors() {}

    public enum Role { HEART_RATE, SPEED, CADENCE, POWER }

    public enum State { CONNECTING, CONNECTED, DISCONNECTED, FAILED }

    public enum BatteryStatus { NEW, GOOD, OK, LOW, CRITICAL, INVALID }

    public interface Discovery {
        /** Announces a stable extension-local ID, name and role for a single-role device. */
        void found(String id, String name, Role role);

        /** Announces the measurement roles of one device. A device is connected while any role uses it. */
        default void found(String id, String name, Set<Role> roles) {
            Objects.requireNonNull(roles);
            if (roles.size() != 1) throw new UnsupportedOperationException("Multiple device roles are not supported");
            found(id, name, roles.iterator().next());
        }
    }

    public interface Connection {
        void state(State state);

        void heartRate(int beatsPerMinute);

        /** Reports a wheel-speed measurement in m/s. Zero indicates a stopped wheel. */
        default void speed(double metersPerSecond) {}

        /** Reports crank cadence in rpm. Zero indicates no pedaling. */
        default void cadence(int revolutionsPerMinute) {}

        /** Reports measured cycling power in watts. Zero is a valid measurement. */
        default void power(int watts) {}

        /** Reports a battery reading from 0 to 100 percent. */
        void battery(int percent);

        /** Reports the battery classification and, when the sensor provides it, the percentage. */
        default void battery(BatteryStatus status, Integer percent) {
            Objects.requireNonNull(status);
            if (percent != null) battery(percent);
        }

        /** Reports manufacturer and model if provided by the device. */
        void manufacturer(String name, String model);

        /** Reports the manufacturer, model and serial number. Each value may be absent. */
        default void manufacturer(String name, String model, String serialNumber) {
            manufacturer(name, model);
        }
    }
}
