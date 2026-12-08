#!/bin/sh
# 把应用的版本号写进本次构建产物的 Info.plist。
# 环境变量给出了 TEISHUCAN_VERSION_CORE 和 TEISHUCAN_VERSION_CODE 时直接写入，省去构建小组件时单独跑一次 Gradle；
# 直接在 Xcode 里构建时，仍从 Gradle 生成的 version.properties 读取（传入 --ensure-generated 时先按需生成）。
set -eu

info_plist="$TARGET_BUILD_DIR/$INFOPLIST_PATH"
version_core="${TEISHUCAN_VERSION_CORE:-}"
version_code="${TEISHUCAN_VERSION_CODE:-}"

if [ -z "$version_core" ] || [ -z "$version_code" ]; then
  if [ -n "$version_core" ] || [ -n "$version_code" ]; then
    echo "error: TEISHUCAN_VERSION_CORE and TEISHUCAN_VERSION_CODE must be set together." >&2
    exit 1
  fi

  properties="$SRCROOT/../composeApp/build/generated/appBuildInfo/version.properties"

  if [ "${1:-}" = "--ensure-generated" ] && [ "${OVERRIDE_KOTLIN_BUILD_IDE_SUPPORTED:-}" != "YES" ]; then
    export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
    (cd "$SRCROOT/.." && ./gradlew :composeApp:generateAppBuildInfo)
  fi

  if [ ! -f "$properties" ]; then
    echo "error: $properties not found; the Compile Kotlin Framework phase should have generated it."
    exit 1
  fi

  version_core="$(sed -n 's/^versionCore=//p' "$properties")"
  version_code="$(sed -n 's/^versionCode=//p' "$properties")"
fi

/usr/libexec/PlistBuddy \
  -c "Set :CFBundleShortVersionString $version_core" \
  -c "Set :CFBundleVersion $version_code" \
  "$info_plist"

echo "Stamped $info_plist with version $version_core ($version_code)"
