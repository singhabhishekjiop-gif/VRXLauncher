# VRX Minecraft runtime integration

## Engine selected

VRX uses the Android source tree from [AngelAuraMC/Amethyst-Android](https://github.com/AngelAuraMC/Amethyst-Android), branch `v3_openjdk`, as the Minecraft Java runtime foundation. This is source code checked out during CI, not a prebuilt app copied into VRX.

The upstream Android engine includes:
- Minecraft Java version downloading and launch flow.
- Fabric, Forge, NeoForge and other supported loader installers.
- Modpack import entry point for `.zip` and `.mrpack` files.
- Microsoft and local account flows.
- Java 8 multi-architecture runtime assets (ARM, ARM64, x86 and x86_64).
- In-game touch controls, keyboard/mouse input, gamepad support and a custom control-layout editor.
- Renderer and resolution-related launcher preferences.

## CI status

- [x] Checkout Amethyst Android source and recursive submodules.
- [x] Download multi-architecture Java 8 runtime assets.
- [x] Build upstream Android runtime baseline successfully.
- [x] Upload baseline debug APK artifact.
- [x] Add a CI patch that changes the application ID and app display name to VRX Launcher 2.
- [ ] Verify the VRX-identity build after the app ID patch.
- [ ] Replace upstream launcher home screen with the VRX dashboard while preserving engine navigation and launch callbacks.
- [ ] Connect the VRX Download Center to version installers and modpack import.
- [ ] Add a direct Modrinth search/download integration; upstream `.mrpack` import alone is not the same as a full Modrinth browser.
- [ ] Expose the upstream default touch layout and custom-control editor from the VRX dashboard.
- [ ] Apply the supplied VRX logo to launcher and Android app icon resources.
- [ ] Test launch, controls, login, loaders, and performance on physical ARM64 Android devices.

## Important integration design

The upstream `LauncherActivity` owns account selection, settings, profile/version management, modpack import, and the game-launch event. The upstream `MainActivity` is the actual Minecraft game surface and contains the touch-input/control integration. VRX should customize the dashboard and branding around these components rather than replacing the game engine or reimplementing touch controls.

The upstream `CustomControlsActivity` and `ControlLayout` already provide the control editor. VRX should expose both the default in-game controls and this editor through its own Controls panel. The default layout is separate from a user's editable custom layout.

## Branding patch

`scripts/prepare-vrx-engine.sh` updates the upstream Gradle application ID to `com.vrx.launcher`, updates its provider authorities, and changes the display name to `VRX Launcher 2` during CI. The engine's Java package namespace remains `net.kdt.pojavlaunch` internally to avoid breaking its source references.

The supplied VRX logo has not yet been installed as the Android launcher icon. The full VRX dashboard has not yet replaced the upstream home screen.

## Licensing

Amethyst Android is licensed under GNU LGPL version 3. VRX distributions that include or modify this engine must preserve required copyright and license notices, provide corresponding source and modifications as required by LGPLv3, and comply with bundled dependency licenses. Review the upstream `LICENSE` and dependency credits before publishing.
