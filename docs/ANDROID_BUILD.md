# Android APK Build Guide

The Android project in `android-app/` uses:
- Kotlin `2.0.21`
- Jetpack Compose BOM `2024.10.01`
- Android Gradle Plugin `8.7.2`
- Gradle `8.9`
- `compileSdk = 35`, `targetSdk = 35`, `minSdk = 24`
- Java / Kotlin target: **JDK 17**

## Requirements

1. **JDK 17** (or JDK 21) installed and set as `JAVA_HOME`.
   - Note: Gradle 8.9 does **not** support JDK 25 yet; if your default `java` is JDK 25, point `JAVA_HOME` to a JDK 17 installation for building.
2. **Android SDK** containing:
   - `platform-tools`
   - `platforms;android-35`
   - `build-tools;35.0.0` (or `34.0.0`)
   - Set `ANDROID_HOME` (or create `android-app/local.properties` with `sdk.dir=C:\\path\\to\\Sdk`).

## Build via Android Studio (Easiest)

1. Open `d:\SpiderMan-Controller\android-app` in **Android Studio**.
2. Wait for Gradle sync to finish.
3. Click **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. The debug APK will be created at:
   ```
   android-app\app\build\outputs\apk\debug\app-debug.apk
   ```

## Build via Command Line

```powershell
cd d:\SpiderMan-Controller\android-app
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.x-hotspot"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
gradle assembleDebug
```

Verify the output file exists:

```powershell
Test-Path ".\app\build\outputs\apk\debug\app-debug.apk"
```

## Installing on Your Phone

```powershell
adb install -r ".\app\build\outputs\apk\debug\app-debug.apk"
```
