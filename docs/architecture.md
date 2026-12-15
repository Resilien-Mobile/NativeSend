# Architecture

NativeSend follows the module responsibilities and dependency direction of the local RootLessStore project. The reference project is read as design material only. It is not modified, executed, or included as a source dependency.

| RootLessStore module | NativeSend module | Responsibility |
| --- | --- | --- |
| `app` | `app` | Android application/activity host, platform permission and picker callbacks, manifest assembly |
| `domain` | `domain` | Pure Kotlin models, repository contracts and platform gateway contracts |
| `data` | `data` | LocalSend networking, DataStore, file access and Android gateway implementations |
| `application` | `application` | Use cases and the transfer runtime coordinator |
| `ui` | `ui` | Compose screens, components, navigation, UI state and Hilt ViewModel |
| `core` | `core` | Shared coroutine bindings and Android resources |
| `service` | `service` | Explicitly enabled Android foreground receiver service |

RootLessStore's `illusioncube` module belongs to its plugin/runtime business. NativeSend has no equivalent feature, so it does not add an empty placeholder module or import that implementation.

## Dependency direction

Production project dependencies are checked exactly:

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

Only app integration tests may add `androidTestImplementation(project(":data"))`. This does not add an app production dependency on data or expose protocol internals as public API.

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
  model/, uistate/, screens/, components/, navigation/, theme/
service/receiver/ TransferService
```

The domain keeps file references as URI strings. Android `Context`, `ContentResolver`, `Uri`, notification objects and socket implementations stay in platform modules. Default device-model naming is supplied by data; constructing domain settings needs no Android runtime.

`AppActions`, `AppUiState`, `AppTab` and `UiEffect` are presentation contracts in `ui.uistate`. The ViewModel receives use cases through its constructor. It does not retrieve an application container or instantiate repositories and network engines.

## Dependency injection

The composition follows the reference's Hilt path:

1. Domain defines repository and gateway interfaces.
2. Data implementations use constructor injection and `@ApplicationContext` where needed.
3. Feature `Provide*Module` bindings use `@Module`, `@InstallIn(SingletonComponent::class)` and `@Binds`.
4. Application use cases use constructor injection and `operator fun invoke`.
5. UI uses an injected `@HiltViewModel`; Android application/activity/service hosts use their Hilt entry-point annotations.

The application runtime coordinator owns reconciliation of visibility, network permission, explicit service preference and actual foreground-service state. The foreground service reports its lifecycle through use cases. It does not create a separate network engine or take over the visible application's listener.

Automatic history persistence and clearing share a coroutine mutex. Clearing preserves active transfers and prevents an older pending write from restoring cleared records after a process restart.

Android gateways do not import app classes. Notification navigation uses an explicit launch component and carries only `received_transfer_id`; the app resolves that identifier against its own completed receive records before opening a file.

## Compatibility boundaries

The restructuring preserves the application ID `com.baidaidai.nativesend`, API 37 target, API 28 minimum, existing DataStore file `nativesend`, preference key strings, transfer-ledger JSON format, certificate identity file, default Downloads location, FileProvider authority and notification channels.

Kotlin property renames such as `isAutoSaveEnabled` are not migrations of stored preference names or LocalSend JSON fields. The HTTPS protocol and upload validation continue in `data.transfer.network`.

The receiver service component is now `com.baidaidai.nativesend.service.receiver.TransferService`. The manifest and local Android verification scripts use that component; the launcher activity and application class names remain unchanged.

## Tests and checks

| Owner | Tests | Reason |
| --- | --- | --- |
| `domain/src/test` | Settings opt-in and independent automatic-save policy | Runs on a JVM without Android |
| `data/src/test` | Protocol safety and chunk decoding | Tests retain access to their own module-internal helpers |
| `application/src/test` | Listener/service policy, event notifications and canonical history, including concurrent clear/write | Uses fake domain ports and a controlled coroutine scheduler |
| `data/src/androidTest` | Receive notification gateway | Uses its test host's notification permission and clears only its own tags |
| `ui/src/androidTest` | Compose actions, Navigation3 back/scroll and pending-send restoration | Exercises presentation with fake `AppActions`, without a production application container |
| `app/src/androidTest` | Native HTTPS and automatic receive integration | Uses the real app FileProvider and Android content resolver |

The app integration tests calculate their own certificate digest instead of importing an internal data helper. Library tests use their own target package for Android permission fixtures. Notification intent and MIME helpers remain internal to data.

Run the read-only architecture check first:

```bash
python3 scripts/check_architecture.py
```

It checks the seven-module graph, production imports, Kotlin source roots, pure domain boundary, Hilt ownership and persisted/platform compatibility values. It does not execute the reference repository, inspect signing material, invoke Gradle, or modify any files.

Build and JVM checks:

```bash
./gradlew :domain:test :data:testDebugUnitTest :application:testDebugUnitTest
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew :data:assembleDebugAndroidTest :ui:assembleDebugAndroidTest
./gradlew :app:lintDebug :data:lintDebug :ui:lintDebug
./gradlew :app:assembleRelease
```

Device test APKs belong to their respective modules. Select an explicit test-device serial when installing and running them. RootLessStore's signing configuration, environment files, plugin-specific dependencies and device state are outside this migration.
