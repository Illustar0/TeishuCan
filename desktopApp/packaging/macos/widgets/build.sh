#!/bin/bash
# 把 iOS 的 SwiftUI 课表小组件编成 macOS 的 WidgetKit 扩展 ClassWidgets.appex，签名交给 Nucleus 打包时做。
# 用法：build.sh <小组件源码目录> <输出目录> <版本号>
set -euo pipefail

sources_dir=$1
output_dir=$2
version=$3
packaging_dir=$(cd "$(dirname "$0")" && pwd)

appex="$output_dir/ClassWidgets.appex"
rm -rf "$appex"
mkdir -p "$appex/Contents/MacOS" "$appex/Contents/Resources"

# 锁屏小组件只有 iOS 有。
swift_files=()
for file in "$sources_dir"/*.swift; do
  [[ $(basename "$file") == LockScreenClassWidget.swift ]] || swift_files+=("$file")
done

# 和打包用的 JDK 一样只编本机架构；入口按系统扩展的约定交给 _NSExtensionMain。
xcrun swiftc -swift-version 5 -O -parse-as-library -application-extension \
  -module-name ClassWidgets -target "$(uname -m)-apple-macos14.0" \
  -Xlinker -e -Xlinker _NSExtensionMain \
  "${swift_files[@]}" -o "$appex/Contents/MacOS/ClassWidgets"

xcrun xcstringstool compile "$sources_dir/Localizable.xcstrings" --output-directory "$appex/Contents/Resources"
xcrun xcstringstool compile "$sources_dir/InfoPlist.xcstrings" --output-directory "$appex/Contents/Resources"

# 系统按版本号缓存小组件的描述，版本跟着应用走，升级后才会重新读取。
cp "$packaging_dir/Info.plist" "$appex/Contents/Info.plist"
plutil -replace CFBundleShortVersionString -string "$version" "$appex/Contents/Info.plist"
plutil -replace CFBundleVersion -string "$version" "$appex/Contents/Info.plist"
