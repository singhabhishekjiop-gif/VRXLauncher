package com.vrx.launcher

import android.app.Activity
import android.app.AlertDialog
import android.app.ProgressDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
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
        binding.root.alpha = 0f
        binding.root.animate().alpha(1f).setDuration(420).setInterpolator(DecelerateInterpolator()).start()
        listOf(binding.newsButton, binding.discordButton, binding.staffButton, binding.shareLogs, binding.openDirectory, binding.installJar, binding.editProfile, binding.playButton).forEach { button ->
            button.setOnTouchListener { view, event ->
                if (event.action == android.view.MotionEvent.ACTION_DOWN) view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(80).start()
                if (event.action == android.view.MotionEvent.ACTION_UP || event.action == android.view.MotionEvent.ACTION_CANCEL) view.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
                false
            }
        }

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
        val currentType = preferences.getString("account_type", "Offline") ?: "Offline"
        val panel = panelContainer()
        panel.addView(panelTitle("ACCOUNT CENTER"))
        panel.addView(panelSubtitle("Choose how you want to play"))
        val profile = panelCard()
        profile.addView(panelText("♛   $current", 20, Color.WHITE, true))
        profile.addView(panelText("$currentType profile", 12, Color.rgb(204, 91, 255), false))
        panel.addView(profile)
        val offline = panelButton("OFFLINE ACCOUNT", "Play with a local player name")
        offline.setOnClickListener { showOfflineAccountDialog(current) }
        panel.addView(offline)
        val microsoft = panelButton("MICROSOFT ACCOUNT", "Sign in with your Microsoft account")
        microsoft.setOnClickListener { showMicrosoftAccountInfo() }
        panel.addView(microsoft)
        panel.addView(panelSubtitle("Offline profiles are stored on this device. Microsoft sign-in will be enabled after OAuth app registration."))
        showPanel("VRX • ACCOUNTS", panel)
    }

    private fun showOfflineAccountDialog(currentName: String) {
        val content = panelContainer()
        content.addView(panelTitle("OFFLINE PROFILE"))
        content.addView(panelSubtitle("Choose your Minecraft player name"))
        val nameInput = EditText(this).apply {
            setText(currentName)
            hint = "Player name"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            background = roundedBackground(Color.rgb(28, 15, 49), Color.rgb(177, 48, 255), 14)
            setPadding(dp(16), dp(13), dp(16), dp(13))
        }
        content.addView(nameInput, panelParams())
        AlertDialog.Builder(this)
            .setView(content)
            .setPositiveButton("SAVE PROFILE") { _, _ ->
                val name = nameInput.text.toString().trim()
                if (name.matches(Regex("[A-Za-z0-9_]{3,16}"))) {
                    preferences.edit().putString("local_account_name", name)
                        .putString("account_type", "Offline").apply()
                    refreshAccountLabel()
                    showMessage("Offline profile saved.")
                } else showMessage("Use 3–16 letters, numbers or underscores.")
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    private fun showMicrosoftAccountInfo() {
        val content = panelContainer()
        content.addView(panelTitle("MICROSOFT SIGN IN"))
        content.addView(panelSubtitle("Connect your Microsoft account to use your owned Minecraft Java profile."))
        val info = panelCard()
        info.addView(panelText("Microsoft account", 17, Color.WHITE, true))
        info.addView(panelText("Secure Xbox and Minecraft authentication will use Microsoft's official OAuth flow. VRX will never ask for or store your Microsoft password.", 13, Color.LTGRAY, false))
        content.addView(info)
        AlertDialog.Builder(this).setView(content).setPositiveButton("OK", null).show()
    }

    private fun refreshAccountLabel() {
        val name = preferences.getString("local_account_name", "PAINN09") ?: "PAINN09"
        val type = preferences.getString("account_type", "Local account") ?: "Local account"
        binding.shareLogs.text = "▣  $name\\n$type"
    }

    private fun showSettingsPanel() {
        val panel = panelContainer()
        panel.addView(panelTitle("LAUNCHER SETTINGS"))
        panel.addView(panelSubtitle("Tune VRX for your device"))

        val ramValue = panelText("", 13, Color.WHITE, true)
        val ramSeek = SeekBar(this).apply {
            max = 3584
            progress = (preferences.getInt("ram_mb", 1024) - 512).coerceIn(0, 3584)
        }
        fun updateRam() {
            val mb = 512 + (ramSeek.progress / 256) * 256
            ramValue.text = "MEMORY ALLOCATION     $mb MB"
        }
        updateRam()
        ramSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { updateRam() }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                preferences.edit().putInt("ram_mb", 512 + (ramSeek.progress / 256) * 256).apply()
            }
        })
        panel.addView(panelCard().apply { addView(ramValue); addView(ramSeek) })

        val resolutionTitle = panelText("", 13, Color.WHITE, true)
        val resolutionSeek = SeekBar(this).apply {
            max = 15
            progress = ((preferences.getInt("resolution_percent", 75) - 25) / 5).coerceIn(0, 15)
        }
        fun updateResolution() {
            resolutionTitle.text = "RESOLUTION SCALE     ${25 + resolutionSeek.progress * 5}%"
        }
        updateResolution()
        resolutionSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { updateResolution() }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                preferences.edit().putInt("resolution_percent", 25 + resolutionSeek.progress * 5).apply()
            }
        })
        panel.addView(panelCard().apply {
            addView(resolutionTitle)
            addView(resolutionSeek)
            addView(panelSubtitle("Lower scale can improve performance. It will affect in-game rendering after runtime integration."))
        })

        panel.addView(settingRow("RENDERER", preferences.getString("renderer", "Auto") ?: "Auto") {
            chooseSetting("Renderer", arrayOf("Auto", "MobileGlues")) { value ->
                preferences.edit().putString("renderer", value).apply()
                showMessage("Renderer preference saved.")
            }
        })
        panel.addView(settingRow("CONTROLS", preferences.getString("controls", "Touch controls") ?: "Touch controls") {
            chooseSetting("Controls", arrayOf("Touch controls", "Keyboard and mouse", "Controller")) { value ->
                preferences.edit().putString("controls", value).apply()
                showMessage("Control preference saved.")
            }
        })
        panel.addView(settingRow("JAVA RUNTIME", preferences.getString("java_runtime", "Auto detect") ?: "Auto detect") {
            chooseSetting("Java runtime", arrayOf("Auto detect", "Java 8", "Java 17", "Java 21")) { value ->
                preferences.edit().putString("java_runtime", value).apply()
                showMessage("Runtime preference saved.")
            }
        })
        panel.addView(settingRow("GAME DIRECTORY", "Choose folder") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQUEST_GAME_DIRECTORY)
        })
        panel.addView(settingRow("APPEARANCE", preferences.getString("appearance", "Purple neon") ?: "Purple neon") {
            chooseSetting("Appearance", arrayOf("Purple neon", "Dark purple", "Black")) { value ->
                preferences.edit().putString("appearance", value).apply()
                showMessage("Appearance saved. Full theme switching is not connected yet.")
            }
        })
        showPanel("VRX • SETTINGS", panel)
    }

    private fun panelContainer(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(16), dp(20), dp(12))
        background = roundedBackground(Color.rgb(13, 7, 28), Color.rgb(174, 43, 255), 24)
    }

    private fun panelCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = roundedBackground(Color.rgb(29, 15, 51), Color.rgb(103, 35, 157), 16)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
    }

    private fun panelTitle(value: String): TextView = panelText(value, 20, Color.WHITE, true).apply {
        letterSpacing = 0.08f
        setPadding(0, 0, 0, dp(4))
    }

    private fun panelSubtitle(value: String): TextView = panelText(value, 12, Color.rgb(206, 185, 225), false)

    private fun panelText(value: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(3), 0, dp(3))
        }

    private fun panelButton(title: String, subtitle: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), dp(10), dp(15), dp(10))
            background = roundedBackground(Color.rgb(35, 15, 62), Color.rgb(178, 42, 255), 16)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
            addView(panelText(title, 15, Color.WHITE, true))
            addView(panelText(subtitle, 11, Color.rgb(215, 180, 245), false))
            setOnTouchListener { view, event ->
                if (event.action == android.view.MotionEvent.ACTION_DOWN)
                    view.animate().scaleX(0.98f).scaleY(0.98f).setDuration(90).start()
                if (event.action == android.view.MotionEvent.ACTION_UP || event.action == android.view.MotionEvent.ACTION_CANCEL)
                    view.animate().scaleX(1f).scaleY(1f).setDuration(130).start()
                false
            }
        }

    private fun settingRow(title: String, value: String, action: () -> Unit): View =
        panelButton(title, value).apply { setOnClickListener { action() } }

    private fun panelParams() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }

    private fun roundedBackground(fill: Int, stroke: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(1), stroke)
        }

    private fun showPanel(title: String, content: View) {
        val scroll = android.widget.ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }
        val dialog = AlertDialog.Builder(this).setTitle(title).setView(scroll)
            .setNegativeButton("CLOSE", null).create()
        dialog.setOnShowListener {
            content.alpha = 0f
            content.scaleX = 0.96f
            content.scaleY = 0.96f
            content.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(240).setInterpolator(DecelerateInterpolator()).start()
        }
        dialog.show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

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
    private fun chooseSetting(title: String, options: Array<String>, onSelected: (String) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(options) { _, which -> onSelected(options[which]) }
            .setNegativeButton("CANCEL", null)
            .show()
    }

}
