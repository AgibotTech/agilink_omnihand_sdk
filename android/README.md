# OmniHand Android SDK 1.1.12 (Java)

[中文说明](README_zh_cn.md)

This Android distribution exposes `com.agilink.omnihand.OmniHand` and reuses the
C++ product protocols over HCAN, USB serial and USB-to-RS485. HCAN supports O10,
O12, H3L S/M, H3UM, OP3 and OP1. Serial availability is listed below.

| Product | Serial mode | Baud rate |
| --- | --- | --- |
| O10 | `SerialMode.USB` or `SerialMode.RS485` | 460800 |
| H3L S/M, OP3 | `SerialMode.RS485` | 460800 |
| OP1 | `SerialMode.RS485` | 115200 |
| O12, H3UM | No serial factory; use HCAN | — |

Serial uses 8 data bits, no parity and 1 stop bit. USB/RS485 selects the product
wire protocol; both access devices through Android USB Host. No `/dev/tty*`
access or root permission is required.

## Package contents

| File or directory | Purpose |
| --- | --- |
| `omnihand-android-1.1.12.aar` | SDK for application integration |
| `maven/` | Local Maven repository, dependency metadata and sources JAR |
| `omnihand-sample.apk` | Installable debug sample |
| `sample/` | Complete Java project with Gradle Wrapper, dependencies, AAR and sources |
| `README.md` / `README_zh_cn.md` | English / Chinese guides |

ABIs included in this package: **arm64-v8a**. The default `arm64-v8a` targets ARM64
Android devices. Emulators and other architectures need a package containing
the matching ABI.

## Included communication dependencies

- **All vendor HCAN Java/Kotlin classes are embedded in the AAR.** Do not add
  `libcanbus-release.aar` separately: it would duplicate these classes.
- **USB serial drivers are embedded too**, using `usb-serial-for-android` 3.9.0.
  Its default probe table supports CDC ACM, FTDI, CP210x, CH34x, PL2303 and other
  supported devices. Do not add a second copy of that library. Its MIT license
  is included at `assets/licenses/usb-serial-for-android.txt` in the AAR.
- The AAR includes `libomnihand_android.so`, `libomnihand.so`,
  `libagilink_logger.so` and `libc++_shared.so`. No manual native library copy is
  required.
- **The Kotlin runtime is an external dependency.** Direct AAR integration must
  declare `org.jetbrains.kotlin:kotlin-stdlib:2.3.20`. Maven integration declares
  it automatically. Your application can use Java throughout; no Kotlin compiler
  plugin is required.
- The sample APK already contains the SDK, HCAN classes and runtime dependencies.

Device access uses Android USB Host APIs. The Android device must support USB Host
/ OTG, and the application needs permission to access the selected USB device.
USB-to-RS485 adapters must switch transmit/receive direction automatically;
the SDK does not drive RTS for manual direction control.

## Try the sample APK

1. Install `omnihand-sample.apk` on Android 8.0 / API 26 or later.
2. Connect HCAN or a USB serial adapter over USB / OTG to the powered hand.
3. Select the product, hand side and transport, click **Scan devices**, then select a port.
4. Select S/M for H3L. Enter the HCAN channel and hand device ID. Channels are
   zero-based; device ID `0` uses the C++ product default/discovery behavior.
5. Click **Grant USB permission** and accept the Android permission dialog.
6. Click **Connect**, then read positions (or device information for OP1).
7. Click **Disconnect** when finished.

The sample defaults to the right hand and demonstrates scanning, authorization,
reading and disconnecting. It sends no motion commands automatically.

## Build the complete sample project

`sample/` includes Gradle 7.6.6 / AGP 7.4.2 configuration, the SDK AAR in
`sample/libs/` and the Kotlin runtime dependency declaration. Copy the directory
on its own to build it without the SDK source, NDK or CMake.

Install JDK 11, Android SDK Platform 33 and Build Tools 33.0.2, then configure
`JAVA_HOME` and `ANDROID_HOME`. On Windows run:

```bat
cd sample
gradlew.bat --no-daemon assembleDebug
```

On Linux / macOS, run `sh gradlew --no-daemon assembleDebug` in `sample/`.
The APK is written to `sample/build/outputs/apk/debug/`.

Alternatively, open `sample/` directly in Android Studio, select JDK 11 as the
Gradle JDK, sync and run. Configure the SDK through the IDE or the sample's
`local.properties`. See [sample/README.md](sample/README.md) for project details.

```text
sample/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradlew / gradlew.bat
├── gradle/wrapper/
├── libs/omnihand-android-1.1.12.aar
└── src/main/
```

## Option 1: Add the AAR directly

### Configure the application

Copy `omnihand-android-1.1.12.aar` into `app/libs/`. Merge the following
into the application module's **`app/build.gradle`**:

```groovy
android {
    compileSdk 33
    defaultConfig {
        minSdk 26
    }
    compileOptions {
        sourceCompatibility JavaVersion.VERSION_11
        targetCompatibility JavaVersion.VERSION_11
    }
    packagingOptions {
        jniLibs {
            useLegacyPackaging true
        }
    }
}

dependencies {
    implementation files('libs/omnihand-android-1.1.12.aar')
    implementation 'org.jetbrains.kotlin:kotlin-stdlib:2.3.20'
}
```

This is **Groovy build configuration** for `.gradle` files. The SDK API and
sample use Java. Include `mavenCentral()` in the application's dependency
repositories to resolve the Kotlin runtime.

The verified JDK 11 build uses Gradle 7.6.6, Android Gradle Plugin 7.4.2, Android
SDK 33 and Build Tools 33.0.2. Applications may use their own compatible build
configuration. **Consuming this prebuilt AAR requires no NDK or CMake.**

`useLegacyPackaging` makes older plugins compress native libraries for
extraction during installation, supporting 16 KB devices with this package's
16 KB aligned native libraries. AGP 8.5.1 and later can directly align
uncompressed native libraries.

### Reuse the sample code in your application

The complete Activity is
[MainActivity.java](sample/src/main/java/com/agilink/omnihand/sample/MainActivity.java),
with an accompanying [AndroidManifest.xml](sample/src/main/AndroidManifest.xml).

Copy these into a Java Android application. The sample package is
`com.agilink.omnihand.sample`: use that namespace / applicationId, or adapt the
Activity package and Manifest to your application. The UI is created in Java;
no layout or image resources need to be copied.

The SDK Manifest already declares USB Host, and Gradle merges it into the app:

```xml
<uses-feature android:name="android.hardware.usb.host" android:required="true" />
```

## Option 2: Use the local Maven repository

Add the absolute path of this package's `maven/` directory to the existing
repository configuration in **`settings.gradle`**. For example, on Windows use
`D:/SDK/android/maven`:

```groovy
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri('/absolute/path/to/android/maven') }
    }
}
```

Then add to **`app/build.gradle`**:

```groovy
dependencies {
    implementation 'com.agilink:omnihand-android:1.1.12'
}
```

Maven metadata declares the Kotlin runtime, so add neither the standalone SDK
AAR nor the vendor HCAN AAR. Apply the same Android / Java 11 configuration as
above. The local repository contains OmniHand artifacts and dependency
metadata; resolving the Kotlin runtime initially requires Maven Central access
or a populated Gradle cache.

## Java lifecycle

**Scan → select HCAN → obtain USB permission → connect → read/write → close.**

1. Call `OmniHand.scanHcan(context)` on a worker to obtain `HcanAdapter[]`.
2. Call `UsbManager.requestPermission(device, pendingIntent)` with the selected
   adapter's `usbDevice`.
3. Wait for the broadcast with `EXTRA_PERMISSION_GRANTED == true`, then open
   the hand on a worker.
4. Reuse that connection. Schedule `close()` on the worker when disconnecting,
   leaving the Activity or receiving a USB detach event.

See `requestPermission()` and `receiver` in the sample for the complete USB
flow. Put the following members in an Activity and pass the selected,
authorized adapter to read once and close the connection:

```java
import android.util.Log;
import com.agilink.omnihand.OmniHand;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

private final ExecutorService communicationWorker = Executors.newSingleThreadExecutor();

private void readPositions(OmniHand.HcanAdapter adapter) {
  communicationWorker.execute(() -> readPositionsOnWorker(adapter));
}

private void readPositionsOnWorker(OmniHand.HcanAdapter adapter) {
  try (OmniHand hand =
      OmniHand.openHcan(
          getApplicationContext(),
          OmniHand.Product.OMNIHAND_2025,
          OmniHand.Hand.RIGHT,
          0,
          adapter.index,
          0)) {
    short[] positions = hand.getAllJointMotorPositions();
    Log.i("OmniHand", "Motor positions: " + Arrays.toString(positions));
  } catch (Exception error) {
    Log.e("OmniHand", "Read positions failed", error);
  }
}
```

`openHcan` takes the Context, product, hand side, hand device ID, adapter index
and channel, in that order. Select `Hand.LEFT` or `Hand.RIGHT`. Opening a
connection does not send a motion command.

For ongoing control, keep and reuse the `OmniHand` instance on your worker.
Connection, queries, control, OTA and closing are synchronous; keep them off the
UI thread. Calls are serialized per instance. `close()` waits for the active
call and receive thread to finish. Shut down your worker after closing the hand.

## USB serial / RS485 integration

On a worker, call `OmniHand.scanSerial(context)` and select a `SerialAdapter`.
As with HCAN, request USB permission for `adapter.usbDevice` before opening on
the worker:

```java
try (OmniHand hand =
    OmniHand.openSerial(
        getApplicationContext(),
        OmniHand.Product.OMNIHAND_2025,
        OmniHand.Hand.RIGHT,
        0,
        adapter,
        OmniHand.SerialMode.RS485)) {
  short[] positions = hand.getAllJointMotorPositions();
  Log.i("OmniHand", "Motor positions: " + Arrays.toString(positions));
}
```

Handle connection and communication exceptions on the worker; the packaged
sample Activity contains the complete flow. For O10 direct USB, select
`SerialMode.USB`. To select H3L M, use the model overload:

```java
OmniHand hand = OmniHand.openSerial(
    context, OmniHand.H3LModel.H3L_M, OmniHand.Hand.RIGHT, 0, adapter);
```

Use the scanned port; `portIndex` distinguishes multiple ports on one device.
A port cannot be opened twice. Close before switching transports. After USB
detachment, close, rescan and request permission again. Do not automatically
switch products or protocols to retry a failed open.

Reuse the synchronous queries, control, interval and timeout methods. OP1 uses
`controlOp1(...)` for control and `getOp1DeviceInfoText()` for information.
There is no Java receive worker: O10, H3L and OP3 reuse the native receive thread
with bounded blocking USB reads; OP1 performs I/O on the caller's worker.

O10, H3L and OP3 reuse their C++ serial OTA through `updateFirmware(...)`.
OP1 RS485 has no OTA implementation. USB re-enumeration during an upgrade may
require renewed Android USB permission, so automatic reconnection is not
guaranteed. A USB-to-RS485 adapter remaining attached avoids hand-side USB
re-enumeration. Validate communication, detachment and OTA on the Android target.

## Products and common operations

| Product | `OmniHand.Product` |
| --- | --- |
| O10 | `OMNIHAND_2025` |
| O12 | `OMNIHAND_PRO_2025` |
| H3L | `OMNIHAND_3_LITE` |
| H3UM | `OMNIHAND_3_ULTRA_M` |
| OP3 | `OMNI_PICKER_3` |
| OP1 | `OMNI_PICKER_2025` |

Names and numeric values match C++ `ProductType`. H3L defaults to S. For M,
replace the product parameter of `openHcan` with `OmniHand.H3LModel.H3L_M`;
use `OmniHand.H3LModel.H3L_S` to select S explicitly.

| Operation | Java method |
| --- | --- |
| Device information | `getVendorInfo()`, `getDeviceInfo()`, `getMotorCount()` |
| All-axis position query/control | `getAllJointMotorPositions()`, `setAllJointMotorPositions(short[])` |
| Timestamped positions | `getAllPositionsWithTimestamp()`, `setAllPositionsWithTimestamp(short[])` |
| Active joint angles | `getAllActiveJointAngles()`, `setAllActiveJointAngles(double[])` |
| Tactile data | `initTactilePointsMap()`, `getAllTactileSensorDataRaw()` |
| O12 tactile data | `getO12TactileSensorData(OmniHand.Finger)` |
| OP1 control | `controlOp1(position, velocity, force, acceleration, deceleration)` |
| Communication settings | `setRequestInterval(ms)`, `setFrameRecvTimeout(ms)`, `setFrameSendTimeout(ms)` |
| Hand OTA (product/transport dependent) | `updateFirmware(path, listener)` |

Units, replies, failure values and feature availability follow the corresponding
C++ product API. Supply motor indices and arrays in the product's motor order;
initialize the tactile point map before querying tactile data. Select operations
supported by the product and firmware; OP1 has its own control operation.

Complete Java declarations and comments are in the
[sources JAR](maven/com/agilink/omnihand-android/1.1.12/omnihand-android-1.1.12-sources.jar),
which can be attached as Sources in an IDE. Internal calibration, pass-through,
H3UM motor diagnostics, node scanning, motor OTA and configured motor
speed/acceleration/deceleration maintenance are excluded from the public API.

## OTA

On the communication worker, call `hand.updateFirmware(path, listener)` on the
existing connection. It returns the final `OtaErrorCode` value; `0` means success.
Use a local file readable by the app. Copy files obtained through content URIs
into application storage before passing their path.

`listener.onProgress(current, total, status)` runs synchronously on the caller's
worker. Return promptly and dispatch UI updates with `runOnUiThread(...)`.
Do not re-enter the device or close it from a callback. Availability depends on
the product and firmware.

## Troubleshooting

| Symptom | Check |
| --- | --- |
| Missing `kotlin.*` class | Direct AAR integration needs `kotlin-stdlib:2.3.20` |
| Duplicate HCAN classes | Remove a separately included `libcanbus-release.aar` or vendor JAR |
| Duplicate USB serial classes | Remove a separately included `usb-serial-for-android` dependency |
| `UnsatisfiedLinkError` | Match the phone/emulator ABI and include all packaged native libraries |
| No HCAN found | Check USB Host / OTG, cables, power and adapter connection |
| No USB serial port found | Check OTG/cables and whether the chip is in the driver's default probe table |
| USB permission denied | Wait for a successful permission broadcast before opening; check permission again after reconnection |
| UI-thread exception or frozen Activity | Move synchronous device operations to a worker |
| Requests time out | Check product, hand side, device ID, channel, CAN wiring and hand power |
| Adapter indices change after hot-plugging | Close every channel, rescan and select the adapter again |
