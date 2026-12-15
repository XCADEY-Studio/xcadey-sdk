# Offline map overlays and GPX import

[简体中文](文件接口示例.md)

Install `sample-alpha800-debug.apk` from the developer bundle or build it from the SDK checkout.

```sh
./gradlew :sample:assembleAlpha800Debug
```

Use an Alpha800 host with protocol **1.59** and support for the two file features. In **Extensions → Ride extensions → SDK ride state sample**, enable the extension and grant the permissions for the examples you want:

- **Allow installing offline map overlays** for installing, replacing, listing and removing overlay files.
- **Allow asking to save GPX courses** for offering a GPX file to the rider.

On the device, open **APP → XCADEY SDK Sample**. Wait for `Connection: READY` or tap **Connect**. The file buttons are below the connection controls, and their results appear in the sample page and in `adb logcat -s XcadeySdkSample`. Use the Alpha800 variant for these examples.

## Install, replace, list and remove a map overlay

Install the Guangdong basemap on Alpha800. In the map browser or a course preview, zoom to level 13 or higher around Shenzhen Nanshan (22.56227, 113.93650) or Guangzhou Yuexiu (23.13050, 113.26240). The [sample files](../sample/src/alpha800/assets/offline-overlay) contain one small, synthetic Mapsforge map and two transparent themes. The markings are for visual verification.

Wait for each result before starting the next step.

| Sample button | API and expected result |
| --- | --- |
| **Install overlay A** | `setMapOverlayFile` installs the map with the cyan theme. On `OK`, return to the map to see the solid cyan lines. |
| **Replace with B** | `setMapOverlayFile` reuses the ID `guangdong-ab-demo` with the magenta theme. On `OK`, the same markings appear as magenta dashes. |
| **Overlay list** | `listMapOverlayFiles` lists this extension's installed overlays. After replacing A with B, the sample shows one row for `guangdong-ab-demo` labelled `Guangdong demo B`. |
| **Remove overlay**, then **Overlay list** | `removeMapOverlayFile` removes the sample ID. The map markings disappear and the ID is absent from the next list. |

Installed overlays persist offline above the basemap, with route and track lines drawn above them. The host removes the overlay when the rider revokes its grant or uninstalls the extension. Use regular files opened as read-only `ParcelFileDescriptor`s. The host copies the map (Mapsforge v3–5, up to 256 MiB) and transparent theme (up to 1 MiB). Keep both descriptors open until the SDK call returns, then close them. Prepare large files off the UI thread.

## Offer a GPX route to the rider

1. End any active ride. In the sample, tap **Course check**. It creates the synthetic track **SDK course QA** near Guangzhou Yuexiu and calls `importCourse(null, file, callback)`. Passing `null` uses the GPX name.
2. In the host's confirmation dialog, check the route name, distance and climb, then tap **Cancel**. The sample reports `importCourse=CANCELLED` and Favorites keeps the same entries.
3. Repeat and tap **Save**. The sample reports `importCourse=OK`. Open **Routes → Favorites → Courses**, then open **SDK course QA** to preview the track. Saving the identical sample again keeps one entry.

Use a regular, read-only GPX file up to 5 MiB. A request during an active ride returns `INVALID_STATE`. Older hosts or hosts without the feature return `UNAVAILABLE`. Check the corresponding rider grant on `DENIED` and the file and format limits on `INVALID_REQUEST` or `TOO_LARGE`.

[Runnable Java example](../sample/src/main/java/com/xcadey/sdk/sample/SampleActivity.java) · [SDK API overview](../README.md)
