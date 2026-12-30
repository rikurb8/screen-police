# Screen Police

Android app that limits chosen apps at night: after a set amount of actual use they are blocked for a while, then allowed again. For personal use; not on Google Play. No internet permission.

## Install on the phone

1. Settings > Security and privacy > Auto Blocker: off while installing (Samsung).
2. On the phone, download [screen-police.apk](https://github.com/rikurb8/screen-police/releases/latest/download/screen-police.apk), open it and allow the browser to install apps.
3. Open Screen Police, choose apps, and tap Open settings to turn on its accessibility access. If Android refuses: App info > ⋮ > Allow restricted settings, then try again.
4. App info > Battery > Unrestricted.
5. Turn Auto Blocker back on.

To update, download and open the newest APK the same way. Settings are kept.

Android's Advanced Protection must be off: on Android 17 it blocks accessibility access for apps like this one.

For a quick check, set Allowed use and Then block for to 1 min, and From and Until to the same time (all day).

## Build

Needs JDK 21 and the Android SDK.

- `./gradlew testDebugUnitTest` runs the tests.
- `./gradlew installDebug` installs a development build on a phone connected by USB. It is signed with a different key than the releases, so uninstall one before installing the other.

Every push to `main` runs `.github/workflows/release.yml`: it tests, builds a signed APK and publishes it as a new release. It needs the repository secrets `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD`.

## Code

- `RuleEngine.kt`: the rule as pure functions, tested by `RuleEngineTest.kt` (`./gradlew testDebugUnitTest`)
- `PoliceService.kt`: accessibility service that sees the visible apps, counts and blocks
- `BlockScreen.kt`: the "Go to sleep" page
- `RuleStore.kt`: saved settings and tonight's progress
- `MainActivity.kt`: settings and app picker
