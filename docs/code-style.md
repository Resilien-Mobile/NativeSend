# Code style

Use one stable term for each NativeSend concept. These conventions follow RootLessStore's `docs/code-style.md`, with NativeSend's own domain vocabulary.

## Parameters and layout

Use named arguments for project-owned Kotlin functions, domain constructors and Compose UI calls. Keep every parameter on its own line in multi-parameter declarations and calls, with a trailing comma. Short single-parameter declarations and calls may stay on one line. Keep the final lambda outside parentheses when that improves readability.

```kotlin
SettingSwitch(
    iconRes = R.drawable.material_symbols_download,
    title = "允许接收文件",
    subtitle = receiveDescription,
    checked = appSettings.isReceiveEnabled,
    onChange = settingScreenActions::updateReceiveEnabled,
)
```

Java APIs do not support named arguments. Function-value invocations, operators, varargs and idiomatic standard-library and coroutine/Flow builders may also retain positional arguments; multi-argument calls still use one argument per line. Do not rewrite protocol strings, serialized field names or persisted enum values to satisfy formatting.

Use four-space indentation, explicit imports and separate lines for independent statements. Avoid semicolon-packed bodies and long inline UI declarations. The root `.editorconfig` defines IDE wrapping and trailing-comma settings.

Composable functions use PascalCase. The escaped `navigation.interface` package follows the reference structure and has a narrowly scoped package-name lint exception.

Top-level functions and properties, including extension declarations, omit `internal`. Class members retain their intended visibility; this convention does not change class visibility.

Use complete feature names for presentation parameters and properties: `nativeSendHomeScreenViewModel`, `nativeSendSettingScreenViewModel`, `homeScreenUiState`, `settingScreenUiState`, `homeScreenActions`, `settingScreenActions` and `appSettings`. Do not shorten them to `viewModel`, `state`, `actions` or `settings` in presentation APIs. Each ViewModel exposes its own named screen state and `uiEffects`; shared presentation contracts must not combine unrelated feature actions.

## Property organization

In layouts and classes, keep related state, derived properties and callbacks together in contiguous groups. Organize them by responsibility instead of scattering related declarations through the file. Place derived properties after the state they depend on, and keep callbacks for the same responsibility together.

Introduce meaningful groups with short single-line comments such as `// Selection state`, `// Derived presentation state` and `// User actions`. Describe the responsibility of the group; do not add a comment for every `val`, repeat property names or create empty sections. A standalone property does not need a section comment.

Property initializers and callbacks follow the same parameter rules: use named arguments wherever Kotlin supports them, and keep one parameter or argument per line.

## UI components

Screens compose reusable controls from `ui.components`. Components reused across features belong in `common` or a focused subpackage such as `common.settings`; feature-specific pieces remain in their feature package. Extract repeated layout and behavior with a clear role. Keep state and callbacks explicit, and avoid wrappers that add no useful boundary.

Keep UiState limited to necessary boolean interaction flags. Expose data and preference flows directly, using `stateIn` when appropriate. Domain errors never become UiState properties: follow RootLessStore with `MutableSharedFlow<NativeSendError?>` / `asSharedFlow`, emit errors in the ViewModel and emit `null` on confirmation. Collect both ViewModels' error events explicitly in `NativeSendLayout` using `LaunchedEffect`, and render one global dialog requiring button confirmation. Screens and page-dialog components do not collect errors. Fallible operation contracts use Michael Bull's `Result<Value, Error>`; ViewModels handle `onOk` / `onErr`, and exception adaptation belongs at platform boundaries with cancellation and fatal errors propagated.

## Domain

Keep these concepts consistent:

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

Do not interchange `Peer` with `Target`, `Member` or `Endpoint` when referring to the same model. File contents, file metadata and transfer records have distinct roles.

## Verbs

| Verb | Meaning |
| --- | --- |
| `get` | Read a current value once |
| `find` | Look up a value that may be absent |
| `require` | Look up a value that must exist |
| `list` | Read several objects once |
| `observe` | Return a Flow that tracks changes |
| `load` | Load from local persistence |
| `fetch` | Fetch from a remote peer |
| `refresh` | Update existing local state from its authoritative source |
| `sync` | Reconcile a supplied value with saved or runtime state |
| `switch` | Change a presentation state |
| `resolve` | Derive a result from context or candidates |
| `validate` | Check validity |
| `parse` | Convert a representation into a structured model |
| `create` | Create a domain entity |
| `add` | Add to an existing collection |
| `register` | Register a peer or platform resource |
| `remove` | Remove from a collection or configuration |
| `delete` | Delete persisted objects |
| `enable` / `disable` | Change an enabled state |
| `start` / `stop` | Begin or normally end a lifecycle |
| `abort` | Force or abnormally end an operation |
| `execute` | Run a defined operation |
| `prepare` | Prepare an operation without executing it |
| `initialize` | Establish first usable state |
| `restore` | Restore saved state |
| `recover` | Recover from failure or inconsistent state |
| `reset` | Return to a baseline |
| `cleanup` | Remove expired or residual resources |
| `reconcile` | Compare states and eliminate differences |
| `ensure` | Idempotently establish a postcondition |
| `post` | Emit a message or notification |

Repository reads that return Flow use `observe`; they are not called `get` or `load`. Settings synchronization and UI state changes remain separate operations.

## Class names

Use cases follow `[Verb][Domain][Qualifier?]UseCase`, for example `ObserveTransferStateUseCase`, `PrepareSharedFilesUseCase` and `SyncSettingsUseCase`. Repositories follow `[Domain]Repository`; implementations add `Impl`. Platform operations belong behind `[Domain]Gateway` contracts.

Single-object operations do not add `One`. Explicit quantities are useful when they change the meaning, such as preparing multiple shared files.

## Acronyms and booleans

Treat acronyms as normal camel-case words in Kotlin: `Uri`, `UiState`, `PeerId`, `FileDto`. Keep externally defined LocalSend JSON names, Android constants and persisted field/key strings unchanged.

Boolean models and public state use `is`, `has`, `can`, `should`, `needs` or `supports`, for example `isReceiveEnabled`, `isForegroundServiceRunning`, `hasNetworkPermission` and `shouldSaveAutomatically`.

## Responsibilities

Prefer a precise domain, verb and role over broad names such as `handle`, `process`, `manage`, `helper` or `utils`. Keep Compose components, UI state, use cases, repository contracts and platform implementations in their owning modules. Shared resources or actual infrastructure belong in core; feature models and UI callbacks do not.
