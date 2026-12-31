# NativeSend

使用 Kotlin、Jetpack Compose 和 Material 3 实现的原生 Android 局域网文件传输应用。首版使用 [LocalSend v2.2 协议](https://github.com/localsend/protocol) 的 HTTP 模式，与同一局域网内关闭了加密的 LocalSend 客户端互传文件，无需账号或云端服务器。

## 功能

- 通过 UDP 组播和 HTTP 注册自动互相发现。普通 Wi-Fi 使用系统路由，开启「绕过 VPN」后可通过 VPN 的本机代理补充发现。
- 中控的横向轮播提供文件、照片与视频、文字、剪贴板四个入口，也支持 Android 分享菜单。
- 点击剪贴板时读取一次，文字、链接和可读取的本机文件或图片加入待发送清单。选定设备后仍需确认发送。
- 默认在接收前逐次确认；可显式开启“自动保存文件”，直接接收并保存到指定目录。
- 可显式开启“前台接收服务”，通过 Android 前台服务持续作为局域网接收端，退到后台也能确认接收或按自动保存偏好保存文件。
- 可独立开启“在最近任务中隐藏”，在最近任务列表隐藏应用卡片，可通过桌面图标或前台服务通知返回。
- 可独立开启“接收完成通知”，每个成功保存的文件、图片或文本都会发出一条完成通知，点按可打开已保存文件。
- 前台收到文字后可在弹窗中复制完整内容，识别为受支持的链接时也可手动打开。
- 设备使用每次安装生成的随机标识去重。文件和文字均以[明文传输](https://developer.android.com/guide/topics/manifest/application-element#usesCleartextTraffic)，请仅在可信局域网内使用，开启自动保存前尤其要确认网络环境。
- 流式读写文件，展示传输进度，支持取消；传输失败会清理未完成的接收文件。
- 默认保存到 `Download/NativeSend`，也可通过系统目录选择器指定接收位置。
- 本地保存设置，支持修改设备名、接收目录及端口。
- 发送和接收确认面板居中显示设备图标、昵称、项目数量和总大小。当前版本不提供 PIN 输入。
- 前台收到请求时可核对文件名和文字预览，点击「接收」或「拒绝」。拒绝时面板先滑出，再结束审批。返回、下滑和点击背景都不会替你决定。
- 收发面板纵向显示加载动画、批次状态和波形进度条，传输中可查看已传容量或主动取消。发送方收到整批成功回执或接收方全部保存成功后显示对勾，10 秒后自动收起。
- Android 12 及以上会随面板展开程度模糊背景，较早版本仅调整遮罩深浅。
- Material 3 配色跟随系统明暗。Android 12 及以上可在「设置 → 文件与显示 → 动态取色」开启系统配色，默认关闭。
- 随内容滚动折叠的 Expressive 大标题顶部应用栏、悬浮胶囊底部导航、单栏布局和接收状态通知。

## 构建与运行

请安装 JDK 21 供 `domain` 模块编译使用。Gradle 守护进程使用 JDK 25，首次构建时可按 `gradle/gradle-daemon-jvm.properties` 中的地址下载。Nightly 工作流会预装这两个版本。

构建需要 Android SDK 37 和网络连接以下载依赖。本地 SDK 路径由 `local.properties` 配置。最低支持 Android 9（API 28），目标版本为 Android 17（API 37）。

Material 3 显式使用 `1.5.0`，以使用公开的 Expressive `LargeFlexibleTopAppBar` API。

默认交付启用 R8 的 Release APK。项目根目录的 `NativeSend.jks` 使用别名 `NativeSend`，库密码和私钥密码均取自 `key.txt` 的单行内容。两份文件均不入库，请妥善备份，后续覆盖安装须使用相同签名。缺少签名材料时，运行 `./gradlew :app:assembleRelease` 会生成 `app/build/outputs/apk/release/app-release-unsigned.apk`。Nightly 在发布任务中单独签名。

```bash
python3 tools/verify_release.py
```

回归命令会构建并校验 `app/build/outputs/apk/release/app-release.apk`，运行 Release Lint 和 Gradle 测试任务，覆盖安装至已授权的 ADB 设备，检查启动、导航、HTTP 服务、接收审批、文本上传和再次冷启动。测试通过 ADB 回环端口和临时模拟对端传输随机样本。执行前请保持设备解锁并结束正在进行的传输，首次使用需允许局域网访问。多设备时用 `ANDROID_SERIAL` 指定目标。脚本从设置页读取实际监听端口，也可用 `NATIVESEND_PORT` 指定。启用自动保存时会验证协商和取消，跳过手动审批。

在使用默认下载目录的一次性模拟器上，可额外设置 `NATIVESEND_VERIFY_STORAGE=1`，逐字节验证二进制文件和 UTF-8 短文本落盘。该选项会在模拟器中留下本次测试样本。

只打包可运行 `./gradlew :app:assembleRelease`。没有本地签名时产出的 `app-release-unsigned.apk` 无法直接安装。

## 使用

1. 两台设备连接同一可信局域网并打开应用。使用 LocalSend 的一端需关闭加密。NativeSend 只支持 HTTP，不会向 HTTPS 设备发送文件。
2. 首次启动按系统提示允许本地网络权限（Android 17+）；开启前台接收服务时可授予通知权限，以显示服务状态和停止按钮。
3. 在“中控”横向滑动选择分享内容，点选附近设备。核对昵称、项目数量和大小后，点“开始发送”。
4. 默认在接收设备确认请求；只有显式启用自动保存才跳过确认。传输过程中可查看进度和取消。
5. 文件保存到指定目录，点按接收完成通知可打开已保存文件。设置中可以修改接收目录和设备名称。

发现不到设备时，检查对方是否已关闭加密，再检查路由器的客户端隔离、防火墙和端口。默认使用 `224.0.0.167:53317` 进行 UDP 组播，HTTP 默认监听 TCP `53317`。自定义端口时会同时在默认和自定义端口收发发现报文，设备公告只声明实际的 HTTP 端口。若其他应用独占一个 UDP 端口，剩余可用端口仍能接收公告。手动连接请填写接收方的实际 `IP:端口`。

默认目录在 Android 10+ 使用 MediaStore Downloads，无需广泛存储权限；Android 9 使用应用外部文件目录。使用自定义目录时由系统 Storage Access Framework 授予目录访问权。

### 查看本机地址、运行日志和重启核心

在「设置 → 设备与网络」查看「本机内网 IP」。这行只读，显示 Wi-Fi 或以太网分配的 IPv4 地址，切换网络时自动更新。没有可用地址时显示「未连接局域网」。

遇到设备搜不到或传输失败时，先复现问题，再到「设置 → 关于 → 运行日志」查看最近的事件。搜索 `UDP`、`HTTP` 或 `VPN` 可以查看发现和连接情况，也可以按调试、信息、警告、错误筛选。

- 「暂停」固定当前列表，后台继续记录。「继续」返回最新记录。
- 「复制」只复制当前筛选结果，长按单条摘要可以选择部分文字。「清空」确认后删除全部日志，包括筛选隐藏和暂停期间新增的记录。
- 日志只在内存中保留本次进程最近的 500 条，不写入文件。应用进程结束后记录消失。日志不包含设备名、IP 地址、文件名、正文、PIN、上传令牌或原始异常消息。

中控右上角的「核心正常」表示本机已获局域网权限并启动监听。需要重建连接时，点按状态并确认「强制重启」。核心会中断当前传输、释放旧连接，并按现有设置重新监听和发现设备。待发送清单、设备标识和前台服务开关均保留。重启失败后可以点按「核心未运行」重试。

### 双向发现回归

运行 `./gradlew :data:testDebugUnitTest` 可离线验证协议字段、双向注册、空列表重试、网络切换及取消。需要验证系统实际选路时，在同一 Wi-Fi 上打开手机的 NativeSend 和 Mac 的 LocalSend，关闭 Mac 端加密，确保 Mac 监听默认端口。以下示例使用手机监听端口 `53318`，请按当前设置替换端口和 Mac 昵称。

```bash
./gradlew :data:assembleDebugAndroidTest
adb install -r -t data/build/outputs/apk/androidTest/debug/data-debug-androidTest.apk
# Android 17 及以上需为独立测试包授权局域网访问。
adb shell pm grant com.baidaidai.nativesend.data.test android.permission.ACCESS_LOCAL_NETWORK
adb shell "am instrument -w -e peerAlias 'My Mac' -e phonePort 53318 -e discoveryPath system com.baidaidai.nativesend.data.test/androidx.test.runner.AndroidJUnitRunner"
```

在关闭 VPN 时运行 `system`。切到规则模式、确认本机代理已就绪且系统已屏蔽未使用 VPN 的连接后，将最后一条命令的 `system` 改成 `proxy` 再运行。测试读取本机正在运行的 NativeSend 的公开身份，自动发现指定昵称的对端，再验证对端的注册回执与发现结果一致。缺少参数时跳过，不修改系统 VPN 配置，也不传输文件。测试结束后可用 `adb uninstall com.baidaidai.nativesend.data.test` 移除测试包。

完整回归还需分别查看双方的设备列表，再从每一端主动发起一次文件传输，逐字节比对收发文件。请单独记录每个方向的结果。注册回执仅能确认对端响应了手机发出的请求，无法证明对端能主动连回手机。测试后恢复原有的 VPN、系统和应用设置。

## 绕过 VPN

如果开启 VPN 后发现不到设备，或能看到设备却发不出文件，可在「设置 → 设备与网络」打开「绕过 VPN」，再回到中控刷新。开关默认关闭，传输或等待接收确认时不能切换。

开启后，NativeSend 会在启动监听和系统网络变化时自动选择适配器。

| 开关 | 系统 VPN | 系统 DNS 检测 | 使用的适配器 |
| --- | --- | --- | --- |
| 关闭 | 任意 | 不查询 | 系统 |
| 开启 | 已连接 | 不查询 | 同网段优先 Wi-Fi，受限时尝试 VPN 本地 HTTP 代理 |
| 开启 | 未连接 | 命中 Fake-IP | Wi-Fi 直连 |
| 开启 | 未连接 | 未命中、解析失败或超时 | 系统 |

DNS 检测使用手机当前的系统解析器查询 `www.baidu.com`，不会打开网页。只要有一个 IPv4 结果属于 `198.18.0.0/15`（含 `198.18.*.*` 和 `198.19.*.*`）即视为命中。查询最多等待 2.5 秒，切网后丢弃旧结果。Android 9 使用系统主机名解析，可能返回缓存结果。

应用优先使用 Wi-Fi 组播，收不到公告时还会尝试 HTTP 发现。手动连接请使用对方的局域网 IPv4 地址。主机名、其他网段以及没有可用 Wi-Fi 时沿用系统路由。应用不会断开 VPN 或修改系统设置。

使用 FlClash 等客户端时，请选择规则模式并允许局域网直连。系统可以保留「阻止未使用 VPN 的连接」。直连受限时，NativeSend 可将同一私网内的设备请求交给活动 VPN 声明的本机 HTTP 代理，即使系统代理排除列表包含该网段。仅支持静态回环代理，不猜测端口，也不会把组播交给 HTTP 代理。

普通 Wi-Fi 和 VPN 规则模式下均无需预填 Mac 的 IP。启动、切换网络或点「刷新」时，应用先等候组播回应，再在当前 Wi-Fi 私有子网内查询默认端口 `53317` 的 `GET /api/localsend/v2/info`，最多覆盖手机所在的 `/24`。普通 Wi-Fi 无需开启「绕过 VPN」。

如果列表仍为空，应用会在首个 30 秒公告周期补查一次，之后每 3 分钟再尝试。也可以点「刷新」立即重新核验已发现的设备并补发注册。

只有响应符合 LocalSend v2、支持 HTTP 且地址、端口和已知设备标识匹配时，才通过同一路径向对方发送 `POST /register`，告知本机昵称、型号、安装标识和实际监听端口。发现过程不会发送文件清单、文件内容或 PIN。若对方只监听自定义端口，可通过组播、对方主动注册或手动连接发现。

应用根据当前代理端点的实际连通性选择路径。发送前先用无正文的 `GET /info` 核对目标地址、端口和已知设备标识。核对失败会终止本次操作。手动通过代理连接时只获取设备信息，后续发送会再次核对。标识用于比对设备，无法验证对端身份。

如果 Android 拒绝为组播指定 Wi-Fi，NativeSend 会在同一网卡上按系统路由继续收发发现消息。附近设备可见只说明发现消息能够到达，实际发文件还需要对方的 HTTP 端口可访问。文件和上传令牌不会自动换一条网络重发。

系统屏蔽未使用 VPN 的连接时，手机可以通过 VPN 的本机代理主动发现、注册和发送。Mac 能识别手机也不代表能主动连回手机的监听端口。若反向发起连接超时，请检查 VPN 是否允许来自局域网的入站连接。

直连流量不经过 VPN，代理路径由 VPN 客户端按自身规则处理。当前版本使用 HTTP 明文，代理可以读取传输内容，仅在可信网络和可信代理中使用。若未提供可用代理且系统启用了[阻止未使用 VPN 的连接](https://developer.android.com/develop/connectivity/vpn#blocked-connections)，直连仍可能被拒绝。

## 自动保存与前台接收服务

在“设置”页面的“接收与后台服务”中控制这两个开关。两项默认均关闭，升级旧版本也不会自动开启前台服务。

| 模式 | 接收行为 | 应用退到后台 |
| --- | --- | --- |
| 两个开关均关闭 | 每次确认后保存 | 停止监听 |
| 仅开启“自动保存文件” | 无需确认，直接保存 | 停止监听 |
| 仅开启“前台接收服务” | 每次确认后保存 | 保持监听，通过通知选择接收或拒绝 |
| 两个开关均开启 | 无需确认，直接保存 | 保持监听并自动保存 |

开启前台接收服务会同时允许接收，但不会开启或锁定自动保存开关。关闭“允许接收文件”也会关闭前台接收服务。两项偏好分别保存在本机。

服务通知显示接收状态、本机地址和传输进度，点按可打开应用，点按“停止服务”会关闭前台服务开关；应用已在后台时也会停止监听。普通切换应用不影响服务接收。系统强制停止应用或重启设备后，需要重新打开应用；没有增加开机自启。

“在最近任务中隐藏”与前台接收服务排列在同一设置分组，默认关闭，保存到本机后随下次打开应用继续生效。开启后通过系统的 [AppTask 最近任务排除接口](https://developer.android.com/reference/android/app/ActivityManager.AppTask#setExcludeFromRecents(boolean)) 隐藏当前应用任务卡片；关闭后恢复显示。桌面入口和前台服务通知仍可用于返回应用，持续后台接收由“前台接收服务”开关控制。

前台接收使用 Android 的 [`connectedDevice` 前台服务类型](https://developer.android.com/develop/background-work/services/fgs/service-types#connected-device)。Android 13+ 即使未授予通知权限仍可运行前台服务，但状态会出现在系统任务管理器中，通知抽屉中的状态和停止按钮需要通知权限，详见 [Android 通知权限说明](https://developer.android.com/develop/ui/compose/notifications/notification-permission)。

后台手动确认使用独立高重要性频道中的 `NotificationCompat.CallStyle` 来电样式，临时替换现有前台服务的常驻通知。系统显示的“拒绝”对应拒绝接收，“接听”对应接收内容；按钮图标和文案由系统提供，详见 [CallStyle 官方说明](https://developer.android.com/develop/ui/compose/notifications/call-style)。点击正文回到应用确认。回到前台、作出选择、发送方取消或请求超时后恢复普通服务通知。该通知不受“接收完成通知”开关控制；若系统通知权限或请求频道被禁用，请打开应用确认，应用不会自动接受，请求到期后拒绝。

接收请求与接收完成通知按发送端信息绘制平台图标：iPhone、iPad 和 Mac 使用苹果，Android 使用机器人，Windows 使用四格窗口，Linux 使用企鹅。无法识别平台时使用手机、电脑或通用设备图标，不根据用户昵称猜测系统。图形来自本地矢量资源，无需联网；接收记录保留发送平台，设备离线后完成通知仍使用本次传输的图标。

## 文字复制与链接打开

前台的接收审批面板可复制完整短文本预览，复制本身不会接收或拒绝请求。内容保存成功后，前台会逐项显示文字弹窗，提供复制和关闭；自动保存及通过上传接收的较长文本也使用这个入口。关闭弹窗不会删除已保存文件。

复制保留完整正文与原始空白，只读取不超过 256 KiB 的有效 UTF-8 文本；超限或编码无效时提示无法直接复制，文件仍保留，不会复制截断内容。完整内容是受支持的网页、邮件、电话或地图链接时，另显示“打开”操作，只有用户点击后才交给系统处理。电话链接只打开拨号入口，不自动呼叫；本地文件地址、`javascript:` 或 `intent:` 等内容不提供打开入口。

## 接收完成通知

“接收完成通知”位于同一个“接收与后台服务”分组中，默认关闭，与前台服务开关独立。开启后，每个成功保存的新接收项目会分别显示“收到文件”“收到图片”或“收到文本”，同时显示文件名和发送设备。多文件接收会保留各自的通知；点按通知通过文件 URI 和实际 MIME 类型打开已保存文件，并向目标应用临时提供文件读取权限。

通知入口直接使用 Activity `PendingIntent` 和系统打开方式选择器。每个文件使用独立标识，避免新文件的打开参数覆盖其他通知。

Android 13+ 需要系统通知权限。拒绝授权后，开关会保持关闭并显示反馈；无法再次弹出授权框或接收通知频道被关闭时，开启操作会引导到对应系统通知设置，返回后具备通知权限才会启用。

完成通知使用独立的 `received_files` 通知频道，默认使用系统提示音并允许振动，具体效果由系统通知频道设置控制。前台服务仍使用安静的低重要性常驻通知。关闭完成通知不会停止接收或关闭前台服务；失败、拒绝、取消和发送出去的文件都不会产生接收完成提示。

## 实现结构

```text
app/             Android Application / Activity 启动与外部 Intent 分派
domain/          纯 Kotlin 领域模型、Repository / Gateway 契约
data/            网络、存储、平台 Gateway 实现与 Hilt 绑定
application/     UseCase、运行时状态协调和业务策略
ui/              layout、平台 effects、screen、component、navigation、Hilt ViewModel
core/            公共协程作用域、前台通知宿主与共享 Android 资源
service/         显式开启的 connectedDevice 前台接收服务
```

模块职责与依赖方向对齐本地 RootLessStore，使用 `src/main/kotlin`、领域分包、Repository/Gateway 接口、`Provide*Module` Hilt 绑定及独立 UseCase。参考项目的 `illusioncube` 属于其插件业务，NativeSend 不建立空壳对应模块。完整映射与依赖图见 [架构说明](docs/architecture.md)，参数排版、命名与组件约定见 [代码风格](docs/code-style.md)。

Kotlin API 默认使用具名参数，方法声明每个形参独占一行。IDE 规则由根目录 `.editorconfig` 配置。`ui.screen` 下只有 `HomeScreen` 和 `SettingScreen`。独立组件与私有 Preview 放在 `ui.component` 下的同名文件中，公共设置控件位于 `ui.component.common.settings`。

设置行使用 Material 3 `ListItem` 的标题、说明、图标和尾部控件槽。每个分组按实际项目列表复用 RootLessStore 的 `getExpressiveListItemShape(index, list)`，单项为 16dp 圆角，首末项外侧为 16dp、内侧为 4dp，中间项为 4dp，项间留白 2dp。通用间距复用 `VerticalSpacer` 与 `HorizontalSpacer`；开关项由整行处理一次切换，尾部 `Switch` 不重复绑定事件。

通用图标使用本地 VectorDrawable，位于 `ui/src/main/res/drawable/material_symbols_*.xml`，命名与 RootLessStore 一致，来源见[第三方声明](THIRD_PARTY_NOTICES.md)。组件通过 `@DrawableRes iconRes` 和 `painterResource` 加载，由 Material 主题着色。前进箭头、发送和普通文件图标保留 RTL 自动镜像。项目不再依赖 `material-icons-extended`。

分享内容使用普通卡片，文件、照片和文字三个入口在同一行排列。

`NativeSendHomeScreenViewModel` 管理分享内容、设备发现、收发操作与临时交互。`NativeSendSettingScreenViewModel` 负责偏好同步，`settingScreenPreferences` 在首次加载前为 `null`。两个 ViewModel 通过用例访问网关，直接暴露已有数据流，各自用 `activeDialog` 表达当前弹窗。运行时协调器统一管理监听器生命周期，偏好由 Preferences DataStore 持久化。

HTTP 层使用 Ktor `3.6.3`。客户端默认采用 Android 引擎，同网段直连使用绑定 Wi-Fi 的 Ktor 引擎，接收端采用 CIO，文件以流式读写，HTTP 分块由 Ktor 解码。UDP 组播发现保留原生套接字。依赖及许可见 [第三方声明](THIRD_PARTY_NOTICES.md)。

两个 ViewModel 分别通过 `homeScreenError` 和 `settingScreenError` 发出领域错误。`NativeSendLayout` 用两个 `LaunchedEffect` 独立收集，优先展示接收审批面板，再依次展示中控和设置错误弹窗。错误只能通过“知道了”确认，确认后清除对应来源的错误。普通连接成功提示使用 Snackbar。

文件准备、发送、设备注册、偏好写入和前台服务启停使用 `com.michael-bull.kotlin-result:kotlin-result:2.3.1`。平台边界通过 `catchingResult` 将可恢复异常转换为领域错误，协程取消和严重错误继续传播。设置校验和写入在同一个 DataStore `edit` 事务内执行。批量选择保留可读取的文件和失败原因，全部失败时返回 `Err`。取消传输会终止会话请求并释放接收流。

设备发现与注册声明 `protocol = http`。本机随机标识只用于区分设备。只支持 HTTPS 的设备不会出现在可发送列表中，手动输入 `https://` 会提示协议不兼容。接收到的文字中仍可包含 HTTPS 链接。

`MainActivity` 将外部分享交给 Activity 作用域的中控 ViewModel，`setContent` 只调用 `NativeSendLayout`。Layout 跟随系统明暗应用 Material 3 配色，在导航分支外取得设置 ViewModel，统一管理 Navigation3、`Scaffold` 和悬浮底栏。两个页面通过 `ScreenContent` 处理内边距，末项可完整滚到底栏上方。`NativeSendPlatformEffects` 协调系统授权、文件和目录选择、窗口及生命周期，平台回调按功能分开。旧主题偏好继续保留用于兼容已有数据。

`NativeSendLayout` 使用 `NativeSendNavigationKey` 直接渲染底栏。初始页面为 `HomeScreenKey`。重复点击当前页无操作，切换同级页面时清空栈并加入目标页。返回交给 `NavDisplay` 默认处理，分享内容不会改变当前页面。

`NativeSendLayout` 按当前导航 Key 选用 `HomeScreenTopAppBar` 或 `SettingScreenTopAppBar`。两个顶栏都使用 Material 3 Expressive `LargeFlexibleTopAppBar`，由 Layout 将同一个折叠行为连接至 `Scaffold` 的嵌套滚动和当前顶栏。切换页面后顶栏恢复展开。

协议实现包括 `info`、`register`、`prepare-upload`、`upload`、`cancel`，接收时校验会话、来源地址、文件 token、长度及可选的 SHA-256 文件校验值。自动保存模式只跳过人工确认，仍保留这些协议校验和失败文件清理。完整短文本兼容 LocalSend 的 prepare 预览与 204 快速响应：通过长度校验且保存提交成功后才返回完成；预览被截断时继续通过 upload 接收完整正文。文本同样保存为可打开的文件并产生接收完成事件。未实现浏览器分享 / Download API，发现报文将 `download` 声明为 `false`。当前不支持断点续传、接收端 PIN 或文件夹递归选择。组播发现受网络环境限制，手动连接可作为补充。

未引入上游源码或 Git submodule；协议通过独立原生实现接入。该项目不是 LocalSend 官方客户端。
