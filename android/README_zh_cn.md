# OmniHand Android SDK 1.1.12（Java）

[English](README.md)

本目录是 Android 发布包。Java 入口为 `com.agilink.omnihand.OmniHand`，复用 C++
产品协议，支持 HCAN、USB 串口和 USB 转 RS485。HCAN 支持 O10、O12、H3L S/M、
H3UM、OP3、OP1；串口支持范围见下表。

| 产品 | 串口模式 | 波特率 |
| --- | --- | --- |
| O10 | `SerialMode.USB` 或 `SerialMode.RS485` | 460800 |
| H3L S/M、OP3 | `SerialMode.RS485` | 460800 |
| OP1 | `SerialMode.RS485` | 115200 |
| O12、H3UM | 当前未提供串口入口，使用 HCAN | — |

串口统一使用 8 数据位、无校验、1 停止位。`USB` / `RS485` 选择产品线协议，
两者在 Android 上都通过 USB Host 访问；不直接打开 `/dev/tty*`，不需要 root。

## 发布包内容

| 文件或目录 | 用途 |
| --- | --- |
| `omnihand-android-1.1.12.aar` | 接入应用的 SDK |
| `maven/` | 同一 SDK 的本地 Maven 仓库，含依赖声明及源码 JAR |
| `omnihand-sample.apk` | 可直接安装的调试示例 |
| `sample/` | 完整 Java 示例工程，含 Gradle Wrapper、依赖配置、AAR 和源码 |
| `README.md` / `README_zh_cn.md` | 英文／中文使用说明 |

本包实际包含的 ABI：**arm64-v8a**。默认 `arm64-v8a` 用于 ARM64 Android 设备；
模拟器或其它架构需要使用包含对应 ABI 的发布包。

## 通信依赖是否需要另外提供

- **HCAN 厂商的 Java/Kotlin 类已全部包含在 AAR 中**，不要再添加
  `libcanbus-release.aar`，否则会产生重复类。
- **USB 串口驱动也已包含**，使用 `usb-serial-for-android` 3.9.0，支持其默认
  探测表中的 CDC ACM、FTDI、CP210x、CH34x、PL2303 等设备，无需另外添加该库。
  MIT 许可证随 AAR 保存在 `assets/licenses/usb-serial-for-android.txt`。
- AAR 已包含 `libomnihand_android.so`、`libomnihand.so`、`libagilink_logger.so`
  和 `libc++_shared.so`，无需自行复制这些原生库。
- **Kotlin 运行库是外部依赖**：直接添加 AAR 时，需要声明
  `org.jetbrains.kotlin:kotlin-stdlib:2.3.20`；通过本包的 Maven 仓库接入时自动声明。
  应用代码可以全部用 Java，无需 Kotlin 编译插件。
- 示例 APK 已包含运行所需的 SDK、HCAN 类和 Kotlin 运行库，可以直接安装。

通信后端通过系统 USB Host 接口访问设备。Android 设备需要支持
USB Host / OTG，并为应用授予该 USB 设备的访问权限。
USB 转 RS485 适配器须支持自动收发方向切换；本 SDK 不通过 RTS 手动切换方向。

## 先运行示例 APK

1. 在 Android 8.0 / API 26 及以上的设备上安装 `omnihand-sample.apk`。
2. 用 USB / OTG 连接 HCAN 或 USB 串口适配器，并接到已供电的灵巧手。
3. 选择产品、左右手及通信方式，点击 **Scan devices**，选择扫描到的端口。
4. H3L 选择 S/M 型号；填写 HCAN 通道和设备 ID。通道从 `0` 开始，设备 ID 为 `0` 时
   沿用 C++ SDK 的默认值或探测行为。
5. 点击 **Grant USB permission**，确认系统授权弹窗。
6. 点击 **Connect**，再点击读取按钮（OP1 读取设备信息，其余产品读取电机位置）。
7. 结束时点击 **Disconnect**。

示例默认选择右手，执行扫描、授权、读取和断开，不会自动发送运动指令。

## 构建完整示例工程

`sample/` 已配好 Gradle 7.6.6 / AGP 7.4.2，SDK AAR 位于 `sample/libs/`，Kotlin
运行依赖也已声明。该目录可以单独复制使用，无需 SDK 源码、NDK 或 CMake。

安装 JDK 11、Android SDK Platform 33 和 Build Tools 33.0.2，配置 `JAVA_HOME`
与 `ANDROID_HOME` 后，在 Windows 终端执行：

```bat
cd sample
gradlew.bat --no-daemon assembleDebug
```

Linux / macOS 在 `sample/` 中执行 `sh gradlew --no-daemon assembleDebug`。
APK 输出到 `sample/build/outputs/apk/debug/`。

也可以直接在 Android Studio 打开 `sample/`，将 Gradle JDK 设为 JDK 11，
同步后运行。SDK 路径也可以通过 IDE 或示例的 `local.properties` 配置。
完整工程说明见 [sample/README.md](sample/README.md)。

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

## 方式一：直接添加 AAR

### 1. 配置应用

将 `omnihand-android-1.1.12.aar` 复制到应用的 `app/libs/`。
在应用模块的 **`app/build.gradle`** 中合并以下配置：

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

这些是 `.gradle` 文件的 **Groovy 配置**，应用接口及示例仍使用 Java。
应用的依赖仓库需要包含 `mavenCentral()`，以解析 Kotlin 运行库。

已验证的 JDK 11 构建组合为 Gradle 7.6.6、Android Gradle 插件 7.4.2、
Android SDK 33 / Build Tools 33.0.2。应用也可以采用自己的兼容构建配置。
**接入已编译的 AAR 无需安装 NDK 或 CMake。**

`useLegacyPackaging` 让旧版插件压缩打包原生库，系统安装时解压，配合本包的
16 KB 对齐原生库支持 16 KB 页设备。AGP 8.5.1 及以上可直接对齐未压缩的原生库。

### 2. 在自己的应用中复用示例代码

完整 Activity 为
[MainActivity.java](sample/src/main/java/com/agilink/omnihand/sample/MainActivity.java)，
Manifest 参考 [AndroidManifest.xml](sample/src/main/AndroidManifest.xml)。

在 Java Android 应用中复制这两个文件；示例包名为
`com.agilink.omnihand.sample`。可将应用的 namespace / applicationId 配置为该包名，
或按自己的应用包名调整 Activity 的 `package` 和 Manifest。
界面由 Java 创建，无需复制布局或图片资源。

SDK Manifest 中已经声明 USB Host，Gradle 会将其合并到应用：

```xml
<uses-feature android:name="android.hardware.usb.host" android:required="true" />
```

## 方式二：使用本地 Maven 仓库

在项目的 **`settings.gradle`** 的现有配置中添加本包 `maven/` 的绝对路径。
Windows 路径可以写成 `D:/SDK/android/maven`：

```groovy
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri('/absolute/path/to/android/maven') }
    }
}
```

在 **`app/build.gradle`** 中添加：

```groovy
dependencies {
    implementation 'com.agilink:omnihand-android:1.1.12'
}
```

此时由 Maven 元数据引入 Kotlin 运行库，不再单独添加 SDK AAR 或 HCAN AAR。
其它 Android / Java 11 配置与前面相同。`maven/` 提供 OmniHand 构件和依赖声明；
Kotlin 运行库首次解析需要访问 Maven Central，或已存在于 Gradle 缓存中。

## Java 调用顺序

**扫描 → 选择 HCAN → USB 授权 → 连接 → 读写 → 关闭。**

1. 工作线程调用 `OmniHand.scanHcan(context)`，得到 `HcanAdapter[]`。
2. 对选中适配器的 `usbDevice` 调用
   `UsbManager.requestPermission(device, pendingIntent)`。
3. 收到 `EXTRA_PERMISSION_GRANTED == true` 的广播后，在工作线程连接。
4. 后续调用复用连接；断开、退出页面或 USB 拔出时，在工作线程调用 `close()`。

完整授权代码见示例的 `requestPermission()` 和 `receiver`。
下面的方法放在 Activity 内，在授权成功后传入选中的 `adapter`，读取一次后关闭：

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

`openHcan` 的参数依次为 Context、产品、左右手、灵巧手设备 ID、适配器索引、
通道号。左右手为 `Hand.LEFT` / `Hand.RIGHT`。连接本身不发送运动指令。

持续控制时，将 `OmniHand` 实例保存在工作线程中复用。不要放在 UI 线程读写；
连接、查询、控制、OTA 和关闭均为同步调用。同一实例会串行执行调用，`close()`
会等待当前调用及接收线程结束。销毁连接后，再关闭应用的工作线程。

## USB 串口／RS485 接入

先在工作线程调用 `OmniHand.scanSerial(context)`，选择返回的 `SerialAdapter`。
与 HCAN 相同，对 `adapter.usbDevice` 请求 USB 权限，授权成功后在工作线程打开：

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

以上代码放在工作线程，并处理连接或通信异常；完整流程见随包的示例 Activity。
O10 直连 USB 时将模式改为 `SerialMode.USB`。H3L M 使用型号重载：

```java
OmniHand hand = OmniHand.openSerial(
    context, OmniHand.H3LModel.H3L_M, OmniHand.Hand.RIGHT, 0, adapter);
```

端口号来自扫描结果，同一设备有多个串口时使用 `portIndex` 区分；同一端口不能
重复打开。切换 HCAN／串口前先关闭连接，USB 拔出后关闭、重新扫描并重新授权。
扫描与打开失败不应通过自动切换产品或协议来重试。

连接后沿用现有同步查询、控制、请求间隔和超时接口。OP1 使用 `controlOp1(...)`
控制，查询信息使用 `getOp1DeviceInfoText()`。接收不增加 Java 工作线程；O10、
H3L、OP3 复用 C++ 接收线程，以有界 USB 阻塞读取等待数据，OP1 在调用线程收发。

O10、H3L、OP3 的串口 OTA 复用对应 C++ 实现，调用同一 `updateFirmware(...)`；
OP1 RS485 没有 OTA 实现。设备若在 OTA 中重新枚举 USB，Android 可能需要重新授权，
原连接不能保证自动恢复。USB 转 RS485 适配器自身不重新枚举时，不存在这类手端
USB 重枚举问题。通信、断开及 OTA 仍需在目标 Android 设备验证。

## 产品与常用接口

| 产品 | `OmniHand.Product` |
| --- | --- |
| O10 | `OMNIHAND_2025` |
| O12 | `OMNIHAND_PRO_2025` |
| H3L | `OMNIHAND_3_LITE` |
| H3UM | `OMNIHAND_3_ULTRA_M` |
| OP3 | `OMNI_PICKER_3` |
| OP1 | `OMNI_PICKER_2025` |

枚举名称和数值与 C++ `ProductType` 一致。H3L 默认选择 S 型号；选择 M 时，
将 `openHcan` 的产品参数替换为 `OmniHand.H3LModel.H3L_M`，
显式选择 S 使用 `OmniHand.H3LModel.H3L_S`。

| 功能 | Java 方法 |
| --- | --- |
| 设备信息 | `getVendorInfo()`、`getDeviceInfo()`、`getMotorCount()` |
| 全轴位置查询／控制 | `getAllJointMotorPositions()`、`setAllJointMotorPositions(short[])` |
| 带时间戳的位置 | `getAllPositionsWithTimestamp()`、`setAllPositionsWithTimestamp(short[])` |
| 主动关节角 | `getAllActiveJointAngles()`、`setAllActiveJointAngles(double[])` |
| 触觉 | `initTactilePointsMap()`、`getAllTactileSensorDataRaw()` |
| O12 触觉 | `getO12TactileSensorData(OmniHand.Finger)` |
| OP1 控制 | `controlOp1(position, velocity, force, acceleration, deceleration)` |
| 通信参数 | `setRequestInterval(ms)`、`setFrameRecvTimeout(ms)`、`setFrameSendTimeout(ms)` |
| 整机 OTA（依产品与通信方式） | `updateFirmware(path, listener)` |

方法的单位、回复值、失败值和支持范围沿用对应的 C++ 产品接口。单轴参数及全轴
数组须按该产品的电机顺序传入；触觉调用先初始化点数映射。请按目标产品和固件
选择接口，OP1 使用自己的控制接口。

完整 Java 声明和注释位于
[源码 JAR](maven/com/agilink/omnihand-android/1.1.12/omnihand-android-1.1.12-sources.jar)，
可在 IDE 中作为 AAR 的 Sources 关联。内部校准、透传、H3UM 电机诊断、节点扫描、
电机固件升级和电机速度／加速度／减速度维护接口不在 Android 公开接口中。

## OTA

在工作线程对现有连接调用 `hand.updateFirmware(path, listener)`，返回最终
`OtaErrorCode` 数值，`0` 表示成功。固件路径必须是应用可读的本地文件；通过系统
文件选择器拿到内容 URI 时，先复制到应用存储再传入路径。

`listener.onProgress(current, total, status)` 在发起 OTA 的工作线程中同步调用。
回调及时返回，界面更新通过 `runOnUiThread(...)` 投递；不要在回调中重新调用
设备接口或关闭连接。具体可用性取决于产品及固件。

## 常见问题

| 现象 | 检查项 |
| --- | --- |
| 找不到 `kotlin.*` 类 | 直接 AAR 接入需声明 `kotlin-stdlib:2.3.20` |
| 出现重复 HCAN 类 | 移除另外引入的 `libcanbus-release.aar` 或其 JAR |
| 出现重复 USB 串口类 | 移除额外添加的 `usb-serial-for-android` 依赖 |
| `UnsatisfiedLinkError` | 确认发布包 ABI 与手机／模拟器一致，未排除上述原生库 |
| 扫描不到 HCAN | 检查 USB Host / OTG、线缆、供电和适配器连接 |
| 扫描不到 USB 串口 | 检查 OTG、线缆及芯片是否在驱动默认探测表中 |
| 无 USB 权限 | 请求权限并收到成功广播后再连接；重新插入后重新确认权限 |
| UI 线程异常或页面卡住 | 将同步设备操作提交到工作线程 |
| 连接后请求超时 | 核对产品、左右手、设备 ID、通道、CAN 接线及设备供电 |
| 热插拔后设备索引变化 | 关闭所有通道，重新扫描并选择适配器 |
