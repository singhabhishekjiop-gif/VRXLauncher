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
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf("No version selected")
        )
        refreshSelectedVersion()

        binding.newsButton.setOnClickListener {
            showMessage("VRX News will be connected to the official update feed.")
        }
        binding.discordButton.setOnClickListener {
            openLink("https://discord.gg/zFnTvZEu8e")
        }
        binding.installJar.setOnClickListener { openVersionManager() }
        binding.shareLogs.setOnClickListener { editLocalProfile() }
        binding.openDirectory.setOnClickListener {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQUEST_GAME_DIRECTORY)
        }
        binding.staffButton.setOnClickListener {
            openLink("https://discord.gg/zFnTvZEu8e")
        }
        binding.editProfile.setOnClickListener {
            showMessage("Music controls UI is ready; audio playback will be added next.")
        }
        binding.playButton.setOnClickListener {
            val selected = preferences.getString("selected_version", null)
            if (selected.isNullOrBlank()) {
                openVersionManager()
            } else {
                showMessage("Selected $selected. Minecraft runtime is the next development milestone.")
            }
        }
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
                    if (choices.isEmpty()) {
                        showMessage("No Minecraft versions were found.")
                    } else {
                        showVersionChoices(choices, latest)
                    }
                }
            } catch (error: Exception) {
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
                    showMessage("Version $versionId added. Game files are not downloaded yet.")
                }
            } catch (error: Exception) {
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
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf(selected)
        )
        binding.selectedVersionLabel?.text = "Version $selected"
    }

    private fun editLocalProfile() {
        val currentName = preferences.getString("local_account_name", "PAINN09") ?: "PAINN09"
        val nameInput = EditText(this).apply {
            setText(currentName)
            hint = "Enter local profile name"
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Local account")
            .setMessage("Change the name shown on your launcher profile.")
            .setView(nameInput)
            .setPositiveButton("Save") { _, _ ->
                val newName = nameInput.text.toString().trim()
                if (newName.isNotEmpty()) {
                    preferences.edit().putString("local_account_name", newName).apply()
                    binding.shareLogs.text = "▣   $newName\n       Local account"
                } else {
                    showMessage("Name cannot be empty.")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
        binding.shareLogs.text = "▣   $currentName\n       Local account"
    }

    @Deprecated("Uses Android's document picker result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_GAME_DIRECTORY && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                val flags = data.flags and (
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION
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
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            showMessage("Could not open link.")
        }
    }

    private fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
