# OmniHand Java sample / Java 示例

SDK: **1.1.12**. Packaged ABIs / 本包 ABI：**arm64-v8a**。

## 中文

发布包中的本目录是完整 Android 工程，已包含 Gradle Wrapper、构建配置、
`libs/` 下的 OmniHand AAR、Java Activity 和 Manifest。Kotlin 运行依赖已配置，
首次构建由 Gradle 从 Maven Central 下载。无需 SDK 源码、NDK 或 CMake。

1. 安装 JDK 11、Android SDK Platform 33 和 Build Tools 33.0.2。
2. 设置 `JAVA_HOME`、`ANDROID_HOME`，或通过 Android Studio 配置 JDK 11 和 SDK。
   也可以在本目录的 `local.properties` 中填写实际的 `sdk.dir`。
3. 在 Android Studio 中打开本目录，选择 JDK 11 作为 Gradle JDK，同步后运行；
   或在本目录执行以下命令。

Windows：

```bat
gradlew.bat --no-daemon assembleDebug
```

Linux / macOS：

```sh
sh gradlew --no-daemon assembleDebug
```

APK 位于 `build/outputs/apk/debug/`。连接 Android 设备后可执行
`gradlew.bat installDebug`（Linux / macOS 使用 `sh gradlew installDebug`）。

应用中依次扫描 HCAN、选择产品及适配器、请求 USB 权限、连接右手、读取位置。
通道从 0 开始。示例不自动发送运动指令。连接代码位于
[MainActivity.java](src/main/java/com/agilink/omnihand/sample/MainActivity.java)。

`gradle.properties` 中的 `omnihandSdkVersion` 指定 `libs/` 中使用的 AAR 版本。
完整 SDK 源码仓库通过父工程构建本模块时，使用同一份 Java 源码和 SDK 源码模块。

## English

In the distribution, this directory is a complete Android project. It includes
the Gradle Wrapper, build configuration, the OmniHand AAR in `libs/`, Java
Activity and Manifest. The Kotlin runtime dependency is configured and downloaded
from Maven Central on the first build. No SDK source, NDK or CMake is required.

Install JDK 11, Android SDK Platform 33 and Build Tools 33.0.2. Set `JAVA_HOME`
and `ANDROID_HOME`, or configure the SDK and Gradle JDK 11 in Android Studio.
Alternatively, set `sdk.dir` in this directory's `local.properties`.

Open this directory in Android Studio and run it, or use the build commands
above. The APK is written to `build/outputs/apk/debug/`; `installDebug` installs
it on a connected Android device.

In the app, scan HCAN, select a product and adapter, grant USB permission, connect
the right hand, then read motor positions. Channels start at 0. The sample sends
no motion commands automatically. The complete connection flow is in
[MainActivity.java](src/main/java/com/agilink/omnihand/sample/MainActivity.java).

`omnihandSdkVersion` in `gradle.properties` selects the AAR in `libs/`. When built
as part of the full SDK repository, this module uses the SDK source project with
the same Java application code.
