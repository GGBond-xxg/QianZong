# Third-party notices

## QianZong v1.0.0 direct dependencies

- AndroidX Activity, Lifecycle, Core and Jetpack Compose: Apache-2.0, copyright The Android Open Source Project and contributors.
- Kotlin and kotlinx.coroutines: Apache-2.0, copyright JetBrains and contributors.
- MIUIX 0.9.5-rc03: Apache-2.0, copyright the MIUIX contributors.
- Coil 2.7.0: Apache-2.0, copyright 2023 Coil Contributors; full text in `licenses/Coil-Apache-2.0.txt`.
- MaterialKolor 6.0.0: MIT, copyright Jordon de Hoog; full text in `licenses/MaterialKolor-MIT.txt`. Its Material Color Utilities implementation retains Google's Apache-2.0 licensing.
- BondMail: MIT, copyright 2026 GGBond-xxg. The about-page structure, public sponsorship addresses and QR images are adapted from the maintainer-provided template. The app identity, navigation, privacy text, actual dependency list and GitHub updater were adapted for QianZong. Full MIT text is bundled as `BondMail-MIT.txt`.

The complete Apache-2.0 text is in `licenses/Apache-2.0.txt`. These notices and full license texts are available offline under Settings → About → Open-source notices. Third-party rights remain with their respective owners. Liquid Glass is a visual style name; no affiliation with Apple or use of Apple's proprietary interface code is claimed.

## AndroidLiquidGlass / Backdrop

Copyright 2025 Kyant and AndroidLiquidGlass contributors.
Source: https://github.com/Kyant0/AndroidLiquidGlass
License: Apache License 2.0; full text: `licenses/AndroidLiquidGlass-Apache-2.0.txt`.

Version 0.1.5 vendors the 26 Backdrop Kotlin source files from the user-authorized local BondMail project, including its safe-normalization / compact-lens edge fixes. The core sources are copied byte-for-byte. The external Backdrop 2.0.1 dependency is removed to avoid duplicate classes and different lens behavior.

The Glass components and interaction utilities under `ui/glass/` are adapted from BondMail's AndroidLiquidGlass-derived LiquidBottomTabs, LiquidBottomTab, DampedDragAnimation and InteractiveHighlight. Modifications made 2026-11-23: package/import names, common QianZong dock dimensions, existing blur preference, semantics/test hooks, avoiding input/accessibility duplication in the sampled icon layer, reduced-motion fallback, and cancelling an old release job when a new touch begins. Reference application data and credentials are not copied.

Version 0.1.6 additionally adapts BondMail's `ui/glass/components/LiquidButton.kt` into QianZong's shared button layer. The optical and deformation formulas are retained; imports, theme colors, blur/effect/accessibility preferences, and test semantics are adapted. The Backdrop core and existing dock optical implementation are unchanged.

Version 0.1.7 adapts the public Catalog `LiquidToggle` and `LiquidSlider` at commit `eb4a0ea2e17542ea28c2e71088f7dd9acf77aad5` into `ui/glass/LiquidValueControls.kt`. Geometry, lens, chromatic aberration, track compositing, press scale and velocity deformation follow those components. Integration changes: shared thumb extraction, local theme/preferences, API/effects/reduced-motion fallback, 48dp touch targets, track tapping, stepped values, controlled-state synchronization, cancellation, disabled/key/accessibility behavior and test semantics.

The shared LiquidButton now uses the Catalog's default optical highlight/shadow instead of Mail's additional flat outline. DampedDragAnimation keys pointer input by controller instance to refresh callbacks after layout-direction/size changes. These do not modify the 26 vendored Backdrop core files or bottom-dock optical parameters.

## MaterialKolor

Version 0.1.10 adds the Maven dependency `com.materialkolor:material-kolor:3.0.1` for complete Material TonalSpot palettes. Source: https://github.com/jordond/MaterialKolor . The wallpaper/custom-seed selection behavior and seven seed choices follow the user-authorized local BondMail `MailTheme.kt` / `AppSettings.kt`; no BondMail account data or credentials are copied.

## MIUIX 0.9.5-rc03 integration

Compose 1.13 compatibility changes in the vendored Backdrop core replace `asFrameworkPaint()` with the Android `nativePaint` extension in HighlightModifier.kt and ShadowModifier.kt. Optical formulas and gesture behavior are unchanged. Glass content cards and joined groups use app-owned borderless filled surfaces; floating controls retain their existing optical rendering.

The MIUIX upgrade migrates the Material theme adapter to material-kolor-material3 6.0.0, matching MIUIX's color-utilities engine. SPEC_2021 remains explicit to preserve the existing TonalSpot color specification.

The 0.9.5-rc03 integration uses the official ui, glass, preference and icons-symbol modules. The native dock/backdrop setup, preference grouping and typography bridge follow the user-authorized local BondMail MIUIX adapters; QianZong retains its own destinations, labels and business state. Official GlassNavigationBar owns its gestures and accessibility. Android versions below API 33 use the official FloatingNavigationBar without shader effects.

Version 1.0.3 adapts BondMail's MainTabContent retained-viewport pattern for MIUIX and Glass. QianZong adds its own idle-scroll scheduling, active-page back handling, RTL direction, unchanged Glass fade timings and motion tests. MIUIX uses an app-owned whole-dock slide instead of the library's scale/fade visibility effect. Navigation icons retain native accessibility descriptions without visible captions.

The in-app Glass theme now also adapts BondMail’s neutral light/dark palette and shared chrome/control materials: live content sampling, vibrancy, blur, neutral tint, and contrast-aware button edges. The app-owned blue/purple background gradient and floating title-card treatment are removed. Backdrop shader formulas remain unchanged.

The shared page chrome also follows BondMail's status-bar-inclusive sampling and MIUIX backdrop fade (20dp blur, near-opaque surface tint from 0.995 to 0.96, a broad 56dp fade on light surfaces and a compact 12dp fade on dark surfaces). Text and actions remain outside the fade layer. The bottom dock uses BondMail's 2dp spacing above gesture navigation, 8dp above tappable system navigation, and 20dp when no navigation inset exists, and applies system insets only once.
