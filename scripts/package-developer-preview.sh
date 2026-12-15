#!/usr/bin/env bash
set -euo pipefail

root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
cd "$root"
version=$(sed -n 's/^xcadeySdkVersion=//p' gradle.properties)
template_version=$(sed -n 's/^xcadeySdkVersion=//p' template/gradle.properties)
if [[ -z "$version" || "$version" != "$template_version" ]]; then
  printf '%s\n' 'Set the same xcadeySdkVersion in gradle.properties and template/gradle.properties.' >&2
  exit 1
fi
bundle="xcadey-sdk-$version"
output="$root/build/distributions"

./gradlew "$@" -PxcadeySdkVersion="$version" \
  :sdk:publishReleasePublicationToDeveloperBundleRepository \
  :sample:assembleDebug :dashboard-sample:assembleDebug :development-host:assembleDebug

mkdir -p "$output"
staging=$(mktemp -d "$output/.stage.XXXXXXXX")
trap 'rm -rf "$staging"' EXIT
package="$staging/$bundle"
mkdir -p "$package"/{doc,gradle,maven/com/xcadey/xcadey-sdk,samples,template/gradle,sample,dashboard-sample}

cp README.md RELEASE_NOTES{,.zh-CN}.md RELEASE_CHECKLIST{,.zh-CN}.md "$package/"
cp doc/{SDK能力说明,扩展开发与分发,SDK例程,Alpha800真机验证记录,文件接口示例,file-api-examples}.md "$package/doc/"
cp sample/build/outputs/apk/alpha800/debug/sample-alpha800-debug.apk "$package/samples/"
cp sample/build/outputs/apk/development/debug/sample-development-debug.apk "$package/samples/"
cp dashboard-sample/build/outputs/apk/debug/dashboard-sample-debug.apk "$package/samples/"
cp development-host/build/outputs/apk/debug/development-host-debug.apk "$package/samples/"
cp build.gradle.kts gradle.properties gradlew gradlew.bat "$package/"
cp -R gradle/wrapper "$package/gradle/"
sed -e 's|"../maven"|"maven"|' -e 's|"xcadey-extension"|"xcadey-sdk-examples"|' \
  template/settings.gradle.kts > "$package/settings.gradle.kts"
printf '\ninclude(":sample", ":dashboard-sample")\n' >> "$package/settings.gradle.kts"
cp -R sample/{build.gradle.kts,src} "$package/sample/"
cp -R dashboard-sample/{README.md,build.gradle.kts,src} "$package/dashboard-sample/"
cp template/{README.md,build.gradle.kts,gradle.properties,settings.gradle.kts} "$package/template/"
cp -R template/src "$package/template/"
cp gradlew gradlew.bat "$package/template/"
cp -R gradle/wrapper "$package/template/gradle/"

artifact="$package/maven/com/xcadey/xcadey-sdk/$version"
cp -R "sdk/build/developer-maven/com/xcadey/xcadey-sdk/$version" "$artifact"
(
  cd "$staging"
  python3 - "$bundle" <<'PY'
from pathlib import Path
import sys
from zipfile import ZIP_DEFLATED, ZipFile

package = Path(sys.argv[1])
with ZipFile(f"{package}.zip", "w", ZIP_DEFLATED) as archive:
    for entry in sorted(package.rglob("*")):
        if entry.is_file():
            archive.write(entry)
PY
  shasum -a 256 "$bundle.zip" > "$bundle.zip.sha256"
)
mv "$staging/$bundle.zip" "$staging/$bundle.zip.sha256" "$output/"
printf '%s\n' "$output/$bundle.zip" "$output/$bundle.zip.sha256"
