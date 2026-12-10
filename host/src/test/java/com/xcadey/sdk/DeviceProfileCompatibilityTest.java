package com.xcadey.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Looper;
import android.os.RemoteException;

import com.xcadey.sdk.ConfigurationListener.Access;
import com.xcadey.sdk.ConfigurationListener.Scope;
import com.xcadey.sdk.internal.IConfigurationListener;
import com.xcadey.sdk.internal.IFieldStreamListener;
import com.xcadey.sdk.internal.IFieldValuesListener;
import com.xcadey.sdk.internal.ILiveRideListener;
import com.xcadey.sdk.internal.IOperationResult;
import com.xcadey.sdk.internal.IRideStateListener;
import com.xcadey.sdk.internal.IXcadeyHost;
import com.xcadey.sdk.internal.Wire;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class DeviceProfileCompatibilityTest {
    @Test
    public void newClientKeepsLegacyScopesOnProtocol110Host() {
        LegacyHost host = new LegacyHost();
        Map<Scope, Access> access = new EnumMap<>(Scope.class);
        List<XcadeySystem.Status> statuses = new ArrayList<>();
        List<RideState> rides = new ArrayList<>();
        XcadeySystem system = connectableSystem(host);
        system.connectConfiguration(new XcadeySystem.Listener() {
            @Override public void onStatus(XcadeySystem.Status status) { statuses.add(status); }
            @Override public void onRideState(RideState state) { rides.add(state); }
        }, new ConfigurationListener() {
            @Override public void onAccess(Scope scope, Access result) { access.put(scope, result); }
        }, EnumSet.of(Scope.DEVICE_INFO, Scope.DEVICE_SERIAL, Scope.ACTIVE_RIDE_PROFILE, Scope.SAVED_POIS));
        shadowOf(Looper.getMainLooper()).idle();

        assertEquals(Wire.SAVED_POIS, host.requestedScopes);
        assertEquals(Access.GRANTED, access.get(Scope.SAVED_POIS));
        assertEquals(Access.UNAVAILABLE, access.get(Scope.DEVICE_INFO));
        assertEquals(Access.UNAVAILABLE, access.get(Scope.DEVICE_SERIAL));
        assertEquals(Access.UNAVAILABLE, access.get(Scope.ACTIVE_RIDE_PROFILE));
        assertEquals(Arrays.asList(XcadeySystem.Status.CONNECTING, XcadeySystem.Status.READY), statuses);
        assertEquals(Arrays.asList(RideState.IDLE), rides);
        List<FieldStreamUpdate.State> stream = new ArrayList<>();
        system.subscribeFieldStream("example.source/sample/seconds", update -> stream.add(update.state()));
        assertEquals(Arrays.asList(FieldStreamUpdate.State.UNAVAILABLE), stream);
        stream.clear();
        system.subscribeFieldValues("example.source/sample/pair", update -> stream.add(update.state()));
        assertEquals(Arrays.asList(FieldStreamUpdate.State.UNAVAILABLE), stream);
        List<OperationResult.Status> notifications = new ArrayList<>();
        system.postNotification(new ExtensionNotification("test", "Sample", null, null,
                ExtensionNotification.Style.UPDATE, null), result -> notifications.add(result.status()));
        assertEquals(Arrays.asList(OperationResult.Status.UNAVAILABLE), notifications);
        system.disconnect();
    }

    @Test
    public void ridePanelOperationsRequireProtocol128WithoutDisablingExistingActions() {
        LegacyHost host = new LegacyHost(Wire.ROUTE_POI_MINOR);
        XcadeySystem system = connectableSystem(host);
        system.connect(new XcadeySystem.Listener() {
            @Override public void onStatus(XcadeySystem.Status status) {}
            @Override public void onRideState(RideState state) {}
        });
        shadowOf(Looper.getMainLooper()).idle();
        List<OperationResult.Status> results = new ArrayList<>();
        for (RideAction action : Arrays.asList(RideAction.BACK_IN_RIDE_PANEL,
                RideAction.CONFIRM_IN_RIDE_PANEL, RideAction.OPEN_QUICK_SETTINGS)) {
            system.perform(action, result -> results.add(result.status()));
        }
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(Arrays.asList(OperationResult.Status.UNAVAILABLE, OperationResult.Status.UNAVAILABLE,
                OperationResult.Status.OK), results);
        assertEquals(Arrays.asList(Wire.OPEN_QUICK_SETTINGS), host.operations);
        system.disconnect();
    }

    @Test
    public void workoutFeelRequiresProtocol130WithoutDisablingRpe() {
        LegacyHost host = new LegacyHost(Wire.MULTI_ROLE_DEVICE_MINOR);
        XcadeySystem system = connectableSystem(host);
        system.connect(new XcadeySystem.Listener() {
            @Override public void onStatus(XcadeySystem.Status status) {}
            @Override public void onRideState(RideState state) {}
        });
        shadowOf(Looper.getMainLooper()).idle();
        List<OperationResult.Status> results = new ArrayList<>();
        system.writeFitWorkoutFeel(75, result -> results.add(result.status()));
        system.writeFitWorkoutFeel(101, result -> results.add(result.status()));
        system.writeFitWorkoutRpe(7.4, result -> results.add(result.status()));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(Arrays.asList(OperationResult.Status.UNAVAILABLE, OperationResult.Status.INVALID_REQUEST,
                OperationResult.Status.OK), results);
        assertEquals(Arrays.asList(Wire.WRITE_FIT_WORKOUT_RPE), host.operations);
        system.disconnect();
    }

    @Test
    public void reportsMapZoomUnavailableWithoutDisablingNavigationOnOlderHosts() {
        LegacyHost host = new LegacyHost(Wire.MAP_LAYER_MINOR);
        Map<Scope, Access> access = new EnumMap<>(Scope.class);
        XcadeySystem system = connectableSystem(host);
        system.connectConfiguration(new XcadeySystem.Listener() {
            @Override public void onStatus(XcadeySystem.Status status) {}
            @Override public void onRideState(RideState state) {}
        }, new ConfigurationListener() {
            @Override public void onAccess(Scope scope, Access result) { access.put(scope, result); }
        }, EnumSet.of(Scope.RIDE_NAVIGATION, Scope.MAP_ZOOM));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(Wire.RIDE_NAVIGATION, host.requestedScopes);
        assertEquals(Access.UNAVAILABLE, access.get(Scope.MAP_ZOOM));
        assertEquals(Access.GRANTED, access.get(Scope.RIDE_NAVIGATION));
        system.disconnect();
    }

    @Test
    public void physiologyWriteRequires142AndReservesTheFitInvalidValue() {
        for (int minor : new int[] {Wire.MAP_ZOOM_MINOR, Wire.FIT_PHYSIOLOGY_MINOR}) {
            LegacyHost host = new LegacyHost(minor);
            XcadeySystem system = connectableSystem(host);
            system.connect(new XcadeySystem.Listener() {
                @Override public void onStatus(XcadeySystem.Status status) {}
                @Override public void onRideState(RideState state) {}
            });
            shadowOf(Looper.getMainLooper()).idle();
            List<OperationResult.Status> results = new ArrayList<>();
            system.writeFitCoreTemperature(37.25, result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();
            system.writeFitEnhancedRespirationRate(27.75, result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();
            system.writeFitCoreTemperature(655.35, result -> results.add(result.status()));
            system.writeFitAbsolutePressure(101325, result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();
            OperationResult.Status physiology = minor == Wire.MAP_ZOOM_MINOR
                    ? OperationResult.Status.UNAVAILABLE : OperationResult.Status.OK;
            assertEquals(Arrays.asList(physiology, physiology, OperationResult.Status.INVALID_REQUEST,
                    OperationResult.Status.OK), results);
            if (minor == Wire.FIT_PHYSIOLOGY_MINOR) {
                assertEquals(139, host.payloads.get(0).getInt("recordField"));
                assertEquals(3725, host.payloads.get(0).getInt("rawValue"));
                assertEquals(108, host.payloads.get(1).getInt("recordField"));
                assertEquals(2775, host.payloads.get(1).getInt("rawValue"));
            }
            system.disconnect();
        }
    }

    @Test
    public void persistentAlertRequires143AndPreservesTimedAlertEncoding() {
        for (int minor : new int[] {Wire.FIT_PHYSIOLOGY_MINOR, Wire.PERSISTENT_RIDE_ALERT_MINOR}) {
            LegacyHost host = new LegacyHost(minor);
            XcadeySystem system = connectableSystem(host);
            system.connect(new XcadeySystem.Listener() {
                @Override public void onStatus(XcadeySystem.Status status) {}
                @Override public void onRideState(RideState state) {}
            });
            shadowOf(Looper.getMainLooper()).idle();
            List<OperationResult.Status> results = new ArrayList<>();
            system.showRideAlert(new ExtensionRideAlert("test", "Timed", null, 1500, null, null, null),
                    result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();
            system.showRideAlert(ExtensionRideAlert.untilDismissed("test", "Persistent", null, null, null, null),
                    result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();
            system.clearRideAlert("test", result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();

            assertEquals(1500, host.payloads.get(0).getInt("durationMillis"));
            if (minor == Wire.PERSISTENT_RIDE_ALERT_MINOR) {
                assertEquals(Arrays.asList(OperationResult.Status.OK, OperationResult.Status.OK,
                        OperationResult.Status.OK), results);
                assertEquals(Arrays.asList(Wire.SHOW_STYLED_RIDE_ALERT, Wire.SHOW_PERSISTENT_RIDE_ALERT,
                        Wire.CLEAR_RIDE_ALERT), host.operations);
                assertFalse(host.payloads.get(1).containsKey("durationMillis"));
                assertEquals("test", host.payloads.get(2).getString("id"));
            } else {
                assertEquals(Arrays.asList(OperationResult.Status.OK, OperationResult.Status.UNAVAILABLE,
                        OperationResult.Status.UNAVAILABLE), results);
                assertEquals(Arrays.asList(Wire.SHOW_STYLED_RIDE_ALERT), host.operations);
            }
            system.disconnect();
        }
    }

    @Test
    public void showMapZoomRequires144AndKeepsFocusOnlyAvailableOnOlderHosts() {
        for (int minor : new int[] {Wire.PERSISTENT_RIDE_ALERT_MINOR, Wire.SHOW_MAP_ZOOM_MINOR}) {
            LegacyHost host = new LegacyHost(minor);
            XcadeySystem system = connectableSystem(host);
            system.connect(new XcadeySystem.Listener() {
                @Override public void onStatus(XcadeySystem.Status status) {}
                @Override public void onRideState(RideState state) {}
            });
            shadowOf(Looper.getMainLooper()).idle();
            List<OperationResult.Status> results = new ArrayList<>();
            system.showMapPage(false, result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();
            system.showMapPage(true, result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();
            if (minor == Wire.SHOW_MAP_ZOOM_MINOR) {
                assertEquals(Arrays.asList(OperationResult.Status.OK, OperationResult.Status.OK), results);
                assertEquals(Arrays.asList(Wire.SHOW_MAP_PAGE, Wire.SHOW_MAP_PAGE_WITH_ZOOM), host.operations);
            } else {
                assertEquals(Arrays.asList(OperationResult.Status.OK, OperationResult.Status.UNAVAILABLE), results);
                assertEquals(Arrays.asList(Wire.SHOW_MAP_PAGE), host.operations);
            }
            system.disconnect();
        }
    }

    @Test
    public void pedalingMetricUsesHalfPercentUnitsAndRequires145() {
        for (int minor : new int[] {Wire.SHOW_MAP_ZOOM_MINOR, Wire.FIT_PEDALING_MINOR}) {
            LegacyHost host = new LegacyHost(minor);
            XcadeySystem system = connectableSystem(host);
            system.connect(new XcadeySystem.Listener() {
                @Override public void onStatus(XcadeySystem.Status status) {}
                @Override public void onRideState(RideState state) {}
            });
            shadowOf(Looper.getMainLooper()).idle();
            List<OperationResult.Status> results = new ArrayList<>();
            system.writeFitPedalingMetric(FitPedalingMetric.LEFT_TORQUE_EFFECTIVENESS, 87.25,
                    result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();
            for (double invalid : new double[] {-0.01, 100.01, Double.NaN}) {
                system.writeFitPedalingMetric(FitPedalingMetric.RIGHT_PEDAL_SMOOTHNESS, invalid,
                        result -> results.add(result.status()));
            }
            OperationResult.Status allowed = minor == Wire.FIT_PEDALING_MINOR
                    ? OperationResult.Status.OK : OperationResult.Status.UNAVAILABLE;
            assertEquals(Arrays.asList(allowed, OperationResult.Status.INVALID_REQUEST,
                    OperationResult.Status.INVALID_REQUEST, OperationResult.Status.INVALID_REQUEST), results);
            if (minor == Wire.FIT_PEDALING_MINOR) {
                assertEquals(Arrays.asList(Wire.WRITE_FIT_PEDALING_METRIC), host.operations);
                assertEquals(43, host.payloads.get(0).getInt("recordField"));
                assertEquals(175, host.payloads.get(0).getInt("rawValue"));
            }
            system.disconnect();
        }
    }

    @Test
    public void classifiedPinIsVersionedAndLegacySavedPlacesUseGeneric() throws Exception {
        for (int minor : new int[] {Wire.FIT_WRITER_MINOR, Wire.CLASSIFIED_PIN_DROP_MINOR}) {
            LegacyHost host = new LegacyHost(minor);
            XcadeySystem system = connectableSystem(host);
            system.connect(new XcadeySystem.Listener() {
                @Override public void onStatus(XcadeySystem.Status status) {}
                @Override public void onRideState(RideState state) {}
            });
            shadowOf(Looper.getMainLooper()).idle();
            List<OperationResult.Status> results = new ArrayList<>();
            MapCoordinate point = new MapCoordinate(23.1291, 113.2644);
            system.launchPinDrop(point, "Coffee", PoiCategory.COFFEE, result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();
            system.launchPinDrop(point, "Coffee", result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();
            if (minor == Wire.CLASSIFIED_PIN_DROP_MINOR) {
                assertEquals(Arrays.asList(OperationResult.Status.OK, OperationResult.Status.OK), results);
                assertEquals("COFFEE", host.payloads.get(0).getString("poiCategory"));
                assertEquals(Arrays.asList(Wire.LAUNCH_CLASSIFIED_PIN_DROP, Wire.LAUNCH_PIN_DROP), host.operations);
            } else {
                assertEquals(Arrays.asList(OperationResult.Status.UNAVAILABLE, OperationResult.Status.OK), results);
                assertEquals(Arrays.asList(Wire.LAUNCH_PIN_DROP), host.operations);
            }
            system.disconnect();
        }
        JSONObject saved = new JSONObject().put("id", "1").put("name", "Coffee")
                .put("latitude", 23.1291).put("longitude", 113.2644).put("savedAtMillis", 1);
        assertEquals(PoiCategory.GENERIC, new SavedPoi(saved).category());
        assertEquals(PoiCategory.COFFEE, new SavedPoi(saved.put("category", "COFFEE")).category());
        assertEquals(PoiCategory.GENERIC, new SavedPoi(saved.put("category", "FUTURE")).category());
    }

    @Test
    public void ebikeBatteryAndModeUseTheirOwnIntegerBoundsAndRequire148() {
        for (int minor : new int[] {Wire.CLASSIFIED_PIN_DROP_MINOR, Wire.FIT_EBIKE_MINOR}) {
            LegacyHost host = new LegacyHost(minor);
            XcadeySystem system = connectableSystem(host);
            system.connect(new XcadeySystem.Listener() {
                @Override public void onStatus(XcadeySystem.Status status) {}
                @Override public void onRideState(RideState state) {}
            });
            shadowOf(Looper.getMainLooper()).idle();
            List<OperationResult.Status> results = new ArrayList<>();
            system.writeFitEbikeMetric(FitEbikeMetric.ASSIST_MODE, 254, result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();
            system.writeFitEbikeMetric(FitEbikeMetric.BATTERY_LEVEL_PERCENT, 101,
                    result -> results.add(result.status()));
            system.writeFitEbikeMetric(FitEbikeMetric.TRAVEL_RANGE_KM, 65535, result -> results.add(result.status()));
            OperationResult.Status allowed = minor == Wire.FIT_EBIKE_MINOR
                    ? OperationResult.Status.OK : OperationResult.Status.UNAVAILABLE;
            assertEquals(Arrays.asList(allowed, OperationResult.Status.INVALID_REQUEST,
                    OperationResult.Status.INVALID_REQUEST), results);
            if (minor == Wire.FIT_EBIKE_MINOR) {
                assertEquals(Arrays.asList(Wire.WRITE_FIT_EBIKE_METRIC), host.operations);
                assertEquals(119, host.payloads.get(0).getInt("recordField"));
                assertEquals(254, host.payloads.get(0).getInt("rawValue"));
            }
            system.disconnect();
        }
    }

    @Test
    public void nativeMetricReportsAvailabilityAndIgnoresSamplesAfterCancellation() throws Exception {
        for (int minor : new int[] {Wire.FIT_EBIKE_MINOR, Wire.RIDE_METRIC_STREAM_MINOR}) {
            LegacyHost host = new LegacyHost(minor);
            XcadeySystem system = connectableSystem(host);
            system.connect(new XcadeySystem.Listener() {
                @Override public void onStatus(XcadeySystem.Status status) {}
                @Override public void onRideState(RideState state) {}
            });
            shadowOf(Looper.getMainLooper()).idle();
            List<RideMetricUpdate> updates = new ArrayList<>();
            XcadeySystem.Operation operation = system.subscribeRideMetric(
                    RideMetrics.Metric.ELAPSED_SECONDS, updates::add);
            if (minor == Wire.RIDE_METRIC_STREAM_MINOR) {
                assertEquals("elapsedSeconds", host.requestedMetric);
                Bundle active = new Bundle();
                active.putBoolean("active", true);
                host.metricListener.onAccess(true);
                host.metricListener.onEvent(Wire.RIDE_METRICS, 1, Bundle.EMPTY);
                host.metricListener.onEvent(Wire.RIDE_METRICS, 2, active);
                Bundle sampled = new Bundle(active);
                sampled.putDouble("elapsedSeconds", 12);
                sampled.putString("source_elapsedSeconds", "rideEngine");
                sampled.putLong("sampledAtMillis", 4321);
                host.metricListener.onEvent(Wire.RIDE_METRICS, 3, sampled);
                host.metricListener.onAccess(false);
                host.metricListener.onEvent(Wire.RIDE_METRICS, 4, sampled);
                shadowOf(Looper.getMainLooper()).idle();
                assertEquals(4, updates.size());
                assertEquals(RideMetricUpdate.State.IDLE, updates.get(0).state());
                assertEquals(RideMetricUpdate.State.SEARCHING, updates.get(1).state());
                assertEquals(RideMetricUpdate.State.STREAMING, updates.get(2).state());
                assertEquals(12.0, updates.get(2).value(), 0);
                assertEquals(4321, updates.get(2).sampledAtMillis());
                assertEquals(RideMetrics.Source.RIDE_ENGINE, updates.get(2).source());
                assertEquals(RideMetricUpdate.State.DENIED, updates.get(3).state());
                assertEquals(Arrays.asList(1L, 2L, 3L, 4L), host.metricAcknowledgements);
                operation.cancel();
                host.metricListener.onAccess(true);
                host.metricListener.onEvent(Wire.RIDE_METRICS, 5, sampled);
                shadowOf(Looper.getMainLooper()).idle();
                assertEquals(4, updates.size());
                assertEquals(1, host.metricUnsubscriptions);
            } else {
                assertEquals(1, updates.size());
                assertEquals(RideMetricUpdate.State.UNAVAILABLE, updates.get(0).state());
                assertEquals(null, host.requestedMetric);
            }
            system.disconnect();
        }
    }

    @Test
    public void averagePedalingUsesSessionFieldIdsOnProtocol150() {
        for (int minor : new int[] {Wire.RIDE_METRIC_STREAM_MINOR, Wire.FIT_AVERAGE_PEDALING_MINOR}) {
            LegacyHost host = new LegacyHost(minor);
            XcadeySystem system = connectableSystem(host);
            system.connect(new XcadeySystem.Listener() {
                @Override public void onStatus(XcadeySystem.Status status) {}
                @Override public void onRideState(RideState state) {}
            });
            shadowOf(Looper.getMainLooper()).idle();
            List<OperationResult.Status> results = new ArrayList<>();
            system.writeFitAveragePedalingMetric(FitPedalingMetric.RIGHT_PEDAL_SMOOTHNESS, 88.75,
                    result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();
            system.writeFitAveragePedalingMetric(FitPedalingMetric.RIGHT_PEDAL_SMOOTHNESS, 100.01,
                    result -> results.add(result.status()));
            system.writeFitPedalingMetric(FitPedalingMetric.RIGHT_PEDAL_SMOOTHNESS, 88.75,
                    result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();
            boolean supportsAverages = minor >= Wire.FIT_AVERAGE_PEDALING_MINOR;
            assertEquals(Arrays.asList(
                    supportsAverages ? OperationResult.Status.OK : OperationResult.Status.UNAVAILABLE,
                    OperationResult.Status.INVALID_REQUEST, OperationResult.Status.OK), results);
            if (supportsAverages) {
                assertEquals(Arrays.asList(Wire.WRITE_FIT_AVERAGE_PEDALING_METRIC, Wire.WRITE_FIT_PEDALING_METRIC),
                        host.operations);
                assertEquals(104, host.payloads.get(0).getInt("sessionField"));
                assertEquals(178, host.payloads.get(0).getInt("rawValue"));
            }
            assertEquals(46, host.payloads.get(host.payloads.size() - 1).getInt("recordField"));
            system.disconnect();
        }
    }

    @Test
    public void extendedFitTypesRequireProtocol151WithoutBlockingLegacyPackets() {
        FitField legacy = new FitField(1, FitField.Type.UINT8, "legacy", "");
        FitField extended = new FitField(2, FitField.Type.UINT32Z, "device_id", "");
        for (int minor : new int[] {Wire.FIT_AVERAGE_PEDALING_MINOR, Wire.FIT_DEVELOPER_INTEGER_TYPES_MINOR}) {
            LegacyHost host = new LegacyHost(minor);
            XcadeySystem system = connectableSystem(host);
            system.connect(new XcadeySystem.Listener() {
                @Override public void onStatus(XcadeySystem.Status status) {}
                @Override public void onRideState(RideState state) {}
            });
            shadowOf(Looper.getMainLooper()).idle();
            List<OperationResult.Status> results = new ArrayList<>();
            system.writeFitSession(Arrays.asList(legacy.value(3), extended.value(4294967295d)),
                    result -> results.add(result.status()));
            system.writeFitSession(List.of(legacy.value(3)), result -> results.add(result.status()));
            shadowOf(Looper.getMainLooper()).idle();
            boolean supported = minor >= Wire.FIT_DEVELOPER_INTEGER_TYPES_MINOR;
            assertEquals(Arrays.asList(supported ? OperationResult.Status.OK : OperationResult.Status.UNAVAILABLE,
                    OperationResult.Status.OK), results);
            assertEquals(supported ? 2 : 1, host.operations.size());
            if (supported) {
                List<Bundle> fields = host.payloads.get(0).getParcelableArrayList("fields");
                assertEquals("UINT32Z", fields.get(1).getString("type"));
                assertEquals(4294967295d, fields.get(1).getDouble("value"), 0);
            }
            system.disconnect();
        }
    }

    @Test
    public void workoutSnapshotsUseProtocol152AndStopOnRevocation() throws Exception {
        for (int minor : new int[] {Wire.FIT_DEVELOPER_INTEGER_TYPES_MINOR, Wire.RIDE_WORKOUT_MINOR}) {
            LegacyHost host = new LegacyHost(minor);
            XcadeySystem system = connectableSystem(host);
            List<Access> access = new ArrayList<>();
            List<RideWorkout> workouts = new ArrayList<>();
            system.connectConfiguration(new XcadeySystem.Listener() {
                @Override public void onStatus(XcadeySystem.Status status) {}
                @Override public void onRideState(RideState state) {}
            }, new ConfigurationListener() {
                @Override public void onAccess(Scope scope, Access state) { access.add(state); }
                @Override public void onRideWorkout(RideWorkout workout) { workouts.add(workout); }
            }, EnumSet.of(Scope.RIDE_WORKOUT));
            shadowOf(Looper.getMainLooper()).idle();
            if (minor == Wire.RIDE_WORKOUT_MINOR) {
                assertEquals(Wire.RIDE_WORKOUT, host.requestedScopes);
                host.configurationListener.onSnapshot(Wire.RIDE_WORKOUT, "{}");
                String active = new JSONObject().put("name", "Intervals").put("state", "PAUSED")
                        .put("stepCount", 4).put("step", new JSONObject()
                                .put("number", 2).put("durationType", "TIME").put("remaining", 12)
                                .put("target", new JSONObject().put("type", "POWER").put("unit", "W")
                                        .put("minimum", 190).put("maximum", 220))).toString();
                host.configurationListener.onSnapshot(Wire.RIDE_WORKOUT, active);
                host.configurationListener.onAccess(Wire.RIDE_WORKOUT, false);
                host.configurationListener.onSnapshot(Wire.RIDE_WORKOUT, active);
                shadowOf(Looper.getMainLooper()).idle();
                assertEquals(List.of(Access.GRANTED, Access.DENIED), access);
                assertEquals(2, workouts.size());
                assertEquals(null, workouts.get(0));
                RideWorkout workout = workouts.get(1);
                assertEquals(RideWorkout.State.PAUSED, workout.state());
                assertEquals(4, workout.stepCount());
                assertEquals(2, workout.step().number());
                assertEquals(Integer.valueOf(12), workout.step().remaining());
                assertEquals(RideWorkout.Target.Type.POWER, workout.step().target().type());
                assertEquals(Double.valueOf(220), workout.step().target().maximum());
            } else {
                assertEquals(0, host.requestedScopes);
                assertEquals(List.of(Access.UNAVAILABLE), access);
                assertEquals(0, workouts.size());
            }
            system.disconnect();
        }
    }

    @Test
    public void localClockUsesProtocol153AndAcceptsMidnight() throws Exception {
        for (int minor : new int[] {Wire.RIDE_WORKOUT_MINOR, Wire.LOCAL_CLOCK_MINOR}) {
            LegacyHost host = new LegacyHost(minor);
            XcadeySystem system = connectableSystem(host);
            system.connect(new XcadeySystem.Listener() {
                @Override public void onStatus(XcadeySystem.Status status) {}
                @Override public void onRideState(RideState state) {}
            });
            shadowOf(Looper.getMainLooper()).idle();
            List<RideMetricUpdate> updates = new ArrayList<>();
            system.subscribeRideMetric(RideMetrics.Metric.LOCAL_CLOCK_SECONDS, updates::add);
            if (minor == Wire.LOCAL_CLOCK_MINOR) {
                assertEquals("localClockSeconds", host.requestedMetric);
                Bundle frame = new Bundle();
                frame.putBoolean("active", true);
                frame.putDouble("localClockSeconds", 0);
                frame.putLong("sampledAtMillis", 1796572800000L);
                frame.putString("source_localClockSeconds", "device");
                host.metricListener.onAccess(true);
                host.metricListener.onEvent(Wire.RIDE_METRICS, 1, frame);
                shadowOf(Looper.getMainLooper()).idle();
                assertEquals(1, updates.size());
                RideMetricUpdate sample = updates.get(0);
                assertEquals(RideMetricUpdate.State.STREAMING, sample.state());
                assertEquals(Double.valueOf(0), sample.value());
                assertEquals(1796572800000L, sample.sampledAtMillis());
                assertEquals(RideMetrics.Source.DEVICE, sample.source());
                assertEquals("s", sample.metric().unit());
            } else {
                assertEquals(1, updates.size());
                assertEquals(RideMetricUpdate.State.UNAVAILABLE, updates.get(0).state());
                assertEquals(null, host.requestedMetric);
            }
            system.disconnect();
        }
    }

    @Test
    public void solarMetricsRequireProtocol154AndPreserveSignedSeconds() throws Exception {
        RideMetrics.Metric[] metrics = {
                RideMetrics.Metric.SUNRISE_LOCAL_SECONDS, RideMetrics.Metric.SUNSET_LOCAL_SECONDS,
                RideMetrics.Metric.SECONDS_TO_SUNRISE, RideMetrics.Metric.SECONDS_TO_SUNSET
        };
        double[] values = {24720, 63900, -300, 0};
        for (int minor : new int[] {Wire.LOCAL_CLOCK_MINOR, Wire.SOLAR_RIDE_METRICS_MINOR}) {
            for (int index = 0; index < metrics.length; index++) {
                RideMetrics.Metric metric = metrics[index];
                LegacyHost host = new LegacyHost(minor);
                XcadeySystem system = connectableSystem(host);
                system.connect(new XcadeySystem.Listener() {
                    @Override public void onStatus(XcadeySystem.Status status) {}
                    @Override public void onRideState(RideState state) {}
                });
                shadowOf(Looper.getMainLooper()).idle();
                List<RideMetricUpdate> updates = new ArrayList<>();
                system.subscribeRideMetric(metric, updates::add);
                if (minor == Wire.SOLAR_RIDE_METRICS_MINOR) {
                    assertEquals(metric.id(), host.requestedMetric);
                    Bundle frame = new Bundle();
                    frame.putBoolean("active", true);
                    frame.putDouble(metric.id(), values[index]);
                    frame.putString("source_" + metric.id(), "estimated");
                    host.metricListener.onAccess(true);
                    host.metricListener.onEvent(Wire.RIDE_METRICS, 1, frame);
                    shadowOf(Looper.getMainLooper()).idle();
                    assertEquals(1, updates.size());
                    assertEquals(RideMetricUpdate.State.STREAMING, updates.get(0).state());
                    assertEquals(Double.valueOf(values[index]), updates.get(0).value());
                    assertEquals(RideMetrics.Source.ESTIMATED, updates.get(0).source());
                    assertEquals("s", metric.unit());
                } else {
                    assertEquals(1, updates.size());
                    assertEquals(RideMetricUpdate.State.UNAVAILABLE, updates.get(0).state());
                    assertEquals(null, host.requestedMetric);
                }
                system.disconnect();
            }
        }
    }

    @Test
    public void heartRateReserveMetricsRequireProtocol158AndDistinguishMissingFromZero() throws Exception {
        RideMetrics.Metric[] metrics = {
                RideMetrics.Metric.HEART_RATE_RESERVE_PERCENT,
                RideMetrics.Metric.AVERAGE_HEART_RATE_RESERVE_PERCENT,
                RideMetrics.Metric.LAP_HEART_RATE_RESERVE_PERCENT
        };
        for (RideMetrics.Metric metric : metrics) {
            for (int minor : new int[] {57, Wire.HEART_RATE_RESERVE_METRICS_MINOR}) {
                LegacyHost host = new LegacyHost(minor);
                XcadeySystem system = connectableSystem(host);
                system.connect(new XcadeySystem.Listener() {
                    @Override public void onStatus(XcadeySystem.Status status) {}
                    @Override public void onRideState(RideState state) {}
                });
                shadowOf(Looper.getMainLooper()).idle();
                List<RideMetricUpdate> updates = new ArrayList<>();
                system.subscribeRideMetric(metric, updates::add);
                if (minor < Wire.HEART_RATE_RESERVE_METRICS_MINOR) {
                    assertEquals(RideMetricUpdate.State.UNAVAILABLE, updates.get(0).state());
                } else {
                    assertEquals(metric.id(), host.requestedMetric);
                    Bundle frame = new Bundle();
                    frame.putBoolean("active", true);
                    host.metricListener.onAccess(true);
                    host.metricListener.onEvent(Wire.RIDE_METRICS, 1, frame);
                    shadowOf(Looper.getMainLooper()).idle();
                    assertEquals(RideMetricUpdate.State.SEARCHING, updates.get(0).state());
                    assertEquals(null, updates.get(0).value());
                    frame.putDouble(metric.id(), 0);
                    host.metricListener.onEvent(Wire.RIDE_METRICS, 2, frame);
                    shadowOf(Looper.getMainLooper()).idle();
                    assertEquals(Double.valueOf(0), updates.get(1).value());
                    assertEquals("%", updates.get(1).metric().unit());
                }
                system.disconnect();
            }
        }
    }

    private static XcadeySystem connectableSystem(LegacyHost host) {
        Application application = RuntimeEnvironment.getApplication();
        Context context = new ContextWrapper(application) {
            @Override public Context getApplicationContext() { return this; }
            @Override public boolean bindService(Intent intent, ServiceConnection connection, int flags) {
                connection.onServiceConnected(intent.getComponent(), host);
                return true;
            }
            @Override public void unbindService(ServiceConnection connection) {}
        };
        return new XcadeySystem(context, new ComponentName("test.host", "Service"));
    }

    private static final class LegacyHost extends IXcadeyHost.Stub {
        final int minor;
        final List<Integer> operations = new ArrayList<>();
        final List<Bundle> payloads = new ArrayList<>();
        int requestedScopes;
        IConfigurationListener configurationListener;
        String requestedMetric;
        ILiveRideListener metricListener;
        final List<Long> metricAcknowledgements = new ArrayList<>();
        int metricUnsubscriptions;

        LegacyHost() { this(Wire.FIT_MINOR); }
        LegacyHost(int minor) { this.minor = minor; }

        @Override public void subscribeRideState(String name, int major, int minor, IRideStateListener callback)
                throws RemoteException {
            callback.onStatus(Wire.READY, Wire.PROTOCOL_MAJOR, this.minor);
            callback.onRideState(Wire.IDLE);
        }

        @Override public void subscribeConfiguration(String name, int scopes, IConfigurationListener callback)
                throws RemoteException {
            requestedScopes = scopes;
            configurationListener = callback;
            for (Scope scope : Scope.values()) {
                if ((scopes & scope.wireValue()) != 0) callback.onAccess(scope.wireValue(), true);
            }
        }

        @Override public void unsubscribeRideState(IRideStateListener listener) {}
        @Override public void subscribeLiveRide(String name, int events, ILiveRideListener listener) {}
        @Override public void acknowledgeRideMetrics(long sequence, ILiveRideListener listener) {
            if (listener == metricListener) metricAcknowledgements.add(sequence);
        }
        @Override public void unsubscribeLiveRide(ILiveRideListener listener) {
            if (listener == metricListener) metricUnsubscriptions++;
        }
        @Override public void subscribeRideMetric(String name, String metricId, ILiveRideListener listener) {
            requestedMetric = metricId;
            metricListener = listener;
        }
        @Override public void unsubscribeConfiguration(IConfigurationListener listener) {}
        @Override public void performOperation(String name, int action, Bundle payload, IOperationResult result)
                throws RemoteException {
            operations.add(action);
            payloads.add(payload);
            result.onComplete(OperationResult.Status.OK.wireValue(), Bundle.EMPTY);
        }
        @Override public void cancelOperation(IOperationResult result) {}
        @Override public void changeRadio(String name, IRideStateListener session, int radio, String id,
                boolean acquire, IOperationResult result) {}
        @Override public void subscribeFieldStream(String name, IRideStateListener session, String fieldKey,
                IFieldStreamListener listener) { throw new AssertionError("Host cannot subscribe to field streams"); }
        @Override public void unsubscribeFieldStream(IFieldStreamListener listener) {}
        @Override public void acknowledgeFieldStream(long sequence, IFieldStreamListener listener) {}
        @Override public void subscribeFieldValues(String name, IRideStateListener session, String streamKey,
                IFieldValuesListener listener) { throw new AssertionError("Host cannot subscribe to named values"); }
        @Override public void unsubscribeFieldValues(IFieldValuesListener listener) {}
        @Override public void acknowledgeFieldValues(long sequence, IFieldValuesListener listener) {}
    }
}
