# Screen Police

Android app that limits chosen apps, more strictly at night: after a set amount of actual use they are blocked for a while, then allowed again. For personal use; not on Google Play. No internet permission.

| | When | Allowed use | Then blocked for |
|---|---|---|---|
| Night | 00:00-06:00 | 30 min | 10 min |
| Day | The rest of the time | 1 h | 10 min |

These are the defaults; all of them can be changed in the app. Each night and each day starts with its full allowed use.

## Install on the phone

1. Settings > Security and privacy > Auto Blocker: off while installing (Samsung).
2. On the phone, download [screen-police.apk](https://github.com/rikurb8/screen-police/releases/latest/download/screen-police.apk), open it and allow the browser to install apps.
3. Open Screen Police, choose apps, and tap Open settings to turn on its accessibility access. If Android refuses: App info > ⋮ > Allow restricted settings, then try again.
4. App info > Battery > Unrestricted.
5. Turn Auto Blocker back on.

If the phone says "App not installed", Google Play Protect may be blocking it, because apps from a browser that ask for accessibility access count as high-risk. Install it from a computer instead, with USB debugging on:

    adb install -r screen-police.apk

To update, install the newest APK the same way. Settings are kept.

Android's Advanced Protection must be off: on Android 17 it blocks accessibility access for apps like this one.

For a quick check, set Allowed use and Then block for to 1 min, for the day or the night, whichever it is now.

## Night report

For each night the app keeps how long the chosen apps were used, how often they were locked, how often they were opened during a block, and when they were last seen. It keeps two weeks, only on the phone. Turn on Morning notice in the report to get it as a silent notification when the phone is first used after the night.

## Build

Needs JDK 21 and the Android SDK.

- `./gradlew testDebugUnitTest` runs the tests.
- `./gradlew installDebug` installs a development build on a phone connected by USB. It is signed with a different key than the releases, so uninstall one before installing the other.

Every push to `main` runs `.github/workflows/release.yml`: it tests, builds a signed APK and publishes it as a new release. It needs the repository secrets `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD`.

## Code

- `RuleEngine.kt`: the rule as pure functions, tested by `RuleEngineTest.kt` (`./gradlew testDebugUnitTest`)
- `PoliceService.kt`: accessibility service that sees the visible apps, counts and blocks
- `NightLog.kt`: what happened each night, as pure functions, tested by `NightLogTest.kt`
- `ReportNotice.kt`, `ReportScreen.kt`: the night report, as a notification and in the app
- `BlockScreen.kt`: the "Stop right there!" page
- `RuleStore.kt`: saved settings and current progress
- `MainActivity.kt`, `RuleScreen.kt`, `AppPicker.kt`, `Theme.kt`: the app's own screens
- `Sprites.kt`, `Scene.kt`, `CopScene.kt`, `Lines.kt`: the cop as pixel art, how he moves, the city behind him, and what he says

Fonts: [Departure Mono](https://departuremono.com) and [Press Start 2P](https://fonts.google.com/specimen/Press+Start+2P), both under the SIL Open Font License (texts in `app/src/main/assets/licenses`).
