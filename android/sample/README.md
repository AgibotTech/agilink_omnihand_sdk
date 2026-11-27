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

应用中选择产品全称和左右手，点击设备下拉框右侧的小刷新图标，选择 HCAN 通道或串口端口。
列表显示为 `HCAN CH0 /dev/…` 或 `serial Port0 /dev/…`，串口保留端口号。
不需要填写适配器索引、通道或串口路径。点击 **连接 / Connect** 时请求 USB 权限，
授权后自动连接。手势页点击卡片发送动作，触觉页自动查询点阵。
H3L 的 S/M 型号在产品下拉框中选择；H3L-M 不展示预设手势。O10 串口需选择 USB / RS485 协议。
示例应用名为 OmniHand，图标为 AGILINK logo。使用产品默认设备 ID，无需输入。
连接后逐行显示型号、固件版本、硬件版本、电压、自由度、设备 ID 和序列号。
支持广播发现的产品先查询 ID，未取得的字段显示“未获取”。
字段名用灰色、数值用主文字色；O10／H3L 显示 `标准 ID (私有 ID)`。
连接后仍可切换左右手，无需重连，也不发送动作；手势卡片每行三张。
O10 串口为 460800，H3L、OP3 RS485 为 460800，OP1 RS485 为 115200，均自动配置 8N1。
USB 转 RS485 适配器需要自动切换收发方向。USB 串口驱动已包含在 SDK AAR 中，
无需单独添加依赖或 root。连接、扫描和产品切换不自动发送运动指令。
拔出设备会关闭对应连接，重新插入后重新扫描、选择和连接；连接期间扫描按钮禁用。
连接代码位于 [MainActivity.java](src/main/java/com/agilink/omnihand/sample/MainActivity.java)，
手势目录位于 [GestureCatalog.java](src/main/java/com/agilink/omnihand/sample/GestureCatalog.java)。

底部为“连接、控制、手势、触觉、设置”五个页面。设置可切换中英文及深浅色，保存选择，
切换时不关闭连接。设置页提供可复制、清空的系统日志，默认记录收发明细、SDK 警告／错误及应用异常，
最多保留 200 条／65536 个字符。页面不重复标签标题和产品／左右手，手势页只显示卡片。

控制页每轴一行：轴号、滑杆、设置数字、实际位置。数字输入后按完成／Enter 发送。
保存整组目标值，同名覆盖。动作按产品／型号、左右手和轴数保存在本机。
下拉选择动作立即执行，重复选择同一动作也执行；刷新列表、保存动作和恢复选择不发送指令。
拖动时最多每 80 ms 发送一次，合并同一轴的待发值，松手后发送最终目标。
请求间隔为 5 ms，接收超时为 250 ms；发送超时与 Toolbox 一致，HCAN 为 100 ms，串口为 20 ms。
普通产品在控制页每 300 ms 查询实际位置，反馈不覆盖编辑目标或已选动作；未知值不能当 0 保存。
OmniPicker 2025 使用 0–100% 开度，没有只读位置查询，实际位置从主动控制的回复更新，
手动设置后可保存；其他运动参数与 C++ 预设一致。

触觉页参考 Toolbox 双手触觉概览，在放大的传感器轮廓上显示柔和热区，适应横竖屏和手机／平板。
支持 O10、H3L、H3UM T1.3／T1.5、OP3 的 raw 数据；未收到数据时显示中性等待轮廓。
O12 也显示五指及掌心的中性轮廓，不显示测量值。H3UM 默认使用 T1.5 的双片样式，收到数据后按实际类型更新。
O10 的 268 个 raw 值使用 Toolbox 坐标和左右手方向，H3UM T1.5 分开显示指尖／指肚及掌心上下片，OP3 为 A／B 面。
拇指轮廓比其他指尖更大，各区域名称居中，读数统一在第二行居中。
O10 总和按协议 1g 单位显示为 `123g`，不加 `sum` 或 Σ；其他产品按数组顺序排列。
三轴数据可切换分量或模长；
仅使用 raw 接口，不提供力值或 O12 通道接口；当前 C++ SDK 的 O12、OP1
没有可用的 raw 点阵实现。点数查询失败但 SDK 仍保留点数映射时会继续尝试 raw 读取。
O10 的 raw 触觉使用 HCAN 或标准 RS485；USB 私有协议模式不支持，页面会明确提示。
位置和触觉共用一个固定 300 ms 定时器：控制页读位置，触觉页读 raw 触觉，其他页面不轮询。
仅页面可见且应用在前台时查询，进入页面立即读取；设备忙时跳过本轮，不积压请求。
失败后在后续周期自动重试，无手动刷新按钮。离开后停止后续查询。
O10 使用固定 0–255 raw 色阶，其他产品按当前帧自动缩放，未转换成压力单位；读取失败时清除过期热区。
触觉代码位于同目录的 `TactileFrame.java`、`TactileView.java`；界面与翻译资源位于 `src/main/res/`。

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

Select the full product name and hand side, then click the small refresh icon beside the device dropdown.
Entries use `HCAN CH0 /dev/…` or `serial Port0 /dev/…`; serial entries always include the port number.
Choose an HCAN channel or serial port from the dropdown without manually entering adapter/channel
indices or port paths. Click **Connect** to request USB permission and automatically
connect after approval. Click a gesture card to send it or open Tactile to view live points.
Select H3L S/M directly in the product dropdown; H3L-M has no preset cards.
O10 serial needs the USB / RS485 protocol selection.
The sample uses the product default device ID without an input field. It displays
model, firmware, hardware, voltage, DOF, device ID and serial number on separate lines.
Products supporting broadcast discovery query the ID before reading vendor information.
Unavailable fields are marked “Unavailable”.
Field labels use a secondary color and values use the primary text color. O10/H3L
display their discovered private ID in parentheses.
Hand side can be changed while connected without reopening or sending motion.
Compact gesture cards are arranged three per row.
The app is named OmniHand and uses the AGILINK logo. Its five bottom tabs are
Connection, Control, Gestures, Tactile and Settings. Settings persists Chinese/English
and Light/Dark without disconnecting. Settings includes a copyable, clearable
system log for communication details, SDK warnings/errors and app exceptions (200 entries / 65536 characters).
The sample enables `showDataDetails(true)` after connecting; SDK callbacks use the logging thread.
The request interval is 5 ms and receive timeout is 250 ms; send timeouts match Toolbox
(100 ms for HCAN, 20 ms for serial).

Control shows one row per axis: axis name, slider, editable target and actual position.
Press Done/Enter to send a numeric target. It stores target vectors locally, grouped by product/model,
hand side and motor count. Saving the same name overwrites it. Selecting an action executes it,
even when reselecting the same action. Refreshing the list, saving and restoring selection never send commands.
Dragging sends at most once every 80 ms, coalescing pending values per axis and sending the final target after release. Ordinary products query
actual positions every 300 ms while Control is visible; feedback leaves edited targets and loaded actions
intact. Unknown values cannot be saved as zeros. OmniPicker 2025 uses 0–100% opening with the C++ preset
motion parameters. It has no read-only position query; actual values come from explicit command replies.

Pages omit repeated titles and product/hand labels; Gestures shows only cards.
Tactile follows Toolbox's dual-hand overview, with larger neutral sensor contours and
soft contact heat instead of point dots. It fits one screen in either orientation and
covers O10, H3L, H3UM T1.3/T1.5 and OP3 raw data, with optional XYZ/magnitude selection.
H3UM T1.5 separates tip/pad and upper/lower palm sheets; OP3 shows sides A/B.
Waiting surfaces appear before a reply. O12 also shows neutral fingertip/palm contours
without measurements. H3UM defaults to
the T1.5 two-part surfaces; received raw data selects the actual layout.
O10 uses Toolbox's coordinates and hand-side mirroring for all 268 raw values.
The thumb surface is larger than the other fingertips.
Every region centers its name on the first line and its reading on the second line. O10 totals show `123g`
using the protocol's 1g unit, without a `sum` label or Σ; waiting points have no sum.
Only raw tactile data is bound, without force or O12 channel interfaces. O12 and OP1
have no usable raw point-array implementation in the current C++ SDK.
If metadata queries fail, the sample attempts a raw read using an existing SDK point map.
O10 raw tactile data requires HCAN or standard RS485. Its private-protocol USB mode is unsupported
and displays a connection-mode hint instead of polling.
One 300 ms timer selects the query by page: positions on Control, raw tactile data
on Tactile, and no polling on the other tabs. Reads run only in the foreground, immediately on entry and
then at a fixed 300 ms polling period without an interval setting. Busy ticks are
skipped while a read or another device operation is active, without a backlog.
Leaving stops future reads; failures retry on subsequent ticks without a manual
refresh button. A failed read clears stale heat. O10 uses a fixed 0–255 raw color range;
other products scale to the current frame, without conversion to pressure units.
See `TactileFrame.java`, `TactileView.java` and the resources in `src/main/res/`.
Serial uses 460800 baud (OP1 RS485: 115200), configured as 8N1.
USB-to-RS485 adapters must switch direction automatically. USB serial drivers
are embedded in the SDK AAR; no additional library or root is required.
The sample sends no motion commands automatically. Removal closes the affected
connection; scan and select again after replugging. Scanning is disabled while connected.
The complete connection flow is in
[MainActivity.java](src/main/java/com/agilink/omnihand/sample/MainActivity.java), with presets in
[GestureCatalog.java](src/main/java/com/agilink/omnihand/sample/GestureCatalog.java).

`omnihandSdkVersion` in `gradle.properties` selects the AAR in `libs/`. When built
as part of the full SDK repository, this module uses the SDK source project with
the same Java application code.
