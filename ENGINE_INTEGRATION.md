# VRX runtime engine integration

## Selected engine baseline

VRX is evaluating the Android source tree from [AngelAuraMC/Amethyst-Android](https://github.com/AngelAuraMC/Amethyst-Android), branch `v3_openjdk`, as its Minecraft Java runtime backend.

The upstream project documents support for Minecraft Java versions, Fabric and Forge, multi-architecture OpenJDK runtimes, LWJGL/GLFW, and Android touch controls. Its source is licensed under GNU LGPL-3.0.

## Integration status

- [x] Select and inspect the upstream Android engine and its build requirements.
- [x] Add a separate CI workflow to compile the upstream runtime baseline.
- [x] Verify the upstream runtime build in GitHub Actions (debug APK artifact uploaded by run 46860750439).
- [ ] Integrate VRX branding, app identity, dashboard and navigation with the engine.
- [ ] Connect VRX version selection and Play action to the engine's actual profile/launch APIs.
- [ ] Connect VRX Default Controls and Custom Controls UI to the engine's in-game input system.
- [ ] Test on physical Android devices, including ARM64.

## Licensing and attribution

The Amethyst Android source is licensed under GNU LGPL version 3. VRX distributions that include or modify this engine must preserve required copyright and license notices, provide the corresponding source and modifications as required by LGPLv3, and respect the license terms of bundled native dependencies. See the upstream repository's `LICENSE` and dependency credits before publishing builds.

This repository's current VRX UI starter is not yet wired to the game runtime. The runtime CI workflow currently builds an isolated upstream baseline; it does not yet produce the final integrated VRX Launcher.
