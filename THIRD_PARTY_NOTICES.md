# Third-party runtime notices

## Android OpenJDK runtimes

VRX Launcher can download Android-targeted OpenJDK runtime archives for Java 8, 17, 21 and 25 from the public releases of AngelAuraMC/angelauramc-openjdk-build:

https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases

The runtime binaries are built from OpenJDK and are distributed under the applicable GNU General Public License, version 2, with the Classpath Exception. The corresponding source and license information are available from:

- https://github.com/AngelAuraMC/angelauramc-openjdk-build
- https://openjdk.org/legal/gplv2+ce.html

VRX Launcher downloads the architecture-matched Android runtime archive at installation time and verifies its SHA-256 digest against the GitHub release metadata before extracting it. These runtime binaries are third-party components and are not authored by VRX Launcher.

## Apache Commons Compress

Used to read TAR archives: https://commons.apache.org/proper/commons-compress/

License: Apache License 2.0.

## XZ for Java

Used to decompress XZ runtime archives: https://tukaani.org/xz/java.html

License: public domain / 0BSD (see upstream project).
