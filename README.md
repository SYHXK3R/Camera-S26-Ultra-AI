# ZEISS Style Camera (Android)

A starter Android Studio project for Samsung Galaxy S26 Ultra and other Android devices.

## Features
- CameraX live preview and photo capture.
- Rear/front camera toggle.
- Automatic on-device ZEISS-inspired color rendering after capture.
- Gallery image import and automatic processing; the edited copy is saved separately.
- Saves output in `Pictures/ZeissStyleCamera`.

## Important limitation
This starter app does **not** contain Vivo's proprietary ZEISS imaging pipeline or a trained AI model. The automatic processing is a lightweight on-device color transform (restrained contrast, saturation, warm highlights and subtle cool shadows). It does not reproduce Vivo X300 Pro computational photography, depth segmentation, multi-frame night fusion, or Samsung's native camera processing. CameraX uses the camera capabilities exposed by Android; some S26 Ultra-specific lenses and controls may not be exposed identically to Samsung's stock Camera app.

## Build an APK
1. Install Android Studio (current stable) and Android SDK Platform 35.
2. Extract this ZIP.
3. Android Studio → **Open** → select the `ZeissStyleCamera` folder.
4. Allow Gradle sync and install any requested SDK components.
5. Connect the S26 Ultra with USB debugging enabled, or use an Android emulator.
6. Choose **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
7. Android Studio will show the APK location (normally `app/build/outputs/apk/debug/app-debug.apk`).

Use JDK 17 for Gradle.

## Project structure
- `app/src/main/java/.../MainActivity.kt` — camera, gallery import, saving and image processing.
- `app/src/main/res/layout/activity_main.xml` — app interface.
- `app/build.gradle.kts` — Android and CameraX dependencies.

## Next development steps
For a more advanced version, add face-aware skin protection, portrait depth segmentation, exposure/white-balance controls, RAW capture where supported, and a TensorFlow Lite / MediaPipe model. These require device testing and additional model assets.
