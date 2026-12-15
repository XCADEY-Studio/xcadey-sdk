# XCADEY SDK 0.1.0-rc.2 Release Notes

**Release candidate · December 15, 2026** · [简体中文](RELEASE_NOTES.zh-CN.md)

| Item | Value |
| --- | --- |
| Maven coordinate | `com.xcadey:xcadey-sdk:0.1.0-rc.2` |
| Host protocol | 1.59 |
| Minimum Android version for extensions | Android 8.1 (API 27) |
| Build environment for bundled projects | JDK 17 or later, Android SDK Platform 36, Gradle Wrapper 8.14, Android Gradle Plugin 8.11.1 |
| Developer bundle | `xcadey-sdk-0.1.0-rc.2.zip` and its companion `.sha256` file |

## What's new in protocol 1.59

- Extensions can install, replace, list and remove persistent Mapsforge overlays. With the offline overlay grant, an installed layer works offline and appears above the basemap and below the navigation route and ride track.
- Extensions can offer a GPX route before a ride. With the course import grant, the rider can review the route and choose whether to save it in Favorites. The callback reports the outcome.
- These APIs require an Alpha800 host with protocol 1.59 and the corresponding grants. Earlier hosts return `UNAVAILABLE`.

## Contents

- This candidate uses the validated `0.1.0-dev.58` runtime baseline. Developers can use Java or Kotlin to create Alpha800 extensions with ride fields and full-page layouts, subscribe to live metrics, profiles, navigation and workouts, perform authorized ride, map, alert and network operations, and write extension data to FIT.
- The ZIP root contains buildable comprehensive and dashboard examples. The standalone starter project under `template/` resolves the candidate SDK from the adjacent `maven/` repository. The Maven publication includes the AAR, POM, Gradle module metadata and source JAR.
- `samples/` includes four debug APKs for the Alpha800 sample, development sample, dashboard and simulated host. Use the development sample with the simulated host to exercise ride state, permissions and graphical field previews. [Example instructions in Chinese](doc/SDK例程.md)

## Integration and compatibility

- To upgrade a preview integration, point the Maven repository at the candidate ZIP's `maven/` directory and select dependency version `0.1.0-rc.2`. New projects can build from `template/`, which uses the candidate version for both the SDK dependency and the starter APK version name.
- Alpha800 requires a host with XCADEY SDK support. Features depend on the minimum host protocol, rider authorization and current ride state. Handle `UNAVAILABLE`, `DENIED` and missing readings. The first Alpha800 release disables extension-provided sensor input. The appropriate grants allow extensions to read values and sensor information from the host. [SDK capabilities in Chinese](doc/SDK能力说明.md)
- Single-metric subscriptions and grouped live ride listeners share four listener slots per extension. The comprehensive example offers separate solar and heart-rate-reserve modes. Its standard mode logs the GPS fix timestamp, average ride speed and route arrival state to help verify heading, ellipsoid altitude and estimated arrival.
- Phone relay requires a paired, connected XCADEY Connect version with relay support and a working network on the phone. Check for the `PHONE` transport in the HTTP result. [Integration and distribution guide in Chinese](doc/扩展开发与分发.md)

## Validation baseline

The `dev.58` baseline was exercised through all seven examples on Alpha800 app 3.2.12 (261208), including FIT export and decoding and a same-signer dashboard update. Follow-up checks used controlled GPS replay on the same Alpha800 for heading, ellipsoid altitude and estimated arrival, and a paired Android phone for HTTP relay. [Alpha800 hardware validation record in Chinese](doc/Alpha800真机验证记录.md)

On Alpha800 app 3.2.12 (261214), we verified offline restart, layer replacement and revocation, and that the navigation line rejoined the original course with the overlay displayed while the ride track retained the detour. GPX coverage included save and cancel, duplicate and malformed files, requests during a ride, and receiving and previewing a route sent by XCADEY Connect. Use the acceptance checklist for the candidate build and package checks. [English checklist](RELEASE_CHECKLIST.md) · [中文验收清单](RELEASE_CHECKLIST.zh-CN.md)
