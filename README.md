# NLS-MT93 Product Label OCR App

Android application for the **Newland NLS-MT93** handheld terminal (Android 13+) that scans printed product labels using **CameraX** and **Google ML Kit Text Recognition (Latin, on-device/offline)**, extracts structured product fields dynamically, supports multiple labels in one photo, and stores confirmed records locally with Room.

## Architecture & Modules

All logic is separated under `app/src/main/java/com/newland/mt93/ocr/`:

- `camera/`
  - `CameraController.kt` — CameraX rear camera preview, tap-to-focus, torch toggle, and high-clarity capture.
  - `ImageCropper.kt` — EXIF orientation correction, memory-safe subsampling/resizing, and normalized/pixel cropping.
- `ocr/`
  - `MlKitOcrEngine.kt` — On-device Google ML Kit Latin text recognizer preserving block and line structure (runs off the main thread).
  - `MultiLabelDetector.kt` — Supports manual multi-crop boxes and automatic spatial clustering to isolate and OCR each label independently.
- `extraction/`
  - `LabelFieldExtractor.kt` — Configurable regex and line-context extraction for `Product Code`, `Quantity`, `Product Description`, `MRP`, `Packing Date`, and `Manufacturer`. Preserves `rawOcrText` without silently altering ambiguous characters (`O/0`, `I/1`, `S/5`).
- `model/` — `ProductLabelData`, `ExtractionConfig`, `OcrScanResult` (`OcrDocument`, `OcrBlock`, `OcrLine`).
- `data/` — Room entity, DAO, database, and repository (`ScannedRecord`, `AppDatabase`, `ScannedRecordRepository`).
- `ui/` — Jetpack Compose (Material 3) screens:
  - `ScanScreen.kt` (Screen 1: live preview, capture, retake, status banner, crop/multi-label overlay)
  - `ReviewScreen.kt` (Screen 2: editable fields, multi-label switcher, raw OCR text viewer, rescan, confirm & save)
  - `RecordsScreen.kt` (Screen 3: saved records list + full detail dialog)

## Build & Deployment Instructions (On Build/Test Machine)

> Note: This project was authored on a machine without JDK/Android SDK installed, so Gradle sync, unit tests, and APK compilation must be run on your Android Studio / SDK machine.

1. **Copy/clone** the `MT93 OCR App` directory to your build machine.
2. **Open in Android Studio** (Ladybug / Koala or newer with JDK 17 and Android SDK 35 installed) and let Gradle sync.
   - If your project does not yet have `gradlew` / `gradle-wrapper.jar`, Android Studio will generate/use its bundled Gradle wrapper automatically on sync.
3. **Run Unit Tests:**
   ```bash
   ./gradlew testDebugUnitTest
   ```
4. **Build Debug APK:**
   ```bash
   ./gradlew assembleDebug
   ```
5. **Deploy to Newland NLS-MT93:**
   - Enable **USB Debugging** in Developer Options on the NLS-MT93 and connect via USB.
   - Install via Android Studio **Run** or ADB:
     ```bash
     adb install -r app/build/outputs/apk/debug/app-debug.apk
     ```
6. **Testing Checklist on NLS-MT93:**
   - Grant Camera permission on first launch.
   - Test single-label capture, tap-to-focus, and crop box adjustment.
   - Test multi-label photo (both auto-detect and manual `+ Add Crop` boxes).
   - Verify blurry, low-light (use torch toggle), rotated, and partially obstructed labels, and confirm ambiguous characters (`O/0`, `I/1`, `S/5`) can be checked against the **Original OCR Text** panel before saving.
