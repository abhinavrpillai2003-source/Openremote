# OpenRemote — Android

Open this directory in Android Studio. It contains the complete existing Kotlin / Jetpack Compose app, Gradle wrapper and unit tests. The launcher name is `OpenRemote`. The application ID remains `com.luma.remote` to avoid breaking saved TVs, pairing, layouts or appearance when updating an existing install.

With JDK 17 and Android SDK 34 configured, run from this directory:

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

Debug output: `app/build/outputs/apk/debug/app-debug.apk`. Place any machine-specific SDK configuration in this directory's ignored `local.properties`, or set `ANDROID_HOME`.

The [workspace README](../README.md) contains setup and support instructions. [Shared documentation](../docs/ARCHITECTURE.md), [UI references](../docs/UI_AUDIT.md) and [test receivers](../tools/) stay outside the Android project. Run `../scripts/share-apk.sh` yourself when you want a temporary phone download URL.

The interface follows the system language (English or Russian). On Android 13 and newer, choose either language in Android Settings → Apps → OpenTV-Remote → Language. Other system languages use English. Saved device names, custom shortcut/preset names, typed text and remote protocol values are not translated.

Casting and local media sharing have been removed, including Google Cast and the local HTTP server. Wi-Fi TV discovery, direct remote control, TV app links, Bluetooth HID, motion controls and saved layouts remain available. The navigation selection is transient, so removing the Cast page needs no stored-data migration.


## Phone-only build option

A GitHub Actions workflow is included at `.github/workflows/android-apk.yml`. After the source is pushed to a GitHub repository, open **Actions → Build OpenRemote Android APK → Run workflow**. Download the `OpenRemote-debug-apk` artifact and install the APK on the phone. The workflow runs unit tests before assembling the APK.

## OpenRemote customization pass

- The default remote layout places playback controls near the top of the main screen.
- The playback row provides rewind, play/pause and fast-forward where the connected TV reports those commands.
- Playback-button haptics have a separate preference, in addition to the global touch-feedback switch.
- The TV keyboard dialog offers the Android system keyboard and a built-in QWERTY / symbols keyboard. In live Android TV IME sessions, built-in key presses are synchronized to the TV text field; in manual sessions, use Send.
- Existing remote-canvas editor controls remain available for per-control sizing and positioning.
