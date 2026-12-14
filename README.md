# airCAM

High-quality Android camera app built with **CameraX** and **Jetpack Compose** (Liquid Glass UI) that captures full-resolution photos and sends them straight to **Crop** or **11zon Image Compressor** (`imagecompressor.11zon.com`) — online or offline.

## Features

- **High-Quality Camera (`CameraScreen`)**
  - CameraX `CAPTURE_MODE_MAXIMIZE_QUALITY`, `ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY`, and `setJpegQuality(100)` with automatic EXIF orientation normalization.
  - Tap-to-focus & metering reticle, pinch-to-zoom + `1x` / `2x` / `3x` quick zoom, flash (`Auto` / `On` / `Off`), shutter timer (`Off` / `3s` / `10s`), `4:3 HQ` / `16:9` aspect toggle, rule-of-thirds grid, exposure compensation (`EV`) slider, front/rear camera switch, and gallery import.
- **Post-Capture Studio (`PostCaptureScreen`)**
  - Immediately previews the captured photo with pixel dimensions and file size (`width×height · size`), `Retake`, `Share`, `Save` to `Pictures/airCAM`, **Crop**, **Quick compress**, and **Open in 11zon Image Compressor**.
- **Interactive Crop (`CropScreen`)**
  - Full-resolution cropping with draggable corner/edge handles, pan support, aspect presets (`Free`, `1:1`, `4:3`, `3:4`, `16:9`, `9:16`, `3:2`), `Rotate 90°`, `Flip`, and `Reset`.
- **11zon Image Compressor — Online & Offline**
  - **11zon Web (`ZonWebScreen`)**: Embeds `https://imagecompressor.11zon.com/en/image-compressor/`, auto-loads your captured/cropped photo into `#zon-file-selection` via `ZonAndroidBridge` (plus a native file chooser fallback), and saves downloaded `blob:` / `data:` files directly to `Pictures/airCAM` or `Downloads/airCAM`.
  - **Quick Compressor (`NativeCompressScreen`)**: Offline 11zon-style compressor with **Slider (`1%–100%`, default `60%`)** and **Target size (`KB`)** modes (`20 KB`–`1 MB` or custom KB), `JPEG` / `PNG` / `WebP` formats, max-resolution cap, live Before/After size & reduction stats, Share, and Save.

## Tech Stack

- **Kotlin** + **Jetpack Compose** (Material 3 + Navigation 3)
- **CameraX** (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`)
- **AndroidX ExifInterface** & `MediaStore` / `FileProvider`
- `minSdk = 24` (Android 7.0+) · `targetSdk = 36` · `compileSdk = 36`

## Building Locally

Requires **JDK 21** and Android SDK Platform 36:

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

Signed release APK output: `app/build/outputs/apk/release/app-release.apk` (also published via GitHub Actions on push/tag).
