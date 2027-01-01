#!/usr/bin/env bash
# Stops an upload to Google Play that has the wrong name, a permission Play restricts, or no signature.
# Run after :app:bundleRelease. SKIP_SIGNATURE=1 leaves out the signature check (a build without the key).
set -euo pipefail

manifest=$(find app/build/intermediates/merged_manifests/release -name AndroidManifest.xml | head -n 1)
bundle=app/build/outputs/bundle/release/app-release.aab
fail() { echo "::error::$1"; exit 1; }

[ -n "$manifest" ] && [ -f "$manifest" ] || fail "The release manifest was not found."
[ -f "$bundle" ] || fail "The release bundle was not found."
grep -q 'package="com.sanjay.pulsehrv"' "$manifest" || fail "The app name is not com.sanjay.pulsehrv."
for word in BIND_ACCESSIBILITY_SERVICE USE_EXACT_ALARM BLOOD_PRESSURE READ_HEIGHT; do
  if grep -q "$word" "$manifest"; then fail "The release app still has $word."; fi
done
if [ "${SKIP_SIGNATURE:-0}" != 1 ]; then
  # Read into a variable: grep -q would close the pipe early, and pipefail would call that a failure.
  signed=$(jarsigner -verify "$bundle" || true)
  grep -q "jar verified" <<< "$signed" || fail "The bundle is not signed with the upload key."
fi
echo "Ready: $(grep -o 'android:versionCode="[0-9]*"' "$manifest" | head -n 1)"