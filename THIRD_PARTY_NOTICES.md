# Third-party notices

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
existing Material icons and theme, and handles safe drawing insets outside the
pill. Navigation remains in `NativeSendLayout`. The upstream app-specific pager,
badges, custom icon loading, theme overrides and optional blur/glass branches are
omitted.
