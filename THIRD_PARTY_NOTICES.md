# Third-party notices

## Ktor HTTP client and server

NativeSend uses Ktor `3.6.3` for its HTTP transport: the Android client engine,
the Netty server engine, and Ktor's core and streaming I/O modules. These are
library dependencies; NativeSend does not copy the Ktor implementation into its
source tree.

- Project: [Ktor](https://github.com/ktorio/ktor)
- Version: `3.6.3`
- License: [Apache License, version 2.0](https://github.com/ktorio/ktor/blob/3.6.3/LICENSE)

## Netty HTTPS server engine

The Ktor server engine uses Netty for HTTPS connections and streamed request
processing. Its version is supplied by the Ktor dependency metadata.
Android optimized builds also use `netty-tcnative-classes:2.0.86.Final` for the
Java types referenced by Netty; no tcnative native binary is packaged.

- Project: [Netty](https://github.com/netty/netty)
- License: [Apache License, version 2.0](https://github.com/netty/netty/blob/netty-4.2.22.Final/LICENSE.txt)
- Additional upstream notices: [Netty NOTICE.txt](https://github.com/netty/netty/blob/netty-4.2.22.Final/NOTICE.txt)

## SukiSU Nova Material floating bottom bar

`ui/components/common/FloatingNavigationBar.kt` adapts the ordinary Material
bottom-bar branch and `FloatingNavItem` from SukiSU Nova's `BottomBarMaterial.kt`.

- Project: [SukiSU Nova](https://github.com/SukiSU-Nova/SukiSU-Nova)
- Revision: `1439545f12bffe0263690ba862139b70ee5f20cf`
- Source: [BottomBarMaterial.kt](https://github.com/SukiSU-Nova/SukiSU-Nova/blob/1439545f12bffe0263690ba862139b70ee5f20cf/manager/app/src/main/java/com/sukisu/nova/ui/component/bottombar/BottomBarMaterial.kt)
- License: GNU General Public License, version 3. The original license is included
  in [SukiSU-Nova-GPL-3.0.txt](ui/src/main/assets/licenses/SukiSU-Nova-GPL-3.0.txt)
  and packaged in the application assets.

NativeSend adapts the code to named arguments and one parameter per line, exposes
stateless bar/item components, distributes its two destinations evenly, uses the
local Material vector drawables and theme, and handles safe drawing insets outside the
pill. Navigation remains in `NativeSendLayout`. The upstream app-specific pager,
badges, custom icon loading, theme overrides and optional blur/glass branches are
omitted.

## Google Material Design icons

The `ui/src/main/res/drawable/material_symbols_*.xml` assets are converted from
the user-supplied Google Material icon SVGs. They are distributed under the
Apache License, version 2.0.

- Project: [Google Material Design icons](https://github.com/google/material-design-icons)
- License: [Material-Design-Icons-Apache-2.0.txt](ui/src/main/assets/licenses/Material-Design-Icons-Apache-2.0.txt),
  also packaged in the application assets.

The conversion retains visible vector paths and the 24dp dimensions, omits fully
transparent SVG paths, and normalizes the fill for Material theme tinting. The
forward arrow, send and document resources enable automatic RTL mirroring to
preserve their previous behavior.

## Devicons device-platform logos

The `core/src/main/res/drawable/ic_device_apple.xml`, `ic_device_android.xml`,
`ic_device_windows.xml` and `ic_device_linux.xml` resources adapt Devicons SVGs
into Android VectorDrawable paths for notification device icons.

- Project: [Devicons](https://github.com/devicons/devicon)
- Revision: `32fe1d3b3f36ad11f90ab94f7db59738139c2bf6`
- Sources: [Apple](https://github.com/devicons/devicon/blob/32fe1d3b3f36ad11f90ab94f7db59738139c2bf6/icons/apple/apple-original.svg),
  [Android](https://github.com/devicons/devicon/blob/32fe1d3b3f36ad11f90ab94f7db59738139c2bf6/icons/android/android-original.svg),
  [Windows 11](https://github.com/devicons/devicon/blob/32fe1d3b3f36ad11f90ab94f7db59738139c2bf6/icons/windows11/windows11-original.svg),
  [Linux Tux](https://github.com/devicons/devicon/blob/32fe1d3b3f36ad11f90ab94f7db59738139c2bf6/icons/linux/linux-plain.svg).
- License: MIT. The complete upstream license is included in
  [Devicons-MIT.txt](core/src/main/assets/licenses/Devicons-MIT.txt) and packaged
  in the application assets.

The conversion preserves every source path, the original solid fills and the
Linux silhouette's even-odd fill rule. Linux uses the upstream plain Tux vector,
which does not require gradient approximation. Platform logos identify the
sending device and do not imply endorsement by their respective owners.

The neutral phone, desktop and unknown-device vector resources are authored
for NativeSend and do not copy additional third-party artwork.
