package com.vrx.launcher

import android.app.Activity
import android.app.AlertDialog
import android.app.ProgressDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Toast
import com.vrx.launcher.databinding.ActivityMainBinding
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : Activity() {
    companion object {
        private const val REQUEST_GAME_DIRECTORY = 1002
        private const val MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
    }

    private lateinit var binding: ActivityMainBinding
    private val preferences by lazy { getSharedPreferences("vrx_settings", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.versionSpinner?.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, listOf("No version selected")
        )
        refreshSelectedVersion()
        refreshAccountLabel()

        binding.newsButton.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("VRX News")
                .setMessage("Welcome to VRX Launcher. Updates and announcements will appear here.")
                .setPositiveButton("OK", null)
                .show()
        }
        binding.discordButton.setOnClickListener { openLink("https://discord.gg/zFnTvZEu8e") }
        binding.installJar.setOnClickListener { openVersionManager() }
        binding.shareLogs.setOnClickListener { showAccountPanel() }
        binding.openDirectory.setOnClickListener { showSettingsPanel() }
        binding.staffButton.setOnClickListener { showMessage("VRX community and staff links are coming soon.") }
        binding.editProfile.setOnClickListener {
            showMessage("Music player controls are designed; audio playback will be added separately.")
        }
        binding.playButton.setOnClickListener {
            val selected = preferences.getString("selected_version", null)
            if (selected.isNullOrBlank()) openVersionManager()
            else showMessage("Selected $selected. The Minecraft runtime is not connected yet.")
        }
    }

    private fun showAccountPanel() {
        val current = preferences.getString("local_account_name", "PAINN09") ?: "PAINN09"
        AlertDialog.Builder(this)
            .setTitle("Account")
            .setMessage("Choose how you want to sign in to VRX Launcher.")
            .setItems(arrayOf("Offline account", "Microsoft account")) { _, which ->
                if (which == 0) showOfflineAccountDialog(current)
                else showMicrosoftAccountInfo()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showOfflineAccountDialog(currentName: String) {
        val nameInput = EditText(this).apply {
            setText(currentName)
            hint = "Enter player name"
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Offline account")
            .setMessage("Choose a local player name. No Microsoft sign-in is required.")
            .setView(nameInput)
            .setPositiveButton("Save") { _, _ ->
                val name = nameInput.text.toString().trim()
                if (name.isNotEmpty()) {
                    preferences.edit()
                        .putString("local_account_name", name)
                        .putString("account_type", "Offline")
                        .apply()
                    refreshAccountLabel()
                    showMessage("Offline profile saved.")
                } else showMessage("Please enter a player name.")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showMicrosoftAccountInfo() {
        AlertDialog.Builder(this)
            .setTitle("Microsoft account")
            .setMessage("Microsoft sign-in is not connected yet. It requires a registered Microsoft/Xbox application and secure OAuth flow. Your offline profile will remain available.")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun refreshAccountLabel() {
        val name = preferences.getString("local_account_name", "PAINN09") ?: "PAINN09"
        val type = preferences.getString("account_type", "Local account") ?: "Local account"
        binding.shareLogs.text = "▣  $name\n$type"
    }

    private fun showSettingsPanel() {
        val entries = arrayOf(
            "Memory allocation  •  ${preferences.getInt("ram_mb", 1024)} MB",
            "Renderer  •  ${preferences.getString("renderer", "Auto")}",
            "Resolution  •  ${preferences.getString("resolution", "Auto")}",
            "Game directory",
            "Controls",
            "Java runtime",
            "Language",
            "Appearance",
            "Reset launcher preferences",
            "About VRX Launcher"
        )
        AlertDialog.Builder(this)
            .setTitle("VRX Settings")
            .setItems(entries) { _, which ->
                when (which) {
                    0 -> chooseSetting("Memory allocation", arrayOf("512 MB", "768 MB", "1024 MB", "1536 MB", "2048 MB")) { value ->
                        preferences.edit().putInt("ram_mb", value.removeSuffix(" MB").toInt()).apply()
                        showMessage("Memory preference saved.")
                    }
                    1 -> chooseSetting("Renderer", arrayOf("Auto", "MobileGlues")) { value ->
                        preferences.edit().putString("renderer", value).apply()
                        showMessage("Renderer preference saved.")
                    }
                    2 -> chooseSetting("Resolution", arrayOf("Auto", "854 × 480", "960 × 540", "1280 × 720")) { value ->
                        preferences.edit().putString("resolution", value).apply()
                        showMessage("Resolution preference saved.")
                    }
                    3 -> startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQUEST_GAME_DIRECTORY)
                    4 -> chooseSetting("Controls", arrayOf("Touch controls", "Keyboard and mouse", "Controller")) { value ->
                        preferences.edit().putString("controls", value).apply()
                        showMessage("Control preference saved.")
                    }
                    5 -> chooseSetting("Java runtime", arrayOf("Auto detect", "Java 8", "Java 17", "Java 21")) { value ->
                        preferences.edit().putString("java_runtime", value).apply()
                        showMessage("Runtime preference saved. Runtime downloads are not connected yet.")
                    }
                    6 -> chooseSetting("Language", arrayOf("System default", "English", "Hindi")) { value ->
                        preferences.edit().putString("language", value).apply()
                        showMessage("Language preference saved. Full translations are not added yet.")
                    }
                    7 -> chooseSetting("Appearance", arrayOf("Purple neon", "Dark purple", "Black")) { value ->
                        preferences.edit().putString("appearance", value).apply()
                        showMessage("Appearance preference saved. Theme switching will be applied in a later UI pass.")
                    }
                    8 -> AlertDialog.Builder(this)
                        .setTitle("Reset settings?")
                        .setMessage("This resets launcher preferences but does not delete downloaded files.")
                        .setPositiveButton("Reset") { _, _ ->
                            preferences.edit().clear().apply()
                            refreshSelectedVersion()
                            refreshAccountLabel()
                            showMessage("Launcher preferences reset.")
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                    9 -> AlertDialog.Builder(this)
                        .setTitle("VRX Launcher")
                        .setMessage("VRX Launcher 2\nA Minecraft Java launcher project for Android.")
                        .setPositiveButton("Close", null)
                        .show()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun chooseSetting(title: String, options: Array<String>, onChosen: (String) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(options) { _, index -> onChosen(options[index]) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun openVersionManager() {
        val progress = ProgressDialog(this).apply {
            setMessage("Loading Minecraft versions…")
            setCancelable(false)
            show()
        }
        Thread {
            try {
                val connection = (URL(MANIFEST_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 20000
                    requestMethod = "GET"
                }
                val manifestText = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val manifest = JSONObject(manifestText)
                val versions = manifest.getJSONArray("versions")
                val choices = ArrayList<Pair<String, String>>()
                val latest = manifest.getJSONObject("latest").optString("release")
                for (i in 0 until versions.length()) {
                    val item = versions.getJSONObject(i)
                    val type = item.optString("type")
                    if (type == "release" || type == "snapshot") {
                        choices.add(Pair(item.optString("id"), item.optString("url")))
                    }
                    if (choices.size >= 80) break
                }
                runOnUiThread {
                    progress.dismiss()
                    if (choices.isEmpty()) showMessage("No Minecraft versions were found.")
                    else showVersionChoices(choices, latest)
                }
            } catch (_: Exception) {
                runOnUiThread {
                    progress.dismiss()
                    showMessage("Could not load versions. Check your internet connection.")
                }
            }
        }.start()
    }

    private fun showVersionChoices(versions: List<Pair<String, String>>, latestRelease: String) {
        val labels = versions.map { (id, _) ->
            if (id == latestRelease) "$id  •  Latest release" else id
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Minecraft Versions")
            .setItems(labels) { _, which ->
                val chosen = versions[which]
                downloadVersionMetadata(chosen.first, chosen.second)
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun downloadVersionMetadata(versionId: String, metadataUrl: String) {
        val progress = ProgressDialog(this).apply {
            setMessage("Preparing Minecraft $versionId…")
            setCancelable(false)
            show()
        }
        Thread {
            try {
                val connection = (URL(metadataUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 20000
                }
                val json = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val versionFolder = File(filesDir, "versions/$versionId").apply { mkdirs() }
                File(versionFolder, "$versionId.json").writeText(json)
                preferences.edit().putString("selected_version", versionId).apply()
                runOnUiThread {
                    progress.dismiss()
                    refreshSelectedVersion()
                    showMessage("Version metadata saved. Game files still need to be installed.")
                }
            } catch (_: Exception) {
                runOnUiThread {
                    progress.dismiss()
                    showMessage("Could not prepare $versionId.")
                }
            }
        }.start()
    }

    private fun refreshSelectedVersion() {
        val selected = preferences.getString("selected_version", null) ?: "No version selected"
        binding.versionSpinner?.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, listOf(selected)
        )
        binding.selectedVersionLabel?.text = "Version $selected"
    }

    @Deprecated("Uses Android's document picker result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_GAME_DIRECTORY && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try {
                val flags = data.flags and (
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                contentResolver.takePersistableUriPermission(uri, flags)
                preferences.edit().putString("game_directory_uri", uri.toString()).apply()
                showMessage("Game directory saved.")
            } catch (_: Exception) {
                showMessage("Could not save directory permission.")
            }
        }
    }

    private fun openLink(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (_: Exception) { showMessage("Could not open link.") }
    }

    private fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
