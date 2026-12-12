#!/bin/bash
# Build a device app for local signing. No Apple account or signing secrets needed.
set -euo pipefail
cd "$(dirname "$0")"
derived="$PWD/DerivedData"
xcodebuild -project BMCHUSIC.xcodeproj -scheme BMCHUSIC -configuration Release \
  -destination 'generic/platform=iOS' -derivedDataPath "$derived" \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO build

app="$derived/Build/Products/Release-iphoneos/BMCHUSIC.app"
test -x "$app/BMCHUSIC"
plutil -lint "$app/Info.plist"
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT
mkdir "$stage/Payload"
ditto "$app" "$stage/Payload/BMCHUSIC.app"
(cd "$stage" && /usr/bin/zip -qry BMCHUSIC-unsigned.ipa Payload)
mv "$stage/BMCHUSIC-unsigned.ipa" "$derived/"
unzip -tq "$derived/BMCHUSIC-unsigned.ipa"
shasum -a 256 "$derived/BMCHUSIC-unsigned.ipa"
