# XCADEY SDK 0.1.0-rc.3 Acceptance Checklist

[简体中文](RELEASE_CHECKLIST.zh-CN.md) · [English release notes](RELEASE_NOTES.md)

## Artifacts and version

- [ ] Confirm that the ZIP, checksum file and extracted root use `xcadey-sdk-0.1.0-rc.3`.
- [ ] Confirm that the Maven path, POM and Gradle module metadata use `com.xcadey:xcadey-sdk:0.1.0-rc.3`. Check for the AAR, source JAR, POM and module metadata.
- [ ] Confirm that `xcadeySdkVersion` in the root and `template/`, the starter APK version name, both release notes and the integration docs use `0.1.0-rc.3`. Inspect the AAR for host protocol 1.60 and minimum Android API 27.
- [ ] Run Android SDK Build Tools `apksigner verify <APK>` on each of the four debug APKs in `samples/`. Check both languages of the release notes and checklist and verify the bundled Markdown links.

From the directory containing the ZIP, run:

```sh
shasum -a 256 -c xcadey-sdk-0.1.0-rc.3.zip.sha256
unzip -t xcadey-sdk-0.1.0-rc.3.zip
```

## Build the extracted package

- [ ] Extract the ZIP into an empty directory. Build both Alpha800 and development variants of the comprehensive sample and the dashboard sample from the extracted root. Check the debug and release APK for each.
- [ ] Use the standalone Gradle Wrapper in the extracted `template/` to build its debug and release APKs. Keep the adjacent `maven/` repository readable.
- [ ] Use `dependencyInsight` to confirm that both comprehensive sample variants, the dashboard and the template resolve the candidate Maven artifact. Release builds may produce unsigned APKs. The installable demos in the ZIP are debug-signed.

From the extracted root, run:

```sh
./gradlew --no-build-cache :sample:assemble :dashboard-sample:assemble
./gradlew :sample:dependencyInsight --dependency com.xcadey:xcadey-sdk --configuration alpha800ReleaseRuntimeClasspath
./gradlew :sample:dependencyInsight --dependency com.xcadey:xcadey-sdk --configuration developmentReleaseRuntimeClasspath
./gradlew :dashboard-sample:dependencyInsight --dependency com.xcadey:xcadey-sdk --configuration releaseRuntimeClasspath
```

From the extracted `template/`, run:

```sh
./gradlew --no-build-cache assemble
./gradlew dependencyInsight --dependency com.xcadey:xcadey-sdk --configuration releaseRuntimeClasspath
```

Use `gradlew.bat` on Windows. Add `--offline` when Gradle and the Android build dependencies are already cached.

## Regression and hardware evidence

- [ ] From the SDK source checkout, run `./gradlew :sdk:assembleRelease :host:assembleRelease :host:testDebugUnitTest` and record the unit test count.
- [ ] Compare the unpacked AAR and SDK source JAR with the published `rc.2` baseline. Check the protocol 1.60 additions and the existing API signatures. ZIP and JAR container timestamps can vary independently.
- [ ] On Alpha800, check declared and legacy permission lists, individual and bulk grants, SDK queries, settings navigation, and revocation when a declaration is removed. Confirm a protocol 1.59 host reports `UNSUPPORTED` for the new query.
- [ ] Check the hardware record for the seven examples, controlled GPS replay and relay through a paired phone. Record the candidate build result and the hardware baseline version used. [Alpha800 hardware validation record in Chinese](doc/Alpha800真机验证记录.md)

## Production channel checks

Read-only checks on December 9, 2026. Use the artifact and deployment evidence for each channel.

| Component | Production evidence | Release criterion |
| --- | --- | --- |
| XCADEY Store in China and internationally | The live admin script in both regions has the same SHA-256 as the script before `release_notes` was added. Neither signed catalog carries `releaseNotes`. The live admin workflow lacks per-APK release note entry. Public endpoints did not independently identify the API and publisher builds. | Where the first extension batch needs release notes, update the admin UI, Store API with its database migration, and signed catalog publisher separately in each region. Verify note entry, the signed catalog and the device display in each target region. |
| Android Connect on Google Play | The production track serves `3.1.2 (261204)`. The original AAB downloaded from Play Console contains `libapp.so` for three architectures. Each matches the APK from before relay support and lacks `http.relay.v1` and `httpRelay.ready`. The locally validated relay APK also identifies as `3.1.2 (261204)` and contains relay code. | Before enabling relay for Android, use a build that includes relay support and has a `versionCode` above `261204`. Validate the app as installed from Google Play. |
| iOS Connect on the App Store | Apple's public US storefront shows `3.1.0`. The public China lookup returned no app. The current evidence does not establish relay support in the App Store binary or on a physical iPhone. | If iOS relay is in launch scope, verify the App Store build on an iPhone. If the current build lacks relay support, update the iOS app and complete hardware validation first. |
| Alpha800 host | The protocol 1.58 baseline used Alpha800 app `3.2.12 (261208)`. Protocol 1.59 overlays and GPX were tested on `3.2.12 (261214)`. | Before exposing extensions to riders, verify discovery, grants and the protocols needed by the first extensions using the host build that will ship. Verify host-side release note display where it is in scope. |

[China Store admin](https://store-cn.xcadey.com:28586/store/) · [International Store admin](https://bkserver.xcadey.com/store/) · [Google Play](https://play.google.com/store/apps/details?id=com.xcadey.xcadey_connect) · [US App Store](https://apps.apple.com/us/app/xcadey-connect/id6821865677)

## Component updates and release order

Follow this sequence after external release is separately approved. SDK delivery to developers and the Wi-Fi path can progress independently.

1. [ ] Confirm the first extension batch, target Store regions and supported relay platforms. Identify the host and Connect build numbers for each channel and record artifact hashes or release tracks. Prepare the host, regional Store updates and Connect builds in parallel where needed.
2. [ ] Ship the Alpha800 host with SDK support first and verify discovery, grants and protocol compatibility. For batches that need version notes, complete the regional Store admin, API and publisher updates before listing APKs. Verify existing catalog records and signature trust, then check a note from upload and approval through the signed catalog to the device display.
3. [ ] Ship a compatible Connect build before advertising relay on that channel. Replace the current Android production build. Determine the iOS update requirement by testing the store build. Pair each actual channel install with Alpha800, disable Wi-Fi on Alpha800, and confirm a successful HTTPS result with transport `PHONE`.
4. [ ] Once the applicable criteria are satisfied, list the corresponding signed extension APKs and announce release notes and relay only for the verified regions and platforms. Verify Wi-Fi-only extensions against their host and Store requirements.

## Handoff

- [ ] Retain the final ZIP, SHA-256 file and validation results for local review. Record the reviewer and acceptance outcome.
- [ ] Obtain separate confirmation before external distribution.
