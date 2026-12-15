# XCADEY Ride Extension

This standalone project provides a ride timer field, displays the host and
ride state, and lets the rider add a FIT marker during a ride. It uses Java and
declares Android 8.1 (API 27) as the minimum. The SDK APIs also work from Kotlin.
This template builds against `com.xcadey:xcadey-sdk:0.1.0-rc.2`.

1. Install JDK 17 and Android SDK Platform 36. Set `ANDROID_HOME` or use Android
   Studio to select your local Android SDK.
2. From the unpacked `template` directory, run `./gradlew assembleDebug` or
   `gradlew.bat assembleDebug` on Windows. The SDK dependency comes from the
   `maven` directory beside the template. The first build may need to download
   Gradle and Android Gradle Plugin dependencies.
3. Install `build/outputs/apk/debug/xcadey-extension-debug.apk` on an Alpha800
   running an SDK-enabled host. In **Extensions → Ride extensions**, enable
   **XCADEY Ride Extension**. In the activity mode's data pages, open a
   slot on a built-in layout and choose **Extension fields → Starter ride seconds**.
4. To try the marker, separately grant **Allow writing FIT developer data**.
   During a ride, open the extension and tap **Add FIT marker**. Save and
   export the ride from History on Alpha800. Examine `ride_note` on the user
   marker Event. The FIT operation requires host protocol 1.10.

Before distributing your own extension, choose a unique `applicationId` and
namespace, rename your source package, and keep the XML extension ID and
`RideExtension.extensionId()` identical. Choose stable field IDs and FIT
definitions. Use your own Android signing key for release updates.

To build this directory from the SDK source checkout, publish the SDK to a
file-based Maven repository first and point the template at that repository.

```sh
./gradlew :sdk:publishReleasePublicationToDeveloperBundleRepository
./gradlew -p template assembleDebug -PxcadeySdkRepository="$PWD/sdk/build/developer-maven"
```

See the [integration and release guide](../doc/扩展开发与分发.md) for Kotlin
examples, FIT field limits and signing instructions.

## Try permission settings

The template declares only `FIT` in `res/xml/extension_info.xml`. On a host
with protocol 1.60, launch the template before enabling the extension and tap
**Open ride extension settings**. Enable the extension and grant FIT access
using the switch or **Allow all**. Return to the template to see the updated
permission state. During a recording, **Add FIT marker** becomes available.
On an older host, open **Extensions → Ride extensions** manually and grant
FIT access there.
