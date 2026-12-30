# 代码风格

NativeSend 中的同一个概念使用统一、稳定的术语。本规范沿用 RootLessStore 的 `docs/code-style.md`，并结合 NativeSend 自身的领域词汇。

## 参数与排版

默认使用具名参数，尤其是布尔值、同类型的多个参数和容易混淆的数值。声明有形参的方法时，在左括号后换行，每个形参独占一行，右括号另起一行。调用时根据可读性排版。明确表达间距等含义的基础组件允许使用位置参数，如 `VerticalSpacer(8.dp)`。

```kotlin
SettingSwitch(
    iconRes = R.drawable.material_symbols_download,
    title = "允许接收文件",
    subtitle = receiveDescription,
    checked = appSettings.isReceiveEnabled,
    onCheckedChange = nativeSendSettingScreenViewModel::updateReceiveEnabled,
)
```

Java API 不支持具名参数。函数类型变量的调用、运算符、可变参数，以及惯用的标准库、协程和 Flow 构建函数，也可以保留位置参数。不要为了排版修改协议字符串、序列化字段名或持久化的枚举值。

非空方法体花括号内首尾各留一个真正的空行。空方法体、极简 Lambda 和紧凑表达式可以省略。多步链式调用每段单独一行，包括前一段以 Lambda 花括号结束的情况。

```kotlin
return catchingResult(
    mapError = ::createTransferError,
) {

    prepareTransfer()

}
    .flatten()
    .onErr { transferError ->

        reportTransferError(transferError = transferError)

    }
```

使用四个空格缩进、显式导入，并将独立语句分行书写。避免用分号堆叠语句，或将较长的 UI 声明挤在同一行。根目录的 `.editorconfig` 统一配置 IDE 换行和末尾逗号规则。

Composable 函数使用 PascalCase 命名。通过转义使用的 `navigation.interface` 包沿用参考项目结构，其包名检查例外只作用于对应目录。

顶层函数和属性，包括扩展声明，不使用 `internal`。类成员保留其职责所需的可见性；这条约定不改变类本身的可见性。

表现层的参数和属性使用完整功能名称，例如 `nativeSendHomeScreenViewModel`、`nativeSendSettingScreenViewModel`、`selectedFiles`、`activeDialog` 和 `settingScreenPreferences`。在导航分支外取得共享 ViewModel，页面通过具名参数接收同一实例。纯组件只接收数据和回调。

业务依赖的字段和构造参数使用具体领域与角色名称，例如 `fileGateway`、`transferGateway`、`notificationGateway`、`foregroundServiceGateway`、`settingPreferencesRepository` 和 `transferRuntimeCoordinator`，避免只写 `gateway`、`repository` 或 `runtime`。UseCase 依赖保留完整类型对应的名称及 `UseCase` 后缀，例如 `getSettingsUseCase`。存储、管理器和协程依赖也说明用途，例如 `preferencesDataStore`、`keyStore`、`notificationManager`、`applicationScope` 和 `ioDispatcher`。包名、导入路径及 SDK 定义的名称遵循原有 API，普通局部变量按实际语境命名。

## 属性与 ViewModel 分区

布局和类中的相关状态、派生属性及回调应连续归组，按职责组织，避免散落在文件各处。派生属性放在其依赖的状态之后，同一职责的回调放在一起。

ViewModel 的状态和事件声明集中在类的前部，再排列操作方法。方法按职责分区：中控可分为内容准备、设备发现与连接、传输控制、权限与生命周期、弹窗交互、错误与反馈；设置可分为偏好修改、前台服务与通知、权限与目录回流、弹窗交互、错误与反馈。构造函数中的依赖也按对应职责排列，便于查找。

使用简短的中文单行注释说明分区职责，例如 `// 页面交互状态`、`// 待发送内容`、`// 设备发现与连接`、`// 传输控制`。不要为每个 `val` 添加注释、机械重复属性名或建立空分区。独立的单个属性不必专门分区。

属性初始化和回调同样遵守参数规则：Kotlin 支持时使用具名参数，声明逐参数换行，调用按可读性换行。

## 文件与类型

按业务职责组织文件。`SharedFile`、`TransferRecord` 等独立模型各自使用同名文件。只服务于特定 ViewModel 的 UiState 默认和该 ViewModel 放在同一文件。专属子 DTO 跟随主 DTO，跨接口复用时再单独提取。

独立类型采用顶层声明。接收会话、发送会话和文件保存目标按职责拆分，通过构造参数建立协作关系。独立 Compose 组件遵循下方的单组件文件规则。

## 方法说明与职责拆分

每个方法都在声明前提供中文 KDoc，包括接口方法、私有方法、覆写方法、Composable 和操作符方法。每个值参数都必须有对应的 `@param`，解释实际用途、约束及回调触发时机；非 Unit 返回值用 `@return` 说明结果和失败语义。概述同时说明必要的状态修改、资源清理等副作用，不能只写一句方法摘要。类型 KDoc 说明单一职责与协作关系，构造参数通过 `@param` 或 `@property` 说明，计算属性的 KDoc 说明派生规则。不要只把方法名翻译一遍或为所有方法复制同一段描述。

方法名和参数名应在不阅读实现时也能表达领域动作。例如 `updateRecord(id, block)` 应明确为 `transformTransferRecord(transferRecordId, transformMatchingRecord)`；`mutableState` 应明确为 `mutableTransferState`。通用记录转换器留在状态持有类内部，公开调用优先使用 `markFileTransferring`、`updateTransferredBytes` 等实际领域动作。状态、会话、通知、接收请求和文件流使用各自的完整名称，避免依赖阅读函数体来猜测 `state`、`record`、`data`、`block` 或 `id` 的含义。通用基础设施中的类型参数、平台 API 约定和真正通用的 Lambda 参数可以保留惯用名称，但必须通过 KDoc 说明契约。

流程入口只表达业务步骤。发送流程分别调用输入校验、目标确认、会话创建、接收协商、逐文件上传、结果更新和资源清理；每一步由具有明确名称的方法或协作类型承载。设备发现、HTTP 协议、文件读写、会话状态和运行生命周期按职责拆开，避免将所有平台细节集中到一个引擎类。UI 同样提取有实际复用价值的状态无关组件或公共方法，页面只组合内容与交互，不复制相同的权限、错误或布局逻辑。

## UI 组件

页面放在 `ui.screen`，通过参数接收 ViewModel，无需 Preview。独立纯组件放入 `ui.component`，公共组件放入 `common` 和 `common.settings`。每个组件使用同名文件，文件内只保留该组件和一个无参私有的 `组件名Preview`。可复用组件的 KDoc 须提供真实调用示例。`Modifier` 默认在声明时排第一，在调用时以具名参数放在最后且不加尾逗号。间距组件可将核心参数放在首位。

ViewModel 通过 Use Case 访问 Gateway。已有数据流直接暴露，需要共享时再使用 `stateIn`。UiState 只表达必要的临时交互，互斥弹窗优先使用可空枚举。两个 ViewModel 分别通过 `MutableSharedFlow<NativeSendError?>` 发出错误。`NativeSendLayout` 分别使用 `LaunchedEffect` 收集，统一展示须明确确认的弹窗，确认时只调用相应来源的 `clearError()`。

使用 Michael Bull 的 `Result<Value, Error>` 表达预期失败。在平台边界复用 `catchingResult` 处理可恢复异常，保留必要的诊断信息。协程取消与严重运行时错误继续传播。资源清理由 `use` 或 `finally` 保证。上游读取的瞬时 I/O 故障可在 `retryWhen` 中按退避策略重试。

在 `Flow.catch` 或 `collect` 的错误处理中，已捕获的异常沿现有领域错误通道上报，禁止按异常类型筛选后重新抛出原异常。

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

构建对象和执行操作也应区分。`createReceivedFileOpenIntent(receivedFileRecord)` 只构造用于打开已保存文件的 Intent，实际启动由平台处理；设备的网络注册入口使用 `registerPeer(address)`。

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
