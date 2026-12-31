# Architecture

NativeSend follows the module responsibilities and dependency direction of the local RootLessStore project. The reference project is read as design material only. It is not modified, executed, or included as a source dependency.

| RootLessStore module | NativeSend module | Responsibility |
| --- | --- | --- |
| `app` | `app` | Android application and activity bootstrap, incoming intent dispatch, Hilt assembly and manifest |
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
    app --> data
    ui --> application
    ui --> domain
    ui --> core
    service --> application
    service --> domain
    service --> core
    application --> domain
    application --> core
    data --> domain
    data --> core
```

`app` assembles the data implementations for Hilt. `application` depends on domain contracts and shared infrastructure. `domain` and `core` have no project dependencies. The Kotlin/JVM domain has no Android, Compose or Ktor imports.

## Code organization

Every module uses `src/main/kotlin`. Feature code follows the reference package roles:

```text
app/             NativeSendApplication, MainActivity
core/di/         shared coroutine scope and dispatcher bindings
core/result/     domain Result adapter for exception-based platform APIs
core/notification/ shared host for the active service's approval and status notification
domain/
  diagnostic/model/, repository/
  peer/model/
  setting/model/, repository/
  transfer/model/, gateway/
  file/gateway/, notification/gateway/, runtime/gateway/
data/
  diagnostic/repository/, module/
  datastore/
  setting/repository/, module/
  transfer/network/, gateway/, module/
  file/gateway/, module/
  notification/gateway/, module/
  runtime/gateway/, module/
application/
  diagnostic/, file/, setting/, transfer/, notification/, runtime/
ui/
  layout/        NativeSendLayout and NativeSendPlatformEffects
  component/     shared controls and feature-specific components with previews
  model/, uistate/, screen/, navigation/, theme/
service/receiver/ TransferService
```

The domain keeps file references as URI strings. Android `Context`, `ContentResolver`, `Uri`, notification objects and socket implementations stay in platform modules. Default device-model naming is supplied by data; constructing domain settings needs no Android runtime.

Independent domain models and session types live in named files. A ViewModel can keep a dedicated temporary state type in its own file when necessary. Independent Compose components each have a matching file and a private preview. Screens receive ViewModels and have no preview.

The network layer separates these responsibilities:

| Component | Responsibility |
| --- | --- |
| `NetworkEngine` | Compose the network components, synchronize settings and control overall startup/shutdown |
| `LocalSendPeerDiscovery` | Multicast discovery, periodic announcements and network-change recovery |
| `LocalSendProtocolCodec` / `LocalSendRequestRouter` | Encode protocol metadata and route incoming requests |
| `LocalSendHttpTransport` | Reuse one HTTP client per listener lifecycle, resolve manual addresses and bound response reads |
| `LocalSendTransferSender` | Coordinate validation, preparation, accepted-file uploads and sending-session cleanup |
| `LocalSendFileUploadContent` | Stream one outgoing file and publish byte progress |
| `LocalSendTransferReceiver` | Approve incoming requests and enforce session, source-IP and token constraints |
| `LocalSendIncomingFileWriter` / `ReceiveStorage` | Check content length/checksum and commit or roll back received files |
| `LocalSendTransferStateStore` | Atomically update transfer records and publish completion/error events |

The sender entry point reads as a sequence of named operations. It delegates byte copying, HTTP resource ownership and state publication rather than embedding those details in one method. Shared UI behavior similarly lives in the permission helpers and screen-error publisher, while each ViewModel retains its own error flow.

Screens collect the flows they display and pass values and callbacks to pure components. Feature ViewModels access gateways through use cases. Separate platform effects handle activity-result launchers and window changes.

The Material 3 dependency explicitly uses version `1.5.0` for the public Expressive `LargeFlexibleTopAppBar` API.

## Compose entry and Android effects

`MainActivity` enables edge-to-edge display and dispatches incoming shares to its activity-scoped `NativeSendHomeScreenViewModel`. Its `setContent` calls `NativeSendLayout` with that same instance.

`NativeSendLayout` applies the system light or dark Material 3 scheme and obtains `NativeSendSettingScreenViewModel` outside `NavDisplay`. It owns the navigation stack, scaffold, top-bar scroll behavior, floating navigation, Snackbar and dialog priority. Each screen receives the matching shared ViewModel.

Settings subscribes to physical Wi-Fi and Ethernet address changes only while visible. The read-only LAN address follows the system interface even when the default route is a VPN or the transfer listener has stopped.

The diagnostic log is a child of Settings. A process-scoped Hilt repository publishes the latest 500 entries in memory. Network components record fixed descriptions, counts, protocol statuses and failure categories. They omit raw exception messages, peer identities, addresses, filenames and request data. The log page can freeze a snapshot while recording continues. Search and level filters apply equally to displayed and copied entries. Confirming a clear discards the snapshot and all levels in the live repository.

The layout uses one `TransferBottomSheet` for outgoing transfers and foreground approval. A shared `TransferProgressColumn` centers the loading indicator above the batch status and wavy progress bar, then replaces it with an animated check mark. Both confirmation sheets center the device icon, nickname and two badges for count and size. The protected stages keep a visible handle with dismissal disabled. Pending requests take priority over other overlays and require an explicit decision. Rejection locks the choice, hides the sheet, then submits the decision for that request even if the exit animation was interrupted. The receiver replaces the pending request and registers its waiting records in one state update. Only a batch accepted in this sheet keeps its progress visible. Its completion check requires every file to be saved, and its ten-second timer uses monotonic time. Automatic saving and notification approvals do not open a progress sheet.

The home ViewModel coordinates share selection, device discovery, sending, approval and completed text actions. The settings ViewModel submits preference changes through use cases. The runtime coordinator owns listener policy and shares network permission state with the UI.

The home status button requests a confirmed restart through `RestartTransferCoreUseCase`. The runtime coordinator serializes the request with permission, visibility and settings changes. The engine releases active sessions, discovery, HTTP clients and the listener under its existing lifecycle lock before rebinding. The selection and foreground service preference survive the restart.

The UI observes existing flows directly. Temporary interactions use `isRefreshing`, the selected peer and a nullable `activeDialog` per feature. The settings ViewModel shares `settingScreenPreferences` eagerly. Its initial `null` distinguishes an outstanding read from loaded defaults.

The home and settings ViewModels each publish errors on a separate nullable `SharedFlow` with replay of one item. Two `LaunchedEffect` collectors in `NativeSendLayout` retain independent pending errors. An incoming request takes priority. Explicit acknowledgement clears only the displayed source. Synchronous failures travel through `Result` and asynchronous failures through the runtime event stream.

Fallible operations use `com.michael-bull.kotlin-result:kotlin-result:2.3.1`. At platform boundaries `catchingResult` maps recoverable exceptions to domain errors while propagating coroutine cancellation and serious runtime failures. Preferences DataStore `edit` serializes reading the current settings, validation and writing a successful change. Reads retry transient I/O failures with bounded backoff.

## HTTP transport

NativeSend uses Ktor `3.6.3` with the Android client engine and an HTTP/1.1 CIO listener. HTTP listens on the configured port, defaulting to `53317`. Discovery advertises `protocol = http` and the actual HTTP port. It sends announcements to `224.0.0.167` on both the configured and standard ports and attempts to join each independently. A single listener is used when both ports match. This allows a second receiver on the same phone to use another HTTP port and still find default LocalSend clients.

Hilt injects `NetworkEngine` into `TransferGatewayImpl`. Discovery and HTTP share one `LocalSendNetworkAdapter`, which observes network changes while the discovery session is active. The gateway has no adapter selection contract. When the preference is off, only the default network is observed. When enabled, a VPN or a system DNS response in `198.18.0.0/15` for `www.baidu.com` activates Wi-Fi observation. A connected VPN skips the DNS check.

Discovery uses UDP multicast first. Android may deny explicit socket binding. In that case the receiver can still use the same interface under system routing. A failed registration keeps the announced peer visible.

Ordinary Wi-Fi supplies the discovery subnet while requests use the system route. When the user enables VPN adaptation, a local HTTP proxy advertised by the VPN can also carry discovery. On startup, network changes and explicit refresh, it gives multicast 800 ms to respond. Only the local private Wi-Fi subnet is eligible, bounded to the containing /24. At most eight concurrent GET requests target the LocalSend v2 info endpoint on the default port. Each response must match the protocol, endpoint and device identity when known. A verified peer becomes visible immediately. A single POST to register on the same route then advertises the phone and its actual listening port to that peer. A failed registration does not discard the peer or retry on a different route. Scheduled announcements renew known peers nearing expiration. An empty list triggers one retry at the next 30-second interval and then one every three minutes. An explicit refresh can retry registration immediately. The discovery session cancels outstanding requests when the network changes and rejects results from prior generations.

For a manual connection or a new send, the adapter checks whether the active VPN advertises a static loopback HTTP proxy. The injected `LocalSendVpnProxyAdapter` only proposes that path for a numeric peer on the current private Wi-Fi subnet. Direct access takes priority. Only a connection failure or a blocked Wi-Fi route permits a proxy probe. A bodyless `GET /info` checks the advertised port and any known device identifier before submission. This checks compatibility. The identifier cannot authenticate the remote device. Manual proxy connections use that response as the peer record.

The chosen HTTP route belongs to the batch. Ktor request attributes supply the connection factory to the existing streaming engine without changing process networking. Proxy requests recheck the VPN, proxy endpoint, Wi-Fi and destination before opening a connection, including remote cancellation. A failed POST is never replayed over another route. The runtime coordinator restarts the listener after port or routing changes, and settings validation rejects those changes while a transfer or approval is pending.

Only HTTP destinations can be selected. Explicit HTTPS addresses are rejected before connecting and automatic redirects are disabled. The protocol advertised by an incoming sender describes its own listener. That field determines whether the peer can receive a return transfer, independently of approval of its current HTTP upload.

The [LocalSend HTTP fingerprint](https://github.com/localsend/protocol#2-fingerprint) is a random installation identifier stored atomically in the Android no-backup directory. It is used for self-filtering and peer deduplication. It provides no authentication. The application no longer loads or generates TLS certificates.

The CIO listener runs the existing Ktor routes and streams request bodies into the file writer. Release builds keep full R8 optimization enabled. Android [consumer rules](../data/consumer-rules.pro) are limited to the optional JVM management APIs used by Ktor debugger detection.

File contents, text and metadata travel in [cleartext](https://developer.android.com/guide/topics/manifest/application-element#usesCleartextTraffic). Use a trusted LAN. The receiver still checks the session, source address, per-file upload token, declared length and optional SHA-256 checksum. Automatic saving bypasses only the approval step.

Each outgoing request runs as a structured child of its sending coroutine. Explicit cancellation stops the active request and schedules a separate, short-lived remote cancellation request when a session ID exists. Shutdown closes the shared client, listener and active receive streams. Failed receives clean up partial files.

## Compose components and navigation

The stateless `FloatingNavigationBar` and `FloatingNavigationBarItem` adapt SukiSU Nova's ordinary Material bottom bar using the existing Compose/Material 3 dependencies. A rounded, elevated surface contains animated items: the selected item shows an icon and label, while other items show only their icon. Selection uses tab semantics and a selectable group. Safe drawing insets and outer spacing stay outside the capsule. The layout leaves `NavDisplay` full-size and passes `Scaffold` content padding to each screen. Each screen delegates padding to `ScreenContent`: top and horizontal insets constrain the scroll viewport, while bottom-bar height and the original bottom spacing are applied inside the scrolling content. Content can pass behind the capsule, and its last item can still scroll fully above the bar. Insets are consumed at the screen container, while Scaffold continues to place Snackbar above the bar. The upstream source and GPLv3 license are recorded in [third-party notices](../THIRD_PARTY_NOTICES.md).

`NativeSendLayout` selects `HomeScreenTopAppBar` or `SettingScreenTopAppBar` in `Scaffold.topBar`. Both use `LargeFlexibleTopAppBar`. The layout creates `exitUntilCollapsedScrollBehavior()` in the current navigation key scope, connects it to the scaffold and passes it to the selected bar. Switching destinations creates a fresh expanded state. Shared controls live under `ui.component.common`.

The home screen keeps a single “即刻分享。” heading, three ordinary share-content cards, nearby-device cards and one manual-connection action. The file, media and text cards use `ShareContentPickerTile` in one row. Refresh appears beside the device-section title through `SectionHeading.trailingContent`. Device discovery without results uses one status line; the decorative radar, repeated instructions, local alias, persistent counts and footer have been removed. Selected files, permission requests and active-transfer controls appear only when relevant.

Settings rows use the Material 3 `ListItem` content slots. `SettingsGroup` receives its actual composable item list and applies the reference project's `getExpressiveListItemShape(index, list)` to each item, with 2dp spacing. A single item has 16dp corners; first and last items have 16dp outer corners and 4dp inner corners; middle items have 4dp corners. `ui.theme.Shape.kt` contains only this shape helper, without adding an application theme. `VerticalSpacer` and `HorizontalSpacer` also reuse the reference implementations. A switch row owns its toggle action and switch semantics; its trailing `Switch` has no separate change callback, preventing duplicate toggles while preserving disabled state.

The supplied Google Material SVG icons are converted to local VectorDrawable resources named `material_symbols_*.xml` in the UI module, matching the reference naming convention. Components and navigation keys expose `@DrawableRes iconRes` values, rendered through `painterResource` and the existing Material tint. The forward arrow, send and document icons retain their previous automatic RTL mirroring. The extended Material icon library is no longer a dependency.

`NativeSendLayout` owns a `NavBackStack` initialized with `HomeScreenKey` (“中控”). The bottom bar renders `NativeSendNavigationKey` entries directly. Reselecting the active destination is a no-op. Switching between the two root destinations clears the stack and adds the selected key. `NavDisplay` handles back navigation. External shares add content without changing destinations.

`NativeSendPlatformEffects` coordinates window and task visibility with the two feature effects. `HomeScreenPlatformEffects` owns file, media and local-network launchers. `SettingScreenPlatformEffects` owns the directory picker, notification settings and permission requests for notifications and the foreground service.

`AppSettings.isHiddenFromRecents` defaults to false and is stored under `hide_from_recents`. `NativeSendTaskVisibilityEffects` maps the same nullable settings flow, ignores pending reads and reapplies the loaded preference on resume. It calls `ActivityManager.AppTask.setExcludeFromRecents` only for the current task. This preserves picker and permission results, launcher and service-notification entry points, and the existing listener lifecycle.

## Dependency injection

The composition follows the reference's Hilt path:

1. Domain defines repository and gateway interfaces.
2. Data implementations use constructor injection and `@ApplicationContext` where needed.
3. Feature `Provide*Module` bindings use `@Module`, `@InstallIn(SingletonComponent::class)` and `@Binds`.
4. Application use cases use constructor injection and `operator fun invoke`.
5. UI uses an injected `@HiltViewModel`; Android application/activity/service hosts use their Hilt entry-point annotations.

The application runtime coordinator owns reconciliation of visibility, network permission, explicit service preference and actual foreground-service state. The foreground service reports its lifecycle through use cases. An accepted start request keeps the existing listener alive while the service reports its running state, avoiding session cancellation when the activity hides during startup. It does not create a separate network engine or take over the visible application's listener.

`IncomingTransferNotificationCoordinator` switches pending approval between the visible layout and a high-importance `NotificationCompat.CallStyle` update to the foreground-service notification. The Android receiver owns `goAsync` and finishes its pending result when its coroutine completes. `RespondToIncomingTransferNotificationUseCase` matches the request ID before applying the answer. Stale actions cannot approve a different request. Automatic acceptance and completion notifications remain independent settings.

`Peer.devicePlatform` resolves presentation-only platform identity from the standard `deviceModel` and `deviceType` metadata. It recognizes Apple models, explicit system names, and the official client’s Android brand metadata in mobile context; unknown values retain a generic device fallback rather than using aliases as operating-system evidence. NativeSend advertises its Android model in the existing free-text field. Transfer records snapshot the platform and device type for completion notifications, including after the peer disconnects. `DeviceNotificationIcons` shares local vector resources between CallStyle Person avatars, notification small icons and completion large icons, with a bounded bitmap cache for circular device avatars. No remote image requests or new icon-library dependency are required.

The singleton `core.notification.TransferServiceNotificationHost` associates the active `TransferService` with its latest ordinary notification. The service first registers its foreground notification, attaches the host, and only then reports that it is running. Approval uses the same notification ID, `53317`, through the real service's `startForeground` call, retaining the `connectedDevice` service type and the separate high-importance approval channel. While approval is visible, progress updates only refresh the stored ordinary notification. Resolving the matching request, timing out, cancelling, or returning to the layout restores that latest notification; stale request cleanup cannot overwrite a newer approval. Service destruction detaches the host and releases its service reference. This path does not add full-screen or phone-call permissions.

The runtime coordinator alone consumes the gateway's received-file events, applies the optional completion-notification preference, and fans foreground completions out through an additional SharedFlow. The home ViewModel subscribes to that flow rather than competing for the gateway Channel. For completed text files it queues transfer records and reads one complete UTF-8 body at a time, with a 256 KiB limit on both declared and actual size; invalid encoding or excess size produces a domain error without truncating the saved file or clipboard contents. The global completed-text dialog supports copying, explicitly opening a supported complete link, and closing before showing the next item. URI handling permits validated web, mail, dialer and map targets through the system viewer; local file addresses and executable application schemes are not offered as open actions. A short-text preview in the approval sheet may be copied, but that action neither approves the request nor launches another application.

The runtime exposes in-flight transfer progress while Preferences DataStore persists application settings. Opening the app enables normal sending and receiving; explicit automatic-save, foreground-service and receive-notification preferences retain their own roles.

Android gateways do not import app classes. `NotificationGatewayImpl.createReceivedFileOpenIntent(receivedFileRecord)` constructs an `ACTION_VIEW` intent for the saved file URI and its MIME type, wrapped in the system chooser with read-only URI access through ClipData. Each saved file retains an independent PendingIntent identity so another notification cannot replace its target.

Completion notifications use `PendingIntent.getActivity` directly with per-file identity, avoiding a broadcast or service trampoline. The completed-text dialog's explicit link-opening action remains a separate `ACTION_VIEW` flow for the received text URI.

## Compatibility boundaries

The application retains ID `com.baidaidai.nativesend`, API 37 target, API 28 minimum, existing DataStore file `nativesend`, settings keys, default Downloads location, FileProvider authority and notification channels.

Stored preference names and LocalSend JSON fields are unchanged. For two-way transfers with NativeSend, configure the other device to listen over HTTP. Existing certificate files from previous versions are unused.

Legacy theme and dynamic-color fields remain in the domain model, and the persisted `theme` and `dynamic_colors` keys remain compatible. They do not select the active presentation theme: the UI follows the system with the official Material 3 light and dark color schemes, without a `ThemeMode` preference branch, custom palette, appearance settings group or theme dialog.

The receiver service component is `com.baidaidai.nativesend.service.receiver.TransferService`. The manifest registers this component; the launcher activity and application class names remain unchanged.
