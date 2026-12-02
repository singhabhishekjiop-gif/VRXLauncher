# VRX Launcher

VRX Launcher is an Android application project for Minecraft: Java Edition.

## Current project status

- Native VRX launcher dashboard and purple theme.
- Minecraft version metadata and vanilla client/library/assets installer.
- Android Java runtime package manager.
- Modrinth project search and .mrpack import/install.
- Offline player profile UI.
- Full-screen settings panels.
- Touch controls settings with Default and Custom presets.
- Custom touch layout editor with draggable controls and local layout saving.

## Important runtime status

The current VRX app does **not yet contain the Minecraft Java game process, graphics renderer bridge, or in-game input event bridge**. Downloading a Minecraft client JAR and installing a Java runtime does not by itself make the game launch on Android. The next engineering milestone is integrating a compatible Android Minecraft runtime/renderer backend, then connecting VRX's version, account, Java runtime, mod-loader and control-layout data to that backend.

The custom controls editor currently saves the selected layout and normalized button positions locally. The live touch overlay becomes functional only after the in-game surface and input bridge are connected.

## Build

Run the `assembleDebug` Gradle task or use GitHub Actions.

- Application ID: `com.vrx.launcher`
- Language: Kotlin
- UI: Android XML Views + custom Canvas control editor
- Minimum Android: 8.0 (API 26)

## APK variants

The CI workflow produces ARMv7, ARM64, x86, x86_64 and universal debug APKs.
