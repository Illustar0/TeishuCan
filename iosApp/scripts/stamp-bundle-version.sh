#!/bin/sh
# 把 Gradle 推导的版本号写进本次构建产物的 Info.plist，本地 Xcode 构建与 CI 共用。
# 版本号由 Gradle 根据 Git 历史和 tag 计算，宿主应用的 Compile Kotlin Framework 阶段会写出 version.properties；
# 扩展目标先于宿主应用构建，传入 --ensure-generated 时先按需生成，确保宿主与扩展版本号完全一致。
set -eu

properties="$SRCROOT/../composeApp/build/generated/appBuildInfo/version.properties"
info_plist="$TARGET_BUILD_DIR/$INFOPLIST_PATH"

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

/usr/libexec/PlistBuddy \
  -c "Set :CFBundleShortVersionString $version_core" \
  -c "Set :CFBundleVersion $version_code" \
  "$info_plist"

echo "Stamped $info_plist with version $version_core ($version_code)"
