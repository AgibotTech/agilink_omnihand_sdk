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
| `OmniHand.apk` | Installable debug sample |
| `sample/` | Complete Java project with Gradle Wrapper, dependencies, AAR and sources |
| `README.md` / `README_zh_cn.md` | English / Chinese guides |

ABIs included in this package: **arm64-v8a**. The default `arm64-v8a` targets ARM64
Android devices. Emulators and other architectures need a package containing
the matching ABI.

## Included communication dependencies

- **HCANFD Mini-I / Mini-II use the SDK's direct USB backend.** C++ handles
  HCAN framing and initialization; Java handles Android USB ownership and raw I/O.
  The vendor `libcanbus-release.aar` and Kotlin runtime are not required.
- **USB serial drivers are embedded too**, using `usb-serial-for-android` 3.9.0.
  Its default probe table supports CDC ACM, FTDI, CP210x, CH34x, PL2303 and other
  supported devices. Do not add a second copy of that library. Its MIT license
  is included at `assets/licenses/usb-serial-for-android.txt` in the AAR.
- The AAR includes `libomnihand_android.so`, `libomnihand.so`,
  `libagilink_logger.so` and `libc++_shared.so`. No manual native library copy is
  required.
- The sample APK already includes all SDK runtime dependencies. No vendor HCAN
  AAR, Kotlin runtime or extra USB serial dependency is needed.

Device access uses Android USB Host APIs. The Android device must support USB Host
/ OTG, and the application needs permission to access the selected USB device.
USB-to-RS485 adapters must switch transmit/receive direction automatically;
the SDK does not drive RTS for manual direction control.

HCAN detection checks VID/PID `A8FA:8598` and verified Mini-I / Mini-II
interface/endpoint layouts before assigning HCAN-only indices. Hubs and serial
adapters cannot shift these indices. Scanning opens no device and requests no
permission. Opening also checks the controller clock and model. Failed startup
releases the claimed interface; closing the final channel releases the physical
USB handle. Control commands are never automatically replayed.

## Try the sample APK

1. Install `OmniHand.apk` on Android 8.0 / API 26 or later.
2. Connect HCAN or a USB serial adapter over USB / OTG to the powered hand.
3. Select the full product name and hand side. Click the small refresh icon beside
   the device dropdown, then select an HCAN channel or serial port. Adapter indices, channels and port
   paths are taken from the result; no manual addressing is needed.
4. Select H3L S/M directly in the product dropdown, or USB / RS485 protocol for O10 serial. The sample has no
   hand device ID input: it passes `0` for C++ product default/discovery behavior.
5. Click **Connect**. Accept the USB permission dialog if prompted; connection
   continues automatically after approval.
6. Click a gesture card to send it, or open Tactile to view live points.
7. Click **Disconnect** when finished. Removal closes the affected connection;
   after replugging, scan and select the device again.

The sample defaults to the right hand. Connecting or selecting a product sends
no motion commands; gesture cards send only when clicked. H3L-M has no preset
cards. Scanning is disabled while connected to preserve active adapter mappings.
After connecting, the sample displays the model, firmware, hardware, voltage, DOF,
device ID and serial number on separate lines. Missing fields show Unavailable.
Hand side remains selectable without reconnecting or sending motion commands.
Compact gesture cards are arranged three per row.

The app is named **OmniHand**, uses the AGILINK logo, and has five bottom tabs:
Connection, Control, Gestures, Tactile and Settings. The compact connection page combines
full product names (including H3L S/M), a device dropdown with a small refresh icon,
a single Connect/Disconnect button and device information. Model, firmware,
hardware, voltage, DOF, device ID and serial number each occupy one line.
Products supporting broadcast discovery query the ID before reading vendor information.
Field labels use a secondary color and values use the primary text color. O10/H3L
IDs include the discovered private ID in parentheses.
Settings switches Chinese/English and Light/Dark in place, persists both choices,
and keeps the current USB connection alive.

Control lays out each axis in one row: axis name, slider, editable target and actual position.
Press Done/Enter to send a numeric target. Actual positions update every 300 ms while this
page is visible in the foreground; feedback never overwrites edited targets or a loaded action.
Busy ticks are skipped without building a request backlog. Slider limits come from
`getJointMotorPositionRange(axis)`, which reuses the C++ SDK bounds. Dragging sends at most
one command every 80 ms and retains only the latest pending value for each axis on a slow link.
All requests use the shared device worker. Leaving the page, backgrounding, changing the hand
side or disconnecting clears pending commands; a request already running finishes normally.
Selecting an action sends its complete target vector, including selecting the same action again.
Refreshing the list, saving an action and restoring the selection do not send commands.
Save records all slider targets locally, grouped by product/model, hand side and motor count.
Saving the same name overwrites it. Unknown axes display “—” and cannot be saved as zeros;
read positions successfully or explicitly set every axis first.
OmniPicker 2025 uses 0–100% opening through `controlOp1`, with the same motion parameters
as the C++ presets. It has no read-only position query, so entering the page sends no command;
its actual position is updated only from replies to explicit control commands.

Pages omit repeated tab titles and product/hand labels. Gestures shows only cards.
Settings includes a system log with Traffic/Copy/Clear for communication details, SDK warnings/errors
and app exceptions, bounded to 200 entries / 65536 characters. Traffic is off by default; enable it
to log CAN IDs / serial ports, SND/RCV, hex data and SDK event timestamps. The selection is retained
across reconnects, app restarts and language/theme changes. Disabling Traffic stops new frame details;
existing entries and warning/error logging are retained.
Its request interval is 5 ms and receive timeout is 250 ms. Send timeouts match Toolbox:
100 ms for HCAN and 20 ms for serial. Applications can use
`OmniHand.setLogListener(...)`; this runs on the logging thread, so post UI updates
and do not call device methods from the callback.

Position and tactile polling share one 300 ms timer: Control reads positions, Tactile
reads raw tactile data, and the other tabs do not poll. The tactile page
reads immediately on entry, then polls every 300 ms with no interval setting.
Ticks are skipped while a read or another device operation is active, without a
request backlog. Leaving the page stops future reads; an active synchronous read
finishes normally. Failed reads retry on subsequent ticks without a manual refresh button.
The view follows Toolbox's dual-hand tactile overview: neutral sensor contours with
soft contact heat, rather than separate point dots. It fits the five fingertips and
palm/dorsum into one screen in either orientation, using larger surfaces and less
space between fingers. The overview covers O10, H3L, H3UM T1.3/T1.5 and OP3 raw data.
H3UM T1.5 keeps fingertip/finger-pad and upper/lower palm sheets separate; OP3 labels
its two surfaces A/B. All supported products show waiting surfaces before receiving data.
O12 also shows neutral fingertip/palm contours, without measurements. H3UM defaults
to the T1.5 two-part surfaces; received raw data selects the actual layout.
The thumb surface is larger than the other fingertips. Every region centers its name
on the first line and its reading on the second line. O10 values use the protocol's 1g unit and
show totals such as `123g`, without a `sum` label or Σ. Other products show sums
of the selected raw component or per-point magnitude;
waiting surfaces have no sum. O10 uses Toolbox's protocol coordinates and hand-side
mirroring for all 268 raw values. Waiting surfaces have no measured value; failed
reads clear stale heat. Three-axis data offers X/Y/Z/magnitude. Android binds only raw
tactile data and point metadata, without force or O12 channel interfaces. O12 and
OP1 have no usable raw point-array implementation in the current C++ SDK.
If metadata queries fail, the sample attempts a raw read with an existing SDK point map.
O10 uses a fixed 0–255 raw color range; other products scale to the current frame.
Raw values are not converted to pressure units.
O10 attempts raw queries over HCAN, RS485 and USB; availability follows the SDK
and firmware's actual response. Empty or failed reads keep waiting contours,
clear stale readings and allow subsequent polling attempts.

## Build the complete sample project

`sample/` includes Gradle 7.6.6 / AGP 7.4.2 configuration and SDK/Vision Maven
publications in `sample/maven/`. Gradle resolves both coordinates locally and
loads their transitive dependencies from POM metadata. Copy the directory on
its own to build it without SDK or Vision source, NDK or CMake.

Install JDK 11, Android SDK Platform 34 and Build Tools 33.0.2, then configure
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
├── maven/com/agilink/            SDK and Vision AAR/POM/module metadata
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
with [GestureCatalog.java](sample/src/main/java/com/agilink/omnihand/sample/GestureCatalog.java)
and [AndroidManifest.xml](sample/src/main/AndroidManifest.xml).

Reuse the whole `sample/src/main/` directory, including Java, layouts, icons and
translation resources. `TactileFrame.java` and `TactileView.java` implement the
tactile data model and canvas. The sample package is
`com.agilink.omnihand.sample`: use that namespace / applicationId, or adapt the
Activity package and Manifest to your application.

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

Use this Maven dependency instead of adding the standalone SDK AAR. Apply the
same Android / Java 11 configuration as above. No vendor HCAN AAR or Kotlin
runtime dependency is required.

## Java lifecycle

**Scan → select a channel or port → USB permission → connect → read/write → close.**

1. Call `OmniHand.scanDevices(context)` on a worker to obtain `ScannedDevice[]`.
   Each item is one CAN FD channel or serial port; `transport` distinguishes
   HCAN and SERIAL when both are attached.
2. Call `UsbManager.requestPermission(device, pendingIntent)` with the selected
   result's `usbDevice`.
3. Wait for the broadcast with `EXTRA_PERMISSION_GRANTED == true`, then open
   the hand on a worker.
4. Reuse that connection. Schedule `close()` on the worker when disconnecting,
   leaving the Activity or receiving a USB detach event.

See `requestPermission()` and `receiver` in the sample for the complete USB
flow. Put the following members in an Activity and pass the selected,
authorized result to read once and close the connection:

```java
import android.util.Log;
import com.agilink.omnihand.OmniHand;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

private final ExecutorService communicationWorker = Executors.newSingleThreadExecutor();

private void readPositions(OmniHand.ScannedDevice device) {
  communicationWorker.execute(() -> readPositionsOnWorker(device));
}

private void readPositionsOnWorker(OmniHand.ScannedDevice device) {
  try (OmniHand hand =
      OmniHand.open(
          getApplicationContext(),
          OmniHand.Product.OMNIHAND_2025,
          OmniHand.Hand.RIGHT,
          0,
          device)) {
    short[] positions = hand.getAllJointMotorPositions();
    Log.i("OmniHand", "Motor positions: " + Arrays.toString(positions));
  } catch (Exception error) {
    Log.e("OmniHand", "Read positions failed", error);
  }
}
```

`open` takes the Context, product, hand side, hand device ID and scanned result.
Select `Hand.LEFT` or `Hand.RIGHT`. Serial defaults to RS485; O10 direct USB uses
`open(..., device, OmniHand.SerialMode.USB)`. For H3L-M use
`open(context, OmniHand.H3LModel.H3L_M, hand, id, device)`.
USB enumeration cannot infer the hand product or its serial protocol.
Opening a connection does not send a motion command.

`ScannedDevice.id` can preserve selection during the current USB attachment;
`displayName` uses `HCAN CH0 /dev/…` or `serial Port0 /dev/…`. Serial entries always
include the port number to distinguish ports on the same USB device.
`permissionGranted` is a scan-time snapshot, so
check `UsbManager` again after authorization. Close removed devices and rescan
after replugging. A new HCAN enumeration invalidates older results to prevent
opening a different adapter through a stale index. Adapter mappings refresh
only after all HCAN channels close. The existing `scanHcan` / `openHcan` and
`scanSerial` / `openSerial` APIs remain available for separate backend access.

On the same worker, call `hand.setHandType(OmniHand.Hand.LEFT)` or `RIGHT` to
update the SDK's hand-side interpretation and kinematics after connecting.
This reuses the connection and sends no motion command.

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
| OP3 | `OMNIPICKER_3` |
| OP1 | `OMNIPICKER_2025` |

Numeric values match C++ `ProductType`. H3L defaults to S. For M,
replace the product parameter of `openHcan` with `OmniHand.H3LModel.H3L_M`;
use `OmniHand.H3LModel.H3L_S` to select S explicitly.

| Operation | Java method |
| --- | --- |
| Device information | `getVendorInfo()`, `getDeviceInfo()`, `getMotorCount()` |
| All-axis position query/control | `getAllJointMotorPositions()`, `setAllJointMotorPositions(short[])` |
| Inclusive position bounds (1-based axis, excluding OP1) | `getJointMotorPositionRange(axis)` |
| Timestamped positions | `getAllPositionsWithTimestamp()`, `setAllPositionsWithTimestamp(short[])` |
| Active joint angles | `getAllActiveJointAngles()`, `setAllActiveJointAngles(double[])` |
| Tactile data | `initTactilePointsMap()`, `getAllTactileSensorDataRaw()` |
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

## Vision sample

The sample also includes a Vision tab. CameraX acquisition belongs to the sample;
the `sample/maven/com/agilink/omnihand-vision-android/` publication provides local recognition,
seven-pose calibration and O10 / H3L S angle mapping. Both AARs and all required
Gradle dependencies are included in the standalone sample project. The device
SDK AAR remains independent of Vision and CameraX. Preview does not require a
connected hand. Following starts automatically while Vision is visible and the
hand is connected with a valid calibration. It pauses during calibration and
stops when leaving the page or backgrounding the app. See
[sample guide](sample/README.md) for the camera workflow.
The sample includes small offline O10 / H3L S models for both hands, rendered
with platform OpenGL ES. They show mapped target poses and add no dependency
to either AAR. The page displays confidence, FPS and latency, with a single
calibration button advancing through Steps 1–7.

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
| Duplicate USB serial classes | Remove a separately included `usb-serial-for-android` dependency |
| `UnsatisfiedLinkError` | Match the phone/emulator ABI and include all packaged native libraries |
| No HCAN found | Check USB Host / OTG, cables, power and adapter connection |
| No USB serial port found | Check OTG/cables and whether the chip is in the driver's default probe table |
| USB permission denied | Wait for a successful permission broadcast before opening; check permission again after reconnection |
| UI-thread exception or frozen Activity | Move synchronous device operations to a worker |
| Requests time out | Check product, hand side, device ID, channel, CAN wiring and hand power |
| Adapter indices change after hot-plugging | Close every channel, rescan and select the adapter again |
