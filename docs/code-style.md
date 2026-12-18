# 代码风格

NativeSend 中的同一个概念使用统一、稳定的术语。本规范沿用 RootLessStore 的 `docs/code-style.md`，并结合 NativeSend 自身的领域词汇。

## 参数与排版

调用项目自有的 Kotlin 函数、领域构造函数和 Compose 组件时，使用具名参数。多参数声明和调用中，每个参数单独一行，并保留末尾逗号。简短的单参数声明和调用可以放在一行；有助于阅读时，将最后一个 Lambda 放在括号外。

```kotlin
SettingSwitch(
    iconRes = R.drawable.material_symbols_download,
    title = "允许接收文件",
    subtitle = receiveDescription,
    checked = appSettings.isReceiveEnabled,
    onChange = settingScreenActions::updateReceiveEnabled,
)
```

Java API 不支持具名参数。函数类型变量的调用、运算符、可变参数，以及惯用的标准库、协程和 Flow 构建函数，也可以保留位置参数；多参数调用仍需逐参数换行。不要为了排版修改协议字符串、序列化字段名或持久化的枚举值。

使用四个空格缩进、显式导入，并将独立语句分行书写。避免用分号堆叠语句，或将较长的 UI 声明挤在同一行。根目录的 `.editorconfig` 统一配置 IDE 换行和末尾逗号规则。

Composable 函数使用 PascalCase 命名。通过转义使用的 `navigation.interface` 包沿用参考项目结构，其包名检查例外只作用于对应目录。

顶层函数和属性，包括扩展声明，不使用 `internal`。类成员保留其职责所需的可见性；这条约定不改变类本身的可见性。

表现层的参数和属性使用完整功能名称，例如 `nativeSendHomeScreenViewModel`、`nativeSendSettingScreenViewModel`、`homeScreenUiState`、`settingScreenUiState`、`homeScreenActions`、`settingScreenActions` 和 `appSettings`。不要在表现层 API 中缩写为 `viewModel`、`state`、`actions` 或 `settings`。每个 ViewModel 分别暴露其页面状态和 `uiEffects`，共享的表现层契约不混合无关功能的操作。

业务依赖的字段和构造参数使用具体领域与角色名称，例如 `fileGateway`、`transferGateway`、`notificationGateway`、`foregroundServiceGateway`、`settingPreferencesRepository` 和 `transferRuntimeCoordinator`，避免只写 `gateway`、`repository` 或 `runtime`。UseCase 依赖保留完整类型对应的名称及 `UseCase` 后缀，例如 `getSettingsUseCase`。存储、管理器和协程依赖也说明用途，例如 `preferencesDataStore`、`keyStore`、`notificationManager`、`applicationScope` 和 `ioDispatcher`。包名、导入路径及 SDK 定义的名称遵循原有 API，普通局部变量按实际语境命名。

## 属性与 ViewModel 分区

布局和类中的相关状态、派生属性及回调应连续归组，按职责组织，避免散落在文件各处。派生属性放在其依赖的状态之后，同一职责的回调放在一起。

ViewModel 的状态和事件声明集中在类的前部，再排列操作方法。方法按职责分区：中控可分为内容准备、设备发现与连接、传输控制、权限与生命周期、弹窗交互、错误与反馈；设置可分为偏好修改、前台服务与通知、权限与目录回流、弹窗交互、错误与反馈。构造函数中的依赖也按对应职责排列，便于查找。

使用简短的中文单行注释说明分区职责，例如 `// 页面交互状态`、`// 待发送内容`、`// 设备发现与连接`、`// 传输控制`。不要为每个 `val` 添加注释、机械重复属性名或建立空分区。独立的单个属性不必专门分区。

属性初始化和回调同样遵守参数规则：Kotlin 支持时使用具名参数，多参数逐项换行。

## UI 组件

页面通过 `ui.components` 中的可复用控件组合内容。跨功能复用的组件放入 `common` 或 `common.settings` 等职责明确的子包；只属于某个功能的组件保留在对应功能包。提取具有明确职责的重复布局和行为，显式传递状态和回调，避免没有实际作用的包装层。

UiState 只保留必要的布尔交互标志。数据和偏好直接暴露为流，按需使用 `stateIn`。领域错误不进入 UiState：沿用 RootLessStore 的 `MutableSharedFlow<NativeSendError?>` / `asSharedFlow`，由 ViewModel 发出错误，用户确认后通过 `clearError()` 发出 `null`。`NativeSendLayout` 分别使用 `LaunchedEffect` 主动收集两个 ViewModel 的错误事件，并统一展示必须通过按钮确认的全局弹窗。页面及页面弹窗组件不收集错误。可能失败的操作使用 Michael Bull 的 `Result<Value, Error>`，ViewModel 通过 `onOk` / `onErr` 处理结果；异常式 API 的适配放在平台边界，捕获的 `Throwable` 统一转换为对应的领域 Error 返回或上报。

异常边界优先复用 `catchingResult`，将 `Throwable` 转换为对应的领域 Error，并保留原始 `cause`。需要手写捕获来清理资源或生成协议响应时，每个 `try` 只使用一个 `catch (error: Throwable)`；捕获后直接构造领域 Error，不为 `CancellationException` 或 `Error` 增加重新抛出的特例。不要连续堆叠不同异常类型的 `catch`，也不要忽略失败的 Result。资源清理失败附加为原异常的 suppressed，继续向上保留完整原因。

同步操作通过 Result 返回领域错误；异步设备发现、文件接收、设置读取等错误通过独立事件流交给运行时协调器，再由 ViewModel 发出。运行时错误队列保留界面订阅前的事件，ViewModel 的错误 SharedFlow 使用 `replay = 1` 保留尚未确认的错误，确认时发出 `null`；同一个同步失败不再重复发送后台事件。批量文件解析中的部分失败也保留领域 Error 对象，不提前转成字符串；传输记录可以保留单项错误说明，但全局错误不存入 TransferState。

## 领域术语

以下概念保持统一：

```text
Peer
SharedFile
IncomingRequest
TransferRecord
TransferState
AppSettings
FileGateway
TransferGateway
NotificationGateway
SettingPreferencesRepository
```

同一个设备模型统一使用 `Peer`，不要交替使用 `Target`、`Member` 或 `Endpoint`。文件内容、文件元数据和传输记录各有职责，不混用概念。

## 方法动词

| 动词 | 含义 |
| --- | --- |
| `get` | 单次读取当前值 |
| `find` | 查找可能不存在的值 |
| `require` | 查找必须存在的值 |
| `list` | 单次读取多个对象 |
| `observe` | 返回持续观察变化的 Flow |
| `load` | 从本地持久化存储加载 |
| `fetch` | 从远端设备获取 |
| `refresh` | 根据权威数据源更新已有的本地状态 |
| `sync` | 将传入值与已保存或运行时的状态同步 |
| `switch` | 切换表现层状态 |
| `resolve` | 根据上下文或候选输入解析出结果 |
| `validate` | 检查有效性 |
| `parse` | 将某种表示转换为结构化模型 |
| `create` | 构建或创建对象 |
| `open` | 实际打开文件、资源或界面 |
| `add` | 向已有集合添加内容 |
| `register` | 注册设备或平台资源 |
| `remove` | 从集合或配置中移除 |
| `clear` | 清空选择、集合、提示或错误等内存状态 |
| `dismiss` | 关闭弹窗等可见 UI |
| `delete` | 删除磁盘文件、数据库记录等持久化对象 |
| `enable` / `disable` | 开启或关闭某项功能 |
| `start` / `stop` | 开始或正常结束生命周期 |
| `abort` | 强制或异常终止操作 |
| `execute` | 执行已定义的操作 |
| `prepare` | 准备操作，但尚不执行 |
| `initialize` | 建立首次可用状态 |
| `restore` | 恢复已保存的状态 |
| `recover` | 从失败或不一致状态中恢复 |
| `reset` | 重置到基准状态 |
| `cleanup` | 清理过期或残留资源 |
| `reconcile` | 比较状态并消除差异 |
| `ensure` | 以幂等方式保证某个条件成立 |
| `post` | 发出消息或通知 |

返回 Flow 的仓储读取方法使用 `observe`，不命名为 `get` 或 `load`。偏好同步与 UI 状态修改保持为独立操作。

根据实际修改的对象选择动词。`clearSelectedSendPeer()` 清空发送目标，`clearSelectedFiles()` 清空待发送文件列表，`clearMessage()` 清空提示，`clearError()` 发出清除错误的事件。`dismissDialog()` 关闭当前可见弹窗。`removeSelectedFile(id)` 只从待发送列表移除一项；删除磁盘上的文件使用 `delete` 命名。

构建对象和执行操作也应区分。`createOpenFileIntent(record)` 只构造用于打开文件的 Intent，实际启动由平台处理；设备的网络注册入口使用 `registerPeer(address)`。

方法名应体现实际职责。中控的 `resolveSharedUris(sharedUris: List<String>)` 负责解析共享 URI 并准备待发送文件。`addCharacters(characters: String)` 负责将整段文字加入待发送内容，复数表示文字内容，不表示处理单个 `Char`。

同一操作在 ViewModel、UseCase 和 Gateway 中统一使用对应的动词、数量和参数名。共享 URI 的调用链使用 `resolveSharedUris`、`ResolveSharedUrisUseCase` 和 `FileGateway.resolveSharedUris`，参数统一为 `sharedUris`；数据层解析单个 URI 的方法使用 `resolveSharedUri(sharedUri)`。文字入口对应 `AddCharactersUseCase`，参数统一为 `characters`。

```kotlin
nativeSendHomeScreenViewModel.resolveSharedUris(
    sharedUris = uris.map(Uri::toString),
)
nativeSendHomeScreenViewModel.addCharacters(
    characters = text,
)
resolveSharedUrisUseCase(
    sharedUris = sharedUris,
)
addCharactersUseCase(
    characters = characters,
)
```

领域模型的 `text` 属性、协议中的文本字段和存储格式保持原有含义。

## 类命名

UseCase 使用 `[Verb][Domain][Qualifier?]UseCase` 结构，例如 `ObserveTransferStateUseCase`、`ResolveSharedUrisUseCase`、`AddCharactersUseCase` 和 `SyncSettingsUseCase`。Repository 使用 `[Domain]Repository`，实现类追加 `Impl`。平台操作通过 `[Domain]Gateway` 契约暴露。

单个对象的操作不额外添加 `One`。当数量确实改变语义时，可以明确使用复数，例如准备多个共享文件。

## 缩写与布尔值

Kotlin 中的缩写按普通驼峰单词处理，例如 `Uri`、`UiState`、`PeerId` 和 `FileDto`。外部定义的 LocalSend JSON 名称、Android 常量以及持久化字段和键字符串保持不变。

布尔模型和公开状态使用 `is`、`has`、`can`、`should`、`needs` 或 `supports` 前缀，例如 `isReceiveEnabled`、`isForegroundServiceRunning`、`hasNetworkPermission` 和 `shouldSaveAutomatically`。

## 职责归属

使用明确的领域、动词和角色命名，避免泛化的 `handle`、`process`、`manage`、`helper` 或 `utils`。Compose 组件、UI 状态、UseCase、仓储契约和平台实现分别放在其所属模块。共享资源及实际基础设施放入 `core`；功能模型和 UI 回调不放入 `core`。
