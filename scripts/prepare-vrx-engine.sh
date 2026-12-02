#!/usr/bin/env bash
set -euo pipefail

ENGINE_DIR="${1:-engine/Amethyst-Android}"
GRADLE_FILE="$ENGINE_DIR/app_pojavlauncher/build.gradle"
STRINGS_FILE="$ENGINE_DIR/app_pojavlauncher/src/main/res/values/strings.xml"

test -f "$GRADLE_FILE"
test -f "$STRINGS_FILE"

python3 - "$GRADLE_FILE" "$STRINGS_FILE" <<'PY'
from pathlib import Path
import sys

gradle = Path(sys.argv[1])
strings = Path(sys.argv[2])

g = gradle.read_text()
replacements = {
    'applicationId "org.angelauramc.amethyst"': 'applicationId "com.vrx.launcher"',
    'org.angelauramc.amethyst.debug': 'com.vrx.launcher.debug',
    'org.angelauramc.amethyst.scoped.gamefolder.debug': 'com.vrx.launcher.scoped.gamefolder.debug',
    'org.angelauramc.amethyst.scoped.controlfolder.debug': 'com.vrx.launcher.scoped.controlfolder.debug',
    'org.angelauramc.amethyst.scoped.gamefolder': 'com.vrx.launcher.scoped.gamefolder',
    "'org.angelauramc.amethyst'": "'com.vrx.launcher'",
    '"Amethyst (Debug)"': '"VRX Launcher 2"',
    '"Amethyst"': '"VRX Launcher 2"',
}
for old, new in replacements.items():
    if old not in g:
        if old == 'org.angelauramc.amethyst.scoped.controlfolder.debug':
            continue
        raise SystemExit(f"Expected upstream identity value not found: {old}")
    g = g.replace(old, new)
gradle.write_text(g)

s = strings.read_text()
s = s.replace('>Amethyst</string>', '>VRX Launcher 2</string>', 1)
strings.write_text(s)
PY

echo "Applied VRX Launcher 2 application identity."
