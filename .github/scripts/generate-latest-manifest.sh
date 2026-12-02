#!/usr/bin/env bash
# 根据打包好的 APK 目录与 release-notes.md 生成 latest.json，供客户端检查更新与校验下载包。
set -euo pipefail

if [[ $# -ne 7 ]]; then
  echo "Usage: $0 <dist_dir> <repo> <tag> <version> <version_code> <notes_file> <output_file>" >&2
  exit 1
fi

dist_dir="$1"
repo="$2"
tag="$3"
version="$4"
version_code="$5"
notes_file="$6"
output_file="$7"

sha256_of() {
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$1" | awk '{print $1}'
  else
    shasum -a 256 "$1" | awk '{print $1}'
  fi
}

shopt -s nullglob
apks=("$dist_dir"/TeishuCan-"$version"-*.apk)
if [[ ${#apks[@]} -eq 0 ]]; then
  echo "::error::No APKs matching TeishuCan-$version-*.apk found in $dist_dir." >&2
  exit 1
fi

assets_json="[]"
for apk in "${apks[@]}"; do
  name="$(basename "$apk")"
  abi="${name#TeishuCan-"$version"-}"
  abi="${abi%.apk}"
  size="$(wc -c < "$apk" | tr -d '[:space:]')"
  sha256="$(sha256_of "$apk")"
  url="https://github.com/${repo}/releases/download/${tag}/${name}"

  assets_json="$(jq \
    --arg abi "$abi" \
    --arg name "$name" \
    --arg url "$url" \
    --arg sha256 "$sha256" \
    --argjson size "$size" \
    '. + [{abi: $abi, name: $name, url: $url, sha256: $sha256, size: $size}]' \
    <<< "$assets_json")"
done

jq -n \
  --arg version "$version" \
  --argjson versionCode "$version_code" \
  --arg tag "$tag" \
  --arg releaseUrl "https://github.com/${repo}/releases/tag/${tag}" \
  --rawfile notes "$notes_file" \
  --argjson assets "$assets_json" \
  '{
    version: $version,
    versionCode: $versionCode,
    tag: $tag,
    releaseUrl: $releaseUrl,
    notes: ($notes | sub("\\n+$"; "")),
    assets: ($assets | sort_by(.abi))
  }' > "$output_file"
