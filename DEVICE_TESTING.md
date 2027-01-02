# Phase 0: Physical Android TV test

This spike uses a persistent GeckoView runtime, opens YouTube's normal homepage
on launch, and bundles the official signed uBlock Origin Firefox XPI. The native
search field is focused at startup and submits a standard YouTube search URL.
Remote-pointer mode lets the TV remote move an on-screen pointer and click the
normal YouTube page.

## Selected builds

- GeckoView stable: `162.0.20261218144139`
- uBlock Origin: `1.78.2`, official signed Firefox XPI
- GeckoView requires Android API 26 or later for this release.
- uBlock's Firefox manifest declares Gecko and Android minimum versions of
  `128.0`; this is a manifest compatibility check, not proof that the extension
  works in GeckoView.

## Install and launch

Connect the TV with USB debugging or `adb connect <TV-IP>`, then:

```sh
adb devices -l
./gradlew :app:assembleDebug
adb shell getprop ro.product.cpu.abilist
# Install the matching APK, e.g.:
adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
adb shell am start -n com.omkarmoghe.toobz/.MainActivity
```

GeckoView `162.0.20261218144139` packages `armeabi-v7a`, `arm64-v8a`, and
`x86_64`; it does not include 32-bit `x86`.

For a clean first-install test only, clear this app's local profile before
launching (this removes its cookies, site storage, and installed extension):

```sh
adb shell pm clear com.omkarmoghe.toobz
```

Capture app and GeckoView logs from a workstation:

```sh
adb logcat -s Toobz Gecko
```

The app logs extension checking, install results, startup readiness, page load
success/failure, and process crashes. It logs only the page host, not full URLs,
titles, cookies, or query strings. The on-screen status shows GeckoView and
uBlock versions/status.

## Test procedure

1. Confirm YouTube's homepage loads and the native search field is focused.
2. Wait for the status to show `uBlock ready`. If it reports a failure or stays
   at `installed (starting)`, capture the `Toobz` logcat output.
3. Enter a query in the already-focused search field with the TV's on-screen
   keyboard and submit it. A remote with a Search key can return focus to the
   field from the page.
4. Confirm YouTube's normal search results page loads; this spike intentionally
   does not depend on `/tv`. A pointer appears after search submission. Move it
   over a video thumbnail with the D-pad and press Select/OK to click it.
   **Menu** toggles pointer mode, and the **Pointer** button also toggles it.
   The remote's Search key exits pointer mode and focuses the search field.
5. Verify video starts, audio is audible, seeking works, and fullscreen
   enters/exits. Try several videos.
6. Restart the app and confirm uBlock becomes ready again without an install
   error. This checks Gecko profile persistence; it does not yet prove filter
   list updates or successful ad blocking.
7. Note any remote focus/navigation problems, stalls, crashes, or playback
   errors. Do not conclude uBlock is functioning based only on its installed
   status; Phase 1 should record ad/filter behavior across multiple scenarios.

## Record the test device

Gather identifying details with:

```sh
adb shell getprop ro.product.manufacturer
adb shell getprop ro.product.model
adb shell getprop ro.build.version.release
adb shell getprop ro.build.version.sdk
adb shell getprop ro.product.cpu.abi
adb shell getprop ro.product.cpu.abilist
adb shell cat /proc/meminfo
```

| Date | Device/model | Android/API | ABI | RAM | Result/notes |
| --- | --- | --- | --- | --- | --- |
| TBD | TBD | TBD | TBD | TBD | Not yet tested on target hardware |

## Current emulator smoke test

On 2026-12-31, the app was installed on the connected AOSP Android TV emulator
(Android 16 / API 36, primary ABI `x86`; it also accepts the ARMv7 split).

- GeckoView initialized when the `armeabi-v7a` APK was installed. GeckoView
  162 has no 32-bit x86 native engine; the x86 split was removed.
- The bundled uBlock Origin 1.78.2 XPI installed and reached GeckoView's
  `onReady` callback. After force-stop/relaunch it was found in the runtime
  extension list and reached `onReady` again without reinstalling.
- GeckoView logged WebExtension manifest warnings for the `menus` permission
  and a `commands` manifest property, plus errors in managed-storage lookup
  while uBlock started. The extension's `onReady` callback is not proof that
  filtering works; investigate these messages during the physical-device test.
- Requests to both `example.com` and YouTube failed in this emulator with
  `NetworkError: Network request failed`, so page rendering, playback, and
  filtering behavior could not be assessed here.

## Bundled uBlock Origin source

The app includes `app/src/main/assets/uBlock0_1.78.2.firefox.signed.xpi`
from the [official uBlock Origin 1.78.2 release](https://github.com/gorhill/uBlock/releases/tag/1.78.2).
SHA-256:

```text
8e2ab7a53250b3543318fe5bf98c5017333296b5d24d6070add67142818d10fe
```

The XPI is unmodified and contains upstream `LICENSE.txt` and third-party
notices. GeckoView installs it locally using its WebExtension controller; no
test extension or YouTube-specific request interception is used.
