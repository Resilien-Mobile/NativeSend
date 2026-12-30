# AGENTS.md — 面向领域的架构与编码范式

> Domain-Oriented Architecture & Coding Paradigm

本文件是项目级 AI 编码与架构协作规范，适用于 Kotlin、Coroutines、Flow、Jetpack Compose 与 Compose Multiplatform 项目。参考 RootLessStore 和 AnyCloud 的架构理念（以项目维护者描述的原则为准），在不破坏现有行为的前提下，建立自身的领域语言、错误体系、公共能力与 UI 组件体系。

## NativeSend 默认交付与回归

- VPN 环境默认按规则模式验证。不要假定用户开启了全局模式，测试结束也不要切换到全局模式。请保持系统「阻止未使用 VPN 的连接」的现有设置。
- 代码变更完成后默认运行 `python3 tools/verify_release.py`，交付 `app/build/outputs/apk/release/app-release.apk`。在已授权设备上覆盖安装、启动并验证实际 Release 的界面和 LocalSend HTTP 收发。多设备通过 `ANDROID_SERIAL` 选择，监听端口从设备设置读取，可用 `NATIVESEND_PORT` 覆盖。一次性模拟器可增加 `NATIVESEND_VERIFY_STORAGE=1` 验证文件和文字落盘。
- 复用项目根目录的 `NativeSend.jks` 和 `key.txt`。签名材料仅保存在本机，禁止提交、打印或发送密码。签名材料缺失时不要自动重建或改用其他签名。覆盖安装失败时不得自行卸载原应用或清空用户数据。
- Release 异常优先通过日志和映射定位，从代码、生命周期或依赖用法解决。尽量少改 R8，确需规则时仅针对已证实的依赖，并用优化后的安装包复验。
- 回归失败应定位、修复并重跑。无法验证或跳过的项目须如实说明。仅有构建成功或 Gradle 的 `NO-SOURCE` 不能视作真机回归通过。

## 1. 核心原则

- **Domain First**：领域优先，先理解业务，再选择技术实现。
- **Semantic First**：语义优先，代码应准确表达业务事实与行为。
- **Reuse before Implementation**：优先复用已有实现、标准库与成熟第三方库。
- **Composition over Inheritance**：组合优于继承。
- **Explicit over Implicit**：显式优于隐式。
- **Declarative over Imperative**：优先采用声明式表达。
- **Stateless by Default**：默认不额外持有状态。
- **Single Source of Truth**：保持单一事实来源，不复制可推导状态。
- **Minimal Necessary Complexity**：每一项复杂度都必须有存在的理由。

不得为了架构而架构、为了抽象而抽象、为了状态管理而制造状态。必须优先保证正确性、可编译性、资源安全与现有行为；偏离本规范时说明原因。

## 2. 架构、职责边界与文件组织

推荐职责布局如下，实际目录应尊重现有项目，不机械创建空层或强制拆分模块：

```text
domain/
    model/
    error/
    repository/
    gateway/
data/
    repository/
    gateway/
    datasource/
    mapper/
util/
    extension/
    result/
    coroutine/
ui/
    component/
```

Soqua 的 `domain` 独立保存领域模型与契约。云端、本机推理、MCP、Shell 和语音的实现归入 `data`。
`util` 只放通用辅助方法，不放业务流程、领域契约或平台实现。

### 2.1 Domain

领域层表达业务事实、规则与约束。主动识别 Domain Model、Value Object、Domain Error、Domain Policy、Repository Contract、Gateway Contract。不得简单复刻数据库实体、网络 DTO 或 UI 表单。原则上不依赖 UI 框架、数据库实现、网络框架或平台 API。

### 2.2 Use Case

**流程归于 Use Case，核心操作归于 Gateway 和 Repository。**

Use Case 负责业务目标、流程编排、领域规则校验、多个能力之间的协调、操作顺序、错误传播与事务边界协调。具体事务机制由相应实现边界提供。

禁止在 Use Case 直接操作 UI、ViewModel、平台 API、网络请求或数据库细节。具有独立业务语义、编排价值或复用价值的操作应建立 Use Case；不要为简单转发机械增加一层。

### 2.3 Gateway

Gateway 是领域与外部系统、平台能力之间的边界，例如 `AuthenticationGateway`、`FileSystemGateway`、`CameraGateway`、`CloudStorageGateway`、`PackageInstallationGateway`。

Gateway 应表达领域需要什么能力，而非第三方库如何实现。不得将第三方 SDK 内部类型、异常及实现细节泄漏到领域契约。Gateway 公共方法必须具有完整 KDoc。

### 2.4 Repository

Repository 负责领域数据访问、持久化、观察、缓存协调及事实来源管理，包括读取、保存、更新、删除与持续观察。不得演变为承载所有业务逻辑的万能 Service。

| 职责 | 面向对象 |
| --- | --- |
| Use Case | 业务目标及完成流程 |
| Gateway | 外部系统及其能力 |
| Repository | 领域数据及其生命周期 |
| Presentation | 展示、交互与必要的界面协调 |

### 2.5 Kotlin 文件的合并与拆分

先按职责确定模块，再按业务领域或功能分组。只服务于一个主体、通常随它一起修改的声明，默认与主体同文件，文件以主体命名。具有独立职责或被多个主体复用的类型，按自身语义拆分。

- **ViewModel 与 UiState** 默认同文件。例如 Soqua 的 `SpeechViewModel.kt` 同时定义 `SpeechViewModel` 和 `SpeechUiState`。是否需要 UiState 见第 9 节。
- **主 DTO 与专属子 DTO** 放在同一文件，按从外到内的顺序声明。例如 AnyCloud 的 `OpenAiResponseDto.kt` 依次定义 `OpenAiResponseDto`、`OpenAiOutputDto` 和 `OpenAiOutputContentDto`。嵌套关系可通过字段表达，无需强制嵌套类。跨请求或响应复用的子 DTO 再独立成文件。网络协议 DTO 仍放在对应的适配层。
- **纯 Compose 组件** 即使只由一个 Screen 使用，一旦提取为独立组件，也要按第 10 节单独建文件。

## 3. 领域语言与动词表

建立项目自己的 Ubiquitous Language。相同领域概念在 Domain、Use Case、Gateway、Repository、ViewModel 与 UI 中保持一致命名。新增领域概念或动词前先检查已有定义，避免随意创造同义词。

以下为初始动词表，项目可根据实际领域扩充：

| 动词 | 语义 |
| --- | --- |
| get | 获取当前数据或快照 |
| observe | 持续观察变化 |
| fetch | 从指定来源主动获取数据 |
| refresh | 刷新现有数据 |
| find | 查找可能不存在的对象 |
| create | 创建领域对象 |
| update | 更新已有对象 |
| save | 保存领域数据 |
| delete | 删除持久化对象 |
| remove | 移除关联或集合成员 |
| resolve | 根据上下文解析目标 |
| validate | 校验领域规则 |
| ensure | 确保条件成立 |
| synchronize | 协调数据来源的一致性 |
| acquire / release | 获取 / 释放具有生命周期的资源 |
| activate / deactivate | 激活 / 停用领域能力或对象 |

避免 `handleData`、`processSomething`、`doAction`、`executeTask`、`manageState` 等缺乏领域语义的命名；框架约定或上下文明确的通用操作除外。

## 4. 领域建模

优先使用 Kotlin 类型系统表达业务约束。合理使用 data class、value class、sealed interface、sealed class、enum class、不可变集合和扩展函数。

不要让具有独立业务语义和约束的概念长期停留在 String、Int、Boolean 等基础类型中，也不要为没有实际价值的基础类型机械创建包装类。

```kotlin
@JvmInline
value class CloudFileId(val value: String)

@JvmInline
value class LocalFilePath(val value: String)

suspend fun downloadFile(
    cloudFileId: CloudFileId,
    destinationPath: LocalFilePath,
): Result<DownloadedFile, FileDownloadError>
```

领域模型应减少非法状态、消除歧义，并让类型系统承担可表达的业务约束。

## 5. 领域错误与 Result 范式

### 5.1 错误建模

错误也是领域的一部分。可预期的业务失败使用类型化返回值表达，而不是仅使用 Exception、Throwable、String 或 Boolean。按照操作或领域建立具有独立语义的错误类型，不要将所有错误堆入全局 Error 枚举。

```kotlin
sealed interface FileDownloadError {

    data object FileNotFound : FileDownloadError

    data object InsufficientStorage : FileDownloadError

    data object PermissionDenied : FileDownloadError

    data object NetworkUnavailable : FileDownloadError

    data class Unexpected(val cause: Throwable) : FileDownloadError

}
```

仅在确有必要且不泄漏不应暴露的实现细节时保留原始 cause。协程取消、严重运行时错误及不可恢复异常不得随意转换成普通领域错误。

### 5.2 Result 辅助能力

优先复用项目已有类型化 `Result<T, E>`、Either 或其他统一错误处理体系。Kotlin 标准库 `Result<T>` 只有一个类型参数，不得混淆。

优先复用已有的 `map`、`mapError`、`flatMap`、`recover`、`fold`、`onSuccess`、`onFailure`、`getOrElse` 等能力。仅在缺失且确有复用价值时补充辅助方法，禁止在不同模块重复实现。

### 5.3 异常处理

尽量不在业务流程中散布 try/catch。优先在 Gateway / Repository 实现边界、第三方适配层或统一 Result 转换辅助方法中处理可预期异常。

- 不得随意捕获 Throwable 或吞掉异常。
- 使用 runCatching 或自定义捕获辅助方法时，必须保证 CancellationException 正常传播；不要默认认为 runCatching 是协程安全的。
- 必要的 try/catch、try/finally 与资源清理必须保留，不能为了形式上的简洁破坏行为。
- 错误转换应保留必要的诊断信息，但不得泄漏敏感数据。

## 6. 第三方库与复用

实现基础设施、算法、扩展函数或通用能力之前，按以下顺序检查：

1. 项目现有实现。
2. Kotlin 标准库。
3. kotlinx 生态及当前项目依赖。
4. 成熟且适合项目的第三方库。
5. 必要时自行实现。

可考虑 kotlinx.coroutines、kotlinx.serialization、kotlinx.collections.immutable、kotlinx.datetime、Arrow、Ktor、Okio 等，但不得将候选库视为必须引入的依赖。

引入依赖前考虑维护情况、平台兼容性、许可证、体积、适配成本与项目现有版本。不得为了节省几行代码引入大型依赖，不得让第三方库主导领域模型。

## 7. 协程与并发

优先结构化并发，明确 CoroutineScope 所有权、生命周期与取消行为。禁止无必要使用 GlobalScope、创建独立 CoroutineScope 或嵌套 launch、async、withContext。

默认不使用 Mutex、Semaphore 或其他显式锁。存在真实共享可变状态竞争、临界区、资源互斥或原子性需求时才引入。

优先评估不可变数据、单一事实来源、MutableStateFlow.update、原子操作、数据库事务、现有并发安全组件、结构化并发与资源所有权。注意这些方式并不天然保证多步骤业务操作的原子性。

必须使用锁时，说明保护的资源、不加锁的风险与临界区范围；不要因为默认不加锁而引入数据竞争。

## 8. ViewModel

ViewModel 是 UI 与业务能力之间的协调者，负责暴露数据、接收用户意图、调用业务能力、管理必要的临时状态、转换展示语义及协调界面生命周期内的任务。

**ViewModel 禁止直接依赖 Gateway，必须通过 Use Case 访问。** 这也适用于状态观察、同步查询和单次调用。Use Case 可以提供原有的只读 Flow，不向 ViewModel 返回 Gateway 实例。

复杂流程下沉至 Use Case。禁止在 ViewModel 中堆积领域规则、数据库访问、网络调用及平台能力实现。

## 9. UI State 与 Flow

### 9.1 默认不创建 UiState

不强制每个 ViewModel 建立 UiState，不把已有 Flow 和领域数据全部复制到巨大 UiState 中。已有 Flow 优先直接暴露；需要共享、缓存最新值或转换为 StateFlow 时再使用 stateIn。UI 根据平台和生命周期自行 collect，例如在适用环境使用 collectAsStateWithLifecycle。

```kotlin
val availableCloudFiles = cloudFileRepository
    .observeAvailableFiles()
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )
```

根据真实加载语义选择初始值，不要把尚未加载误表示为已确认无数据。共享策略和订阅生命周期应根据实际需求确定。

### 9.2 UiState 的职责与位置

UiState 用于必要的临时交互状态，或确实需要保持一致性的状态组合。仅限组件的状态可优先留在组件内部。UiState 默认与对应 ViewModel 同文件（见第 2.5 节），只有确有共享、规模或独立建模需求时才拆分。

```kotlin
data class CameraUiState(
    val isCameraOpen: Boolean = false,
    val isFlashEnabled: Boolean = false,
    val isCameraSwitchAvailable: Boolean = false,
    val isPermissionDialogVisible: Boolean = false,
)
```

上述字段仅在确属 UI 临时状态时才放入 UiState；若实际状态由 Gateway 或 Repository 提供，通过用例观察原始数据流，不额外复制。

### 9.3 禁止状态镜像同步

禁止通过以下方式机械同步 UI State：

- 在 ViewModel 使用 while (true) 或定时轮询复制状态。
- 为镜像已有状态创建额外 collect。
- 使用 Effect 将已有状态重复写入 UiState。
- 在多个 MutableStateFlow 之间进行双向同步。
- 通过 setter 人为维护可推导状态。

可派生状态优先使用 map、combine、stateIn 等 Flow 操作，或由 UI 直接推导。Effect 仅用于真实副作用，不用于状态镜像。真实事件消费、外部资源监听、必要的长期任务不属于上述机械同步，但必须正确管理生命周期。

### 9.4 状态命名

使用 `isCameraOpen`、`isCameraAvailable`、`isFlashEnabled`、`isDialogVisible`、`isDownloadInProgress`、`hasStoragePermission`、`canRetryDownload`、`shouldDisplayWarning` 等完整语义。避免无上下文的 `flag`、`loading`、`show`、`enabled`、`state`。互斥状态优先考虑 sealed interface 或 enum class，减少非法 Boolean 组合。

## 10. Compose 页面与组件组织

### 10.1 页面调用关系

常规 Android 页面采用 **Activity → Layout → Scaffold → Screen**。Layout 和 Screen 各自使用与函数同名的文件，分别放在 `ui/layout` 和 `ui/screen`，需要时再按功能分组。

| 层级 | 职责 |
| --- | --- |
| Activity | 处理系统入口、窗口和必要的生命周期回调，在 `setContent` 中调用 Layout。通过参数传入入口数据和 `finish()` 等平台回调，业务判断与流程编排交给领域层和 Use Case。 |
| Layout | 组合主题、导航与页面级控件，调用 `Scaffold` 或已有的 `LargeTopBarScaffold` 等容器。 |
| Scaffold | 承载顶栏、底栏和悬浮按钮等，在内容槽中调用 Screen，并传递内容边距或已应用边距的 Modifier。多页面时可在内容槽中通过导航选择 Screen。 |
| Screen | 通过参数接收所需的 ViewModel、布局参数和回调，按生命周期收集数据，组合页面内容并转发用户意图。避免重复搭建外层已有的 Scaffold。 |

例如 AnyCloud 的 `PurchaseActivity` 在 `setContent` 中调用 `PurchaseLayout` 并传入返回回调，后者在 `Scaffold` 的内容槽中调用 `PurchaseScreen`。

### 10.2 ViewModel 的作用域与传递

当 Layout 与 Screen 之间或多个 Screen 之间需要共享 ViewModel 时，由共同的 Layout 在导航分支外获取 ViewModel，通过具名参数把**同一实例**传给需要它的 Screen。各 Screen 不再分别获取这份 ViewModel。仅供某个页面使用的 ViewModel 留在该页面的作用域内。

例如 RootLessStore 的 `ProcessActivityLayout` 将 `processManagerViewModel` 传给 `ProcessManagerScreen`，每个详情页则在自己的导航条目内获取独立的 `ProcessDetailsViewModel`。

### 10.3 纯组件文件与 Preview

主动提取重复布局、交互、Modifier 组合、样式、页面容器、列表项、加载、空状态、错误状态、对话框、输入组件与间距规范，逐步形成自身组件库和 Design System。

通用组件放在 `ui/component/common`，页面专用组件按功能放在 `ui/component/<功能>`。纯组件尽可能无状态，通过参数接收数据、通过回调表达用户意图，不直接依赖 ViewModel、Repository 或 Use Case。无需为仅使用一次且没有独立语义的布局片段创建组件。

**一个纯组件 = 一个同名 `.kt` 文件 + 一个组件函数 + 一个私有 Preview 函数。** 文件名与组件函数名大小写一致。不要在同一文件追加重载、辅助函数或其他组件。例如 `VerticalSpacer` 与 `HorizontalSpacer` 分别放在 `VerticalSpacer.kt` 和 `HorizontalSpacer.kt`。

| 对象 | Preview 要求 |
| --- | --- |
| 可独立渲染的纯组件，包括页面专用组件 | 同文件只写一个无参的私有预览函数，命名为 `组件名Preview`。标注 `@Composable`，并选用 `@Preview` 或 `@PreviewLightDark`。使用示例数据和空回调渲染组件。 |
| 无法独立渲染的 Menu、Popup 浮层 | 仅免除 Preview，仍须同名独立文件、单组件函数和 KDoc。可单独渲染的菜单项、按钮等照常预览。 |
| Screen | 不写 Preview。ViewModel 通过参数提供，预览放在抽出的纯组件上，无需为预览构造 ViewModel。 |

组件的 KDoc 按复用范围区分，见第 17 节。

## 11. Modifier 参数规范

**面向签名，Modifier 排第一；面向使用，Modifier 排最后。**

自定义 Composable 的 Modifier 默认作为第一个参数，通常提供默认值 `Modifier`。调用时使用具名参数放在最后，最后的 Modifier 表达式不加尾逗号。

以下片段仅展示参数顺序。包含 KDoc 和 Preview 的组件示例见第 17 节。

```kotlin
@Composable
fun AppActionCard(
    modifier: Modifier = Modifier,
    title: String,
    description: String,
    onClick: () -> Unit,
) {

    // Render the action card.
    Card(
        onClick = onClick,
        modifier = modifier
    ) {
        Text(title)
        Text(description)
    }

}
```

```kotlin
AppActionCard(
    title = title,
    description = description,
    onClick = onClick,
    modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp)
)
```

对于 `VerticalSpacer(2.dp)` 这类核心参数极明确的基础组件，允许将核心参数放在签名首位，Modifier 紧随其后。第三方组件遵循实际 API；必要的 trailing lambda 也以合法语法和可读性为准，不为格式强行包装。

## 12. 函数声明与参数传递

### 12.1 声明时的形参换行

**只要有形参，左括号后就换行，每个形参独占一行，哪怕只有一个。** 形参相对声明缩进一级，右括号另起一行，与声明对齐。返回类型、`=` 或方法体左花括号接在右括号之后。短方法、局部函数、扩展函数、Composable 和表达式体函数都遵守此规则。

以助理面板的拖动和高度换算为例，下面分别展示双参数方法的签名和单参数方法的表达式体。

```kotlin
fun drag(
    bounds: SheetBounds,
    delta: Float
): Boolean

fun height(
    position: Float
) = if (position <= 1f) half * position else half + (full - half) * (position - 1f)
```

**无参方法按签名长度和语义排版。** 短名称保留 `fun grab()`。名称较长时先检查是否有冗余，保留准确表达语义所需的词。若签名仍很长，保留行末的 `(`，下一行直接写 `)`，中间不插入空白行。

```kotlin
@Composable
fun getExpressiveListItemContainerShape(
): RoundedCornerShape {

    return RoundedCornerShape(4.dp)

}
```

### 12.2 调用时的实参传递

第 12.1 节的强制换行仅适用于函数声明。调用时按可读性排版，简短且语义明确的调用可保留在一行。

默认使用具名参数，尤其是同类型的多个参数、Boolean、缺乏上下文的数值或顺序不明显的参数。

```kotlin
downloadFile(
    cloudFileId = selectedCloudFileId,
    destinationPath = downloadDestinationPath,
)
```

当参数语义可以从方法名称和上下文直接推导时，允许使用简洁的位置参数：

```kotlin
VerticalSpacer(2.dp)
HorizontalSpacer(8.dp)
Text("Hello")
delay(1_000)
```

不为形式统一写出无意义的具名参数，也不得为了简短牺牲业务语义。

## 13. 命名与语义透明度

变量、参数、类型、方法使用完整语义，不进行无必要的简写、缩写或过度浓缩。

| 不推荐 | 推荐 |
| --- | --- |
| cfg | applicationConfiguration |
| repo | cloudFileRepository |
| res | fileDownloadResult |
| ctx | applicationContext |
| vm | cameraViewModel |
| `val menu = getCurrentMenuState()` | `val currentMenuState = getCurrentMenuState()` |
| `val file = getSelectedCloudFile()` | `val selectedCloudFile = getSelectedCloudFile()` |
| `val result = validateDownloadPermission()` | `val downloadPermissionValidationResult = validateDownloadPermission()` |

避免冗长且重复上下文的名称。泛型 T、E、R、极简 Lambda 的 it 和具有明确行业共识的缩写可作为例外。复杂 Lambda 参数应显式命名。

## 14. 方法体与排版

使用花括号定义的非空方法体，开括号后及闭括号前必须各保留一个真正的空行（不含空格字符）。

```kotlin
suspend fun refreshAvailableCloudFiles() {

    // Refresh cloud file information.
    cloudFileRepository.refreshAvailableFiles()

}
```

足够简单的方法可以使用 expression body：

```kotlin
fun isCameraAvailable(): Boolean =
    cameraGateway.isCameraAvailable()
```

空方法体、极简 Lambda 与紧凑语言表达式可省略方法体内的首尾空行，函数声明仍按第 12.1 节换行。不要为制造空行改变代码语义；格式化工具与本规范冲突时说明并协调，不反复制造无意义 diff。

## 15. 链式调用

具有多个处理步骤的链式调用推荐一行一个调用，保持数据流清晰。

```kotlin
val availableCloudFiles = cloudFileRepository
    .observeAvailableFiles()
    .map { cloudFiles ->
        cloudFiles.filter { cloudFile ->
            cloudFile.isAvailable
        }
    }
    .distinctUntilChanged()
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )
```

非常简短且语义连续的表达式可保留单行，例如：

```kotlin
val displayValue = result.let { it * 4 }.toString()
val normalizedName = name.trim().lowercase()
```

## 16. 代码分块与注释

方法按业务步骤合理分块，独立代码段使用简洁准确的分段注释，说明该步骤做什么、为什么需要、在整体流程中的作用以及必要约束。避免仅复述赋值、调用等显而易见的动作。

例如（以下示意假设相关操作已经统一为兼容的领域错误类型，并复用项目已有 flatMap）：

```kotlin
suspend operator fun invoke(
    cloudFileId: CloudFileId,
    destinationPath: LocalFilePath,
): Result<DownloadedFile, FileDownloadError> {

    // Resolve the requested file before accessing remote resources.
    return cloudFileRepository
        .findCloudFile(cloudFileId)
        .flatMap { cloudFile ->

            // Validate local prerequisites before starting the transfer.
            fileSystemGateway
                .validateDownloadDestination(destinationPath)
                .flatMap {

                    // Delegate the actual transfer to the cloud gateway.
                    cloudStorageGateway.downloadFile(
                        cloudFile = cloudFile,
                        destinationPath = destinationPath,
                    )

                }

        }

}
```

若辅助函数并不支持上述 suspend 调用方式，应按真实 API 调整，不虚构函数签名。存在过多独立步骤时评估是否拆分为具有独立语义的方法。注释语言遵循项目已有约定。

## 17. KDoc

原则上，每个具备独立职责的方法尽量添加 KDoc。公共辅助方法、扩展函数、Gateway 方法、Repository 公共契约、公共 Use Case、具有复杂约束的领域模型和其他公共 API 必须具有完整 KDoc。Compose 组件按复用范围执行以下规则，即使函数声明为 `public` 也适用。

- **可复用组件** 必须有完整 KDoc，说明用途、适用场景、各参数含义、状态由谁持有、回调触发时机及必要约束，并提供调用示例。
- **Screen 等单一场景专用组件** 只需用 `@param` 逐项说明参数。例如说明 ViewModel 由谁提供、内容边距应用到哪里、回调何时触发。无需额外提供调用示例。

完整文档应按实际行为说明核心职责、适用场景、参数、返回值及错误语义、前置条件、副作用、生命周期、并发或线程安全约束，并提供使用示例。对于不适用的项目无需机械填写；不得虚构行为或复述方法名称。

### Gateway 示例

```kotlin
/**
 * Downloads a cloud file to the specified local destination.
 *
 * Use this operation to transfer a domain file without exposing
 * provider-specific details. Expected failures are represented by
 * [FileDownloadError]. Coroutine cancellation is propagated.
 *
 * Example:
 * ```
 * cloudStorageGateway.downloadFile(
 *     cloudFile = selectedCloudFile,
 *     destinationPath = localDownloadPath,
 * )
 * ```
 *
 * @param cloudFile The domain file describing the remote resource.
 * @param destinationPath The local destination of the download.
 * @return The downloaded file or a domain-specific download error.
 */
suspend fun downloadFile(
    cloudFile: CloudFile,
    destinationPath: LocalFilePath,
): Result<DownloadedFile, FileDownloadError>
```

### 可复用组件示例 · `VerticalSpacer.kt`

```kotlin
/**
 * Inserts vertical space between UI elements.
 *
 * Use inside vertical layouts to express spacing without repeatedly
 * constructing a Spacer modifier.
 *
 * Example:
 * ```
 * VerticalSpacer(8.dp)
 * ```
 *
 * @param height The vertical space to reserve.
 * @param modifier Additional layout configuration for the spacer.
 */
@Composable
fun VerticalSpacer(
    height: Dp,
    modifier: Modifier = Modifier,
) {

    Spacer(
        modifier = modifier.height(height)
    )

}

@PreviewLightDark
@Composable
private fun VerticalSpacerPreview() {

    SoquaTheme(isDynamicColorEnabled = false) {
        Surface {
            Column {
                Text("上方内容")
                VerticalSpacer(8.dp)
                Text("下方内容")
            }
        }
    }

}
```

上例采用基础组件的位置参数例外。文档必须与实现一致，示例应使用真实可用的 API；必要时补充 @throws、@see、@sample 等标签。

### Screen 参数注释示例 · `ModelScreen`

```kotlin
/**
 * @param modifier 应用于模型设置页的最外层容器。
 * @param onBack 用户返回或设置保存成功时调用。传输中返回需先确认放弃传输。
 * @param viewModel 管理配置草稿和模型操作，默认由当前导航条目的作用域提供。
 */
```

## 18. 抽象与公共能力

主动沉淀 Result Extensions、Flow Extensions、Coroutine Utilities、Domain Error Mappers、File System Utilities、Modifier Extensions、Reusable Components 与 Design Tokens 等能力。

按自身语义组织公共代码，不堆入万能 Utils.kt、Manager、Helper、Service 或 BaseViewModel。不为单一实现添加无意义的多层转发，不对假设中的未来需求提前制造扩展点。抽象来自真实共性或明确需求。

## 19. 重构与持续演进

发现业务流程、错误处理、辅助方法或 UI 重复，ViewModel 职责过重，状态镜像，第三方细节泄漏，基础类型缺乏领域语义，无必要的锁、异常捕获或协程嵌套时，主动评估重构价值。

优先局部、渐进、可验证的重构，保持原有行为及兼容性。除非需求明确要求，不因局部任务无依据地重写整个项目。

## 20. AI 执行协议

实现需求前必须检查项目已有架构、领域模型、动词表、错误体系、公共组件、依赖与相关测试。

1. 理解真实业务目标及所属领域。
2. 搜索已有实现和可复用能力。
3. 判断职责属于 Use Case、Gateway、Repository 或 Presentation，按第 2.5 节和第 10 节确定文件归属及拆分方式。
4. 判断是否需要新的领域模型与领域错误。
5. 优先复用已有方法、组件及第三方库。
6. 交付最小且完整的解决方案。
7. 检查状态、错误、并发、资源及生命周期语义。
8. 按复用范围补充 KDoc，为可独立渲染的纯组件提供 Preview，补充分段注释及必要测试。
9. 运行适用的构建、测试及静态检查；无法运行时明确说明。

不得虚构项目中的类型、方法、依赖或第三方 API。不能确认时检查源码、现有依赖或官方文档；仍无法确认则明确假设。项目已有成熟约定时优先兼容，不未经说明引入另一套体系。

## 21. 交付前自检

- [ ] 领域语义、模型、错误及动词表是否一致？
- [ ] 专属 UiState、嵌套子 DTO 是否分别与对应 ViewModel、主 DTO 同文件？拆分是否有独立使用或维护的理由？
- [ ] 流程是否位于合适的 Use Case，核心操作是否归于 Gateway / Repository？
- [ ] ViewModel 是否仅通过 Use Case 访问 Gateway，包括只读状态与同步查询？
- [ ] 是否优先复用现有能力，没有多余依赖或抽象？
- [ ] 是否避免不必要的 try/catch，并正确传播协程取消？
- [ ] 是否避免不必要的 Mutex，同时保证真实并发安全？
- [ ] 是否避免 UI State 镜像，优先使用 Flow 派生及 UI collect？
- [ ] 常规页面是否遵循 Activity → Layout → Scaffold → Screen，Activity 是否只处理必要的平台职责？
- [ ] 需要共享时，Layout 是否将同一个 ViewModel 实例传给各 Screen？
- [ ] 是否复用公共组件及 UI 辅助方法？
- [ ] 纯组件是否一个同名文件、一个组件函数、一个私有 Preview？无法独立渲染的 Menu、Popup 是否仅免除 Preview？Screen 是否省略 Preview？
- [ ] Modifier 签名和调用顺序是否符合规范？
- [ ] 有参函数是否每个形参独占一行、右括号另起一行，单参数也不例外？长无参签名是否按需拆行？
- [ ] 具名参数与位置参数是否选择合理？
- [ ] 变量和参数是否完整表达业务语义？
- [ ] 方法体首尾空行、链式调用和代码分块是否正确？
- [ ] 可复用组件及其他要求完整文档的 API 是否有完整 KDoc 和真实用例？Screen 等专用组件是否逐项说明了参数？
- [ ] 是否保持原有功能、兼容性、资源安全及可编译性？
- [ ] 是否完成适用的验证，并如实报告未验证内容及规范例外？

## 22. 最终原则

以领域为核心，以 Use Case 编排流程，以 Gateway 与 Repository 承载核心能力，以类型系统表达约束，以复用控制复杂度，以完整语义表达代码。

让代码成为领域语言的表达，让架构自然反映业务职责，让每一项复杂度都有存在的理由。
