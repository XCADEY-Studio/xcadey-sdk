package com.xcadey.sdk;

import android.os.Bundle;

/** A live ride snapshot, or the subset of values declared by a selected field. */
public final class RideMetrics {
    public enum Metric {
        ELAPSED_SECONDS("elapsedSeconds", "s"),
        SPEED_METERS_PER_SECOND("speedMetersPerSecond", "m/s"),
        DISTANCE_METERS("distanceMeters", "m"),
        POWER_WATTS("powerWatts", "W"),
        HEART_RATE_BPM("heartRateBpm", "bpm"),
        CADENCE_RPM("cadenceRpm", "rpm"),
        TOTAL_ELAPSED_SECONDS("totalElapsedSeconds", "s"),
        PAUSED_SECONDS("pausedSeconds", "s"),
        LAP_SECONDS("lapSeconds", "s"),
        COMPLETED_LAPS("completedLaps", "count"),
        LAP_DISTANCE_METERS("lapDistanceMeters", "m"),
        MAX_SPEED_METERS_PER_SECOND("maxSpeedMetersPerSecond", "m/s"),
        ESTIMATED_CALORIES_KCAL("estimatedCaloriesKcal", "kcal"),
        LIGHT_COUNT("lightCount", "count"),
        AVERAGE_SPEED_METERS_PER_SECOND("averageSpeedMetersPerSecond", "m/s"),
        LAP_AVERAGE_SPEED_METERS_PER_SECOND("lapAverageSpeedMetersPerSecond", "m/s"),
        LAST_LAP_SECONDS("lastLapSeconds", "s"),
        AVERAGE_LAP_SECONDS("averageLapSeconds", "s"),
        LAST_LAP_DISTANCE_METERS("lastLapDistanceMeters", "m"),
        LAST_LAP_AVERAGE_SPEED_METERS_PER_SECOND("lastLapAverageSpeedMetersPerSecond", "m/s"),
        ELEVATION_METERS("elevationMeters", "m"),
        GRADE_PERCENT("gradePercent", "%"),
        ASCENT_METERS("ascentMeters", "m"),
        DESCENT_METERS("descentMeters", "m"),
        LAP_ASCENT_METERS("lapAscentMeters", "m"),
        LAP_DESCENT_METERS("lapDescentMeters", "m"),
        AVERAGE_VAM_METERS_PER_HOUR("averageVamMetersPerHour", "m/h"),
        LAP_VAM_METERS_PER_HOUR("lapVamMetersPerHour", "m/h"),
        VAM_30S_METERS_PER_HOUR("vam30sMetersPerHour", "m/h"),
        LAST_LAP_ASCENT_METERS("lastLapAscentMeters", "m"),
        LAST_LAP_DESCENT_METERS("lastLapDescentMeters", "m"),
        HEART_RATE_ZONE("heartRateZone", "zone"),
        HEART_RATE_MAX_PERCENT("heartRateMaxPercent", "%"),
        HEART_RATE_RESERVE_PERCENT("heartRateReservePercent", "%"),
        AVERAGE_HEART_RATE_BPM("averageHeartRateBpm", "bpm"),
        MAX_HEART_RATE_BPM("maxHeartRateBpm", "bpm"),
        AVERAGE_HEART_RATE_MAX_PERCENT("averageHeartRateMaxPercent", "%"),
        AVERAGE_HEART_RATE_RESERVE_PERCENT("averageHeartRateReservePercent", "%"),
        LAP_HEART_RATE_BPM("lapHeartRateBpm", "bpm"),
        LAP_HEART_RATE_MAX_PERCENT("lapHeartRateMaxPercent", "%"),
        LAP_HEART_RATE_RESERVE_PERCENT("lapHeartRateReservePercent", "%"),
        LAST_LAP_HEART_RATE_BPM("lastLapHeartRateBpm", "bpm"),
        AVERAGE_CADENCE_RPM("averageCadenceRpm", "rpm"),
        LAP_CADENCE_RPM("lapCadenceRpm", "rpm"),
        LAST_LAP_CADENCE_RPM("lastLapCadenceRpm", "rpm"),
        POWER_3S_WATTS("power3sWatts", "W"),
        POWER_10S_WATTS("power10sWatts", "W"),
        POWER_30S_WATTS("power30sWatts", "W"),
        POWER_ZONE("powerZone", "zone"),
        POWER_FTP_PERCENT("powerFtpPercent", "%"),
        POWER_PER_KG("powerPerKg", "W/kg"),
        POWER_3S_PER_KG("power3sPerKg", "W/kg"),
        POWER_10S_PER_KG("power10sPerKg", "W/kg"),
        POWER_30S_PER_KG("power30sPerKg", "W/kg"),
        AVERAGE_POWER_WATTS("averagePowerWatts", "W"),
        MAX_POWER_WATTS("maxPowerWatts", "W"),
        NORMALIZED_POWER_WATTS("normalizedPowerWatts", "W"),
        INTENSITY_FACTOR("intensityFactor", "ratio"),
        TRAINING_STRESS_SCORE("trainingStressScore", "score"),
        POWER_WORK_KILOJOULES("powerWorkKilojoules", "kJ"),
        AVERAGE_POWER_PER_KG("averagePowerPerKg", "W/kg"),
        BEST_1_MIN_POWER_WATTS("best1MinPowerWatts", "W"),
        BEST_5_MIN_POWER_WATTS("best5MinPowerWatts", "W"),
        BEST_20_MIN_POWER_WATTS("best20MinPowerWatts", "W"),
        BEST_60_MIN_POWER_WATTS("best60MinPowerWatts", "W"),
        LAP_POWER_WATTS("lapPowerWatts", "W"),
        LAP_MAX_POWER_WATTS("lapMaxPowerWatts", "W"),
        LAP_NORMALIZED_POWER_WATTS("lapNormalizedPowerWatts", "W"),
        LAP_POWER_PER_KG("lapPowerPerKg", "W/kg"),
        LAST_LAP_POWER_WATTS("lastLapPowerWatts", "W"),
        LAST_LAP_NORMALIZED_POWER_WATTS("lastLapNormalizedPowerWatts", "W"),
        AVERAGE_LEFT_POWER_BALANCE_PERCENT("averageLeftPowerBalancePercent", "%"),
        LAP_LEFT_POWER_BALANCE_PERCENT("lapLeftPowerBalancePercent", "%"),
        LEFT_POWER_BALANCE_3S_PERCENT("leftPowerBalance3sPercent", "%"),
        LEFT_POWER_BALANCE_10S_PERCENT("leftPowerBalance10sPercent", "%"),
        LEFT_POWER_BALANCE_30S_PERCENT("leftPowerBalance30sPercent", "%"),
        SEATED_SECONDS("seatedSeconds", "s"),
        STANDING_SECONDS("standingSeconds", "s"),
        LAP_SEATED_SECONDS("lapSeatedSeconds", "s"),
        LAP_STANDING_SECONDS("lapStandingSeconds", "s"),
        FRONT_GEAR("frontGear", "index"),
        REAR_GEAR("rearGear", "index"),
        GEAR_RATIO("gearRatio", "ratio"),
        GEAR_BATTERY_PERCENT("gearBatteryPercent", "%"),
        TRAINER_RESISTANCE_LEVEL("trainerResistanceLevel", "level"),
        TRAINER_RESISTANCE_TARGET_PERCENT("trainerResistanceTargetPercent", "%"),
        EBIKE_BATTERY_PERCENT("eBikeBatteryPercent", "%"),
        EBIKE_ASSIST_PERCENT("eBikeAssistPercent", "%"),
        EBIKE_RANGE_METERS("eBikeRangeMeters", "m"),
        EBIKE_CAPACITY_WH("eBikeCapacityWh", "Wh"),
        EBIKE_ODOMETER_METERS("eBikeOdometerMeters", "m"),
        EBIKE_TRIP_METERS("eBikeTripMeters", "m"),
        LEFT_POWER_BALANCE_PERCENT("leftPowerBalancePercent", "%"),
        RIGHT_POWER_BALANCE_PERCENT("rightPowerBalancePercent", "%"),
        LEFT_TORQUE_EFFECTIVENESS_PERCENT("leftTorqueEffectivenessPercent", "%"),
        RIGHT_TORQUE_EFFECTIVENESS_PERCENT("rightTorqueEffectivenessPercent", "%"),
        LEFT_PEDAL_SMOOTHNESS_PERCENT("leftPedalSmoothnessPercent", "%"),
        RIGHT_PEDAL_SMOOTHNESS_PERCENT("rightPedalSmoothnessPercent", "%"),
        LEFT_PEDAL_OFFSET_MILLIMETERS("leftPedalOffsetMillimeters", "mm"),
        RIGHT_PEDAL_OFFSET_MILLIMETERS("rightPedalOffsetMillimeters", "mm"),
        LEFT_POWER_PHASE_START_DEGREES("leftPowerPhaseStartDegrees", "deg"),
        LEFT_POWER_PHASE_END_DEGREES("leftPowerPhaseEndDegrees", "deg"),
        LEFT_POWER_PHASE_PEAK_START_DEGREES("leftPowerPhasePeakStartDegrees", "deg"),
        LEFT_POWER_PHASE_PEAK_END_DEGREES("leftPowerPhasePeakEndDegrees", "deg"),
        RIGHT_POWER_PHASE_START_DEGREES("rightPowerPhaseStartDegrees", "deg"),
        RIGHT_POWER_PHASE_END_DEGREES("rightPowerPhaseEndDegrees", "deg"),
        RIGHT_POWER_PHASE_PEAK_START_DEGREES("rightPowerPhasePeakStartDegrees", "deg"),
        RIGHT_POWER_PHASE_PEAK_END_DEGREES("rightPowerPhasePeakEndDegrees", "deg"),
        FRONT_GEAR_COUNT("frontGearCount", "count"),
        REAR_GEAR_COUNT("rearGearCount", "count"),
        FRONT_GEAR_TEETH("frontGearTeeth", "count"),
        REAR_GEAR_TEETH("rearGearTeeth", "count"),
        DEVICE_BATTERY_PERCENT("deviceBatteryPercent", "%"),
        MAX_CADENCE_RPM("maxCadenceRpm", "rpm"),
        /** Seconds since device-local midnight (0–86399), updated during the ride. */
        LOCAL_CLOCK_SECONDS("localClockSeconds", "s"),
        /** Today's sunrise, in seconds since device-local midnight. */
        SUNRISE_LOCAL_SECONDS("sunriseLocalSeconds", "s"),
        /** Today's sunset, in seconds since device-local midnight. */
        SUNSET_LOCAL_SECONDS("sunsetLocalSeconds", "s"),
        /** Signed seconds until today's sunrise. Negative after sunrise. */
        SECONDS_TO_SUNRISE("secondsToSunrise", "s"),
        /** Signed seconds until today's sunset. Negative after sunset. */
        SECONDS_TO_SUNSET("secondsToSunset", "s");

        private final String id;
        private final String unit;

        Metric(String id, String unit) {
            this.id = id;
            this.unit = unit;
        }

        /** Stable identifier used in the extension XML declaration. */
        public String id() {
            return id;
        }

        /** Canonical unit independent of the rider's display preferences. */
        public String unit() { return unit; }
    }

    public enum Source {
        RIDE_ENGINE, GPS, WHEEL_SENSOR, TRAINER, SENSOR, ESTIMATED, UNKNOWN, EXTENSION,
        BAROMETER, DEVICE
    }

    private final Bundle values;

    RideMetrics(Bundle values) {
        this.values = values == null ? Bundle.EMPTY : values;
    }

    /** Returns null if the requested metric is currently unavailable. */
    public Double get(Metric metric) {
        double value = values.getDouble(metric.id(), Double.NaN);
        return Double.isFinite(value) ? value : null;
    }

    /** Host snapshot UTC epoch time in milliseconds, or zero when unavailable. */
    public long sampledAtMillis() {
        return values.getLong("sampledAtMillis");
    }

    public boolean isRideActive() {
        return values.getBoolean("active");
    }

    public Source source(Metric metric) {
        switch (values.getString("source_" + metric.id(), "")) {
            case "rideEngine": return Source.RIDE_ENGINE;
            case "gps": return Source.GPS;
            case "wheel": return Source.WHEEL_SENSOR;
            case "trainer": return Source.TRAINER;
            case "sensor": return Source.SENSOR;
            case "extension": return Source.EXTENSION;
            case "estimated": return Source.ESTIMATED;
            case "barometer": return Source.BAROMETER;
            case "device": return Source.DEVICE;
            default: return Source.UNKNOWN;
        }
    }
}
