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

## Before closed testing (not done yet)

1. **Back up your history first.** A Play install is signed differently from the app now on
   the phone, so it needs an uninstall. Check that a restore works before relying on it.
2. **Target Android 16.** New phone apps must target API 36 from 31 Aug 2026; PulseHRV
   targets 35. Source: <https://developer.android.com/google/play/requirements/target-sdk>
3. **Samsung approval for the watch app.** Public distribution needs a Samsung partnership
   registered with the package name and release-key fingerprint; until then it works only in
   developer mode. Source: <https://developer.samsung.com/health/sensor/faq.html>
4. **Tester rule.** A personal developer account opened after 13 Nov 2023 needs 12 testers
   opted in for 14 days in a row before going public. Source:
   <https://support.google.com/googleplay/android-developer/answer/14151465>
5. **Play Console declarations**: health data access, privacy policy, data safety form. Health data now includes blood pressure (read only if the user allows it).
6. **Raise `versionCode`** for every upload.
7. **Watch face and watch app uploads** are not built by CI yet.
