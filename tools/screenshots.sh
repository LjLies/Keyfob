#!/bin/sh
# Renders the screens (ScreenshotTest) and copies the store screenshots into fastlane/, in
# English and Italian. Run from the repository's root.
set -e
out=$(mktemp -d)
./gradlew -q testDebugUnitTest --tests '*ScreenshotTest*' -Pscreenshots="$out" "$@"
for lang in en-US it-IT; do
    dir=fastlane/metadata/android/$lang/images/phoneScreenshots
    rm -rf "$dir" && mkdir -p "$dir"
    s=""; [ "$lang" = it-IT ] && s="-it"
    n=1
    for shot in home alarm thermostat alarm-messages thermostat-settings alarm-dark; do
        src="$out/$shot$s.png"
        [ -f "$src" ] || src="$out/$shot.png"
        cp "$src" "$dir/$n-$shot.png"
        n=$((n + 1))
    done
done
rm -rf "$out"
