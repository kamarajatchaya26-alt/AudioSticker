# Audio Sticker – build & install

## Requirements
- Android Studio Koala (2024.1) or newer (bundles JDK 17), with Android SDK Platform 34
- Internet access for the first Gradle sync (downloads Gradle 8.7 + dependencies)

## Build the APK in Android Studio
1. File > Open... and choose the `AudioSticker` folder. Wait for "Gradle sync" to finish.
2. Build > Build Bundle(s) / APK(s) > Build APK(s).
3. Studio shows a "locate" link; the file is `app/build/outputs/apk/debug/app-debug.apk`.

## Build from the command line
    # JDK 17 and ANDROID_HOME (Android SDK, platform 34 + build-tools) must be set
    ./gradlew assembleDebug          # -> app/build/outputs/apk/debug/app-debug.apk
    ./gradlew assembleRelease        # -> app/build/outputs/apk/release/app-release.apk (signed with the debug key)

## Install on a phone
- USB: enable Developer options + USB debugging, then `adb install -r app/build/outputs/apk/debug/app-debug.apk`
- Or copy the APK to the phone, open it from Files, and allow "Install unknown apps" for that app.

## Notes
- Sharing: WhatsApp gets an .m4a audio file; Instagram gets an MP4 (cover art + audio). Neither app has native audio stickers.
- Video export draws frames in real time, so it takes about as long as the clip (limit 90 s).
- Save-to-gallery for video needs Android 10+. On older versions use "Other apps – video" and save from the share sheet.
