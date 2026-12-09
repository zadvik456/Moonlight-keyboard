# Moonlight Keyboard

Moonlight Keyboard is a keyboard and mouse build of [Moonlight](https://moonlight-stream.org) for Android.
It is an open source client for NVIDIA GameStream and [Sunshine](https://github.com/LizardByte/Sunshine),
with an on-screen keyboard and mouse overlay for streaming on Android.

## Download

* [GitHub Releases](https://github.com/zadvik456/Moonlight-keyboard/releases) (APK)

## Features

* Translucent on-screen keyboard drawn over the stream, with white key labels and a see-through fill.
* Multi-touch support: each finger is tracked on its own.
* Taps in the gaps between keys still hit the nearest key.
* Modifier keys are sent on first press and released when the last key lifts.
* A WIN key (`KEYCODE_META_LEFT`) is included, between ALT and TAB.
* An edge mouse control box with a mouse pad, left/right click buttons and a scroll area.
* The keyboard and mouse box use the same see-through style.
* The keyboard and mouse box can be used at the same time.
* The mouse box moves above the keyboard when the keyboard is shown.
* The last connected host is remembered and can be restored after a reinstall.
* Each client uses its own unique ID instead of a shared one.
* Stream audio focus is requested while streaming and released when the stream ends.

## Building

* Install Android Studio and the Android NDK.
* Run `git submodule update --init --recursive` from within `moonlight-android/`.
* In `moonlight-android/`, create a file called `local.properties`.
* Add an `ndk.dir=` property to `local.properties` and set it to your NDK directory.
* Build the APK with:

```
JAVA_HOME=/path/to/jbr ./gradlew assembleNonRootDebug --no-daemon
```

## Credits

* Moonlight by [Cameron Gutman](https://github.com/cgutman), [Diego Waxemberg](https://github.com/dwaxemberg), [Aaron Neyer](https://github.com/Aaronneyer), and [Andrew Hennessy](https://github.com/yetanothername).
* Moonlight Keyboard fork by [zadvik456](https://github.com/zadvik456).

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE).