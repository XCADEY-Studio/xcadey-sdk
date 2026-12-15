# XCADEY SDK 0.1.0-rc.3 Release Notes

**Release candidate · December 15, 2026** · [简体中文](RELEASE_NOTES.zh-CN.md)

| Item | Value |
| --- | --- |
| Maven coordinate | `com.xcadey:xcadey-sdk:0.1.0-rc.3` |
| Host protocol | 1.60 |
| Minimum Android version for extensions | Android 8.1 (API 27) |
| Build environment | JDK 17 or later, Android SDK Platform 36, Gradle 8.14, Android Gradle Plugin 8.11.1 |
| Developer bundle | `xcadey-sdk-0.1.0-rc.3.zip` and its companion `.sha256` file |

## Extension permissions

- Extensions can declare the switches they use in `extension_info.xml`. Ride extensions shows the supported declared switches. Riders can grant them individually or select **Allow all** after enabling the extension.
- Extensions without a declaration keep their existing settings and grants. The host revokes a grant when it observes that an extension removed the corresponding declaration. Adding the switch again requires rider consent.
- `XcadeySystem.getPermissionStates()` reads the calling extension's enabled flag and permission switches, including before it is enabled. `createPermissionSettingsIntent()` opens its Ride extensions detail page. Older hosts return `UNSUPPORTED` for the query and continue to use their existing permission settings.
- The comprehensive example can display the full permission snapshot. The starter template declares only FIT access and reads the current state before enabling its FIT marker button. [Integration guide](README.md#declare-and-check-permissions)

## Package and validation

The ZIP includes the local Maven repository, buildable examples, the starter template, and four debug-signed demo APKs. To update an existing integration, point Gradle to the ZIP's `maven/` directory and select version `0.1.0-rc.3`.

We validated the permission workflow and protocol 1.59 fallback on Alpha800 firmware `cm001_02_0.0.38_261211` using a test host based on app 3.2.12 (261217). The host firmware needs protocol 1.60 for the new settings and APIs. [Alpha800 validation record](doc/Alpha800真机验证记录.md) · [Acceptance checklist](RELEASE_CHECKLIST.md)
