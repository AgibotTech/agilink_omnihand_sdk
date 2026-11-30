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
| `OmniHand.apk` | 可直接安装的调试示例 |
| `sample/` | 完整 Java 示例工程，含 Gradle Wrapper、依赖配置、AAR 和源码 |
| `README.md` / `README_zh_cn.md` | 英文／中文使用说明 |

本包实际包含的 ABI：**arm64-v8a**。默认 `arm64-v8a` 用于 ARM64 Android 设备；
模拟器或其它架构需要使用包含对应 ABI 的发布包。

## 通信依赖是否需要另外提供

- **HCANFD Mini-I／Mini-II 使用 SDK 自己的 USB 后端**。C++ 负责 HCAN
  协议、初始化和帧解析，Java 负责 Android USB 资源与原始读写。
  不需要厂商的 `libcanbus-release.aar` 或 Kotlin 运行库。
- **USB 串口驱动也已包含**，使用 `usb-serial-for-android` 3.9.0，支持其默认
  探测表中的 CDC ACM、FTDI、CP210x、CH34x、PL2303 等设备，无需另外添加该库。
  MIT 许可证随 AAR 保存在 `assets/licenses/usb-serial-for-android.txt`。
- AAR 已包含 `libomnihand_android.so`、`libomnihand.so`、`libagilink_logger.so`
  和 `libc++_shared.so`，无需自行复制这些原生库。
- 示例 APK 已包含全部 SDK 运行依赖，可以直接安装；无需额外添加 HCAN AAR、
  Kotlin 运行库或 USB 串口库。

通信后端通过系统 USB Host 接口访问设备。Android 设备需要支持
USB Host / OTG，并为应用授予该 USB 设备的访问权限。
USB 转 RS485 适配器须支持自动收发方向切换；本 SDK 不通过 RTS 手动切换方向。

## 先运行示例 APK

1. 在 Android 8.0 / API 26 及以上的设备上安装 `OmniHand.apk`。
2. 用 USB / OTG 连接 HCAN 或 USB 串口适配器，并接到已供电的灵巧手。
3. 选择产品全称、左右手，点击设备下拉框右侧的小刷新图标。HCAN 通道和串口端口
   会一起列在下拉框中，选择一项即可，无需填写适配器索引、通道号或串口路径。
4. H3L 的 S/M 型号直接在产品下拉框选择；O10 串口选择 USB / RS485 协议。示例不需要输入设备 ID，
   固定传 `0`，沿用 C++ SDK 的产品默认值或探测行为。
5. 点击 **连接 / Connect**，需要权限时会弹出 USB 授权框，同意后自动继续连接。
6. 在手势页点击卡片发送动作，或在触觉页查看实时点阵。
7. 结束时点击 **断开 / Disconnect**。拔出设备会关闭对应连接，重新插入后重新扫描连接。

示例默认右手，连接及切换产品不会自动发送动作。控制页、手势页可主动控制设备；
标定有效且设备已连接时，进入视觉页会自动跟随，标定期间暂停。
H3L-M 暂无适用的预设手势。连接期间扫描按钮禁用，避免改变正在使用的设备映射。
连接后逐行显示型号、固件版本、硬件版本、电压、自由度、设备 ID 和序列号，
字段名用灰色、数值用主文字色；O10／H3L 显示 `标准 ID (私有 ID)`。
支持广播发现的产品先查询 ID，未取得的字段显示“未获取”。
左右手在连接后仍可切换，复用当前连接且不发送动作。紧凑手势卡片每行三张。

应用名称为 **OmniHand**，图标使用 AGILINK logo。底部导航为“设置、控制、手势、触觉、视觉、日志”：

- 设置：产品全称、左右手、扫描设备下拉框、小刷新图标、连接／断开按钮、设备信息及语言／外观切换。
- 控制：每轴一行，依次为轴号、滑杆、设置数字、实际位置；支持保存动作和下拉执行。
- 手势：只显示手势卡片。
- 触觉：参考 Toolbox 双手触觉概览，以传感器轮廓和热区显示 raw 数据；三轴可选择 X、Y、Z 或模长。
- 视觉：相机追踪、标定、映射及模型预览。
- 日志：支持通讯开关、复制和清空的系统日志。

数字输入后按完成／Enter 发送。普通产品在控制页可见且应用在前台时，每 300 ms 读取全轴实际位置；
反馈只刷新实际值，不覆盖正在编辑的目标或已选动作。设备忙时跳过本轮，不积压请求。
滑杆上下限来自 `getJointMotorPositionRange(axis)`，复用 C++ SDK 定义。
拖动时最多每 80 ms 发送一次，同一轴只保留最新待发值，所有通信复用同一工作线程。
离开控制页、进入后台、切换左右手或断开时清除待发值，已开始的请求允许正常返回。
下拉选择动作立即整组发送，重复选择同一动作也执行；刷新列表、保存动作或恢复选择不发送指令。
保存的是整组目标值，同名覆盖，
按产品／型号、左右手和轴数分别保存在本机，重启应用后仍可使用。
位置查询失败时未取得的轴显示“—”，不能把未知值当作 0 保存；可在手动设置全部轴后保存。
OmniPicker 2025 使用 0–100% 开度，通过现有 `controlOp1` 发送，其他运动参数与 C++ 预设一致。
该接口没有只读位置查询，因此进入页面不发送初始化动作；实际位置仅通过主动控制的回复更新，
手动设置后才有可保存的目标值。

系统日志集中记录收发明细、SDK 警告／错误及应用异常，最多保留 200 条／65536 个字符。
页面不重复标签标题和产品／左右手，也不显示“手势已发送”等常规成功提示。
系统日志旁的“通讯”按钮默认关闭，开启后记录 CAN ID／串口、SND／RCV、十六进制数据及 SDK 事件时间。
开关状态在重连、重启应用及切换语言／主题后保留。关闭后停止新增收发明细，已有日志保留，警告和异常始终记录。
示例请求间隔为 5 ms，接收超时为 250 ms；发送超时与 Toolbox 一致，HCAN 为 100 ms，串口为 20 ms。
应用可用 `OmniHand.setLogListener(...)` 接收 SDK 日志；回调运行在日志线程，
需要投递 UI 更新，不要在其中调用设备方法。

位置和触觉共用一个 300 ms 定时器，控制页读位置，触觉页读 raw 触觉，其他页面不轮询。
触觉仅在该页可见且应用在前台时查询，进入页面立即查询一次，之后固定每 300 ms
触发轮询，暂不提供周期设置。上一轮未结束或正在执行其他设备操作时跳过本次触发，不积压请求。
离开页面或进入后台后停止后续查询，当前同步请求允许正常返回。查询失败后在后续周期自动重试，无手动刷新按钮。
概览覆盖 O10、H3L、H3UM T1.3／T1.5、OP3 的 raw 数据，不再逐点画圆，改为放大的传感器轮廓和柔和热区。
H3UM T1.5 保留指尖／指肚、掌心上下片；OP3 显示 A／B 面。支持的产品未收到数据时也显示中性等待轮廓。
O12 也显示五指及掌心的中性轮廓，不显示测量值。H3UM 默认使用 T1.5 的双片样式，收到 raw 数据后按实际类型更新。
Android 不提供力值、合力或 O12 通道接口。当前 C++ SDK 的 O12、OP1 未提供可用的 raw 点阵实现。
点数查询失败但 SDK 保留点数映射时继续尝试 raw 读取。O10 的 268 个 raw 值沿用 Toolbox 坐标和左右手方向。
概览按手机／平板及横竖屏的可用宽高在一屏中紧凑排列，拇指轮廓比其他指尖更大。
各区域名称居中，读数统一在第二行居中。O10 的点值单位为 1g，总和显示为 `123g`，不加 `sum` 或 Σ。
三轴的总和使用所选分量或逐点模长；未收到数据时不显示总和。
中性轮廓表示等待数据，没有测量值；读取失败后清除过期热区。
O10 的热区使用固定 0–255 raw 色阶，其他产品按当前帧自动缩放；原始值不换算成压力单位。
O10 的 HCAN、RS485、USB 均尝试 raw 查询，是否有数据以 SDK 和固件实际返回为准。
查询为空或失败时保留默认轮廓、清除过期读数，后续轮询继续尝试。

## 构建完整示例工程

`sample/` 已配好 Gradle 7.6.6 / AGP 7.4.2，SDK 和 Vision 制品位于 `sample/maven/`。
Gradle 按 Maven 坐标读取本地 AAR，运行依赖由 POM 自动传递。该目录可以单独复制
使用，无需 SDK 或 Vision 源码、NDK 或 CMake。

安装 JDK 11、Android SDK Platform 34 和 Build Tools 33.0.2，配置 `JAVA_HOME`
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
├── maven/com/agilink/            SDK 和 Vision 的 AAR、POM、模块元数据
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
手势目录为 [GestureCatalog.java](sample/src/main/java/com/agilink/omnihand/sample/GestureCatalog.java)，
Manifest 参考 [AndroidManifest.xml](sample/src/main/AndroidManifest.xml)。

复用示例的整个 `sample/src/main/` 目录，包含 Java、布局、图标和翻译资源；示例包名为
`com.agilink.omnihand.sample`。可将应用的 namespace / applicationId 配置为该包名，
或按自己的应用包名调整 Activity 的 `package` 和 Manifest。
同目录的 `TactileFrame.java` 和 `TactileView.java` 提供触觉数据整理与画布绘制。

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

采用 Maven 接入后不再单独添加 SDK AAR。其它 Android / Java 11 配置与前面相同。
不需要厂商 HCAN AAR 或 Kotlin 运行库。

## Java 调用顺序

**统一扫描 → 选择通道或端口 → USB 授权 → 连接 → 读写 → 关闭。**

1. 工作线程调用 `OmniHand.scanDevices(context)`，得到 `ScannedDevice[]`。
   每项为一个 CAN FD 通道或串口端口，通过 `transport` 区分 HCAN / SERIAL。
2. 对选中结果的 `usbDevice` 调用
   `UsbManager.requestPermission(device, pendingIntent)`。
3. 收到 `EXTRA_PERMISSION_GRANTED == true` 的广播后，在工作线程连接。
4. 后续调用复用连接；断开、退出页面或 USB 拔出时，在工作线程调用 `close()`。

完整授权代码见示例的 `requestPermission()` 和 `receiver`。
下面的方法放在 Activity 内，在授权成功后传入选中的 `device`，读取一次后关闭：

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

`open` 的参数依次为 Context、产品、左右手、灵巧手设备 ID、扫描结果。
左右手为 `Hand.LEFT` / `Hand.RIGHT`，串口默认 RS485；O10 USB 使用
`open(..., device, OmniHand.SerialMode.USB)`。H3L-M 使用
`open(context, OmniHand.H3LModel.H3L_M, hand, id, device)`。
产品及串口协议由应用选择，USB 枚举不能推断。连接本身不发送运动指令。

`ScannedDevice.id` 可保留当前 USB 接入期间的列表选择，`displayName` 用于显示。
列表格式为 `HCAN CH0 /dev/…` 或 `serial Port0 /dev/…`，串口始终保留端口号以区分同一设备上的端口。
`permissionGranted` 是扫描时快照，授权后通过 `UsbManager` 再检查。
设备拔出后应关闭连接，重新插入后重新扫描并选择；HCAN 扫描结果在新一轮枚举后失效，
避免旧索引指向另一台适配器。全部 HCAN 通道关闭后才刷新其枚举映射。
HCAN 先按 VID/PID `A8FA:8598` 和经过验证的 Mini-I／Mini-II 接口、端点布局识别，
再单独排序编号；Hub、USB 串口和其它 USB 设备不会占用 HCAN 索引。
扫描不打开设备，也不请求权限。连接时进一步核对控制器时钟和型号。
连接失败会释放本次 USB 接口，最后一个通道关闭时释放物理句柄；控制指令不会自动重发。
原有 `scanHcan` / `openHcan`、`scanSerial` / `openSerial` 仍可单独使用。

连接后在工作线程调用 `hand.setHandType(OmniHand.Hand.LEFT)` 或 `RIGHT`，可更新
SDK 的左右手解释及运动学，不需要断开重连，也不发送运动指令。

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
| OP3 | `OMNIPICKER_3` |
| OP1 | `OMNIPICKER_2025` |

枚举数值与 C++ `ProductType` 一致。H3L 默认选择 S 型号；选择 M 时，
将 `openHcan` 的产品参数替换为 `OmniHand.H3LModel.H3L_M`，
显式选择 S 使用 `OmniHand.H3LModel.H3L_S`。

| 功能 | Java 方法 |
| --- | --- |
| 设备信息 | `getVendorInfo()`、`getDeviceInfo()`、`getMotorCount()` |
| 全轴位置查询／控制 | `getAllJointMotorPositions()`、`setAllJointMotorPositions(short[])` |
| 带时间戳的位置 | `getAllPositionsWithTimestamp()`、`setAllPositionsWithTimestamp(short[])` |
| 主动关节角 | `getAllActiveJointAngles()`、`setAllActiveJointAngles(double[])` |
| 触觉 | `initTactilePointsMap()`、`getAllTactileSensorDataRaw()` |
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

## 视觉示例

示例另有“视觉”页。CameraX 采集代码位于 Sample，独立的
`sample/maven/com/agilink/omnihand-vision-android/` 制品提供本地识别、七姿势标定和 O10／H3L S
角度映射。独立示例工程已带两个 AAR 和完整 Gradle 依赖；设备 SDK AAR 本身不依赖
Vision 或 CameraX。相机预览无需连接手；标定有效且设备已连接时，进入视觉页自动跟随，
标定期间暂停，离开本页或退到后台时停止。
操作见[示例说明](sample/README.md)。
Sample 内置 O10、H3L S 左右手的轻量模型，使用系统 OpenGL ES 显示映射目标姿态，
无需下载模型，也不给两个 AAR 增加依赖。页面只显示置信度、FPS、耗时，
一个标定按钮依次推进步骤 1–7。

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
| 出现重复 USB 串口类 | 移除额外添加的 `usb-serial-for-android` 依赖 |
| `UnsatisfiedLinkError` | 确认发布包 ABI 与手机／模拟器一致，未排除上述原生库 |
| 扫描不到 HCAN | 检查 USB Host / OTG、线缆、供电和适配器连接 |
| 扫描不到 USB 串口 | 检查 OTG、线缆及芯片是否在驱动默认探测表中 |
| 无 USB 权限 | 请求权限并收到成功广播后再连接；重新插入后重新确认权限 |
| UI 线程异常或页面卡住 | 将同步设备操作提交到工作线程 |
| 连接后请求超时 | 核对产品、左右手、设备 ID、通道、CAN 接线及设备供电 |
| 热插拔后设备索引变化 | 关闭所有通道，重新扫描并选择适配器 |
