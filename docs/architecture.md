# Architecture

NativeSend follows the module responsibilities and dependency direction of the local RootLessStore project. The reference project is read as design material only. It is not modified, executed, or included as a source dependency.

| RootLessStore module | NativeSend module | Responsibility |
| --- | --- | --- |
| `app` | `app` | Android application/activity bootstrap, system-following Material 3 theme wrapper, incoming intent dispatch and manifest assembly |
| `domain` | `domain` | Pure Kotlin models, repository contracts and platform gateway contracts |
| `data` | `data` | LocalSend networking, DataStore, file access and Android gateway implementations |
| `application` | `application` | Use cases and the transfer runtime coordinator |
| `ui` | `ui` | Compose layout, platform effects, screens, components, navigation, UI state and Hilt ViewModel |
| `core` | `core` | Shared coroutine bindings, Result boundary adapter, foreground notification host and Android resources |
| `service` | `service` | Explicitly enabled Android foreground receiver service |

RootLessStore's `illusioncube` module belongs to its plugin/runtime business. NativeSend has no equivalent feature, so it does not add an empty placeholder module or import that implementation.

## Dependency direction

Production project dependencies follow this direction:

```mermaid
flowchart TD
    app --> application
    app --> core
    app --> ui
    app --> service
    app --> domain
    ui --> application
    ui --> domain
    ui --> core
    service --> application
    service --> domain
    service --> core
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
core/result/     domain Result adapter for exception-based platform APIs
core/notification/ shared host for the active service's approval and status notification
domain/
  peer/model/
  setting/model/, repository/
  transfer/model/, gateway/
  file/gateway/, notification/gateway/, runtime/gateway/
data/
  datastore/
  setting/repository/, module/
  transfer/network/, gateway/, module/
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

Each named type lives in its own file, including protocol messages, transfer sessions, domain models and UI dialog enums. Types are not nested inside other types. Every method has Chinese KDoc describing its responsibility and relevant side effects.

The network layer separates these responsibilities:

| Component | Responsibility |
| --- | --- |
| `NetworkEngine` | Compose the network components, synchronize settings and control overall startup/shutdown |
| `LocalSendPeerDiscovery` | Multicast discovery, periodic announcements and network-change recovery |
| `LocalSendProtocolCodec` / `LocalSendRequestRouter` | Encode protocol metadata and route incoming requests |
| `LocalSendHttpTransport` | Manage fingerprint-specific HTTP clients and bounded response parsing |
| `LocalSendTransferSender` | Coordinate validation, preparation, accepted-file uploads and sending-session cleanup |
| `LocalSendFileUploadContent` | Stream one outgoing file and publish byte progress |
| `LocalSendTransferReceiver` | Approve incoming requests and enforce session, source-IP and token constraints |
| `LocalSendIncomingFileWriter` / `ReceiveStorage` | Check content length/checksum and commit or roll back received files |
| `LocalSendTransferStateStore` | Atomically update transfer records and publish completion/error events |

The sender entry point reads as a sequence of named operations. It delegates byte copying, HTTP resource ownership and state publication rather than embedding those details in one method. Shared UI behavior similarly lives in the permission helpers and screen-error publisher, while each ViewModel retains its own error flow.

`HomeScreenActions`, `HomeScreenUiState`, `HomeScreenUiEffect` and their settings equivalents are feature-specific presentation contracts in `ui.uistate`. Presentation parameters use the complete feature names and `appSettings`. Both ViewModels expose their own screen state and `uiEffects` and receive use cases through their constructors. They do not retrieve an application container or instantiate repositories and network engines.

The Material 3 dependency explicitly uses version `1.5.0` for the public Expressive `LargeFlexibleTopAppBar` API.

## Compose entry and Android effects

`MainActivity` initializes the Android host, enables edge-to-edge display and dispatches incoming share intents. Its composition selects the official Material 3 `lightColorScheme()` or `darkColorScheme()` using `isSystemInDarkTheme()` and passes that scheme to `MaterialTheme` around `NativeSendLayout()`. It does not register Compose launchers, collect presentation state or construct navigation and screen content.

`ui.layout.NativeSendLayout` is the single layout implementation. It obtains `NativeSendHomeScreenViewModel` and `NativeSendSettingScreenViewModel` from the host Activity's ViewModelStore and Hilt-aware default factory, outside the navigation entries. The home instance is also used by `MainActivity` for incoming shares. Switching root pages therefore retains pending assets, page interaction state and permission callback targets. The layout observes only the flags, transfer data, preferences and feedback required by its chrome, platform integration and global incoming-transfer confirmation. Screens receive their explicitly named ViewModel and collect their own feature flows. The layout owns the Navigation3 back stack, `NavDisplay`, the floating bottom navigation and Material 3 `Scaffold`. There is no width-based expanded-layout state, navigation rail, internal theme wrapper, parallel rendering overload or separate navigation scaffold file.

`NativeSendHomeScreenViewModel` owns file/text preparation, selected assets, discovery, sending, transfer response/cancellation, its dialog and peer selection, warning state and informational feedback. `NativeSendSettingScreenViewModel` owns atomic preference transforms through `SyncSettingsUseCase`, foreground-service policy through its dedicated use case, permission-completion checks, settings dialogs and synchronization warnings. It reads the live transfer state only to prevent port changes during active transfers. Neither ViewModel holds the other. Separate action interfaces and platform-effect types prevent settings writes from entering home actions.

UiState contains only necessary boolean interaction flags. Assets, selected peer, transfer data, preferences, service state and messages remain independent flows; existing StateFlow sources are exposed directly, and ordinary cold preference flows use `stateIn`. Errors follow RootLessStore's event handling: each ViewModel owns a nullable `MutableSharedFlow<NativeSendError?>`, exposes `asSharedFlow()` and emits the original Result error from `onErr`. `NativeSendLayout` actively collects both error flows in separate `LaunchedEffect` blocks and holds the local `currentError` and its originating ViewModel's confirmation action. The common `WarningDialog` uses the RootLessStore-style `ExpressiveDialog` with scrollable content and a no-op `onDismissRequest`; only its confirmation button calls that ViewModel's `clearError`, which emits `null`. Error display is global and independent of the active destination. Time-limited incoming-transfer confirmation takes priority over errors; unconfirmed errors remain available after approval and still take priority over page-specific dialogs. Ordinary successful connection feedback uses Snackbar. The former combined ViewModel, app-wide state/actions/effect types and root-local page dialog state have been removed.

Sending and registration report their failures only through Result. Listener startup, background discovery, receiving, settings reads and notification failures reach the runtime coordinator as domain-error events and are forwarded by the settings ViewModel. The coordinator queues errors until a ViewModel subscribes, and each ViewModel uses `replay = 1` to retain its unconfirmed error until the layout collects it. Global errors are absent from TransferState; individual transfer records retain their own error descriptions. Dialog confirmation does not call a UseCase or clear network/runtime state, and the former dismiss-error UseCases and gateway controls have been removed.

Fallible operation contracts use `com.github.michaelbull.result.Result<Value, Error>` from `com.michael-bull.kotlin-result:kotlin-result:2.3.1`, matching the reference project. File, transfer, settings, notification and runtime errors have separate domain types. Pure validation returns `Err` without throwing; ViewModels consume `onOk` / `onErr`. `core.result.catchingResult` adapts exception-based platform boundaries using the library's `runCatching` and `mapError`, mapping every caught Throwable to a domain error without cancellation or Java Error rethrow exceptions. Suspend operation boundaries include their dispatcher switches or mutex waits. DataStore performs its read, typed transform and successful write under the same mutex; a transform `Err` skips the write. Partial file selection retains valid assets and typed FileError values; network start/send and receive-storage creation return actual failure results rather than returning successful Unit after recording an error. Observable flows and pure control operations are not wrapped in empty Result containers. Resource cleanup and wire-protocol exception handling remain at their platform boundaries.

HTTP transport uses Ktor `3.6.3`. `KtorLocalSendClient` configures the Android client engine; `KtorLocalSendServer` hosts the protocol with the Netty engine and an HTTPS connector. `NetworkEngine` owns discovery, sessions, protocol validation and transfer state, while these adapters own HTTP resources. Request and response bodies remain streamed; Ktor decodes HTTP chunk framing, so there is no separate chunk parser or callback-to-coroutine bridge. UDP multicast discovery continues to use Android's network and socket APIs.

The HTTPS client loads its persistent local identity before building a client. The Android engine's `sslManager` supplies the configured JCA SSLContext. Its X509 key-manager adapter ignores peer issuer hints only when choosing a client certificate, preserving key-type selection and delegating server alias, certificate-chain and private-key access. This accommodates LocalSend's self-signed client identities without weakening peer SHA-256 fingerprint verification. The Android engine retains this behavior because CIO's client-certificate selection filters issuer hints itself. See [Ktor SSL configuration](https://ktor.io/docs/client-ssl.html), the [CIO certificate-selection implementation](https://github.com/ktorio/ktor/blob/3.6.3/ktor-network/ktor-network-tls/jvm/src/io/ktor/network/tls/TLSClientHandshake.kt), the upstream [LocalSend verifier](https://github.com/localsend/localsend/blob/main/packages/core/src/http/server/common/client_cert_verifier.rs) and [Conscrypt alias selection](https://github.com/google/conscrypt/blob/master/common/src/main/java/org/conscrypt/KeyManagerImpl.java).

The Netty HTTPS connector uses the same persisted KeyStore and enables TLS 1.2 / 1.3. Each password accessor supplies a fresh array, since the connector clears its private-key password after use. Server and client adapters report failures as `TransferError` through their Result contracts or the existing background-error stream.

Android packaging excludes the unused desktop QUIC native artifacts and JAR indexes, and merges Netty version metadata. The data module supplies Java-only tcnative API types and [consumer rules](../data/consumer-rules.pro) for Netty's generic handler reflection, runtime annotations and named leak-detector methods. Optional desktop-only API references are listed individually; the application's full R8 optimization remains enabled.

Device-certificate generation uses Bouncy Castle's ASN.1/X.509 builders with the system's default JCA providers for RSA signing and certificate parsing. It does not instantiate or explicitly select the BC provider, whose algorithm registration relies on dynamically loaded classes. The existing RSA-2048 identity, SHA256withRSA signature algorithm and PKCS12 file remain compatible. This follows [Android's provider-selection guidance](https://developer.android.com/privacy-and-security/cryptography#specify-a-provider-only-with-the-android-keystore-system).

Each outgoing session tracks its request Jobs. Cancellation cancels those Jobs and closes active receive streams; stopping the engine also closes its cached HTTP clients and HTTPS listener. Response parsing stays within the Ktor request scope. Caught failures are converted to domain Result errors, preserving the existing ViewModel-to-layout error flow. Remote-session cancellation runs as cleanup in the application scope when a session ID is available.

The stateless `FloatingNavigationBar` and `FloatingNavigationBarItem` adapt SukiSU Nova's ordinary Material bottom bar using the existing Compose/Material 3 dependencies. A rounded, elevated surface contains animated items: the selected item shows an icon and label, while other items show only their icon. Selection uses tab semantics and a selectable group. Safe drawing insets and outer spacing stay outside the capsule. The layout leaves `NavDisplay` full-size and passes `Scaffold` content padding to each screen. Each screen delegates padding to `ScreenContent`: top and horizontal insets constrain the scroll viewport, while bottom-bar height and the original bottom spacing are applied inside the scrolling content. Content can pass behind the capsule, and its last item can still scroll fully above the bar. Insets are consumed at the screen container, while Scaffold continues to place Snackbar above the bar. The upstream source and GPLv3 license are recorded in [third-party notices](../THIRD_PARTY_NOTICES.md).

The UI has two destinations: `HomeScreen` and the settings screen. `HomeScreenNecessaryComponents` and the settings feature's `NecessaryComponents` object provide their corresponding top bars, implemented with the Material 3 Expressive `LargeFlexibleTopAppBar`. `NativeSendLayout` selects the appropriate bar by the current navigation key in `Scaffold.topBar`. Inside `key(currentNavigationKey)`, the layout creates `TopAppBarDefaults.exitUntilCollapsedScrollBehavior()`, connects its `nestedScrollConnection` to the `Scaffold` modifier and passes that same `scrollBehavior` instance to the selected bar. Both bar components only receive and forward the behavior; screen bodies keep their existing vertical scrolling content and do not own app-bar state. Upward scrolling collapses the bar; pulling down after the content reaches the top expands it, with fling and snap behavior. Switching peer root pages creates a fresh expanded state in the new key scope, synchronized with that page's content. Shared controls remain in `components.common`, with shared settings controls in `components.common.settings`.

The home screen keeps a single “即刻分享。” heading, three ordinary share-content cards, nearby-device cards and one manual-connection action. The file, media and text cards use `PickTile` in one row. Refresh appears beside the device-section title through `SectionHeading.trailingContent`. Device discovery without results uses one status line; the decorative radar, repeated instructions, local alias, persistent counts and footer have been removed. Selected files, permission requests and active-transfer controls appear only when relevant.

Settings rows use the Material 3 `ListItem` content slots. `SettingsGroup` receives its actual composable item list and applies the reference project's `getExpressiveListItemShape(index, list)` to each item, with 2dp spacing. A single item has 16dp corners; first and last items have 16dp outer corners and 4dp inner corners; middle items have 4dp corners. `ui.theme.Shape.kt` contains only this shape helper, without adding an application theme. `VerticalSpacer` and `HorizontalSpacer` also reuse the reference implementations. A switch row owns its toggle action and switch semantics; its trailing `Switch` has no separate change callback, preventing duplicate toggles while preserving disabled state.

The supplied Google Material SVG icons are converted to local VectorDrawable resources named `material_symbols_*.xml` in the UI module, matching the reference naming convention. Components and navigation keys expose `@DrawableRes iconRes` values, rendered through `painterResource` and the existing Material tint. The forward arrow, send and document icons retain their previous automatic RTL mirroring. The extended Material icon library is no longer a dependency.

The layout exclusively owns its `NavBackStack`, initialized with `HomeScreenKey`, displayed as “中控”. `NativeSendNavigationKey` also declares the bottom-navigation `title` and `iconRes`; the two serializable destination objects implement them with computed getters rather than serialized backing fields. Bottom navigation uses `List<NativeSendNavigationKey>` directly for display and comparison, without a conversion enum. 中控 and settings are peer root pages: selecting the current key does nothing; selecting a different key clears the stack and adds that key, leaving only the current destination. The back callback directly invokes `removeLastOrNull()`, and the current destination comes from this stack. Incoming shares add pending send content without changing the navigation stack. Receive-completion notifications open the saved file URI through the system viewer.

`ui.layout.NativeSendPlatformEffects` receives both feature ViewModels and `appSettings`. It collects the independent home and settings effect streams. File/media selection, network permission and visibility updates return to the home ViewModel; directory selection and foreground-service/notification authorization return to the settings ViewModel. Status-bar and navigation-bar icon appearance is derived from the luminance of the actual `MaterialTheme` colors. Permission-request flags use saveable Compose state. Lifecycle effects preserve foreground/background behavior through activity recreation. This helper depends on Android host APIs rather than importing app-module classes.

The independent `AppSettings.isHiddenFromRecents` preference defaults to false and is persisted under the `hide_from_recents` key. `NativeSendTaskVisibilityEffects` applies it to the current host task with `ActivityManager.AppTask.setExcludeFromRecents`, both when the preference changes and when the host resumes. Its `hiddenFromRecentsPreference` comes directly from the mapped and deduplicated repository flow, avoiding the page StateFlow’s placeholder initial value; the effect leaves existing task flags untouched until the first repository emission. This changes the task’s recent-list flag while retaining the activity for file/media picker and permission results. The task can be shown again when the preference is disabled, and app/task recreation reapplies the persisted choice. Launcher and service-notification entry points remain available. The setting does not change foreground-service or listener policy.

## Dependency injection

The composition follows the reference's Hilt path:

1. Domain defines repository and gateway interfaces.
2. Data implementations use constructor injection and `@ApplicationContext` where needed.
3. Feature `Provide*Module` bindings use `@Module`, `@InstallIn(SingletonComponent::class)` and `@Binds`.
4. Application use cases use constructor injection and `operator fun invoke`.
5. UI uses an injected `@HiltViewModel`; Android application/activity/service hosts use their Hilt entry-point annotations.

The application runtime coordinator owns reconciliation of visibility, network permission, explicit service preference and actual foreground-service state. The foreground service reports its lifecycle through use cases. An accepted start request keeps the existing listener alive while the service reports its running state, avoiding session cancellation when the activity hides during startup. It does not create a separate network engine or take over the visible application's listener.

`IncomingTransferNotificationCoordinator` switches pending approval between the visible layout dialog and a high-importance `NotificationCompat.CallStyle` update to the existing foreground-service notification. `forIncomingCall` receives the sending device as an AndroidX `Person`, with its decline intent rejecting the transfer and its answer intent accepting the contents. The template supplies the localized button text and icons; separate custom actions are not appended. AndroidX adapts the template for supported older Android versions. Notification actions target a non-exported receiver and carry the exact request ID; duplicate or expired actions cannot approve another session. Completion notifications retain their separate optional setting. The foreground-service preference only keeps the listener alive; the automatic-save preference alone authorizes unattended acceptance.

`Peer.devicePlatform` resolves presentation-only platform identity from the standard `deviceModel` and `deviceType` metadata. It recognizes Apple models, explicit system names, and the official client’s Android brand metadata in mobile context; unknown values retain a generic device fallback rather than using aliases as operating-system evidence. NativeSend advertises its Android model in the existing free-text field. Transfer records snapshot the platform and device type for completion notifications, including after the peer disconnects. `DeviceNotificationIcons` shares local vector resources between CallStyle Person avatars, notification small icons and completion large icons, with a bounded bitmap cache for circular device avatars. No remote image requests or new icon-library dependency are required.

The singleton `core.notification.TransferServiceNotificationHost` associates the active `TransferService` with its latest ordinary notification. The service first registers its foreground notification, attaches the host, and only then reports that it is running. Approval uses the same notification ID, `53317`, through the real service's `startForeground` call, retaining the `connectedDevice` service type and the separate high-importance approval channel. While approval is visible, progress updates only refresh the stored ordinary notification. Resolving the matching request, timing out, cancelling, or returning to the layout restores that latest notification; stale request cleanup cannot overwrite a newer approval. Service destruction detaches the host and releases its service reference. This path does not add full-screen or phone-call permissions.

The runtime coordinator alone consumes the gateway's received-file events, applies the optional completion-notification preference, and fans foreground completions out through an additional SharedFlow. The home ViewModel subscribes to that flow rather than competing for the gateway Channel. For completed text files it queues transfer records and reads one complete UTF-8 body at a time, with a 256 KiB limit on both declared and actual size; invalid encoding or excess size produces a domain error without truncating the saved file or clipboard contents. The global completed-text dialog supports copying, explicitly opening a supported complete link, and closing before showing the next item. URI handling permits validated web, mail, dialer and map targets through the system viewer; local file addresses and executable application schemes are not offered as open actions. A short-text preview in the earlier approval dialog may be copied, but that action neither approves the request nor launches another application.

The runtime exposes in-flight transfer progress while Preferences DataStore persists application settings. Opening the app enables normal sending and receiving; explicit automatic-save, foreground-service and receive-notification preferences retain their own roles.

Android gateways do not import app classes. `NotificationGatewayImpl.createReceivedFileOpenIntent(receivedFileRecord)` constructs an `ACTION_VIEW` intent for the saved file URI and its MIME type, wrapped in the system chooser with read-only URI access through ClipData. Each saved file retains an independent PendingIntent identity so another notification cannot replace its target.

Completion notifications use `PendingIntent.getActivity` directly with per-file identity, avoiding a broadcast or service trampoline. The completed-text dialog's explicit link-opening action remains a separate `ACTION_VIEW` flow for the received text URI.

## Compatibility boundaries

The application retains the application ID `com.baidaidai.nativesend`, API 37 target, API 28 minimum, existing DataStore file `nativesend`, settings preference key strings, certificate identity file, default Downloads location, FileProvider authority and notification channels.

Kotlin property renames such as `isAutoSaveEnabled` are not migrations of stored preference names or LocalSend JSON fields. The HTTPS protocol and upload validation continue in `data.transfer.network`.

Legacy theme and dynamic-color fields remain in the domain model, and the persisted `theme` and `dynamic_colors` keys remain compatible. They do not select the active presentation theme: the UI follows the system with the official Material 3 light and dark color schemes, without a `ThemeMode` preference branch, custom palette, appearance settings group or theme dialog.

The receiver service component is `com.baidaidai.nativesend.service.receiver.TransferService`. The manifest registers this component; the launcher activity and application class names remain unchanged.
