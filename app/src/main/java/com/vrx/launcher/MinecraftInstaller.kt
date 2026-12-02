package com.vrx.launcher

import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class MinecraftInstaller(private val root: File) {
    data class Result(val version: String, val filesDownloaded: Int, val totalBytes: Long)

    fun install(version: String, metadataUrl: String?, progress: (Int, String) -> Unit): Result {
        val versionDir = File(root, "versions/$version").apply { mkdirs() }
        val metadataFile = File(versionDir, "$version.json")
        if (!metadataFile.exists() || metadataFile.length() == 0L) {
            val url = metadataUrl ?: findVersionUrl(version)
            download(url, metadataFile, null) { p -> progress(p, "Downloading version manifest…") }
        }
        val metadata = JSONObject(metadataFile.readText())
        val downloads = metadata.optJSONObject("downloads") ?: error("This Minecraft version has no downloadable client.")
        val client = downloads.optJSONObject("client") ?: error("Client download is unavailable for $version.")
        val clientUrl = client.optString("url")
        require(clientUrl.startsWith("https://")) { "Invalid client download URL." }
        val clientFile = File(versionDir, "$version.jar")
        val files = ArrayList<Triple<String, String, String?>>()
        files.add(Triple(clientUrl, clientFile.absolutePath, client.optString("sha1").takeIf { it.isNotBlank() }))
        val libraries = metadata.optJSONArray("libraries")
        if (libraries != null) {
            for (i in 0 until libraries.length()) {
                val artifact = libraries.optJSONObject(i)?.optJSONObject("downloads")?.optJSONObject("artifact") ?: continue
                val url = artifact.optString("url")
                val path = artifact.optString("path")
                if (url.startsWith("https://") && path.isNotBlank() && !path.contains("..")) {
                    files.add(Triple(url, File(root, "libraries/$path").absolutePath, artifact.optString("sha1").takeIf { it.isNotBlank() }))
                }
            }
        }
        val assetIndex = metadata.optJSONObject("assetIndex")
        var assetFiles = emptyList<Triple<String, String, String?>>()
        var assetBytes = 0L
        if (assetIndex != null) {
            val indexId = assetIndex.optString("id")
            val indexUrl = assetIndex.optString("url")
            val indexFile = File(root, "assets/indexes/$indexId.json")
            download(indexUrl, indexFile, assetIndex.optString("sha1").takeIf { it.isNotBlank() }) { p ->
                progress(5 + p / 20, "Downloading asset index…")
            }
            val objects = JSONObject(indexFile.readText()).optJSONObject("objects")
            val list = ArrayList<Triple<String, String, String?>>()
            if (objects != null) {
                val keys = objects.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val obj = objects.getJSONObject(key)
                    val hash = obj.optString("hash")
                    if (hash.length == 40) {
                        val target = File(root, "assets/objects/${hash.substring(0, 2)}/$hash")
                        list.add(Triple("https://resources.download.minecraft.net/${hash.substring(0, 2)}/$hash", target.absolutePath, hash))
                        assetBytes += obj.optLong("size", 0L)
                    }
                }
            }
            assetFiles = list
        }
        val all = files + assetFiles
        var completed = 0
        var downloadedBytes = 0L
        all.forEachIndexed { index, pair ->
            val target = File(pair.second)
            val before = target.length()
            download(pair.first, target, pair.third) { _ ->
                val fraction = ((index + 1) * 100 / all.size.coerceAtLeast(1))
                progress(25 + fraction * 75 / 100, "Installing game files… ${index + 1}/${all.size}")
            }
            if (before == 0L) downloadedBytes += target.length()
            completed++
        }
        return Result(version, completed, downloadedBytes)
    }

    private fun findVersionUrl(version: String): String {
        val connection = (URL("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json").openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 30000
        }
        val manifest = connection.inputStream.bufferedReader().use { it.readText() }
        connection.disconnect()
        val versions = JSONObject(manifest).getJSONArray("versions")
        for (i in 0 until versions.length()) {
            val item = versions.getJSONObject(i)
            if (item.optString("id") == version) return item.optString("url")
        }
        error("Minecraft version $version was not found in the official manifest.")
    }

    private fun download(url: String, target: File, expectedSha1: String?, report: (Int) -> Unit) {
        if (target.exists() && target.length() > 0L && (expectedSha1.isNullOrBlank() || sha1(target) == expectedSha1)) {
            report(100); return
        }
        require(url.startsWith("https://")) { "Only secure HTTPS downloads are allowed." }
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, target.name + ".part")
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 45000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "VRXLauncher/0.1")
        }
        try {
            val length = connection.contentLengthLong
            connection.inputStream.use { input ->
                temp.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        total += count
                        if (length > 0) report((total * 100 / length).toInt().coerceIn(0, 100))
                    }
                }
            }
            if (expectedSha1 != null && expectedSha1.isNotBlank() && sha1(temp) != expectedSha1) {
                temp.delete()
                error("File verification failed for ${target.name}. Please retry.")
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun sha1(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
