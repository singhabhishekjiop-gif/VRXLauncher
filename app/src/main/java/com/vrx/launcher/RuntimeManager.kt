package com.vrx.launcher

import android.content.Context
import android.os.Build
import android.system.Os
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class RuntimeManager(private val context: Context) {
    data class InstalledRuntime(val major: Int, val displayVersion: String, val home: File)

    fun supportedVersions(): List<Int> {
        val arch = deviceArch()
        return if (arch == "x86" || arch == "x86_64") listOf(8, 17, 21) else listOf(8, 17, 21, 25)
    }

    fun deviceArchitecture(): String = deviceArch()

    fun installedRuntimes(): List<InstalledRuntime> {
        val base = File(context.filesDir, "vrx-runtimes")
        if (!base.exists()) return emptyList()
        return base.listFiles()?.filter { it.isDirectory }?.mapNotNull { dir ->
            val home = findRuntimeHome(dir) ?: return@mapNotNull null
            val text = File(home, "release").readText()
            val raw = Regex("JAVA_VERSION=\"([^\"]+)\"").find(text)?.groupValues?.get(1) ?: return@mapNotNull null
            val pieces = raw.split(".")
            val major = if (pieces.firstOrNull() == "1") pieces.getOrNull(1)?.toIntOrNull() else pieces.firstOrNull()?.toIntOrNull()
            if (major == null) null else InstalledRuntime(major, raw, home)
        }?.sortedBy { it.major } ?: emptyList()
    }

    fun install(version: Int, onProgress: (Int, String) -> Unit) {
        require(version in supportedVersions()) { "Java $version is not available for \${deviceArch()}." }
        val arch = deviceArch()
        val api = URL("https://api.github.com/repos/AngelAuraMC/angelauramc-openjdk-build/releases/tags/download_jre$version")
        val releaseJson = JSONObject(readUrl(api))
        val assetName = "jre$version-android-$arch.tar.xz"
        val assets = releaseJson.getJSONArray("assets")
        var downloadUrl: String? = null
        var expectedHash: String? = null
        var expectedSize = -1L
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            if (asset.optString("name") == assetName) {
                downloadUrl = asset.optString("browser_download_url")
                expectedHash = asset.optString("digest").removePrefix("sha256:")
                expectedSize = asset.optLong("size", -1L)
                break
            }
        }
        require(!downloadUrl.isNullOrBlank()) { "Java $version package for $arch was not found." }
        require(!expectedHash.isNullOrBlank() && expectedHash.length == 64) { "Runtime checksum is unavailable; installation stopped for safety." }

        val cache = File(context.cacheDir, "vrx-runtime-downloads").apply { mkdirs() }
        val archive = File(cache, assetName)
        val connection = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 30000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "VRX-Launcher")
        }
        try {
            connection.connect()
            val total = if (connection.contentLengthLong > 0) connection.contentLengthLong else expectedSize
            connection.inputStream.use { input ->
                FileOutputStream(archive).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        val percent = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
                        onProgress(percent, "Downloading Java $version • \${downloaded / (1024 * 1024)} MB")
                    }
                }
            }
        } finally {
            connection.disconnect()
        }

        onProgress(100, "Verifying runtime package…")
        val actualHash = sha256(archive)
        require(actualHash.equals(expectedHash, ignoreCase = true)) {
            archive.delete()
            "Runtime checksum did not match. The package was rejected."
        }

        val base = File(context.filesDir, "vrx-runtimes").apply { mkdirs() }
        val staging = File(base, ".java-$version-installing").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            extractTarXz(archive, staging) { name ->
                onProgress(100, "Installing Java $version • $name")
            }
            val runtimeHome = findRuntimeHome(staging)
                ?: throw IllegalStateException("The downloaded package does not contain a valid Java runtime.")
            val release = File(runtimeHome, "release").readText()
            val javaBinary = File(runtimeHome, "bin/java")
            require(javaBinary.isFile) { "Runtime package is missing bin/java." }
            val rawVersion = Regex("JAVA_VERSION=\"([^\"]+)\"").find(release)?.groupValues?.get(1) ?: ""
            val pieces = rawVersion.split(".")
            val actualMajor = if (pieces.firstOrNull() == "1") pieces.getOrNull(1)?.toIntOrNull() else pieces.firstOrNull()?.toIntOrNull()
            require(actualMajor == version) { "Downloaded Java version did not match the selected runtime." }

            val destination = File(base, "Java-$version")
            destination.deleteRecursively()
            if (runtimeHome == staging) {
                if (!staging.renameTo(destination)) throw IllegalStateException("Could not move runtime into its install folder.")
            } else {
                runtimeHome.copyRecursively(destination, overwrite = true)
                if (!File(destination, "release").exists()) throw IllegalStateException("Could not finish runtime installation.")
            }
            val installedHome = findRuntimeHome(destination) ?: destination
            File(installedHome, ".vrx-runtime").writeText("VRX Java Runtime $version\n")
            onProgress(100, "Java $version installed successfully")
        } finally {
            staging.deleteRecursively()
            archive.delete()
        }
    }

    private fun deviceArch(): String {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: Build.CPU_ABI
        return when {
            abi.contains("arm64", true) || abi.contains("aarch64", true) -> "arm64"
            abi.contains("armeabi") || abi == "arm" -> "arm"
            abi.contains("x86_64", true) -> "x86_64"
            abi.contains("x86", true) -> "x86"
            else -> throw IllegalStateException("Unsupported Android CPU architecture: $abi")
        }
    }

    private fun readUrl(url: URL): String {
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "VRX-Launcher")
        }
        return try {
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun findRuntimeHome(root: File): File? {
        if (File(root, "release").isFile && File(root, "bin/java").isFile) return root
        val children = root.listFiles()?.filter { it.isDirectory } ?: return null
        for (child in children) {
            if (File(child, "release").isFile && File(child, "bin/java").isFile) return child
        }
        return null
    }

    private fun extractTarXz(archive: File, destination: File, onEntry: (String) -> Unit) {
        val rootPath = destination.canonicalPath + File.separator
        TarArchiveInputStream(XZCompressorInputStream(BufferedInputStream(FileInputStream(archive)))).use { tar ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val entry = tar.nextTarEntry ?: break
                val name = entry.name.replace('\\', '/')
                require(!name.startsWith("/") && name.split('/').none { it == ".." }) {
                    "Unsafe path in runtime archive."
                }
                val output = File(destination, name)
                require(output.canonicalPath.startsWith(rootPath) || output.canonicalPath == destination.canonicalPath) {
                    "Runtime archive contains an invalid path."
                }
                onEntry(name)
                if (entry.isDirectory) {
                    output.mkdirs()
                } else {
                    output.parentFile?.mkdirs()
                    if (entry.isSymbolicLink) {
                        val linkTarget = File(output.parentFile, entry.linkName).canonicalPath
                        require(linkTarget.startsWith(rootPath)) { "Runtime archive contains an unsafe symbolic link." }
                        if (output.exists() || output.isFile) output.delete()
                        Os.symlink(entry.linkName, output.absolutePath)
                    } else if (entry.isLink) {
                        val linkTarget = File(destination, entry.linkName).canonicalPath
                        require(linkTarget.startsWith(rootPath)) { "Runtime archive contains an unsafe hard link." }
                        if (output.exists()) output.delete()
                        Os.link(linkTarget, output.absolutePath)
                    } else {
                        FileOutputStream(output).use { out ->
                            while (true) {
                                val count = tar.read(buffer)
                                if (count <= 0) break
                                out.write(buffer, 0, count)
                            }
                        }
                        val permissions = entry.mode and 0x1FF
                        if (permissions != 0) Os.chmod(output.absolutePath, permissions)
                    }
                }
            }
        }
    }
}
