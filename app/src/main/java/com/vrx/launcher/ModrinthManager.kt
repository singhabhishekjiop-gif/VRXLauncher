package com.vrx.launcher

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipFile

class ModrinthManager(private val context: Context) {
    data class Modpack(val id: String, val slug: String, val title: String, val description: String, val downloads: Int, val iconUrl: String?)
    data class InstallResult(val title: String, val gameVersion: String, val loaders: List<String>, val folder: File, val filesInstalled: Int)

    fun search(query: String = "", offset: Int = 0): List<Modpack> {
        val facets = java.net.URLEncoder.encode("[[\"project_type:modpack\"]]", "UTF-8")
        val q = java.net.URLEncoder.encode(query, "UTF-8")
        val json = JSONObject(readUrl(URL("https://api.modrinth.com/v2/search?facets=$facets&query=$q&limit=30&offset=$offset&index=downloads")))
        val hits = json.getJSONArray("hits")
        return (0 until hits.length()).map { i ->
            val hit = hits.getJSONObject(i)
            Modpack(hit.getString("project_id"), hit.getString("slug"), hit.optString("title", hit.getString("slug")),
                hit.optString("description"), hit.optInt("downloads"), hit.optString("icon_url").takeIf { it.isNotBlank() })
        }
    }

    fun installProject(pack: Modpack, onProgress: (Int, String) -> Unit): InstallResult {
        val versions = org.json.JSONArray(readUrl(URL("https://api.modrinth.com/v2/project/${pack.id}/version")))
        require(versions.length() > 0) { "No published modpack versions were found." }
        var chosen = versions.getJSONObject(0)
        val files = chosen.getJSONArray("files")
        var primary: JSONObject? = null
        for (i in 0 until files.length()) if (files.getJSONObject(i).optBoolean("primary")) primary = files.getJSONObject(i)
        val file = primary ?: files.getJSONObject(0)
        val url = file.getString("url")
        val archive = File(context.cacheDir, "modrinth-${pack.slug}.mrpack")
        download(url, archive) { p -> onProgress(p / 2, "Downloading ${pack.title}…") }
        return installArchive(archive, pack.slug, pack.title, onProgress)
    }

    fun installArchive(archive: File, slug: String, fallbackTitle: String = slug,
                       onProgress: (Int, String) -> Unit): InstallResult {
        val destination = File(context.filesDir, "modpacks/${safeName(slug)}").apply {
            deleteRecursively()
            mkdirs()
        }
        val temp = File(context.cacheDir, "mrpack-${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            ZipFile(archive).use { zip ->
                val indexEntry = zip.getEntry("modrinth.index.json")
                    ?: throw IllegalArgumentException("This is not a Modrinth .mrpack file (missing modrinth.index.json).")
                val index = zip.getInputStream(indexEntry).bufferedReader().use { it.readText() }
                val manifest = JSONObject(index)
                require(manifest.optInt("formatVersion") == 1) { "Unsupported Modrinth modpack format." }
                val title = manifest.optString("name", fallbackTitle)
                val gameVersion = manifest.optString("dependencies").let {
                    JSONObject(it).optString("minecraft", "")
                }
                val dependencies = manifest.getJSONObject("dependencies")
                val loaders = mutableListOf<String>()
                listOf("fabric-loader", "forge", "neoforge", "quilt-loader").forEach { key ->
                    if (dependencies.has(key)) loaders.add(key.substringBefore('-').replaceFirstChar { it.uppercase() })
                }
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val name = entry.name.replace('\\', '/')
                    require(!name.startsWith("/") && name.split('/').none { it == ".." }) { "Unsafe path in modpack archive." }
                    if (name.startsWith("overrides/") && !entry.isDirectory) {
                        val rel = name.removePrefix("overrides/")
                        val out = File(destination, rel)
                        require(out.canonicalPath.startsWith(destination.canonicalPath + File.separator))
                        out.parentFile?.mkdirs()
                        zip.getInputStream(entry).use { input -> FileOutputStream(out).use { input.copyTo(it) } }
                    }
                }
                val packFiles = manifest.getJSONArray("files")
                var installed = 0
                for (i in 0 until packFiles.length()) {
                    val item = packFiles.getJSONObject(i)
                    val env = item.optJSONObject("env")
                    if (env != null && env.optString("client", "required") == "unsupported") continue
                    val path = item.getString("path").replace('\\', '/')
                    require(!path.startsWith("/") && path.split('/').none { it == ".." }) { "Unsafe mod path in index." }
                    val hashes = item.getJSONObject("hashes")
                    val hash = hashes.optString("sha1").ifBlank { hashes.optString("sha512") }
                    require(hash.isNotBlank()) { "Modpack file is missing its checksum." }
                    val urlList = item.getJSONArray("downloads")
                    require(urlList.length() > 0) { "Modpack file has no download URL: $path" }
                    val out = File(destination, path)
                    require(out.canonicalPath.startsWith(destination.canonicalPath + File.separator))
                    out.parentFile?.mkdirs()
                    download(urlList.getString(0), out) { p ->
                        onProgress(50 + ((i + p / 100f) / packFiles.length() * 45).toInt(), "Installing files ${i + 1}/${packFiles.length()}")
                    }
                    val algorithm = if (hash.length == 128) "SHA-512" else "SHA-1"
                    require(digest(out, algorithm).equals(hash, true)) { "Checksum failed for $path" }
                    installed++
                }
                File(destination, "vrx-modpack.json").writeText(JSONObject().put("name", title)
                    .put("gameVersion", gameVersion).put("loaders", loaders.joinToString(","))
                    .put("source", "Modrinth").toString())
                onProgress(100, "Modpack installed")
                return InstallResult(title, gameVersion, loaders, destination, installed)
            }
        } catch (e: Exception) {
            destination.deleteRecursively()
            throw e
        } finally {
            temp.deleteRecursively()
            archive.delete()
        }
    }

    private fun download(url: String, out: File, progress: (Int) -> Unit) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000; readTimeout = 30000; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "VRX-Launcher/1.0 (Modrinth modpack installer)")
        }
        try {
            connection.connect()
            require(connection.responseCode in 200..299) { "Download failed: HTTP ${connection.responseCode}" }
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                FileOutputStream(out).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var count: Int
                    var done = 0L
                    while (input.read(buffer).also { count = it } >= 0) {
                        if (count == 0) continue
                        output.write(buffer, 0, count); done += count
                        if (total > 0) progress((done * 100 / total).toInt().coerceIn(0, 100))
                    }
                }
            }
        } finally { connection.disconnect() }
    }

    private fun readUrl(url: URL): String {
        val c = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000; readTimeout = 20000
            setRequestProperty("User-Agent", "VRX-Launcher/1.0 (Modrinth modpack browser)")
        }
        return try { require(c.responseCode in 200..299) { "Modrinth API error: HTTP ${c.responseCode}" }; c.inputStream.bufferedReader().use { it.readText() } }
        finally { c.disconnect() }
    }

    private fun digest(file: File, algorithm: String): String {
        val md = MessageDigest.getInstance(algorithm)
        file.inputStream().use { input ->
            val b = ByteArray(65536); var n: Int
            while (input.read(b).also { n = it } > 0) md.update(b, 0, n)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun safeName(value: String) = value.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "modpack" }
}
