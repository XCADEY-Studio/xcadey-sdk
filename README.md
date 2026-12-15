# XCADEY SDK for Alpha800

Release candidate **0.1.0-rc.3** for host protocol **1.60** includes the SDK library,
buildable Android examples, and an extension template.

| 开发者资料 | 内容 |
| --- | --- |
| 发布说明 / Release notes | [简体中文](RELEASE_NOTES.zh-CN.md) · [English](RELEASE_NOTES.md) |
| 验收清单 / Acceptance checklist | [简体中文](RELEASE_CHECKLIST.zh-CN.md) · [English](RELEASE_CHECKLIST.md) |
| [SDK 能力说明](doc/SDK能力说明.md) | 接口、授权、运行条件、缺测语义和协议兼容性 |
| [SDK 使用说明](doc/扩展开发与分发.md) | 安装、接入、生命周期、签名和分发 |
| [SDK 例程](doc/SDK例程.md) | APK 与源码、操作步骤、预期结果和故障排查 |
| 文件接口示例 / File API examples | [离线图层和 GPX 导入](doc/文件接口示例.md) · [Offline overlays and GPX import](doc/file-api-examples.md) |
| [Alpha800 真机验证记录](doc/Alpha800真机验证记录.md) | 七个例程的实测结果、修正和验证范围 |
| [Contributing / 参与贡献](CONTRIBUTING.md) | 分享扩展想法、报告问题、构建测试和提交 PR |

This Android SDK lets an independently signed extension APK read ride state and
add numeric or graphical fields to an Alpha800 ride page. Protocol 1.13 adds
launcher wallpaper control and audio alert settings events. Protocol 1.14 adds
logical speed, cadence and power devices. Protocol 1.15 adds selected course and
destination snapshots, 1.16 adds rider shortcuts, 1.17 adds tappable map POIs,
1.18 adds ride interface actions, 1.19 adds field display options, 1.20 adds
custom map icons and polyline widths, 1.21 adds the standard FIT Session RPE
field, 1.22 adds cross-extension subscriptions to shared numeric fields, and
1.23 adds logical grid spans and in-ride graphic display updates. Protocol 1.24
adds in-ride formatting and status messages for numeric fields. Protocol 1.25
adds authorized asynchronous streams of named values between extensions.
Protocol 1.26 adds notification styles and buttons that open declared pages.
Protocol 1.27 adds route POI categories and cumulative distances for repeated passes.
Protocol 1.28 adds Back and Confirm within the foreground ride panels.
Protocol 1.29 lets one extension sensor publish multiple measurement roles over a shared connection.
Protocol 1.30 adds the standard FIT Session workout feel rating.
Protocol 1.31 adds the layout and field spans of the visible ride page and configured profile pages.
Protocol 1.32 adds icons and colors for in-ride reminders.
Protocol 1.33 adds the standard FIT Record absolute pressure field.
Protocol 1.34 adds standard Record mappings for FIT developer fields.
Protocol 1.35 adds typed FIT alert markers with thresholds and developer values.
Protocol 1.36 adds elevation, temperature, grade, and weight display formats.
Protocol 1.37 adds stable activity mode IDs and default routing metadata.
The public API works from Java or Kotlin. Android 8.1
(API 27) is the minimum supported version.

| Module | Purpose |
| --- | --- |
| `sdk` | Developer AAR, service base class, client and versioned Binder interfaces |
| `host` | Alpha800's Binder service, per-extension grants and native management screen |
| `sample` | Sample extension with separate Alpha800 and development variants |
| `dashboard-sample` | Standalone Alpha800 sample that declares two layouts for editable host data fields |
| `development-host` | Standalone APK for exercising authorization and simulated ride state |
| `template` | Standalone starter extension for developers |

To try the release candidate locally, unpack the distribution ZIP and
build the bundled [template](template/README.md). It resolves
`com.xcadey:xcadey-sdk:0.1.0-rc.3` from the bundled Maven repository. The
[integration and release guide](doc/扩展开发与分发.md) covers setup, FIT and signing.

## Acknowledgments

Thanks to [matiasozdy](https://github.com/matiasozdy) for contributing offline
map overlays and GPX course import in [PR #1](https://github.com/XCADEY-Studio/xcadey-sdk/pull/1)
and informing the permission declaration design in `extension_info.xml`.

## Build

Use JDK 17 or newer and Android SDK Platform 36.

In the developer ZIP, run the commands in the [sample guide](doc/SDK例程.md#构建和选择-apk).
From an SDK source checkout, build the library and development host with:

```sh
./gradlew :sdk:assembleRelease :host:assembleRelease :sample:assembleDebug :dashboard-sample:assembleDebug :development-host:assembleDebug
```

The developer library is `sdk/build/outputs/aar/sdk-release.aar`. The
`publishReleasePublicationToMavenLocal` task publishes
`com.xcadey:xcadey-sdk:0.1.0-rc.3` locally for development.

## Run the sample

The developer ZIP includes ready-to-install APKs in `samples/`. See the
[sample guide](doc/SDK例程.md) for the APK paths, grants, and expected results.

Install `development-host-debug.apk` and `sample-development-debug.apk` on
Android 8.1 or newer. In **XCADEY SDK Test Host**, open **Manage extensions** and
allow access for the sample. Open **XCADEY SDK Sample** and tap **Connect**. The
sample receives the current ride state, then state changes from the test host.
The companion APKs have separate package names and can coexist with the bike
computer app.

On Alpha800, install `sample-alpha800-debug.apk` on a host built with SDK
support. The sample targets `com.xcadey.bike_computer`
and ships as a separate APK. In **Extensions → Ride extensions**, enable
**SDK ride state sample** and grant the permissions needed for the demo. You
can add its fields to a ride page or add its actions to the ride shortcuts menu.
The **Ride extensions** entry appears when the device has at least one
compatible extension installed. Each extension is listed under its own name.

To try a custom ride page, build the standalone [dashboard sample](dashboard-sample/README.md).

## Integrate an extension

Declare one exported extension service per APK, protected by
`com.xcadey.bike_computer.permission.BIND_XCADEY_EXTENSION`. Register the
`com.xcadey.sdk.action.EXTENSION` action and the
`com.xcadey.sdk.EXTENSION_INFO` XML resource. The XML root is
`<xcadey-extension id="your-extension-id" />`. Implement
`XcadeyExtension.extensionId()` with that same ID. The APK uses its own signing key.

For example, a Kotlin activity can subscribe on the Android main thread.

```kotlin
val system = XcadeySystem(this)
system.connect(object : XcadeySystem.Listener {
    override fun onStatus(status: XcadeySystem.Status) {
        // Display authorization and connection status.
    }

    override fun onRideState(state: RideState) {
        // Renders IDLE, RECORDING, PAUSED_MANUALLY, or PAUSED_AUTOMATICALLY.
    }
})
```

Call `system.disconnect()` with the activity or service that owns the listener.
Authorization is managed by the rider. An extension in the foreground can ask
the rider to enable it when it receives `NOT_ENABLED`, then reconnect.

Use the three-argument `connect` overload to request `LiveRideListener.Event`
types such as `METRICS`, `LAP`, and `PAGE`. The rider controls live data with
a separate switch in the extension manager. `onAccess(false)` reports denied
access or an older host while the ordinary ride-state connection can still
work. Metric snapshots have a UTC epoch timestamp, canonical units, and source
identifiers. Null represents a missing or stale sample. The host keeps at most
one metric update in flight per listener and sends the newest pending snapshot
after it is acknowledged. Lap events include the manual, distance, or time
trigger. Joining a ride starts with the current snapshots and future laps.

## Declare and check permissions

Host protocol **1.60** lets an extension specify which switches appear in its
Ride extensions settings. Add a single `permissions` element to
`extension_info.xml` and declare each switch the extension uses.

```xml
<xcadey-extension id="weather-alerts">
    <permissions>
        <permission id="REMINDERS" />
        <permission id="NETWORK" />
    </permissions>
</xcadey-extension>
```

The rider enables the extension and then grants switches individually or taps
**Allow all**. The host only shows switches that apply to the extension and
are supported by the device. Use `<permissions />` when the extension needs
only basic ride state, ordinary ride fields, or layouts. Leave the element out
for the legacy settings behavior. On adoption, existing grants that match the
declaration are kept. Newly requested switches start off, and a removed switch
requires rider consent if the extension later requests it again. Older hosts
use their existing settings behavior.

Call `getPermissionStates` on the main thread. The callback works before the
rider enables the extension and returns the enabled flag and a read-only map
of all permission IDs known to the host. `GRANTED` and `DENIED` describe the
effective grant. `NOT_DECLARED` means the extension has a declaration that
omits the switch. `UNSUPPORTED` means the switch is unavailable for this host
or extension. Check the snapshot status first. An older host returns
`UNSUPPORTED` for the query, and a missing or unreachable host returns
`UNAVAILABLE`. Operation callbacks still determine whether any particular
request can run.

```kotlin
val system = XcadeySystem(this)
system.getPermissionStates { snapshot ->
    if (snapshot.status() == ExtensionPermissionStates.Status.OK) {
        renderFitPermission(snapshot.isExtensionEnabled(), snapshot.state("FIT"))
    }
}

try {
    startActivity(system.createPermissionSettingsIntent())
} catch (_: ActivityNotFoundException) {
    showManualSettingsPath() // Extensions → Ride extensions
}
```

Launch the settings Intent in response to a rider action from a foreground
Activity. It opens the calling extension's details even while disabled.
See the [permission ID reference](doc/扩展开发与分发.md#声明和查询权限) and
the [FIT marker template](template/src/main/java/com/xcadey/template/ExtensionActivity.java).

## Provide a ride data field

Add a `data-field` element to the extension XML. Use a stable ID, a display
label, and the metric IDs that the field needs. A numeric field can declare a
unit, zero to three decimal places, and a numeric preview.

Protocol 1.19 also accepts a `description`, a drawable resource as `icon`,
`textSizeSp` (12–60), `alignment` (`left`, `center`, or `right`), `showHeader`,
and `showBorder`. For graphical fields, use `FieldViewConfig.hasDisplayOptions()`
to check for these settings, then use the supplied size and alignment in your
`RemoteViews`. The host draws the optional header and border.

```xml
<xcadey-extension id="sample">
    <data-field id="ride-seconds" label="Ride seconds" unit="s"
        inputs="elapsedSeconds" preview="42" />
    <data-field id="timer-card" label="Timer card" graphical="true"
        inputs="elapsedSeconds" />
</xcadey-extension>
```

Override `XcadeyExtension.evaluateField(fieldId, metrics)` to return
`FieldValue.number(...)` or `FieldValue.graphic(remoteViews)`. Return null when an
input is unavailable. The stable XML input identifiers and canonical units are
available through `RideMetrics.Metric.id()` and `unit()`. Protocol 1.12 adds
moving, total and paused time, lap metrics, climbing, device battery, power,
heart-rate and cadence statistics, pedal dynamics, shifting, trainer and e-bike
values. The host samples the selected fields on the visible ride page
about once per second. It sends only the metrics declared by that field.
Graphical fields use `RemoteViews` from the extension APK. Keep each result
within the 64 KiB IPC limit and return promptly from the Binder callback.
Override the version of `evaluateField` with `FieldViewConfig` to adapt to
the pixel dimensions of each displayed slot. `isPreview()` marks editor
requests, which receive an empty metric snapshot. Preview implementations
should use representative values. Extensions built with the earlier field API
keep their live fields through the original callback.

After granting access to an extension on Alpha800, choose its fields under
**Activity modes → Data pages → Extension fields**. The host stores the field ID
in the riding profile. A missing extension appears as an unavailable field
with its saved label.

### Logical dimensions and in-ride graphic display

Protocol 1.23 gives graphical fields `gridColumns()` and `gridRows()` in
`FieldViewConfig`. A slot that spans the full page width and one quarter of its
logical height reports 60 columns and 15 rows. The editor and ride view report
the slot's logical span and their own actual pixel dimensions. An older host
or a slot without grid information returns zero for the logical dimensions.

When `supportsGraphicDisplayUpdates()` is true, the field can include a
`GraphicFieldConfig` in its `FieldValue.graphic` result. The rider can see the
change on the active data page while riding. A null property preserves its
previous value in the same slot. The next callback exposes the applied header
and format. Changing pages, replacing the field, ending the ride or disabling
the extension clears the runtime settings for the affected slot.

```java
return FieldValue.graphic(transparentViews, elapsedSeconds,
        new GraphicFieldConfig(false, GraphicFieldConfig.Format.DURATION));
```

The host renders the optional number behind the `RemoteViews`. Keep that part
of the graphic transparent to expose the number. Formats include decimal,
duration (seconds), speed (m/s), distance (meters), power (watts), heart rate
(bpm), cadence (rpm) and percent (0–100 scale). Speed and distance follow the
rider's unit settings. `Format.NONE` removes the numeric layer. Omit the number
when its input is unavailable. [Upstream ViewConfig](https://hammerheadnav.github.io/karoo-ext/karoo-ext/io.hammerhead.karooext.models/-view-config/index.html) · [Upstream UpdateGraphicConfig](https://hammerheadnav.github.io/karoo-ext/karoo-ext/io.hammerhead.karooext.models/-update-graphic-config/index.html)

### In-ride numeric formatting and status messages

On protocol 1.24, `supportsNumericDisplayUpdates()` indicates that a numeric
ride slot accepts a `NumericFieldConfig` with its sample. Formats are shared
with graphic fields. Use the corresponding canonical input unit. For example,
`Format.SPEED` expects m/s and uses the rider's km/h or mph setting.

```java
if (speedMetersPerSecond == null) {
    return FieldValue.number(null, new NumericFieldConfig(
            GraphicFieldConfig.Format.SPEED, "Waiting for speed", null));
}
return FieldValue.number(speedMetersPerSecond, new NumericFieldConfig(
        GraphicFieldConfig.Format.SPEED, "", null));
```

A null format or message preserves that setting. `Format.NONE` restores XML
formatting. An empty message clears the custom status. A nonempty single-line
message may contain up to 64 characters and can use an optional opaque ARGB
color. It replaces the displayed number until cleared. `format()` and
`numericStatusMessage()` report the active override for the slot. Leaving the
page, changing the field or ending the ride clears the slot's overrides.
Older hosts continue displaying numeric samples with the XML settings, as do
extensions that only return `FieldValue.number(value)`. Shared field streams
carry the source's scalar sample and use their own access and availability
states. [Upstream UpdateNumericConfig](https://hammerheadnav.github.io/karoo-ext/karoo-ext/io.hammerhead.karooext.models/-update-numeric-config/index.html) · [Upstream ShowCustomStreamState](https://hammerheadnav.github.io/karoo-ext/karoo-ext/io.hammerhead.karooext.models/-show-custom-stream-state/index.html)

## Subscribe to another extension's field

With protocol 1.22, a producer can mark a numeric `data-field` with
`shareable="true"`. Its `evaluateField` implementation should produce the same
value for the same inputs regardless of where the rider displays the field.
The host evaluates the field during an active ride even when it is absent from
all data pages. It sends the numeric result in the producer's declared unit.

In **Ride extensions**, the rider enables both extensions and grants **Allow
sharing opt-in fields with extensions** to the producer and **Allow reading
shared extension fields** to the consumer. After connecting and receiving `READY`,
subscribe on the main thread using the producer's stable field address.

```kotlin
val subscription = system.subscribeFieldStream("com.example.source/sample/ride-seconds") { update ->
    renderSharedValue(update.value(), update.state())
}
```

`STREAMING` includes the value and its UTC sample timestamp. Clear the
displayed value for `IDLE`, `SEARCHING`, `NO_VALUE`, `SOURCE_UNAVAILABLE`, or
`DENIED`. A disabled producer or revoked sharing permission reports
`SOURCE_UNAVAILABLE`. A revoked consumer read permission reports `DENIED`.
The subscription can resume when eligibility returns. `BUSY` indicates the
subscription limit, currently four per consumer and twelve across the host.
`UNAVAILABLE` includes older protocol versions. The host skips samples while
a consumer is still handling the previous value. Cancel on the main thread
when finished, and subscribe again after a disconnected host reaches `READY`.

## Publish and subscribe to a named field stream

With protocol 1.25, a producer can declare up to eight `field-stream` entries.
Each stream has a stable ID, distinct from its display field IDs, and one to
eight values. Use names matching `[a-z][a-z0-9_-]{0,63}` and short unit symbols
such as `s`, `W`, `m/s` or `1` for a dimensionless number. Units describe the
transmitted values. Subscribers receive the same numbers and units.

```xml
<field-stream id="paired-sample">
    <value name="sample-seconds" unit="s" />
    <value name="sample-power" unit="W" />
</field-stream>
```

Override `XcadeyExtension.startFieldValues(streamId, emitter)` to start the
producer. Return a cleanup runnable that stops its timer, callback or other
resource on the main thread. `emitter.publish(values)` sends all declared
finite values together. `emitter.unavailable()` reports missing data. A frame
with extra, missing or non-finite values is discarded as a unit. Allow at least
200 ms between producer updates.

In **Ride extensions**, enable both APKs. Grant **Allow sharing multi-value
field streams** to the publisher and **Allow reading shared multi-value field
streams** to the consumer. These grants are separate from the scalar stream
permissions. Changes to a publisher's stream names, member names or units
require a new publishing grant.

```kotlin
val subscription = system.subscribeFieldValues("com.example.source/sample/paired-sample") { update ->
    if (update.state() == FieldStreamUpdate.State.STREAMING) {
        showFrame(update.values(), update.units(), update.sampledAtMillis())
    } else {
        clearFrame(update.state())
    }
}
```

Call after `READY` and cancel on the main thread. The host starts one producer
per stream while a ride is active and at least one authorized subscriber is
present. Both subscribers can receive the same host timestamp and complete
frame. The host skips frames for a listener still processing the previous one.
It releases the producer when the last eligible subscription ends, the source
is disabled, its publishing grant is withdrawn, the last reader loses access,
or the ride ends. Publish loss reports `SOURCE_UNAVAILABLE` and a withdrawn
read grant reports `DENIED`. The host can resume the same subscription after
eligibility returns. Hosts below 1.25 report `UNAVAILABLE` for this API.
 [Upstream DataPoint](https://hammerheadnav.github.io/karoo-ext/karoo-ext/io.hammerhead.karooext.models/-data-point/index.html) · [Upstream DataTypeImpl](https://hammerheadnav.github.io/karoo-ext/karoo-ext/io.hammerhead.karooext.extension/-data-type-impl/index.html)

## Observe rider, bikes and saved sensors

Protocol 1.3 provides read-only configuration subscriptions while the device is
idle or recording. Request the scopes you use through
`XcadeySystem.connectConfiguration(listener, configurationListener, scopes)`.
Apps that also use live ride events can request both listeners through
the five-argument `connect` overload.

The rider grants profile, bikes and saved sensors separately in **Ride
extensions**. The listener receives access status on the main thread, followed
by the latest granted snapshot and later changes. Clear previously displayed
snapshots when access is revoked or the host disconnects. Older hosts report
`UNAVAILABLE` for configuration and still support their existing ride API.

`RiderProfile` exposes weight in kilograms, preferred units, configured heart
rates, FTP, and zone bounds in bpm or watts. `BikeConfiguration` exposes the
bike ID, name, wheel circumference, crank length, and which bike is active.
Starting in protocol 1.4, the per-bike odometer reports meters from saved or
recovered rides. Each ride keeps the bike selected at its start. Deleting an
activity removes its distance from the total. Rides recorded before bike
assignment became available remain unassigned.
`SavedSensor` exposes the saved name, transport, device type, supported role
IDs and auto-connect preference. It uses the paired-device repository and
includes sensors that are offline. Protocol 1.4 adds the last recorded device
and component metadata, plus gear counts and known tooth sizes for a shifting
device. `gearInfo().ratio(frontGear, rearGear)` uses one-based gear indices.
The ratio is available once both tooth counts are known. The SDK receives
metadata through the normal sensor link, and does not expose peripheral MAC
addresses or make the extension open a new radio connection.

## Control a ride, show reminders, and make an HTTP request

Protocol 1.5 supports `perform(RideAction, callback)` for marking a lap,
pausing, resuming a manually paused ride, and changing the display state from
an active ride. The host validates the current ride state and screen context.
Each completion reports an `OperationResult.Status` on the main thread.

`showRideAlert`, `playBeepPattern`, `postNotification` and
`clearNotification` use the extension's independent reminder permission.
Notification IDs are scoped to the extension. Timed ride alerts close after
1–15 seconds, and native navigation, battery and exercise alerts take
priority. Beep patterns may contain up to three seconds of audio.

### Style an in-ride reminder

Call `showRideAlert(ExtensionRideAlert, callback)` with the existing reminders
grant. The optional icon is a PNG alpha mask up to 128 by 128 pixels and 64 KiB.
Text and background colors are optional opaque ARGB values. The host uses a
contrasting foreground if the supplied foreground and background have less than
4.5:1 contrast. The foreground also tints the icon and close button. Reusing the
same ID replaces the reminder and restarts its 1–15-second timer. Revoking the
grant removes the active reminder. Earlier hosts return `UNAVAILABLE` for the
styled overload and continue to support the basic overload.

With protocol 1.43, use `ExtensionRideAlert.untilDismissed(id, title, detail,
iconPng, textColor, backgroundColor)` to show a reminder without a timer.
`clearRideAlert(id, callback)` clears a visible reminder owned by the calling
extension when the ID matches. It is safe to call again after the rider has
closed the card. The host shows one extension reminder at a time and clears it
when the ride ends or the rider revokes the reminder grant. Both new operations
return `UNAVAILABLE` on earlier hosts. Timed reminders remain available.

### Style a notification and add a page button

With protocol 1.26, call the `postNotification(ExtensionNotification, callback)`
overload. Choose `EVENT`, `ERROR`, `UPDATE`, `EDUCATION`, or `SETUP` for the
host's notification appearance. Alpha800 shows these cards and buttons in the
Messages page of its status panel. An optional header adds context above the
title. An optional button names an action declared in the extension's XML.

```xml
<notification-action id="notice-detail" activity="com.example.extension.NoticeActivity" />
```

```kotlin
val action = ExtensionNotification.Action("notice-detail", "Open details")
val notice = ExtensionNotification("ride-ready", "Ride ready", "The report is available.",
    "Reports", ExtensionNotification.Style.UPDATE, action)
system.postNotification(notice, ::showResult)
```

Declare the destination as an exported Activity in the publishing APK. Use the
Activity name from the merged Android manifest. You can protect it with the
host's signature-level `BIND_XCADEY_EXTENSION` permission, as the sample does.
The host accepts only a component resolved inside that APK. It rechecks the
rider's reminder grant, the current notification and the destination when the
rider presses the button. Tapping the card body opens the extension's normal
launch Activity when available. The host dismisses the card after opening a
page successfully.

Reusing an ID replaces that extension's card and invalidates the previous
clicks. A different APK can use the same ID independently. Clearing the card
or withdrawing the reminder grant also invalidates its buttons. The original
`postNotification(id, title, detail, callback)` overload continues to work
on older hosts. [Upstream SystemNotification](https://hammerheadnav.github.io/karoo-ext/karoo-ext/io.hammerhead.karooext.models/-system-notification/index.html)

Protocol 1.13 adds the separate `AUDIO_ALERT_SETTINGS` subscription. With the
rider's permission, `onAudioAlertSettings` receives the current sound setting
and Bluetooth audio connection state, followed by changes. `headsetConnected()`
also covers a connection in progress. `playBeepPattern` returns `INVALID_STATE`
while sounds are disabled or a Bluetooth audio session is present.

`applyLauncherBackground(imageBytes, callback)` uses the separate wallpaper
permission. Apply a JPEG or PNG up to 192 KiB and 2048 pixels on either side
while the device is idle. Pass null to clear the calling extension's wallpaper.
Clearing, losing permission, or uninstalling restores the rider's own wallpaper.
The rider can also replace the image through the normal wallpaper settings.

Use `makeHttpRequest(method, url, headers, body, waitForConnection, callback)`
with the network permission. Protocol 1.6 uses active Alpha800 Wi-Fi first.
With Wi-Fi unavailable, it can send the request through a paired Connect
app that advertises relay support. `waitForConnection` allows time for either
transport to become available. Each exchange has a 30-second deadline and
limits uploads and downloads to 100 KiB each. Check `result.httpTransport()`
for `WIFI` or `PHONE` on success. HTTP status and response body are separate
from the SDK transport result. The caller handles redirect responses. Cancel
the returned operation to stop an in-flight request.

## Supply a logical cycling sensor

The first Alpha800 release uses the native Sensors page to pair devices.
Extensions can read the resulting ride metrics or the saved-sensor list with
the corresponding grant. Extension-provided sensor discovery and input are
disabled, including saved selections and permissions from earlier preview hosts.
The following producer API is retained for hosts that enable sensor input with
`xcadey_host_extension_sensors_enabled`.

Override `XcadeyExtension.startScan` to announce each device with a stable
extension-local ID, name and role. Override `connectDevice` to emit connection
state, battery percentage and optional manufacturer and model. Report a
measurement for the declared role with `heartRate` (bpm), `speed` (m/s),
`cadence` (rpm), or `power` (W). From protocol 1.29, a shared device can declare
multiple roles under its stable ID. Both hooks run on the extension main thread
and return a cleanup callback. Discovery and measurement callbacks can be used
from an I/O thread.

On a host with extension sensor input enabled, allow it in **Ride extensions** and choose the
device in **Sensors → Extension sensors**. A fresh physical measurement for
the same role takes priority. Extension speed can supply mileage and current
speed when no wheel or trainer measurement is available. Extension power is
preferred over estimated power. Metrics from an extension use `Source.EXTENSION`.

Protocol 1.8 remembers the selected logical heart-rate sensor. Protocol 1.14
stores and connects one device per role independently. The host retries a
lost connection with a delay up to one minute. Forgetting the sensor or
revoking its grant clears the saved selection. A normal app update preserves
the selection when the extension still matches the authorized installation.

Protocol 1.39 adds `manufacturer(name, model, serialNumber)` and
`battery(status, percent)` to the device connection. A null percentage means the
device only reports the classification. A selected extension device appears in
`onSavedSensors` with connection type `EXTENSION`, subject to the saved-sensor
grant. The host stamps battery observations and reads fresh details on reconnect.

Use `requestRadio(ExtensionRadio.BLUETOOTH, resourceId, callback)` or
`requestRadio(ExtensionRadio.ANT, resourceId, callback)` after connecting to
`XcadeySystem` and obtaining the radio permission. Release the same resource
ID with `releaseRadio`. Resource IDs are scoped to the SDK connection and
radio. The host releases them when the connection ends or access is revoked.
Bluetooth requests temporarily enable the system adapter. ANT requests hold
the existing 52832 transport available and check its firmware response. ANT
release leaves the shared native serial port and sensor channels available.

## Observe navigation and add ride map overlays

Use `ConfigurationListener.Scope.RIDING_LOCATION` for fresh GPS fixes and
`RIDE_NAVIGATION` for route phase, remaining distance, rerouting and visible
map zoom. Riders grant the two scopes independently. Location is nullable when
an active ride has no fresh fix. Use the independent map control grant for
`showMapPage`, `zoomMap`, `setMapSymbol`, `setMapPolyline` and `removeMapOverlay`.
Map controls target an existing map data page in the active ride. Overlay IDs
are local to each extension. Alpha800 clears an extension's overlays when its
map grant is revoked and releases the layers when the ride map is destroyed.

Protocol 1.56 adds `RidingLocation.headingDegrees()` under the existing
riding-location grant. It reports GPS course over ground clockwise from true
north. Alpha800 uses a reliable GPS-reported course or estimates it from recent
displacement. The heading is null on earlier hosts and when movement or fix
freshness is insufficient. A fresh position can still be reported without
a heading.

Protocol 1.57 adds `RidingLocation.gpsSpeedMetersPerSecond()`,
`ellipsoidAltitudeMeters()` and `verticalAccuracyMeters()` under the same
grant. GPS speed describes the fix. `RideMetrics` still provides the ride's
fused speed and calibrated elevation. The GPS altitude is referenced to the
WGS84 ellipsoid. Alpha800 only reports it when the native fix supplies that
reference and a vertical accuracy estimate. A stationary speed of zero and
negative GPS heights are valid. Missing values and older hosts return null.

Protocol 1.41 adds `ConfigurationListener.Scope.MAP_ZOOM`. With its own read
grant, `onMapZoomLevel` delivers the current integer level when the ride map
becomes visible and reports changes while it stays visible. A hidden map emits
no zoom callbacks. Returning delivers the current level again. Navigation
subscriptions continue to include the existing zoom property.

Protocol 1.44 adds `showMapPage(true, callback)`. It opens the configured map
from a data page and toggles between levels 16 and 17 when the map is already
visible and ready. The original overload and `showMapPage(false, callback)`
focus the map without changing its zoom.

Protocol 1.47 adds a `launchPinDrop(point, name, category, callback)` overload.
The map preview displays the supplied category and keeps it when the rider
saves the place. The saved places scope returns the category as
`SavedPoi.category()`. Older places default to `GENERIC`.

Protocol 1.20 adds `setMapIcon(id, point, png, bearingDegrees, callback)`
and a `setMapPolyline` overload with `widthDp`. The icon accepts a PNG up to
96 × 96 pixels and 64 KiB. It is centered at the coordinate and drawn with a
longest edge of 32 dp. Artwork facing up points north at 0° and east at 90°.
The icon turns with the map. Polyline widths range from 1 to 24 dp.

Protocol 1.38 adds `updateMapOverlays(changes, callback)` for adding, updating or
removing dots, icons and POIs together. Use each local ID once per batch. A batch
may include up to 16 changes with 128 KiB of PNG data in total. The host validates
and prepares all changes before updating the map.

From protocol 1.40, a service that declares `mapLayer="true"` can override
`XcadeyExtension.startMap` to publish a layer while the ride map is visible and
in the foreground. Return a cleanup that cancels the layer's work. The map grant
controls the producer. Entering the map again starts a new producer session.
Publish `MapOverlayChange.polyline` in a batch from the producer or from an
activity using `updateMapOverlays`. Producer overlay IDs and individual map
operation IDs are independent within each extension.

Protocol 1.9 adds `launchPinDrop(point, suggestedName, callback)` to the same
map-control grant. The host shows the pin in a bottom sheet on the map. The
rider can edit its name, save it, or prepare navigation from a current GPS fix.
Starting a route from a pin uses the regular ride preparation flow while the
device is idle.

Protocol 1.15 adds `RIDE_ROUTE` and `onRideRoute` under the navigation grant.
It reports the selected saved course or destination, including during ride
preparation. A cleared selection reports null. `RideRoute` includes distance,
segmented geometry, available elevation, and analyzed climbs. Paths generated
from a live fix also require the location grant. `RideNavigation` separately
reports available on-course, turn, and climb progress during recording.
The current `nextTurnType()` accompanies `distanceToNextTurnMeters()`.
Route arrival publishes `phase() == IDLE` and `arrived() == true` while
recording continues. Navigation transitions are sent as they happen, including
rerouting that starts and finishes between GPS samples. Older hosts return
null turn types and false arrival through these accessors.

Protocol 1.55 adds `remainingAscentMeters()`, `estimatedTimeToDestinationSeconds()`,
and `estimatedArrivalLocalSeconds()` to the same navigation subscription. The
last value is in the device's local time, as seconds after midnight. Time
estimates use ride average speed. Estimates are available while matched to the
course, following either the original route or the recalculated guidance.
They clear during a reroute and on arrival. Older hosts return null for these
accessors, as do snapshots with missing elevation or average speed for the
dependent estimates.

Request `ConfigurationListener.Scope.SAVED_POIS` to observe the rider's saved
places on Alpha800 through `onSavedPois`. The separate read grant controls the
initial list and subsequent changes. Saved places are shared across activity
modes on this device and use local storage. The rider can open or remove them
from **Favorites → Markers** on the map.

Protocol 1.17 adds `setMapPoi(poi, callback)` under the map-control grant.
While the ride map is visible, publish a `MapPoi` with a stable local ID, a
coordinate, a color, a title and an optional description. Supply both an
action label and an action ID to show a button in the POI popup. Override
`XcadeyExtension.onMapPoiAction(poiId, actionId)` to handle that button on the
extension main thread. Update by ID or call `removeMapOverlay` to remove the POI.

Protocol 1.27 adds `RideRoute.pois()` for waypoints on the selected saved course.
Their categories come from GPX waypoint `type` or `sym`. The host matches each
waypoint within 30 metres of the full track and reports distances from the
start, even before a GPS fix. Each waypoint has one route-local ID and an
ascending `distancesAlongRouteMeters()` list. The POI list is sorted by first
encounter. Dedicated track segments add no distance across gaps.
Earlier hosts return an empty list. `poisTruncated()` indicates that the host
omitted points or passes to fit the snapshot.

Use the `MapPoi` overload with a `PoiCategory` and optional cumulative distances
to show category and position information in an extension marker's detail popup.
This overload reports `UNAVAILABLE` on earlier hosts when it carries new data.

Protocol 1.59 adds offline map overlay files under a separate offline-overlay grant. Call
`setMapOverlayFile(id, label, mapFile, renderTheme, callback)` with read-only
`ParcelFileDescriptor`s for a Mapsforge map (versions 3 to 5) and its render
theme. Use descriptors for regular files. The host copies both files, so the overlay keeps working offline and
while the extension isn't running, and draws it in its own transparent layer
above the base map. Reusing an ID replaces that overlay. Use
`removeMapOverlayFile(id, callback)` and `listMapOverlayFiles(callback)`, which
reports `OperationResult.mapOverlayFiles()`. The host refuses themes with a
DOCTYPE or symbols outside `jar:` and `assets:` (`INVALID_REQUEST`), maps over
256 MiB, themes over 1 MiB, a ninth installed overlay on the device or
more than 512 MiB of installed overlay data (`TOO_LARGE`). Overlays are
deleted when the rider revokes the grant or removes the extension.

```java
try (ParcelFileDescriptor map = ParcelFileDescriptor.open(mapFile, ParcelFileDescriptor.MODE_READ_ONLY);
     ParcelFileDescriptor theme = ParcelFileDescriptor.open(themeFile, ParcelFileDescriptor.MODE_READ_ONLY)) {
    system.setMapOverlayFile("trails", "Local trails", map, theme, result -> { /* OK, TOO_LARGE ... */ });
}
```

The same protocol adds `importCourse(suggestedName, gpxCourse, callback)` while
no ride is active, with the separate course-import grant. GPX files are limited to 5 MiB.
The host reads the GPX track or route and shows its name,
distance and climb. The result is `OK` when the rider saves it to Courses and
`CANCELLED` when they decline. GPX waypoints keep their `type` and `sym`, so
`RideRoute.pois()` works on imported courses. Earlier hosts report
`UNAVAILABLE` for all four calls.

Walk through install, replace, list, remove and **Course check** with the
[Alpha800 file API examples](doc/file-api-examples.md).

## Offer rider shortcuts

Protocol 1.16 discovers `bonus-action` declarations in extension XML. Use a
stable local `id` and a display `label`. Override `XcadeyExtension.onBonusAction`
to receive the ID on the extension main thread when the rider selects it.

```xml
<bonus-action id="record-fuel" label="Record fuel" />
```

The rider enables the separate shortcut permission and selects actions under
**Ride extensions → Extension shortcuts**. Selected actions are available in
the riding controls. Revoking the permission removes the actions from that list.

## Change the active ride interface

With protocol 1.18 and a separate ride-interface grant, use `perform` with
`RideAction.PREVIOUS_PAGE`, `NEXT_PAGE`, `OPEN_QUICK_SETTINGS`, or
`OPEN_RIDE_SHORTCUTS`. The ride screen must be in the foreground and actively
recording. Page changes require at least two pages. The shortcut menu requires
at least one selected shortcut. Opening it leaves the choice to the rider.

With protocol 1.28, `BACK_IN_RIDE_PANEL` dismisses the visible Quick Settings
overlay or ride shortcuts sheet. `CONFIRM_IN_RIDE_PANEL` follows the Quick
Settings panel's right button to the next page. Both use the existing
ride-interface grant and apply only while the ride is recording in the
foreground. A different dialog or a paused ride returns `INVALID_STATE`.
The shortcut sheet only responds to Back. Shortcut activation still requires
the rider's selection. Protocol 1.27 and earlier return `UNAVAILABLE` for these
two actions.

## Use the rider's display units

Protocol 1.36 adds `ELEVATION` (metres), `TEMPERATURE` (°C), `GRADE` (percentage
points) and `WEIGHT` (kg) to `GraphicFieldConfig.Format`. Use the same formats in
`NumericFieldConfig`. Call `FieldViewConfig.supportsFormat(format)` before
requesting one. Alpha800 renders them using the rider's unit settings and keeps
the original value for the extension. Continue with the field's default display
when a host does not advertise the format.

## Observe the device and active ride profile

Request the `DEVICE_INFO`, `DEVICE_SERIAL` or `ACTIVE_RIDE_PROFILE` scopes in
`connectConfiguration`. Riders control each grant separately. An older host
reports `Access.UNAVAILABLE` for these scopes and continues existing subscriptions.

- `onDeviceInfo` exposes the Android model and product, firmware build, Android
  API level and the host application version.
- `onDeviceSerial` exposes the hardware serial only after its own grant.
  Android may leave the serial unavailable, in which case the callback receives null.
- `onActiveRideProfile` receives the selected mode while idle and the mode in use
  during recording or a pause. Changes publish a new snapshot with configured
  pages and slots, automatic sensor pages, auto lap, alerts, touchscreen,
  automatic pause, Wi-Fi, virtual power and climb settings. Treat the mode index
  as its current list position. Alert speed is in m/s, lap distance is in metres,
  and intervals are in seconds. A null value means the snapshot exceeded the
  host configuration transport limit.

From protocol 1.37, use the mode's `id()` as the local key. Editing the mode
and changing its list position preserve its ID. A copy gets its own ID.
`indoor()` and `defaultActivityType()` expose stable activity metadata.
`routingPreference()` gives the BRouter profile for a new pin destination and
is null in indoor mode. With earlier hosts the new properties are null.

[Android hardware serial API](https://developer.android.com/reference/android/os/Build#getSerial())

## Observe ride page layouts

Subscribe to `LiveRideListener.Event.PAGE` for the visible ride page. With the
live ride grant, `onPage` includes the page's ID, index, page count and, from
protocol 1.31, `page.layoutDetails()`. The layout describes the page template,
whether it includes a map, and its configured slots in display order. Each
slot identifies a built-in or extension field. `gridColumns()` and `gridRows()`
describe its span on a logical 60 by 60 page grid.

`layoutDetails()` is null for older hosts and dedicated training or climb pages.
The callback receives a null page when the ride ends. Clear cached data when
`onAccess(false)` arrives. The separate `ACTIVE_RIDE_PROFILE` grant supplies
the same layout details for configured data and automatic sensor pages, including
when idle. Slot spans from older profile snapshots are null.

## Build the Alpha800 app with the SDK

From the `codex/xcadey-sdk-host` worktree, point the Gradle composite build at
the standalone SDK checkout.

```sh
ORG_GRADLE_PROJECT_xcadeySdkSource=/absolute/path/to/xcadey_sdk flutter build apk --debug
```

Use the normal Alpha800 Android platform signing setup. The SDK-enabled build
adds **Ride extensions** to the existing Extensions page. Without
`xcadeySdkSource`, the app uses its regular build and package configuration.

## Write developer data to FIT

Request the independent **Allow writing FIT developer data** grant in the
extension manager. FIT writes require protocol 1.10 or later. Define a `FitField` with a stable number, type, name and
units, then pass its values to the relevant `XcadeySystem` operation.

| Operation | Message and timing |
| --- | --- |
| `writeFitRecord` | Adds values to the latest native Record during active recording. |
| `writeFitSession` | Sets the latest developer values for the ride's Session, including during pauses. |
| `writeFitEvent` | Appends a user marker with developer values during a ride, including during pauses. |

Protocol 1.21 adds `writeFitWorkoutRpe(7.4, callback)` under the FIT write
grant. It writes standard Session field 193 as unsigned byte `74`. Ratings
range from 0 to 10 in tenths. For each ride, the first successful extension may
update the value. Other extensions receive `CONFLICT`.

Protocol 1.30 adds `writeFitWorkoutFeel(75, callback)` under the same FIT grant.
It writes standard Session field 192 as an unsigned byte on the 0–100 scale.
Workout feel and RPE each retain their own writer and value for the ride.

Protocol 1.33 adds `writeFitAbsolutePressure(101325L, callback)` under the
same grant. It writes standard Record field 91 as an unsigned 32-bit integer
in Pa. The first successful extension owns the field for the ride. A write
affects only the most recent native sample while actively recording. Gaps keep
their native Record and export with no pressure value.

Protocol 1.42 adds `writeFitCoreTemperature(37.25, callback)` in degrees Celsius
and `writeFitEnhancedRespirationRate(27.75, callback)` in breaths per minute.
These write standard Record fields 139 and 108 as unsigned 16-bit integers
scaled by 100. Each field has its own writer for the ride and uses the latest
native sample while recording. Missing readings stay empty in the FIT file.

Protocol 1.45 adds `writeFitPedalingMetric(metric, percent, callback)` for left
and right torque effectiveness and pedal smoothness. Each field accepts 0–100
percent and is encoded as a FIT unsigned byte at half-percentage-point
resolution. Each has its own writer for the ride and uses the most recent
native sample while recording. The existing FIT grant applies.

Protocol 1.46 lets an extension declare `fitFile="true"` in its XML and override
`XcadeyExtension.startFit(FitRideWriter)`. The host opens the writer during an
active ride when the extension has FIT permission. Use it on the main thread
to write developer values into Record, Session, and Event messages. The same
writer spans pause and resume. Return a cleanup callback to stop sampling when
the ride ends or the grant is removed. A closed writer reports `CANCELLED`.

Protocol 1.48 adds `writeFitEbikeMetric(metric, value, callback)` for travel
range in kilometres, battery percentage, sensor-specific assist mode, and
assist percentage. Each value uses its standard FIT Record type and has its
own writer for the ride. Writes use the most recent native sample while
recording under the existing FIT grant.

Protocol 1.49 adds `subscribeRideMetric(RideMetrics.Metric, callback)` for a
single built-in metric. Connect first, then subscribe after `READY`. Updates
report `IDLE` outside an activity, `SEARCHING` while waiting for a value,
`STREAMING` when a value arrives, or `DENIED` when the live-data grant is
missing or revoked. Older hosts and exhausted subscriptions report
`UNAVAILABLE`. Values carry the canonical unit, host timestamp, and source.
Cancel the returned operation to stop delivery.

Protocol 1.50 adds `writeFitAveragePedalingMetric(metric, percent, callback)`
for extension-computed left and right torque effectiveness and pedal
smoothness in the FIT Session. Pass 0–100 percent. The host rounds to half a
percentage point and accepts values during recording and pause. Each field
has its own writer for the ride under the existing FIT grant. Earlier hosts
return `UNAVAILABLE`.

Protocol 1.51 adds four FIT developer field types for Record, Session and
Event, available through `XcadeySystem` and `FitRideWriter`. `ENUM` accepts
0–254. `UINT8Z`, `UINT16Z` and `UINT32Z` reserve zero for FIT invalid data
and accept up to the full unsigned maximum. A packet containing any new
type returns `UNAVAILABLE` on older hosts.

Protocol 1.52 adds `ConfigurationListener.Scope.RIDE_WORKOUT` and
`onRideWorkout` for active structured workout progress. With the rider's
permission, extensions receive the course name, step number and count,
remaining seconds or metres, and the current target range. A null
snapshot means there is no structured workout in the current ride.

Protocol 1.53 exposes `RideMetrics.Metric.LOCAL_CLOCK_SECONDS` as the
device-local time of day in seconds since midnight. It shares the ride data
page's clock sample and keeps `sampledAtMillis()` as UTC epoch milliseconds.
Subscribe with `subscribeRideMetric` or declare `localClockSeconds` as a
data field input. Single-metric subscriptions require the live ride grant.

Protocol 1.54 exposes `SUNRISE_LOCAL_SECONDS`, `SUNSET_LOCAL_SECONDS`,
`SECONDS_TO_SUNRISE`, and `SECONDS_TO_SUNSET`. The first two are seconds
since device-local midnight. The other two are signed differences from the
same sample to today's events. A negative value means the event has passed.
The device calculates all four offline from the position available to the
ride, and reports their source as `ESTIMATED`. The live ride grant applies.
Missing solar events are omitted, and single-metric subscriptions return
`UNAVAILABLE` on hosts before 1.54.

Protocol 1.58 adds `HEART_RATE_RESERVE_PERCENT`,
`AVERAGE_HEART_RATE_RESERVE_PERCENT`, and `LAP_HEART_RATE_RESERVE_PERCENT` to
live metrics and single-metric subscriptions. They use the same heart-rate
samples and maximum and resting heart rates as the native data page. When the
sensor disconnects, the current value clears. Ride and lap averages retain
their recorded samples. The new lap uses current heart rate until it has its
own samples. Earlier hosts report `UNAVAILABLE` for these subscriptions.

Protocol 1.34 lets an extension write an equivalent developer measurement, for
example `new FitField(20, "secondary_pressure", FitField.NativeRecordField.ABSOLUTE_PRESSURE)`.
The enum supplies the standard type and unit for heart rate, cadence, power, or
absolute pressure. Pass the value to `writeFitRecord`. The FIT Field Description
contains the standard message and field numbers. The device stores the value in
the extension's own developer field. FIT readers may use the mapping to select
an alternative source. Earlier hosts return `UNAVAILABLE` for a mapped packet.

Protocol 1.35 adds `writeFitEvent(FitAlertEvent.POWER_HIGH_ALERT, 250, values, callback)`.
It records a FIT marker at host time. Available thresholds are power in watts,
time in seconds, distance in metres, and energy in kilocalories. Time accepts
millisecond precision and distance centimetre precision. The rider's FIT grant
also covers these events during a pause. The original `writeFitEvent(values, callback)`
continues to write a user marker. An older host returns `UNAVAILABLE` for a typed alert.

Invoke on the main thread. Check the operation result and keep field numbers
unique across the extension's message types. Alpha800 stores accepted values
with the activity and its periodic checkpoint. History export uses the stored
values even when the extension is offline. See the [FIT developer
guide](doc/扩展开发与分发.md#fit-开发者字段) for the complete contract and an example.

