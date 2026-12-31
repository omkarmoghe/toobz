# YouTube TV Browser --- GeckoView + uBlock Origin POC

## Project objective

Build a sideloadable Android TV application that embeds Mozilla
GeckoView, loads YouTube in a persistent browser session, and attempts
to install uBlock Origin as a bundled Firefox WebExtension.

This is a local-device proof of concept, not a Play Store release. The
first goal is to validate the two highest-risk assumptions:

1.  The selected GeckoView release supports the WebExtension APIs and
    extension behavior required by the selected uBlock Origin release.
2.  YouTube playback works reliably on the target Android TV device,
    including audio, fullscreen, hardware decoding, and remote-control
    interaction.

Do not build a custom YouTube client, scrape YouTube APIs, or implement
a replacement video player for the initial POC. Render the normal
YouTube website and let its HTML5 player handle playback.

## Recommended architecture

``` text
Android TV application (Kotlin)
├── MainActivity
│   ├── Android TV entry point / lifecycle
│   ├── immersive playback and window handling
│   └── D-pad / Back key dispatch
├── BrowserController
│   ├── GeckoRuntime lifecycle
│   ├── GeckoSession lifecycle
│   ├── GeckoView attachment
│   ├── navigation and session persistence
│   └── extension installation / readiness
├── TvShell (initially minimal)
│   ├── launch YouTube
│   ├── optional URL/search entry
│   └── browser status / error screen
├── RemoteInputController
│   ├── D-pad and select
│   ├── Back / Escape behavior
│   └── media key behavior where supported
└── bundled extension assets
    └── uBlock Origin WebExtension distribution
```

Runtime flow:

1.  Start the Activity and initialize one `GeckoRuntime`.
2.  Create a `GeckoSession`, open it against the runtime, and attach it
    to a `GeckoView`.
3.  Install the bundled uBlock Origin extension using the GeckoView
    WebExtension controller's built-in-extension API, if supported by
    the chosen GeckoView version and extension package.
4.  Wait for installation/registration to complete; surface failures in
    a diagnostic screen/log.
5.  Navigate to `https://www.youtube.com/tv` only if that endpoint is
    still usable; otherwise use `https://www.youtube.com/` and test the
    site's responsive TV/desktop behavior. Do not assume `/tv` is
    supported.
6.  Keep the session/profile data persistent across app restarts so
    cookies and site storage can survive.
7.  Let GeckoView render and play video; the native app supplies the TV
    shell and input/lifecycle integration.

## Technology choices

-   **Language:** Kotlin.
-   **Build:** Android Gradle Plugin and Gradle Kotlin DSL; use current
    compatible stable versions when scaffolding rather than copying
    stale version numbers from examples.
-   **Browser:** Mozilla GeckoView Android artifact. Use Mozilla's
    current official setup documentation to choose the dependency
    channel/version.
-   **Ad blocking:** Official uBlock Origin Firefox WebExtension
    package/source. Verify the extension's supported Firefox/GeckoView
    API requirements against the selected GeckoView release before
    investing in UI work.
-   **UI:** Start with a single Activity and a minimal native shell.
    Avoid adding Compose or a navigation framework until the browser
    spike works.
-   **Distribution:** Debug APK installed over ADB on a physical Android
    TV / Google TV device.

## Implementation plan

### Phase 0 --- Compatibility spike and repository setup

**Goal:** Establish whether GeckoView + uBlock Origin is viable before
building product UI.

Tasks:

1.  Create a minimal Kotlin Android application with an Activity and a
    placeholder view.
2.  Add GeckoView using the official GeckoView setup instructions.
3.  Build and install a debug APK on the target TV device.
4.  Display a GeckoView and load a neutral test page, then YouTube.
5.  Record device model, Android version/API level, CPU ABI, available
    RAM, and GeckoView version in the README or a test log.
6.  Inspect the current uBlock Origin Firefox release/package and its
    manifest/API requirements.
7.  Confirm the GeckoView WebExtension API supports the required
    extension installation and runtime APIs.
8.  Make a tiny test extension install first, then attempt uBlock
    Origin. Do not silently swallow installation errors.

**Exit criteria:** - GeckoView launches on the actual TV. - YouTube
loads. - A video plays with audio. - The extension can be
installed/registered, or a concrete incompatibility is documented.

**Important:** `WebExtensionController.installBuiltIn(...)` is a
GeckoView API pattern, not a guarantee that an arbitrary desktop
extension package will work unchanged. Follow the exact signature and
packaging requirements in the API docs for the selected GeckoView
version.

### Phase 1 --- uBlock Origin integration

**Goal:** Bundle and initialize the extension reliably.

Tasks:

1.  Select a uBlock Origin release compatible with the target GeckoView
    WebExtension implementation. Prefer an official release
    artifact/source from the upstream project.
2.  Review its license and packaging instructions. Preserve required
    license and attribution files.
3.  Place the extension's complete required distribution files in the
    app's assets/resources in the structure expected by GeckoView's
    built-in extension installation API.
4.  Register/install the extension during browser initialization.
5.  Persist the extension installation state where appropriate; avoid
    reinstalling on every Activity recreation.
6.  Expose a simple diagnostic status: installed, initialization failed,
    or unsupported.
7.  Test filter-list updates and extension storage persistence.
    Determine whether the extension can update lists normally in the
    embedded environment.
8.  Test representative YouTube pages and playback scenarios. Record
    results rather than assuming success based on a single video.

Test cases: - YouTube homepage and search. - Signed-out and signed-in
browsing (if login is in scope). - Video start, mid-roll behavior, and
playback after seeking. - Navigation between videos. - Page reload and
app restart. - Extension initialization with network unavailable. -
Filter-list update behavior.

Do not add brittle YouTube-specific URL blocking rules as a substitute
for the extension. If uBlock cannot run correctly in GeckoView, stop and
reassess rather than layering ad-hoc interception on top without
understanding the failure.

### Phase 2 --- Playback and Android TV input

**Goal:** Make the browser usable with a television remote.

Tasks:

1.  Verify video playback, audio output, fullscreen transitions, and
    hardware decoding on target hardware.
2.  Handle Android Activity lifecycle events and GeckoSession
    pause/resume/close correctly.
3.  Handle the remote's D-pad, center/select, Back, and available media
    keys.
4.  Test focus movement in YouTube's web UI. Avoid intercepting keys
    that should be delivered to the page/player.
5.  Define Back behavior:
    -   If the page/player is in an overlay or fullscreen state, allow
        the page to exit it first.
    -   Otherwise navigate browser history when possible.
    -   Otherwise return to the app's home/launcher screen or exit
        cleanly.
6.  Ensure the app does not unexpectedly exit when the user presses Back
    during playback.
7.  Test long-press behavior and remote variants if available.

**Exit criteria:** A user can launch YouTube, browse, start a video,
control it, exit fullscreen, and navigate back using only the TV remote.

### Phase 3 --- Minimal TV shell

**Goal:** Provide a simple app experience around the embedded browser.

Initial scope: - Home screen with a prominent "Open YouTube" action. -
Optional search/URL entry using Android's on-screen keyboard. - Browser
view occupying the screen. - Basic loading, network error, and extension
status feedback. - Settings limited to useful POC controls (e.g. clear
site data, restart browser, show diagnostics).

Keep this intentionally small. Do not build accounts, recommendations,
playlists, custom video browsing, or a bespoke player in the POC.

### Phase 4 --- Persistence, reliability, and packaging

Tasks:

1.  Use a persistent Gecko profile/session configuration so cookies and
    site storage survive restarts.
2.  Verify login persistence without storing credentials in application
    code.
3.  Add a visible or log-accessible diagnostic screen for GeckoView and
    extension versions/status.
4.  Handle network loss, renderer/process crashes, and Activity
    recreation.
5.  Verify app launch from the Android TV launcher.
6.  Generate a debug APK and document ADB install/update/uninstall
    commands.
7.  Test cold start, warm start, repeated playback, and extended
    playback.
8.  Document known limitations and reproducible test results.

## Suggested milestones

  Milestone   Deliverable                 Gate
  ----------- --------------------------- ----------------------------------
  M0          GeckoView hello-world APK   Runs on physical TV
  M1          YouTube playback spike      Video/audio/fullscreen work
  M2          uBlock installation spike   Extension installs and runs
  M3          TV remote integration       Basic end-to-end remote use
  M4          Minimal home shell          Usable POC
  M5          Persistence and packaging   Repeatable sideload/test process

Prioritize M1 and M2. If the extension cannot run on the selected
GeckoView build, the project architecture needs to be revisited before
UI implementation.

## Repository and engineering guidance for the coding agent

1.  Start by checking the current official documentation and upstream
    repositories linked below. APIs, artifact coordinates, and extension
    compatibility can change.
2.  Do not invent GeckoView APIs. Confirm exact method signatures
    against the selected dependency's documentation or source.
3.  Pin the chosen GeckoView version and document why it was selected.
4.  Keep GeckoView initialization, session lifecycle, extension
    installation, and UI responsibilities in separate classes.
5.  Add structured logging for runtime initialization, session creation,
    navigation, extension installation, and playback-related errors. Do
    not log cookies, tokens, or personal browsing data.
6.  Keep the first implementation minimal and buildable after each
    milestone.
7.  Do not add ad hoc YouTube request blocking before diagnosing whether
    uBlock is installed and functioning.
8.  Do not assume desktop Firefox extension compatibility implies
    GeckoView compatibility.
9.  Test on a physical Android TV device early. Emulator success is not
    sufficient for video decoding and remote behavior.
10. If a compatibility blocker appears, write a short technical note
    with the exact API/version/error and propose alternatives before
    changing architecture.

## Acceptance checklist

-   [ ] Debug APK installs and launches on target Android TV.
-   [ ] GeckoView initializes without fatal errors.
-   [ ] YouTube homepage/search can be navigated.
-   [ ] Video and audio playback work.
-   [ ] Fullscreen enter/exit works.
-   [ ] uBlock Origin installs successfully.
-   [ ] Extension remains initialized across app restarts.
-   [ ] Ad-blocking behavior is tested across multiple videos and
    sessions.
-   [ ] D-pad and Back navigation work without a mouse/touchscreen.
-   [ ] Cookies/site storage persist as intended.
-   [ ] App can be launched from the TV launcher.
-   [ ] Build/install/test instructions are documented.

## Upstream documentation and links

### GeckoView

-   GeckoView documentation: https://mozilla.github.io/geckoview/
-   GeckoView GitHub repository: https://github.com/mozilla/geckoview
-   GeckoView Android components / examples:
    https://github.com/mozilla-mobile/firefox-android
-   GeckoView API reference:
    https://mozilla.github.io/geckoview/javadoc/

### WebExtensions and uBlock Origin

-   GeckoView WebExtension guide: https://mozilla.github.io/geckoview/
-   uBlock Origin upstream repository: https://github.com/gorhill/uBlock
-   uBlock Origin Firefox listing:
    https://addons.mozilla.org/firefox/addon/ublock-origin/
-   Firefox WebExtensions documentation:
    https://developer.mozilla.org/docs/Mozilla/Add-ons/WebExtensions

### Android TV

-   Android TV app quality guidelines:
    https://developer.android.com/docs/quality-guidelines/tv-app-quality
-   Android TV development overview:
    https://developer.android.com/training/tv
-   Android TV input/navigation guidance:
    https://developer.android.com/training/tv/get-started/navigation
-   Android app manifest / TV launcher guidance:
    https://developer.android.com/training/tv/start/start

### YouTube

-   YouTube: https://www.youtube.com/
-   YouTube Help: https://support.google.com/youtube/

## Key risks and decision points

1.  **GeckoView extension API compatibility is the primary technical
    risk.** Verify uBlock Origin against the exact GeckoView release.
    The fact that uBlock Origin works in Firefox for Android does not
    prove it works in an embedded GeckoView app.
2.  **YouTube web playback on TV hardware is the second major risk.**
    Validate codecs, audio, fullscreen, and remote navigation on the
    actual device.
3.  **YouTube's ad delivery and site behavior change.** A successful
    test today is not a permanent guarantee; record the uBlock version,
    filter-list state, GeckoView version, and test date.
4.  **Do not rely on YouTube's `/tv` URL.** Treat it as an experiment,
    not a dependency; verify the current site behavior and fall back to
    the standard website.
5.  **Extension packaging details are version-sensitive.** Follow the
    current GeckoView API reference and upstream uBlock release
    structure rather than assuming a desktop XPI can be copied into
    assets without modification.

## First task for the coding agent

Implement only Phase 0:

-   Scaffold a minimal Kotlin Android app.
-   Add a currently supported GeckoView dependency using Mozilla's
    official instructions.
-   Render a GeckoView in the main Activity.
-   Load a simple test page, then YouTube.
-   Add clear logging and a short `DEVICE_TESTING.md` describing the
    physical TV test procedure.
-   Build and install the debug APK.

Do not implement the custom home UI or attempt uBlock integration until
GeckoView and YouTube playback have been verified on the target device.
Then investigate and prototype WebExtension installation as a separate,
small change.
