# Downloads from GitHub, and the road to Play closed testing

## Download the phone app from a build

GitHub, Actions, "Build phone APK", open the newest run for your branch, then Artifacts:

- `PulseHRV-phone-…`: the app to install on your own phone (a zip holding the APK).
- `PulseHRV-play-bundle-…`: the file Play Console takes. It cannot be installed directly.

You must be signed in to GitHub. The watch app is never offered for download because it
contains Samsung's licensed SDK.

## Secrets (the owner adds these; never commit or send a key to anyone)

GitHub, Settings, Secrets and variables, Actions, New repository secret.

| Secret | What it is |
|---|---|
| `DEBUG_KEYSTORE_B64` | The signing key of the computer that installed the current app |
| `UPLOAD_KEYSTORE_B64` | A new key only for uploading to Play |
| `UPLOAD_STORE_PASSWORD`, `UPLOAD_KEY_ALIAS`, `UPLOAD_KEY_PASSWORD` | Its passwords and name |

To copy the first one to the clipboard (PowerShell):

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\.android\debug.keystore")) | Set-Clipboard
```

Keep a private backup of both key files. Without `DEBUG_KEYSTORE_B64` the downloaded APK
will not install over the app on the phone, and uninstalling erases recorded history.

## Reproducible builds

The same source gives the same unsigned release app: the runner's Java 17, a pinned runner, Gradle (with
checksum) and library versions, and no randomly encrypted dependency list in the APK.
CI builds twice and fails on any difference. This compares two builds on the same kind of
machine; Windows against Linux is not checked.

## Upload to Play internal testing

GitHub, Actions, "Upload phone app to Play internal testing", Run workflow, branch `main`.
It tests, builds, signs and checks the app, then leaves a **draft** in internal testing. Nobody
gets it until a person opens Play Console, Internal testing, and releases the draft.

- It needs one more secret, `PLAY_SERVICE_ACCOUNT_JSON`: the key of a Google service account with
  access to PulseHRV only (view app information, release to testing tracks).
- **Raise `versionCode` first, every time**: the phone by 1, the watch always the phone's plus
  10000 (`app/build.gradle.kts`, `wear/build.gradle.kts`; a unit test checks the pair).
- `scripts/check_play_build.sh` stops the upload if the name is wrong, the signature is missing, or
  a permission Play restricts has come back.
- Play may ask for the very first bundle to be uploaded by hand in Play Console. Use the
  `PulseHRV-play-bundle-...` file from "Build phone APK" for that.

## The Play version and the GitHub version

Both are called `com.sanjay.pulsehrv` but are signed differently, so they cannot be on one phone together.
The old app (`com.pulsehrv.app`) is a different app to Android and can stay beside either.
The Play version has no Fitify import. A Play phone app and a GitHub watch app **cannot talk to each
other**, so watch sync needs the watch app on Play too.

## Before closed testing

Done in the code: new name, Android 16 target (watch: 15), privacy policy in the app, no blood
pressure, no restricted alarm permission, no screen reading.

1. **Move your history first.** Back up in the old app, install the new one beside it, restore, and
   compare. Do not remove the old app until the history is confirmed in the new one.
2. **Google sign-in for the new name.** In the same Google Cloud project, add an Android client for
   `com.sanjay.pulsehrv` with the key that signs each version (GitHub, then Play's own).
   Without it Drive backup does not work in the new app.
3. **Scheduled readings on real devices.** "Alarms and reminders" is off after a new install. Try one
   full night each: refused, allowed, and allowed then restarted. If readings fail while allowed, do not release.
4. **Samsung approval for the watch app.** Public distribution needs a Samsung partnership
   registered with the package name and release-key fingerprint; until then it works only in
   developer mode. Source: <https://developer.samsung.com/health/sensor/faq.html>
5. **Tester rule.** A personal developer account opened after 13 Nov 2023 needs 12 testers
   opted in for 14 days in a row before going public. Source:
   <https://support.google.com/googleplay/android-developer/answer/14151465>
6. **Play Console declarations**: health data access, foreground services (connected device, media
   playback), privacy policy, data safety form.
7. **Watch face and watch app uploads** are not built by CI yet.
