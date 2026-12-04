#!/usr/bin/env bash
# 校验 release APK 已签名，按 TeishuCan-<versionName>-<abi>.apk 复制到 $1，
# 并将 version 与 version-code 写入 GitHub Actions 步骤输出。
set -euo pipefail

output_dir="$1"
apk_dir=androidApp/build/outputs/apk/release
metadata="$apk_dir/output-metadata.json"

mkdir -p "$output_dir"
version="$(jq -r '.elements[0].versionName' "$metadata")"
version_code="$(jq -r '.elements[0].versionCode' "$metadata")"

jq -r '.elements[] | [.outputFile, ((.filters[] | select(.filterType == "ABI") | .value) // "universal")] | @tsv' "$metadata" |
  while IFS=$'\t' read -r apk abi; do
    if [[ "$apk" == *-unsigned.apk ]]; then
      echo "::error::$apk is unsigned; check the release signing environment variables."
      exit 1
    fi
    cp "$apk_dir/$apk" "$output_dir/TeishuCan-$version-$abi.apk"
  done

{
  echo "version=$version"
  echo "version-code=$version_code"
} >> "$GITHUB_OUTPUT"
