# NativeSend

使用 Kotlin、Jetpack Compose 和 Material 3 实现的原生 Android 局域网文件传输应用，遵循 [LocalSend v2.2 协议](https://github.com/localsend/protocol)。同一局域网内可与支持 v2 上传 API 的 LocalSend 客户端互传文件，无需账号或云端服务器。

## 功能

- 通过 UDP 组播自动发现设备，也可输入 IP 地址及端口手动连接。
- 通过系统文件选择器、照片选择器或 Android 分享菜单添加文件；可发送文字内容。
- 默认在接收前逐次确认；可显式开启“自动保存文件”，直接接收并保存到指定目录。
- 可显式开启“前台接收服务”，通过 Android 前台服务持续作为局域网接收端，退到后台也能确认接收或按自动保存偏好保存文件。
- 可独立开启“隐藏后台任务”，在最近任务列表隐藏应用卡片，可通过桌面图标或前台服务通知返回。
- 可独立开启“接收完成通知”，每个成功保存的文件、图片或文本都会发出一条完成通知，点按可打开已保存文件。
- 前台收到文字后可在弹窗中复制完整内容，识别为受支持的链接时也可手动打开。
- HTTPS 加密传输，使用本机持久证书及 SHA-256 证书指纹识别设备。
- 流式读写文件，展示传输进度，支持取消；传输失败会清理未完成的接收文件。
- 默认保存到 `Download/NativeSend`，也可通过系统目录选择器指定接收位置。
- 本地保存设置，支持修改设备名、接收目录及端口。
- 跟随系统明暗的 Material 3 默认配色、随内容滚动折叠的 Expressive 大标题顶部应用栏、悬浮胶囊底部导航、单栏布局和接收状态通知。

## 构建与运行

需要 JDK 21、Android SDK 37 和网络连接以下载 Gradle 依赖。最低支持 Android 9（API 28），目标版本为 Android 17（API 37）。本地 SDK 路径由 `local.properties` 配置。

Material 3 显式使用 `1.5.0`，以使用公开的 Expressive `LargeFlexibleTopAppBar` API。

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

Debug APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。安装到指定设备：

```bash
adb devices -l
adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5554 shell am start -n com.baidaidai.nativesend/.MainActivity
```

Release 构建启用 R8 优化，产物为 `app/build/outputs/apk/release/app-release-unsigned.apk`。发行签名尚未配置，发布时使用自己的 keystore；上面的 Debug APK 可直接安装运行。

## 使用

1. 两台设备连接同一 Wi-Fi 或局域网，并打开 NativeSend / LocalSend。
2. 首次启动按系统提示允许本地网络权限（Android 17+）；开启前台接收服务时可授予通知权限，以显示服务状态和停止按钮。
3. 在“中控”页面点击分享内容卡片，选择文件、照片或输入文字，再选择附近设备；应用打开时即可接收文件，并显示在途传输进度。
4. 默认在接收设备确认请求；只有显式启用自动保存才跳过确认。传输过程中可查看进度和取消。
5. 文件保存到指定目录，点按接收完成通知可打开已保存文件。设置中可以修改接收目录和设备名称。

发现不到设备时，检查路由器的客户端隔离、防火墙以及两端端口设置。默认 UDP 组播为 `224.0.0.167:53317`，HTTPS 为 TCP `53317`。可使用手动连接指定 `IP:端口`。改变接收端口后，两端需使用匹配的发现配置或手动连接。

默认目录在 Android 10+ 使用 MediaStore Downloads，无需广泛存储权限；Android 9 使用应用外部文件目录。使用自定义目录时由系统 Storage Access Framework 授予目录访问权。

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

“隐藏后台任务”与前台接收服务排列在同一设置分组，默认关闭，保存到本机后随下次打开应用继续生效。开启后通过系统的 [AppTask 最近任务排除接口](https://developer.android.com/reference/android/app/ActivityManager.AppTask#setExcludeFromRecents(boolean)) 隐藏当前应用任务卡片；关闭后恢复显示。桌面入口和前台服务通知仍可用于返回应用，持续后台接收由“前台接收服务”开关控制。

前台接收使用 Android 的 [`connectedDevice` 前台服务类型](https://developer.android.com/develop/background-work/services/fgs/service-types#connected-device)。Android 13+ 即使未授予通知权限仍可运行前台服务，但状态会出现在系统任务管理器中，通知抽屉中的状态和停止按钮需要通知权限，详见 [Android 通知权限说明](https://developer.android.com/develop/ui/compose/notifications/notification-permission)。

后台手动确认使用独立高重要性频道中的 `NotificationCompat.CallStyle` 来电样式，临时替换现有前台服务的常驻通知。系统显示的“拒绝”对应拒绝接收，“接听”对应接收内容；按钮图标和文案由系统提供，详见 [CallStyle 官方说明](https://developer.android.com/develop/ui/compose/notifications/call-style)。点击正文回到应用确认。回到前台、作出选择、发送方取消或请求超时后恢复普通服务通知。该通知不受“接收完成通知”开关控制；若系统通知权限或请求频道被禁用，请打开应用确认，应用不会自动接受，请求到期后拒绝。

接收请求与接收完成通知按发送端信息绘制平台图标：iPhone、iPad 和 Mac 使用苹果，Android 使用机器人，Windows 使用四格窗口，Linux 使用企鹅。无法识别平台时使用手机、电脑或通用设备图标，不根据用户昵称猜测系统。图形来自本地矢量资源，无需联网；接收记录保留发送平台，设备离线后完成通知仍使用本次传输的图标。

## 文字复制与链接打开

前台的接收审批弹窗可复制完整短文本预览，复制本身不会接收或拒绝请求。内容保存成功后，前台会逐项显示文字弹窗，提供复制和关闭；自动保存及通过上传接收的较长文本也使用这个入口。关闭弹窗不会删除已保存文件。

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
ui/              layout、平台 effects、screens、components、navigation、Hilt ViewModel
core/            公共协程作用域、前台通知宿主与共享 Android 资源
service/         显式开启的 connectedDevice 前台接收服务
```

模块职责与依赖方向对齐本地 RootLessStore，使用 `src/main/kotlin`、领域分包、Repository/Gateway 接口、`Provide*Module` Hilt 绑定及独立 UseCase。参考项目的 `illusioncube` 属于其插件业务，NativeSend 不建立空壳对应模块。完整映射与依赖图见 [架构说明](docs/architecture.md)，参数排版、命名与组件约定见 [代码风格](docs/code-style.md)。

Kotlin 自有 API 与 Compose 调用使用具名参数。方法声明的参数逐项换行，调用时按长度和可读性决定是否换行。IDE 规则由根目录 `.editorconfig` 配置。UI 仅保留 `HomeScreen` 和设置页面。`HomeScreenNecessaryComponents` 与设置页的 `NecessaryComponents` 集中提供对应功能组件，通用设置控件位于 `ui.components.common.settings`。

设置行使用 Material 3 `ListItem` 的标题、说明、图标和尾部控件槽。每个分组按实际项目列表复用 RootLessStore 的 `getExpressiveListItemShape(index, list)`，单项为 16dp 圆角，首末项外侧为 16dp、内侧为 4dp，中间项为 4dp，项间留白 2dp。通用间距复用 `VerticalSpacer` 与 `HorizontalSpacer`；开关项由整行处理一次切换，尾部 `Switch` 不重复绑定事件。

通用图标使用用户提供的 SVG 转换为本地 VectorDrawable，位于 `ui/src/main/res/drawable/material_symbols_*.xml`，命名与 RootLessStore 一致。组件通过 `@DrawableRes iconRes` 和 `painterResource` 加载，继续由 Material 主题着色；前进箭头、发送和普通文件图标保留 RTL 自动镜像。项目不再依赖 `material-icons-extended`。

分享内容使用普通卡片，文件、照片和文字三个入口在同一行排列。

UI 按页面划分状态、动作和平台事件。`NativeSendHomeScreenViewModel` 管理待发送文件/文字、设备发现和收发操作；`homeScreenUiState` 只保留刷新、网络权限及弹窗显示等布尔标志，`selectedFiles`、`selectedSendPeer`、`transferState` 和消息分别暴露独立流。`NativeSendSettingScreenViewModel` 负责原子同步偏好；`settingScreenUiState` 只保留弹窗显示标志，`settingScreenPreferences` 直接通过 `stateIn` 暴露，前台服务状态直接复用原有 StateFlow。两者分别提供 `HomeScreenActions` / `SettingScreenActions` 和各自的 `uiEffects`，互不持有对方。应用与服务通过 Hilt 获取依赖。运行时协调器统一管理监听器生命周期。网络及文件读写在协程 IO 调度器执行，设置保存在 Preferences DataStore。

HTTP 层使用 Ktor `3.6.3`：客户端采用 Android 引擎，接收端采用 Netty HTTPS，文件保持流式读写，HTTP 分块由 Ktor 解码。UDP 组播发现保留原生套接字，证书生成继续使用 Bouncy Castle。依赖及许可见 [第三方声明](THIRD_PARTY_NOTICES.md)。

错误处理沿用 RootLessStore：`FileError`、`TransferError`、`SettingError`、`NotificationError` 和 `RuntimeError` 实现领域 `NativeSendError` 接口，VM 通过 `homeScreenError` / `settingScreenError` 的独立 SharedFlow 发出错误，不进入 UiState。`NativeSendLayout` 分别使用 `LaunchedEffect` 主动收集，更新本地 `currentError`，跨页面统一展示 `ExpressiveDialog`。错误弹窗只能点击“知道了”确认，由对应 VM 发出 `null` 关闭，外部点击和返回键不会关闭。发送和注册失败仅通过 Result 发出一次；监听启动及前台服务错误经运行时事件转发。有时限的跨页接收请求优先展示，未确认错误保留到审批后处理；其余弹窗仅在所属页面显示，普通连接成功提示仍使用 Snackbar。

文件准备、发送、设备注册、偏好写入和前台服务启停使用与 RootLessStore 一致的 `com.michael-bull.kotlin-result:kotlin-result:2.3.1`，公开操作返回 `Result<Value, Error>`。预期校验失败直接返回 `Err`，VM 使用 `onOk` / `onErr`，不再包裹 `try/catch`。异常式平台 API 在边界通过 `catchingResult` 将捕获的 `Throwable` 转换为领域错误并保留 `cause`，不设置取消或 Java `Error` 的重抛特例。设置在同一互斥区内读取原值、执行返回 Result 的变换，仅 `Ok` 时落盘。批次选择保留可读取的文件和领域错误，全部失败时返回 `Err`；发送失败由网络层真实返回结果。取消操作通过会话的协程 Job 和接收流终止传输。

HTTPS 客户端通过 Ktor Android 引擎复用本机持久化证书及 JCA KeyManager，兼容 LocalSend 的客户端证书 issuer 提示，避免因提示不匹配而发送空证书。对端 SHA-256 证书指纹校验保持不变，接收端继续提供 TLS 1.2 / 1.3。

`MainActivity` 在 `setContent` 中根据系统明暗选择官方 `lightColorScheme()` 或 `darkColorScheme()`，通过 `MaterialTheme` 包裹 `NativeSendLayout()`，并将分享 Intent 交给 Activity 作用域的中控 VM。`ui/layout/NativeSendLayout.kt` 保留唯一布局实现，通过默认 `viewModel<NativeSendHomeScreenViewModel>()` 和 `viewModel<NativeSendSettingScreenViewModel>()` 获取两个 Activity 作用域的 VM，集中承载 Navigation3、悬浮底部导航和 Material 3 `Scaffold`，页面使用普通单栏布局。底栏移植自 SuKisu Nova 的常规 Material 实现，封装为无状态的 `FloatingNavigationBar` / `FloatingNavigationBarItem`，继续使用现有 Material 3 依赖。选中项展开图标与文字，未选中项仅显示图标；安全区和留白位于胶囊背景之外。Layout 将 Scaffold 的 `contentPadding` 传给各 Screen，由 `ScreenContent` 管理页面内边距：顶部和左右安全区约束滚动视口，底部栏高度与原有留白加入可滚动内容，使内容能经过胶囊背后，末项仍可完整滚到栏上方；Snackbar 继续由 Scaffold 避开底栏。来源和许可见 [第三方声明](THIRD_PARTY_NOTICES.md)。系统授权、文件选择器、通知设置、窗口与生命周期联动由同目录的 `NativeSendPlatformEffects.kt` 处理：文件与媒体选择回到中控 VM，目录选择、服务与通知授权回到设置 VM；授权流程标记通过 `rememberSaveable` 保留。状态栏和导航栏图标根据实际 `MaterialTheme` 颜色的亮度决定明暗。旧主题和动态配色偏好继续保留在领域模型与 DataStore 中，仅用于兼容已有数据，不驱动当前主题。

导航栈由 `NativeSendLayout` 独占，以 `HomeScreenKey` 初始化。底部导航直接使用 `NativeSendNavigationKey`，目的地 Key 同时提供 `title` 和 `iconRes` 显示信息，无需转换枚举。中控和设置为两个同级根页面：重复点击当前页不操作，切换其他页时先清空栈再加入目标，仅保留当前 Key；返回直接调用 `removeLastOrNull()`。分享内容加入待发送列表，不自动切换页面；接收完成通知通过文件 URI 打开已保存文件。

两个页面使用 Material 3 Expressive `LargeFlexibleTopAppBar`，由 `NativeSendLayout` 在 `Scaffold.topBar` 中按当前导航 Key 统一加载。Layout 在 `key(currentNavigationKey)` 作用域中创建 `exitUntilCollapsedScrollBehavior()`，将其 `nestedScrollConnection` 接入 `Scaffold`，并把同一 `scrollBehavior` 传给当前页面的 `NecessaryComponents` 顶部栏。向上滚动时顶部栏折叠，内容回到顶部后下拉展开，并带有惯性吸附；切换同级页面时创建新的展开状态，与当前页面内容同步。顶部栏只接收并转交行为，页面仅保留原有滚动内容。

协议实现包括 `info`、`register`、`prepare-upload`、`upload`、`cancel`，接收时校验会话、来源地址、文件 token、长度及可选的 SHA-256 文件校验值。自动保存模式只跳过人工确认，仍保留这些协议校验和失败文件清理。完整短文本兼容 LocalSend 的 prepare 预览与 204 快速响应：通过长度校验且保存提交成功后才返回完成；预览被截断时继续通过 upload 接收完整正文。文本同样保存为可打开的文件并产生接收完成事件。未实现浏览器分享 / Download API，发现报文将 `download` 声明为 `false`。当前不支持断点续传、接收端 PIN 或文件夹递归选择。组播发现受网络环境限制，手动连接可作为补充。

未引入上游源码或 Git submodule；协议通过独立原生实现接入。该项目不是 LocalSend 官方客户端。
