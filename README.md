# NativeSend

使用 Kotlin、Jetpack Compose 和 Material 3 实现的原生 Android 局域网文件传输应用，遵循 [LocalSend v2.2 协议](https://github.com/localsend/protocol)。同一局域网内可与支持 v2 上传 API 的 LocalSend 客户端互传文件，无需账号或云端服务器。

## 功能

- 通过 UDP 组播自动发现设备，也可输入 IP 地址及端口手动连接。
- 通过系统文件选择器、照片选择器或 Android 分享菜单添加文件；可发送文字内容。
- 默认在接收前逐次确认；可显式开启“自动保存文件”，直接接收并保存到指定目录。
- 可显式开启“前台接收服务”，通过 Android 前台服务持续作为局域网接收端，退到后台也能直接保存文件。
- 可独立开启“接收完成通知”，每个成功保存的文件、图片或文本都会发出一条完成通知。
- HTTPS 加密传输，使用本机持久证书及 SHA-256 证书指纹识别设备。
- 流式读写文件，展示传输进度，支持取消；传输失败会清理未完成的接收文件。
- 默认保存到 `Download/NativeSend`，也可通过系统目录选择器指定接收位置。
- 本地保存传输历史及设置，支持打开已接收文件、清除历史、修改设备名及端口。
- Material 3 明暗主题、Android 12+ 动态配色、平板导航栏和接收状态通知。

## 构建与运行

需要 JDK 21、Android SDK 37 和网络连接以下载 Gradle 依赖。最低支持 Android 9（API 28），目标版本为 Android 17（API 37）。本地 SDK 路径由 `local.properties` 配置。

```bash
./gradlew :app:assembleDebug
./gradlew :domain:test :data:testDebugUnitTest :application:testDebugUnitTest
./gradlew :app:lintDebug :data:lintDebug :ui:lintDebug
./gradlew :app:assembleRelease
```

Debug APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。安装到指定设备：

```bash
adb devices -l
adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5554 shell am start -n com.baidaidai.nativesend/.MainActivity
```

Release 构建启用 R8 优化，产物为 `app/build/outputs/apk/release/app-release-unsigned.apk`。发行签名尚未配置，发布时使用自己的 keystore；上面的 Debug APK 可直接安装测试。

## 使用

1. 两台设备连接同一 Wi-Fi 或局域网，并打开 NativeSend / LocalSend。
2. 首次启动按系统提示允许本地网络权限（Android 17+）；开启前台接收服务时可授予通知权限，以显示服务状态和停止按钮。
3. 在“发送”中选择文件、照片或输入文字，再选择附近设备。
4. 默认在接收设备确认请求；启用自动保存或前台接收服务后，文件会直接保存。传输过程中可查看进度和取消。
5. 完成后在“历史”中打开接收文件。设置中可以修改接收目录和设备名称。

发现不到设备时，检查路由器的客户端隔离、防火墙以及两端端口设置。默认 UDP 组播为 `224.0.0.167:53317`，HTTPS 为 TCP `53317`。可使用手动连接指定 `IP:端口`。改变接收端口后，两端需使用匹配的发现配置或手动连接。

默认目录在 Android 10+ 使用 MediaStore Downloads，无需广泛存储权限；Android 9 使用应用外部文件目录，可通过应用历史打开。使用自定义目录时由系统 Storage Access Framework 授予目录访问权。

## 自动保存与前台接收服务

在“设置”或“接收”页面的“接收与后台服务”中控制这两个开关。两项默认均关闭，升级旧版本也不会自动开启前台服务。

| 模式 | 接收行为 | 应用退到后台 |
| --- | --- | --- |
| 两个开关均关闭 | 每次确认后保存 | 停止监听 |
| 仅开启“自动保存文件” | 无需确认，直接保存 | 停止监听 |
| 开启“前台接收服务” | 始终自动保存，作为接收服务器 | 保持前台服务并继续接收 |

开启前台接收服务会同时允许接收，自动保存开关显示为开启且暂时不可修改。关闭服务后会恢复之前独立的自动保存设置；关闭“允许接收文件”也会关闭前台接收服务。两项偏好均保存在本机。

服务通知显示接收状态、本机地址和传输进度，点按可打开应用，点按“停止服务”会关闭前台服务开关；应用已在后台时也会停止监听。普通切换应用不影响服务接收。系统强制停止应用或重启设备后，需要重新打开应用；没有增加开机自启。

前台接收使用 Android 的 [`connectedDevice` 前台服务类型](https://developer.android.com/develop/background-work/services/fgs/service-types#connected-device)。Android 13+ 即使未授予通知权限仍可运行前台服务，但状态会出现在系统任务管理器中，通知抽屉中的状态和停止按钮需要通知权限，详见 [Android 通知权限说明](https://developer.android.com/develop/ui/compose/notifications/notification-permission)。

## 接收完成通知

“接收完成通知”位于同一个“接收与后台服务”分组中，默认关闭，与前台服务开关独立。开启后，每个成功保存的新接收项目会分别显示“收到文件”“收到图片”或“收到文本”，同时显示文件名和发送设备。多文件接收会保留各自的通知；点按通知会进入对应接收记录并尝试打开已保存的本机文件。

Android 13+ 需要系统通知权限。拒绝授权后，开关会保持关闭并显示反馈；无法再次弹出授权框或接收通知频道被关闭时，开启操作会引导到对应系统通知设置，返回后具备通知权限才会启用。

完成通知使用独立的 `received_files` 通知频道，默认使用系统提示音并允许振动，具体效果由系统通知频道设置控制。前台服务仍使用安静的低重要性常驻通知。关闭完成通知不会停止接收或关闭前台服务；失败、拒绝、取消、发送出去的文件和重新载入历史记录都不会产生接收完成提示。

## 实现结构

```text
app/             Android Application / Activity、系统选择器与权限结果
domain/          纯 Kotlin 领域模型、Repository / Gateway 契约
data/            网络、存储、平台 Gateway 实现与 Hilt 绑定
application/     UseCase、运行时状态协调和业务策略
ui/              screens、components、navigation、uistate、Hilt ViewModel
core/            公共协程作用域与共享 Android 资源
service/         显式开启的 connectedDevice 前台接收服务
```

模块职责与依赖方向对齐本地 RootLessStore，使用 `src/main/kotlin`、领域分包、Repository/Gateway 接口、`Provide*Module` Hilt 绑定及独立 UseCase。参考项目的 `illusioncube` 属于其插件业务，NativeSend 不建立空壳对应模块。完整映射、依赖图与测试归属见 [架构说明](docs/architecture.md)，参数排版、命名与组件约定见 [代码风格](docs/code-style.md)。

Kotlin 自有 API 与 Compose 调用使用具名参数，多参数声明和调用逐参数换行；IDE 规则由根目录 `.editorconfig` 配置。UI 提取页面容器、标题、传输卡片、权限提示、文字输入弹窗和接收模式组；跨接收页与设置页复用的设置控件位于 `ui.components.common.settings`。

UI 通过不可变状态和事件接口与 ViewModel 协作；ViewModel 注入 UseCase，应用与服务通过 Hilt 获取依赖。运行时协调器统一管理监听器生命周期。网络及文件读写在协程 IO 调度器执行，设置和有限长度的传输记录保存在 Preferences DataStore。网络层继续使用 OkHttp、NanoHTTPD 和 Bouncy Castle。

静态边界与兼容性检查：

```bash
python3 scripts/check_architecture.py
```

该脚本只读取本项目的构建与源码，校验精确七模块依赖图、导入边界、Hilt 归属及包名、SDK、持久化键和平台组件兼容性，不执行参考仓库或读取签名配置。

协议实现包括 `info`、`register`、`prepare-upload`、`upload`、`cancel`，接收时校验会话、来源地址、文件 token、长度及可选的 SHA-256 文件校验值。自动保存模式只跳过人工确认，仍保留这些协议校验和失败文件清理。未实现浏览器分享 / Download API，发现报文将 `download` 声明为 `false`。当前不支持断点续传、接收端 PIN 或文件夹递归选择。组播发现受网络环境限制，手动连接可作为补充。

未引入上游源码或 Git submodule；协议通过独立原生实现接入。该项目不是 LocalSend 官方客户端。

## 协议端到端验证

`scripts/protocol_smoke_test.py` 仅依赖 Python 3 标准库，针对显式指定的本地测试设备运行。脚本不需要关闭应用的接收确认机制。先安装并打开应用，再执行：

```bash
python3 scripts/protocol_smoke_test.py \
  --serial emulator-5554 --forward
```

增加 `--transfers --ui` 可以使用 UIAutomator 自动批准/拒绝脚本发出的测试请求，覆盖接收保存及取消等完整链路：

```bash
python3 scripts/protocol_smoke_test.py \
  --serial emulator-5554 --forward --transfers --outgoing --chunked --ui
```

基础检查包含设备信息、证书指纹、注册、非法 JSON、空文件列表、负文件长度和无效上传凭据。完整检查增加用户拒绝/批准、错误 token、二进制内容逐字节比对、已完成 token 重放拒绝、会话取消、校验值不匹配及长度不匹配。`--chunked` 额外检查分块编码的注册、准备及文件上传。`--outgoing` 会启动本机 HTTP 测试接收端，通过模拟器的 `10.0.2.2` 地址手动连接，再通过 Android 分享文字入口验证应用的真实出站上传和元数据；其他设备可使用 `--peer-host` 指定能够访问测试接收端的地址。

测试文件默认清理，`--keep-files` 可保留成功样本。UI 测试要求应用处于前台、屏幕解锁，且接收目录为默认目录；`--download-dir` 可指定其他可由 ADB 读取的实际路径。脚本只向指定测试端建立连接，不扫描其他地址。

协议测试是针对本项目实现的兼容性检查；与每一个上游客户端版本的互通仍需相应设备实测。需要测试另一端口时使用 `--device-port`，本机测试地址可使用 `--base` 修改。

自动保存与服务端模式使用单独脚本验证：

```bash
python3 scripts/server_mode_test.py --serial emulator-5554
```

该脚本通过真实 UI 开关和通知停止按钮验证模式切换，向明确指定的测试设备发送文件，并比对 Downloads 中的完整内容。覆盖默认手动确认、自动保存独立运行、前台服务后台接收、通知停止、偏好持久化及恢复手动确认；测试完成后关闭这两个开关并清理测试文件。应使用专用模拟器、默认接收目录，并保持屏幕解锁。

接收完成通知使用单独脚本验证：

```bash
python3 scripts/receive_notification_test.py \
  --serial emulator-5554 --screenshots screenshots --skip-permission-flow
python3 scripts/receive_notification_test.py \
  --serial emulator-5554 --screenshots screenshots --settings-return-only
```

第一条命令验证后台接收三种 MIME 的逐项通知、通知频道与独立标签、失败和出站不通知、历史不重放，以及关闭通知后前台服务仍运行。第二条命令单独验证拒绝授权、永久拒绝后的系统设置入口，以及授权后返回应用自动启用该选项。仅查询 NativeSend 的活动通知，测试结束时关闭三个接收模式开关并清理自己的测试文件和端口转发。应使用专用模拟器，权限测试会改变该测试应用的系统通知权限。

## 功能开发阶段验证记录

2026 年 12 月 14 日，在 Android 16 / API 36 ARM64 模拟器上完成：

| 检查 | 结果 |
| --- | --- |
| Debug / Release APK 构建 | 通过 |
| Android Lint | 通过 |
| JVM 协议与分块解码测试 | 9 / 9 通过 |
| 接收完成通知相关 Android 设备测试 | 15 / 15 通过 |
| 接收完成通知端到端检查（16 主流程 + 4 权限返回） | 20 / 20 通过 |
| Compose 交互测试（前一阶段，含开关与清空历史回归） | 11 / 11 通过 |
| 自动保存与前台服务端端到端检查（前一阶段） | 19 / 19 通过 |
| Python 独立协议端到端检查（前一阶段） | 27 / 27 通过 |

Python 检查覆盖 Android 分享入口出站上传、手动 IP 连接、接收批准/拒绝、123 KB 二进制落盘比对、大请求体的无效会话重放拒绝、错误 token、取消、SHA-256 不匹配及清理、长度不匹配和分块编码上传。Android 原生传输测试另使用内容 URI 传输 1 MiB + 3 字节数据，并验证错误证书指纹会被拒绝。

新增服务端检查验证了默认无前台服务、自动保存独立运行、HOME 后后台直接收发、真实通知停止按钮、开启与关闭偏好在进程重启后的持久化，以及停服后恢复手动确认。对应截图：[服务开关](screenshots/server-settings.png)、[服务端接收页](screenshots/server-receive.png)、[常驻服务通知](screenshots/server-notification.png)。

接收完成通知阶段的 15 项设备测试包含 4 项通知测试、6 项自动接收与成功事件测试、2 项 TLS 流式传输测试及 3 项通知 UI 测试。通知端到端检查使用真实后台文件、图片和文本上传，并从系统活动通知中验证各自标题、文件名、发送设备及独立标签；另验证了失败和出站不发通知、历史不重放、关闭完成通知保留前台服务，以及在系统设置授权后返回应用自动启用。截图：[通知开关](screenshots/receive-notification-setting.png)、[逐项接收通知](screenshots/received-file-notifications.png)、[系统授权返回](screenshots/receive-notification-settings-return.png)。

## 架构调整验证

Debug / Release 构建和各 Android 模块 Lint 通过。七模块静态依赖、导入边界、Hilt 归属与兼容性检查 63 / 63 通过。领域策略、协议安全和运行时协调器 JVM 测试共 16 / 16 通过，包含清空历史与后台写入互斥的确定性回归。测试已按职责迁移到 domain、data、application、ui 和 app，原有协议与平台集成断言保留；测试归属和执行命令见 [架构说明](docs/architecture.md#tests-and-checks)。

具名参数和逐参数换行整理后，全项目 ktlint 与 Kotlin PSI 参数布局检查通过，并重新完成上述构建、Lint、16 项 JVM 和下面的 29 项设备回归。

最终 APK 的 Android 设备测试 29 / 29 通过：UI 模块 17 项（包含 Navigation3 返回、页面独立滚动及发送确认/PIN 状态恢复），app 集成 8 项，data 通知 Gateway 4 项。

使用旧单模块 APK 建立设置与证书身份，再覆盖安装七模块 APK，实测设备别名、独立自动保存开关和 HTTPS 证书指纹保持一致。升级前后的历史记录未逐条比对。

新架构外部端到端检查全部通过：

| 检查 | 结果 |
| --- | --- |
| 自动保存与前台服务端 | 19 / 19 通过 |
| 接收完成通知主流程 | 16 / 16 通过 |
| 拒绝通知权限与系统设置授权返回 | 4 / 4 通过 |
| 独立协议检查，含出站、手动批准和分块传输 | 27 / 27 通过 |

这些检查通过真实 UI 与本机 HTTPS 转发访问专用 API 36 模拟器。完成后恢复原设备别名，关闭自动保存、前台接收服务和接收完成通知，并清理测试文件与端口转发。

项目使用 SDK 37 编译并适配 Android 17 本地网络权限；本次实际运行验证仅覆盖 API 36，Android 17 权限交互及不同厂商设备仍需真机验证。[发送](screenshots/send.png)、[接收](screenshots/receive.png)、[设置](screenshots/settings.png)及[深色模式](screenshots/dark.png)截图位于 `screenshots/`。
