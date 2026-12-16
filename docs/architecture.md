# Architecture

NativeSend follows the module responsibilities and dependency direction of the local RootLessStore project. The reference project is read as design material only. It is not modified, executed, or included as a source dependency.

| RootLessStore module | NativeSend module | Responsibility |
| --- | --- | --- |
| `app` | `app` | Android application/activity bootstrap, system-following Material 3 theme wrapper, incoming intent dispatch and manifest assembly |
| `domain` | `domain` | Pure Kotlin models, repository contracts and platform gateway contracts |
| `data` | `data` | LocalSend networking, DataStore, file access and Android gateway implementations |
| `application` | `application` | Use cases and the transfer runtime coordinator |
| `ui` | `ui` | Compose layout, platform effects, screens, components, navigation, UI state and Hilt ViewModel |
| `core` | `core` | Shared coroutine bindings and Android resources |
| `service` | `service` | Explicitly enabled Android foreground receiver service |

RootLessStore's `illusioncube` module belongs to its plugin/runtime business. NativeSend has no equivalent feature, so it does not add an empty placeholder module or import that implementation.

## Dependency direction

Production project dependencies follow this direction:

```mermaid
flowchart TD
    app --> application
    app --> ui
    app --> service
    app --> domain
    ui --> application
    ui --> domain
    ui --> core
    service --> application
    service --> domain
    application --> data
    application --> domain
    application --> core
    data --> domain
    data --> core
```

`domain` and `core` have no project dependencies. `domain` uses the Kotlin/JVM plugin and contains no Android or Compose imports. The reference permits `application → data`; NativeSend preserves that Gradle relationship while use cases consume the domain interfaces.

## Code organization

Every module uses `src/main/kotlin`. Feature code follows the reference package roles:

```text
app/             NativeSendApplication, MainActivity
core/di/         shared coroutine scope and dispatcher bindings
domain/
  peer/model/
  setting/model/, repository/
  transfer/model/, gateway/, repository/
  file/gateway/, notification/gateway/, runtime/gateway/
data/
  datastore/
  setting/repository/, module/
  transfer/network/, gateway/, repository/, module/
  file/gateway/, module/
  notification/gateway/, module/
  runtime/gateway/, module/
application/
  file/, setting/, transfer/, notification/, runtime/
ui/
  layout/        NativeSendLayout and NativeSendPlatformEffects
  components/    shared controls and feature NecessaryComponents objects
  model/, uistate/, screens/, navigation/
service/receiver/ TransferService
```

The domain keeps file references as URI strings. Android `Context`, `ContentResolver`, `Uri`, notification objects and socket implementations stay in platform modules. Default device-model naming is supplied by data; constructing domain settings needs no Android runtime.

`AppActions`, `AppUiState` and `UiEffect` are presentation contracts in `ui.uistate`. Presentation parameters use the complete names `nativeSendViewModel`, `appUiState`, `appActions` and `appSettings`. `NativeSendViewModel` exposes its public streams as `appUiState` and `uiEffects` and receives use cases through its constructor. It does not retrieve an application container or instantiate repositories and network engines.

The Material 3 dependency explicitly uses version `1.5.0` for the public Expressive `LargeFlexibleTopAppBar` API.

## Compose entry and Android effects

`MainActivity` initializes the Android host, enables edge-to-edge display and dispatches incoming share and notification intents. Its composition selects the official Material 3 `lightColorScheme()` or `darkColorScheme()` using `isSystemInDarkTheme()` and passes that scheme to `MaterialTheme` around `NativeSendLayout()`. It does not register Compose launchers, collect presentation state or construct navigation and screen content.

`ui.layout.NativeSendLayout` is the single layout implementation. Its `nativeSendViewModel` parameter defaults to `viewModel<NativeSendViewModel>()`, using the host Activity's ViewModelStore and Hilt-aware default factory to obtain the same instance used for intent handling. It collects `nativeSendViewModel.appUiState` and owns the Navigation3 back stack, `NavDisplay`, a fixed bottom `NavigationBar` and Material 3 `Scaffold`. Feature screens receive `appUiState` and `appActions` and render ordinary single-column destination content. There is no width-based expanded-layout state, navigation rail, internal theme wrapper, parallel rendering overload or separate navigation scaffold file.

Each feature's `NecessaryComponents` object provides its corresponding `SendScreenTopAppBar`, `ReceiveScreenTopAppBar`, `HistoryScreenTopAppBar` or `SettingScreenTopAppBar`, implemented with the Material 3 Expressive `LargeFlexibleTopAppBar`. `NativeSendLayout` selects the appropriate bar by the current navigation key in `Scaffold.topBar`. Inside `key(currentNavigationKey)`, the layout creates `TopAppBarDefaults.exitUntilCollapsedScrollBehavior()`, connects its `nestedScrollConnection` to the `Scaffold` modifier and passes that same `scrollBehavior` instance to the selected bar. The four bar components only receive and forward the behavior; screen bodies keep their existing vertical scrolling content and do not own app-bar state. Upward scrolling collapses the bar; pulling down after the content reaches the top expands it, with fling and snap behavior. Switching peer root pages creates a fresh expanded state in the new key scope, synchronized with that page's content. The bars retain their page actions. The history clear action lives in `HistoryScreenTopAppBar`, while the layout owns `activeDialog` and the confirmation dialog. Shared controls remain in `components.common`, with shared settings controls in `components.common.settings`; feature components stay with their feature's `NecessaryComponents` object.

The layout exclusively owns its `NavBackStack`, initialized with `SendScreenKey`. `NativeSendNavigationKey` also declares the bottom-navigation `title` and `icon`; the four serializable destination objects implement them with computed getters rather than serialized backing fields. Bottom navigation uses `List<NativeSendNavigationKey>` directly for display and comparison, without a conversion enum. All four destinations are peer root pages: selecting the current key does nothing; selecting a different key clears the stack and adds that key, leaving only the current destination. The back callback directly invokes `removeLastOrNull()`, and the current destination comes from this stack. Incoming shares add pending send content, and receive-completion notifications attempt to open a file after record lookup; these entry points do not change the navigation stack.

`ui.layout.NativeSendPlatformEffects` receives `nativeSendViewModel` and `appSettings` and collects `nativeSendViewModel.uiEffects` to connect presentation events to Android permission requests, document/media/directory pickers, notification settings, opening received files and window effects. Status-bar and navigation-bar icon appearance is derived from the luminance of the actual `MaterialTheme` colors. Permission-request flags use saveable Compose state. Lifecycle effects synchronize application visibility and permission state with the ViewModel, preserving foreground/background behavior through activity recreation. This helper depends on Android host APIs rather than importing app-module classes.

## Dependency injection

The composition follows the reference's Hilt path:

1. Domain defines repository and gateway interfaces.
2. Data implementations use constructor injection and `@ApplicationContext` where needed.
3. Feature `Provide*Module` bindings use `@Module`, `@InstallIn(SingletonComponent::class)` and `@Binds`.
4. Application use cases use constructor injection and `operator fun invoke`.
5. UI uses an injected `@HiltViewModel`; Android application/activity/service hosts use their Hilt entry-point annotations.

The application runtime coordinator owns reconciliation of visibility, network permission, explicit service preference and actual foreground-service state. The foreground service reports its lifecycle through use cases. It does not create a separate network engine or take over the visible application's listener.

Automatic history persistence and clearing share a coroutine mutex. Clearing preserves active transfers and prevents an older pending write from restoring cleared records after a process restart.

Android gateways do not import app classes. A receive-completion notification uses an explicit host launch component and carries only `received_transfer_id`; the app resolves that identifier against its own completed receive records before attempting to open a file.

## Compatibility boundaries

The restructuring preserves the application ID `com.baidaidai.nativesend`, API 37 target, API 28 minimum, existing DataStore file `nativesend`, preference key strings, transfer-ledger JSON format, certificate identity file, default Downloads location, FileProvider authority and notification channels.

Kotlin property renames such as `isAutoSaveEnabled` are not migrations of stored preference names or LocalSend JSON fields. The HTTPS protocol and upload validation continue in `data.transfer.network`.

Legacy theme and dynamic-color fields remain in the domain model, and the persisted `theme` and `dynamic_colors` keys remain compatible. They do not select the active presentation theme: the UI follows the system with the official Material 3 light and dark color schemes, without a `ThemeMode` preference branch, custom palette, appearance settings group or theme dialog.

The receiver service component is `com.baidaidai.nativesend.service.receiver.TransferService`. The manifest registers this component; the launcher activity and application class names remain unchanged.
