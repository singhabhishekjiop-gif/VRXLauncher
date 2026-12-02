package com.vrx.launcher

import android.app.Activity
import android.app.AlertDialog
import android.app.ProgressDialog
import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.media.MediaPlayer
import android.widget.ScrollView
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.ImageView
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
        private const val REQUEST_MUSIC_FILE = 1003
        private const val REQUEST_MODPACK_FILE = 1004
        private const val MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
    }

    private lateinit var binding: ActivityMainBinding
    private var musicPlayer: MediaPlayer? = null
    private var selectedMusicName: String = "No track selected"
    private val preferences by lazy { getSharedPreferences("vrx_settings", MODE_PRIVATE) }
    private val runtimeManager by lazy { RuntimeManager(this) }
    private val modrinthManager by lazy { ModrinthManager(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.alpha = 0f
        binding.root.animate().alpha(1f).setDuration(420).setInterpolator(DecelerateInterpolator()).start()
        listOf(binding.downloadButton, binding.newsButton, binding.discordButton, binding.staffButton, binding.shareLogs, binding.openDirectory, binding.installJar, binding.editProfile, binding.playButton).forEach { button ->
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
        binding.installJar.visibility = View.GONE
        binding.downloadButton.setOnClickListener { showVersionHub() }
        binding.shareLogs.setOnClickListener { showAccountPanel() }
        binding.openDirectory.setOnClickListener { showSettingsPanel() }
        binding.staffButton.setOnClickListener { showMessage("VRX community and staff links are coming soon.") }
        binding.editProfile.setOnClickListener { showMusicPanel() }
        binding.playButton.setOnClickListener { onPlayPressed() }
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
        content.addView(panelTitle("CREATE OFFLINE PROFILE"))
        content.addView(panelSubtitle("Your local Minecraft Java player identity"))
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
        content.addView(panelButton("SAVE OFFLINE ACCOUNT", "3–16 letters, numbers or underscores").apply {
            setOnClickListener {
                val name = nameInput.text.toString().trim()
                if (name.matches(Regex("[A-Za-z0-9_]{3,16}"))) {
                    preferences.edit().putString("local_account_name", name)
                        .putString("account_type", "Offline").apply()
                    refreshAccountLabel()
                    showMessage("Offline profile saved.")
                } else showMessage("Use 3–16 letters, numbers or underscores.")
            }
        })
        showPanel("VRX • NEW ACCOUNT", content)
    }

    private fun showMicrosoftAccountInfo() {
        val content = panelContainer()
        content.addView(panelTitle("MICROSOFT SIGN IN"))
        content.addView(panelSubtitle("Connect your Microsoft account to use your owned Minecraft Java profile."))
        val info = panelCard()
        info.addView(panelText("Microsoft account", 17, Color.WHITE, true))
        info.addView(panelText("Secure Xbox and Minecraft authentication will use Microsoft's official OAuth flow. VRX will never ask for or store your Microsoft password.", 13, Color.LTGRAY, false))
        content.addView(info)
        content.addView(panelButton("BACK TO ACCOUNTS", "Close this information panel").apply { setOnClickListener { showAccountPanel() } })
        showPanel("VRX • MICROSOFT", content)
    }

    private fun refreshAccountLabel() {
        val name = preferences.getString("local_account_name", "PAINN09") ?: "PAINN09"
        val type = preferences.getString("account_type", "Local account") ?: "Local account"
        binding.shareLogs.text = "▣  $name\n$type"
    }

    private fun showSettingsPanel() {
        val panel = panelContainer()
        panel.addView(panelTitle("SETTINGS"))
        panel.addView(panelSubtitle("Choose a settings category"))
        panel.addView(settingRow("VIDEO SETTINGS", "Resolution scaling, performance and rendering") { showVideoSettingsPanel() })
        panel.addView(settingRow("CONTROL SETTINGS", "Touch layout, keyboard, mouse and controller") { showControlSettingsPanel() })
        panel.addView(settingRow("GAME SETTINGS", "Game path, custom info, language and Java") { showGameSettingsPanel() })
        panel.addView(settingRow("LAUNCHER SETTINGS", "Background, animation and interface") { showLauncherSettingsPanel() })
        panel.addView(settingRow("EXPERIMENTAL SETTINGS", "Advanced options and external patches") { showExperimentalSettingsPanel() })
        showPanel("VRX • SETTINGS", panel)
    }

    private fun showControlSettingsPanel() {
        val panel = panelContainer()
        val active = preferences.getString("active_control_layout", "Default") ?: "Default"
        panel.addView(panelTitle("CONTROL SETTINGS"))
        panel.addView(panelSubtitle("Choose your Minecraft touch layout"))
        panel.addView(panelCard().apply {
            addView(panelText("ACTIVE LAYOUT", 11, Color.rgb(204, 91, 255), true))
            addView(panelText(active.uppercase(), 18, Color.WHITE, true))
        })
        panel.addView(panelButton("DEFAULT CONTROLS", "Classic Minecraft touch buttons") {
            preferences.edit().putString("active_control_layout", "Default").apply()
            showControlSettingsPanel()
        })
        panel.addView(panelButton("CUSTOM CONTROLS", "Your Zalith-inspired PAINN09 layout") {
            preferences.edit().putString("active_control_layout", "Custom").apply()
            showControlSettingsPanel()
        })
        panel.addView(panelButton("EDIT CUSTOM LAYOUT", "Drag F3, TAB, joystick, PRI/SEC and action keys") {
            showControlLayoutEditor()
        })
        panel.addView(panelSubtitle("LAYOUT & INPUT"))
        addPreferenceSlider(panel, "Control size", "control_scale", 50, 150, 100, "%")
        addPreferenceSlider(panel, "Control opacity", "control_opacity", 20, 100, 82, "%")
        addPreferenceToggle(panel, "Show touch controls", "touch_controls_enabled", true)
        addPreferenceToggle(panel, "Show button labels", "touch_control_labels", true)
        addPreferenceToggle(panel, "Vibration feedback", "control_vibration")
        panel.addView(settingRow("CONTROLLER SETTINGS", "Gamepad mapping and sensitivity") {
            showMessage("Controller mapping is queued for the game input bridge.")
        })
        panel.addView(panelSubtitle("The selected layout and editor positions are saved on this device. The live overlay will activate when the Minecraft game screen/input bridge is integrated."))
        panel.addView(panelButton("BACK", "Settings categories") { showSettingsPanel() })
        showPanel("VRX • CONTROLS", panel)
    }

    private fun showControlLayoutEditor() {
        val saved = preferences.getString("custom_controls_layout", null)
        var editor = ControlLayoutEditorView(this, saved, true)
        val dialog = Dialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(Color.rgb(8, 7, 12))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = TextView(this).apply {
            text = "‹"; textSize = 30f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundedBackground(Color.rgb(43, 15, 67), Color.rgb(190, 54, 255), 14)
        }
        header.addView(back, LinearLayout.LayoutParams(dp(44), dp(42)))
        header.addView(panelText("CUSTOM CONTROLS EDITOR", 16, Color.WHITE, true).apply {
            setPadding(dp(12), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header)
        root.addView(panelText("Drag any control to move it. Save to keep your layout.", 11, Color.LTGRAY, false))
        root.addView(editor, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = dp(8); bottomMargin = dp(8)
        })
        val editTools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun editorTool(label: String, action: () -> Unit) {
            val button = panelButton(label, "")
            button.gravity = Gravity.CENTER
            editTools.addView(button, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                marginEnd = dp(4)
            })
            button.setOnClickListener { action() }
        }
        editorTool("− SIZE") {
            if (!editor.resizeSelected(.85f)) showMessage("Tap a control first, then resize it.")
        }
        editorTool("+ SIZE") {
            if (!editor.resizeSelected(1.15f)) showMessage("Tap a control first, then resize it.")
        }
        editorTool("DELETE") {
            if (!editor.deleteSelected()) showMessage("Tap a control first, then delete it.")
        }
        editorTool("ADD +") {
            val keys = arrayOf("W", "A", "S", "D", "JUMP", "SNEAK", "ATTACK", "USE", "E", "F", "F3", "F5", "TAB", "CHAT", "ESC", "CTRL", "ALT", "PRI", "SEC", "KEYBOARD")
            chooseSetting("Add control button", keys) { editor.addControl(it) }
        }
        root.addView(editTools)
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val reset = panelButton("RESET", "Restore reference positions").apply {
            setOnClickListener {
                root.removeView(editor)
                editor = ControlLayoutEditorView(this@MainActivity, null, true)
                root.addView(editor, 2, LinearLayout.LayoutParams(-1, 0, 1f))
                showMessage("Reference layout restored. Save to apply.")
            }
        }
        val save = panelButton("SAVE LAYOUT", "Save custom control positions").apply {
            setOnClickListener {
                preferences.edit().putString("custom_controls_layout", editor.exportJson())
                    .putString("active_control_layout", "Custom").apply()
                dialog.dismiss()
                showMessage("Custom control layout saved.")
                showControlSettingsPanel()
            }
        }
        actions.addView(reset, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginEnd = dp(6) })
        actions.addView(save, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginStart = dp(6) })
        root.addView(actions)
        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        dialog.window?.setLayout(-1, -1)
        back.setOnClickListener { dialog.dismiss() }
    }

    private fun showGameSettingsPanel() {
        val panel = panelContainer()
        panel.addView(panelTitle("GAME SETTINGS"))
        panel.addView(panelSubtitle("Minecraft profile and game behaviour"))
        addPreferenceToggle(panel, "Version isolation", "version_isolation", true)
        panel.addView(settingRow("CUSTOM INFO", preferences.getString("custom_game_info", "VRX Launcher") ?: "VRX Launcher") {
            val edit = EditText(this).apply { setText(preferences.getString("custom_game_info", "VRX Launcher")); setTextColor(Color.WHITE) }
            AlertDialog.Builder(this).setTitle("Custom game info").setView(edit)
                .setPositiveButton("SAVE") { _, _ -> preferences.edit().putString("custom_game_info", edit.text.toString()).apply() }
                .setNegativeButton("CANCEL", null).show()
        })
        panel.addView(settingRow("GAME LANGUAGE", preferences.getString("game_language", "System default") ?: "System default") {
            chooseSetting("Game language", arrayOf("System default", "English", "Hindi")) { v -> preferences.edit().putString("game_language", v).apply(); showGameSettingsPanel() }
        })
        panel.addView(settingRow("JAVA RUNTIME", "Install and select Java 8, 17, 21 or 25") { showJavaRuntimePanel() })
        panel.addView(panelButton("BACK", "Settings categories").apply { setOnClickListener { showSettingsPanel() } })
        showPanel("VRX • GAME", panel)
    }

    private fun showJavaRuntimePanel() {
        val panel = panelContainer()
        panel.addView(panelTitle("JAVA RUNTIME MANAGER"))
        panel.addView(panelSubtitle("Android-optimized OpenJDK runtimes • downloads require internet"))
        val arch = try { runtimeManager.deviceArchitecture() } catch (e: Exception) { "Unsupported" }
        panel.addView(panelCard().apply {
            addView(panelText("DEVICE ARCHITECTURE", 11, Color.rgb(204, 91, 255), true))
            addView(panelText(arch.uppercase(), 16, Color.WHITE, true))
        })
        val selected = preferences.getString("selected_java_runtime", "Automatic") ?: "Automatic"
        panel.addView(panelSubtitle("SELECTED RUNTIME  •  $selected"))
        val installed = runtimeManager.installedRuntimes().associateBy { it.major }
        runtimeManager.supportedVersions().forEach { version ->
            val found = installed[version]
            val detail = if (found != null) {
                "INSTALLED • Java ${found.displayVersion} • Tap to select"
            } else {
                "DOWNLOAD • Android ${arch} • Approx. 25–40 MB"
            }
            panel.addView(panelButton("JAVA $version", detail) {
                if (found != null) {
                    preferences.edit().putString("selected_java_runtime", "Java-$version").apply()
                    showMessage("Java $version selected. Game launch integration is the next step.")
                    showJavaRuntimePanel()
                } else {
                    installJavaRuntime(version)
                }
            })
        }
        panel.addView(panelSubtitle("Runtimes install in VRX's private app storage. Downloads are checked with SHA-256 before extraction."))
        panel.addView(panelButton("BACK", "Return to Game Settings") { showGameSettingsPanel() })
        showPanel("VRX • JAVA RUNTIMES", panel)
    }

    private fun installJavaRuntime(version: Int) {
        val progress = ProgressDialog(this).apply {
            setTitle("VRX Runtime Installer")
            setMessage("Preparing Java $version…")
            setProgressStyle(ProgressDialog.STYLE_HORIZONTAL)
            max = 100
            progress = 0
            setCancelable(false)
            show()
        }
        Thread {
            try {
                runtimeManager.install(version) { value, message ->
                    runOnUiThread {
                        if (!isFinishing) {
                            progress.progress = value
                            progress.setMessage(message)
                        }
                    }
                }
                runOnUiThread {
                    if (!isFinishing) {
                        progress.dismiss()
                        preferences.edit().putString("selected_java_runtime", "Java-$version").apply()
                        showMessage("Java $version installed and selected successfully.")
                        showJavaRuntimePanel()
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (!isFinishing) {
                        progress.dismiss()
                        showMessage("Java $version installation failed: ${error.message ?: "unknown error"}")
                    }
                }
            }
        }.start()
    }

    private fun showLauncherSettingsPanel() {
        val panel = panelContainer()
        panel.addView(panelTitle("LAUNCHER SETTINGS"))
        panel.addView(panelSubtitle("Customize the launcher interface"))
        addPreferenceToggle(panel, "Launcher background image", "launcher_background", true)
        addPreferenceToggle(panel, "Enable animations", "launcher_animations", true)
        addPreferenceToggle(panel, "Opaque panels", "opaque_panels")
        panel.addView(settingRow("ANIMATION SPEED", preferences.getString("animation_speed", "Normal") ?: "Normal") {
            chooseSetting("Animation speed", arrayOf("Slow", "Normal", "Fast")) { v -> preferences.edit().putString("animation_speed", v).apply(); showLauncherSettingsPanel() }
        })
        panel.addView(panelButton("BACK", "Settings categories").apply { setOnClickListener { showSettingsPanel() } })
        showPanel("VRX • LAUNCHER", panel)
    }

    private fun showExperimentalSettingsPanel() {
        val panel = panelContainer()
        panel.addView(panelTitle("EXPERIMENTAL SETTINGS"))
        panel.addView(panelSubtitle("Advanced options"))
        addPreferenceToggle(panel, "External patches", "external_patches")
        addPreferenceToggle(panel, "Enable shader output", "shader_output")
        panel.addView(panelButton("BACK", "Settings categories").apply { setOnClickListener { showSettingsPanel() } })
        showPanel("VRX • EXPERIMENTAL", panel)
    }

    private fun addPreferenceToggle(panel: LinearLayout, title: String, key: String, defaultValue: Boolean = false) {
        val enabled = preferences.getBoolean(key, defaultValue)
        val row = settingRow(title, if (enabled) "ON" else "OFF") {}
        row.setOnClickListener {
            val next = !preferences.getBoolean(key, defaultValue)
            preferences.edit().putBoolean(key, next).apply()
            if (row is LinearLayout && row.childCount > 1) {
                (row.getChildAt(1) as? TextView)?.text = if (next) "ON" else "OFF"
            }
        }
        panel.addView(row)
    }

    private fun addPreferenceSlider(panel: LinearLayout, title: String, key: String, min: Int, max: Int, defaultValue: Int, suffix: String) {
        val label = panelText("", 14, Color.WHITE, true)
        val seek = SeekBar(this).apply { this.max = max - min; progress = (preferences.getInt(key, defaultValue) - min).coerceIn(0, this.max) }
        fun update() { label.text = "$title     ${min + seek.progress}$suffix" }
        update()
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) { update() }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) { preferences.edit().putInt(key, min + seek.progress).apply() }
        })
        panel.addView(panelCard().apply { addView(label); addView(seek) })
    }

    private fun showVideoSettingsPanel() {
        val panel = panelContainer()
        panel.addView(panelTitle("VIDEO SETTINGS"))
        panel.addView(panelSubtitle("Resolution and graphics performance"))
        addPreferenceSlider(panel, "Resolution scaling", "resolution_percent", 25, 100, 100, "%")
        addPreferenceToggle(panel, "Sustained performance mode", "sustained_performance")
        addPreferenceToggle(panel, "Alternative surface rendering", "alternative_surface")
        addPreferenceToggle(panel, "Allow V-Sync with Zink", "vsync_zink")
        addPreferenceToggle(panel, "Use system Vulkan driver", "system_vulkan")
        panel.addView(panelButton("BACK", "Settings categories").apply { setOnClickListener { showSettingsPanel() } })
        showPanel("VRX • VIDEO", panel)
    }

    private fun panelContainer(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(12), dp(16), dp(10))
        background = roundedBackground(Color.rgb(13, 7, 28), Color.rgb(174, 43, 255), 24)
    }

    private fun panelCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(9), dp(12), dp(9))
        background = roundedBackground(Color.rgb(29, 15, 51), Color.rgb(103, 35, 157), 16)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
    }

    private fun panelTitle(value: String): TextView = panelText(value, 18, Color.WHITE, true).apply {
        letterSpacing = 0.08f
        setPadding(0, 0, 0, dp(4))
    }

    private fun panelSubtitle(value: String): TextView = panelText(value, 11, Color.rgb(206, 185, 225), false)

    private fun panelText(value: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value
            textSize = (size * 0.90f).coerceAtLeast(9f)
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(3), 0, dp(3))
        }

    private fun panelButton(title: String, subtitle: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(7), dp(12), dp(7))
            background = roundedBackground(Color.rgb(35, 15, 62), Color.rgb(178, 42, 255), 16)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) }
            val isModrinth = title.contains("MODRINTH", true) || title.contains("IMPORT MODPACK", true)
            if (isModrinth) {
                addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.ic_modrinth); contentDescription = "Modrinth" },
                    LinearLayout.LayoutParams(dp(27), dp(27)).apply { marginEnd = dp(11) })
            } else {
                val glyph = when {
                    title.contains("FABRIC", true) -> "◆"
                    title.contains("FORGE", true) -> "⚒"
                    title.contains("NEOFORGE", true) -> "⬡"
                    title.contains("QUILT", true) -> "▦"
                    title.contains("OPTIFINE", true) -> "◈"
                    title.contains("JAVA", true) || title.contains("RUNTIME", true) -> "☕"
                    title.contains("VERSION", true) || title.contains("VANILLA", true) -> "⬢"
                    title.contains("ACCOUNT", true) || title.contains("PROFILE", true) -> "♟"
                    title.contains("SETTING", true) || title.contains("CONTROL", true) -> "⚙"
                    title.contains("MUSIC", true) || title.contains("AUDIO", true) -> "♫"
                    title.contains("BACK", true) -> "‹"
                    title.contains("PLAY", true) -> "▶"
                    else -> "✦"
                }
                addView(panelText(glyph, 21, Color.rgb(205, 93, 255), true).apply { gravity = Gravity.CENTER },
                    LinearLayout.LayoutParams(dp(27), dp(30)).apply { marginEnd = dp(11) })
            }
            val labels = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                addView(panelText(title, 13, Color.WHITE, true))
                addView(panelText(subtitle, 10, Color.rgb(215, 180, 245), false))
            }
            addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            setOnTouchListener { view, event ->
                if (event.action == android.view.MotionEvent.ACTION_DOWN) view.animate().scaleX(0.98f).scaleY(0.98f).setDuration(90).start()
                if (event.action == android.view.MotionEvent.ACTION_UP || event.action == android.view.MotionEvent.ACTION_CANCEL) view.animate().scaleX(1f).scaleY(1f).setDuration(130).start()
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
        val dialog = Dialog(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(11), dp(14), dp(10))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(8, 4, 20), Color.rgb(28, 8, 53), Color.rgb(9, 5, 22)))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }
        val back = TextView(this).apply {
            text = "‹"; textSize = 29f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundedBackground(Color.rgb(42, 14, 75), Color.rgb(193, 62, 255), 14)
        }
        top.addView(back, LinearLayout.LayoutParams(dp(42), dp(40)))
        top.addView(panelText(title, 17, Color.WHITE, true).apply {
            setPadding(dp(14), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        page.addView(top)
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(content)
        }
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        dialog.setContentView(page)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setOnShowListener {
            dialog.window?.setLayout(-1, -1)
            page.alpha = 0f
            page.translationY = dp(18).toFloat()
            page.animate().alpha(1f).translationY(0f).setDuration(260)
                .setInterpolator(DecelerateInterpolator()).start()
        }
        back.setOnClickListener { dialog.dismiss() }
        dialog.show()
        dialog.window?.setLayout(-1, -1)
    }

    private fun onPlayPressed() {
        val version = preferences.getString("selected_version", null)
        if (version.isNullOrBlank()) {
            showVersionHub()
            showMessage("Choose a Minecraft version or modpack first.")
            return
        }
        val versionFolder = File(filesDir, "versions/$version")
        val clientJar = File(versionFolder, "$version.jar")
        if (!clientJar.exists() || clientJar.length() == 0L) {
            installMinecraftFilesFromPlay(version)
            return
        }
        val runtimeName = preferences.getString("selected_java_runtime", "Automatic") ?: "Automatic"
        AlertDialog.Builder(this)
            .setTitle("Minecraft files are installed")
            .setMessage("Minecraft $version client, libraries and assets are ready. VRX still needs its Android game process, native runtime bridge and renderer connection before the game can open. Selected runtime: $runtimeName.")
            .setPositiveButton("OK", null)
            .setNeutralButton("DOWNLOAD CENTER") { _, _ -> showVersionHub() }
            .show()
    }

    private fun installMinecraftFilesFromPlay(version: String) {
        val progress = ProgressDialog(this).apply {
            setTitle("VRX • Minecraft Installer")
            setMessage("Preparing Minecraft $version…")
            setProgressStyle(ProgressDialog.STYLE_HORIZONTAL)
            max = 100
            progress = 0
            setCancelable(false)
            show()
        }
        Thread {
            try {
                val result = MinecraftInstaller(filesDir).install(version, null) { value, message ->
                    runOnUiThread {
                        if (!isFinishing) {
                            progress.progress = value.coerceIn(0, 100)
                            progress.setMessage(message)
                        }
                    }
                }
                preferences.edit().putString("selected_version", version).apply()
                runOnUiThread {
                    if (!isFinishing) {
                        progress.dismiss()
                        refreshSelectedVersion()
                        AlertDialog.Builder(this)
                            .setTitle("Minecraft installed")
                            .setMessage("Minecraft $version client, ${result.filesDownloaded} libraries/assets files are downloaded and verified. The Android launch engine and renderer bridge are still being integrated, so the game cannot open yet.")
                            .setPositiveButton("OK", null)
                            .setNeutralButton("DOWNLOAD CENTER") { _, _ -> showVersionHub() }
                            .show()
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (!isFinishing) {
                        progress.dismiss()
                        AlertDialog.Builder(this)
                            .setTitle("Installation failed")
                            .setMessage(error.message ?: "Could not install Minecraft $version. Check your connection and retry.")
                            .setPositiveButton("RETRY") { _, _ -> installMinecraftFilesFromPlay(version) }
                            .setNegativeButton("CANCEL", null)
                            .show()
                    }
                }
            }
        }.start()
    }

    private fun showVersionHub() {
        val panel = panelContainer()
        panel.addView(panelTitle("DOWNLOAD CENTER"))
        panel.addView(panelSubtitle("Choose a Minecraft version or mod loader"))
        val current = preferences.getString("selected_version", "No version selected") ?: "No version selected"
        val loader = preferences.getString("selected_loader", "Vanilla") ?: "Vanilla"
        panel.addView(panelCard().apply {
            addView(panelText("CURRENT PROFILE", 11, Color.rgb(204, 91, 255), true))
            addView(panelText("$loader  •  $current", 17, Color.WHITE, true))
        })
        panel.addView(panelSubtitle("MINECRAFT VERSIONS"))
        panel.addView(panelButton("VANILLA", "Official Minecraft releases and snapshots") { openVersionManager("Vanilla") })
        panel.addView(panelSubtitle("MOD LOADERS"))
        listOf("Fabric", "Forge", "NeoForge", "Quilt", "OptiFine").forEach { item ->
            panel.addView(panelButton(item.uppercase(), "Choose a Minecraft version for $item") { openVersionManager(item) })
        }
        panel.addView(panelButton("JAVA RUNTIME MANAGER", "Install Java 8, 17, 21 or 25") { showJavaRuntimePanel() })
        panel.addView(panelSubtitle("MODPACKS"))
        panel.addView(panelButton("MODRINTH MODPACKS", "Browse and install modpacks from Modrinth") { showModrinthPanel() })
        panel.addView(panelButton("IMPORT MODPACK", "Install a Modrinth .mrpack file from your device") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/x-modrinth-modpack", "application/zip", "application/octet-stream"))
            }
            startActivityForResult(intent, REQUEST_MODPACK_FILE)
        })
        panel.addView(panelButton("VERSION ISOLATION", if (preferences.getBoolean("version_isolation", true)) "Enabled • separate profile folders" else "Disabled") {
            val enabled = !preferences.getBoolean("version_isolation", true)
            preferences.edit().putBoolean("version_isolation", enabled).apply()
            showVersionHub()
        })
        showPanel("VRX • DOWNLOAD", panel)
    }

    private fun panelButton(title: String, subtitle: String, action: () -> Unit): LinearLayout =
        panelButton(title, subtitle).apply { setOnClickListener { action() } }

    private fun showModrinthPanel() {
        val panel = panelContainer()
        panel.addView(panelTitle("MODRINTH • MODPACK LIBRARY"))
        panel.addView(panelSubtitle("Browse community modpacks and install their latest release"))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val search = EditText(this).apply {
            hint = "Search modpacks…"; setSingleLine(true); setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
            background = roundedBackground(Color.rgb(28, 15, 49), Color.rgb(177, 48, 255), 14)
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        row.addView(search, LinearLayout.LayoutParams(0, dp(46), 1f))
        val searchButton = TextView(this).apply {
            text = "⌕"; textSize = 25f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = roundedBackground(Color.rgb(92, 19, 145), Color.rgb(199, 72, 255), 14)
        }
        row.addView(searchButton, LinearLayout.LayoutParams(dp(48), dp(46)).apply { marginStart = dp(8) })
        panel.addView(row, panelParams())
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(results, panelParams())
        fun searchPacks() {
            val term = search.text.toString().trim()
            results.removeAllViews(); results.addView(panelSubtitle("SEARCHING MODRINTH…"))
            Thread {
                try {
                    val packs = modrinthManager.search(term)
                    runOnUiThread {
                        results.removeAllViews()
                        if (packs.isEmpty()) results.addView(panelSubtitle("No modpacks found. Try another search."))
                        packs.forEach { pack ->
                            val card = panelButton(pack.title, "${pack.downloads} downloads • ${pack.description.take(100)}")
                            card.setOnClickListener { installModrinthPack(pack) }
                            results.addView(card)
                        }
                    }
                } catch (e: Exception) {
                    runOnUiThread { results.removeAllViews(); results.addView(panelSubtitle("Modrinth error: ${e.message ?: "network error"}")) }
                }
            }.start()
        }
        searchButton.setOnClickListener { searchPacks() }
        panel.addView(panelButton("TRENDING MODPACKS", "Load popular Modrinth packs") { searchPacks() })
        showPanel("VRX • MODRINTH", panel)
        searchPacks()
    }

    private fun installModrinthPack(pack: ModrinthManager.Modpack) {
        val progress = ProgressDialog(this).apply {
            setTitle("Modrinth • ${pack.title}"); setMessage("Preparing download…")
            setProgressStyle(ProgressDialog.STYLE_HORIZONTAL); max = 100; setCancelable(false); show()
        }
        Thread {
            try {
                val result = modrinthManager.installProject(pack) { value, message ->
                    runOnUiThread { if (!isFinishing) { progress.progress = value; progress.setMessage(message) } }
                }
                runOnUiThread {
                    progress.dismiss()
                    preferences.edit().putString("selected_version", result.gameVersion)
                        .putString("selected_loader", result.loaders.firstOrNull() ?: "Vanilla")
                        .putString("selected_modpack", result.title).putString("selected_modpack_path", result.folder.absolutePath).apply()
                    refreshSelectedVersion()
                    AlertDialog.Builder(this).setTitle("Modpack installed")
                        .setMessage("${result.title}\nMinecraft: ${result.gameVersion}\nLoader: ${result.loaders.joinToString().ifBlank { "Not specified" }}\nFiles: ${result.filesInstalled}\n\nPack files are saved in VRX storage. Game runtime and launch integration are still required before Play can run it.")
                        .setPositiveButton("OK", null).show()
                }
            } catch (e: Exception) {
                runOnUiThread { progress.dismiss(); showMessage("Modpack install failed: ${e.message ?: "unknown error"}") }
            }
        }.start()
    }

    private fun installImportedModpack(uri: Uri) {
        val progress = ProgressDialog(this).apply {
            setTitle("VRX Modpack Installer"); setMessage("Reading .mrpack…")
            setProgressStyle(ProgressDialog.STYLE_HORIZONTAL); max = 100; setCancelable(false); show()
        }
        Thread {
            try {
                val archive = File(cacheDir, "vrx-import-${System.currentTimeMillis()}.mrpack")
                contentResolver.openInputStream(uri)?.use { input -> archive.outputStream().use { input.copyTo(it) } }
                    ?: throw IllegalStateException("Could not read selected file.")
                val result = modrinthManager.installArchive(archive, "imported-${System.currentTimeMillis()}") { value, message ->
                    runOnUiThread { if (!isFinishing) { progress.progress = value; progress.setMessage(message) } }
                }
                runOnUiThread {
                    progress.dismiss()
                    preferences.edit().putString("selected_version", result.gameVersion)
                        .putString("selected_loader", result.loaders.firstOrNull() ?: "Vanilla")
                        .putString("selected_modpack", result.title).putString("selected_modpack_path", result.folder.absolutePath).apply()
                    refreshSelectedVersion()
                    showMessage("${result.title} installed. Game launch integration is still pending.")
                }
            } catch (e: Exception) {
                runOnUiThread { progress.dismiss(); showMessage("Import failed: ${e.message ?: "not a valid Modrinth .mrpack"}") }
            }
        }.start()
    }

    private fun showMusicPanel() {
        val panel = panelContainer()
        panel.addView(panelTitle("VRX MUSIC PLAYER"))
        panel.addView(panelSubtitle("Play audio files stored on your device"))
        panel.addView(panelCard().apply { addView(panelText(selectedMusicName, 15, Color.WHITE, true)) })
        panel.addView(panelButton("CHOOSE AUDIO", "Select MP3, M4A or other supported audio").apply {
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "audio/*"
                }
                startActivityForResult(intent, REQUEST_MUSIC_FILE)
            }
        })
        panel.addView(panelButton("PLAY / PAUSE", "Control the selected local track").apply {
            setOnClickListener {
                val player = musicPlayer
                if (player == null) showMessage("Choose an audio file first.")
                else if (player.isPlaying) { player.pause(); showMessage("Music paused.") }
                else { player.start(); showMessage("Music playing.") }
            }
        })
        panel.addView(panelButton("STOP", "Stop current playback").apply {
            setOnClickListener { musicPlayer?.let { it.pause(); it.seekTo(0) } }
        })
        showPanel("VRX • MUSIC", panel)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun openVersionManager(loader: String = "Vanilla") {
        val progress = ProgressDialog(this).apply { setMessage("Loading all Minecraft versions…"); setCancelable(false); show() }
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
                    if (type == "release" || type == "snapshot" || type == "old_beta" || type == "old_alpha") {
                        choices.add(Pair(item.optString("id"), item.optString("url")))
                    }
                }
                runOnUiThread {
                    progress.dismiss()
                    if (choices.isEmpty()) showMessage("No Minecraft versions were found.")
                    else showVersionChoices(choices, latest, loader)
                }
            } catch (_: Exception) {
                runOnUiThread { progress.dismiss(); showMessage("Could not load Minecraft versions. Check your internet connection.") }
            }
        }.start()
    }

    private fun showVersionChoices(versions: List<Pair<String, String>>, latestRelease: String, loader: String) {
        val panel = panelContainer()
        panel.addView(panelTitle("$loader • VERSION SELECTOR"))
        panel.addView(panelSubtitle("Search and select from all official Minecraft version entries"))
        val search = EditText(this).apply {
            hint = "Search version, e.g. 1.20.1"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            background = roundedBackground(Color.rgb(28, 15, 49), Color.rgb(177, 48, 255), 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        panel.addView(search, panelParams())
        val versionSpinner = android.widget.Spinner(this)
        var filtered = versions
        fun refreshList(query: String) {
            filtered = versions.filter { it.first.contains(query.trim(), ignoreCase = true) }
            versionSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
                filtered.map { if (it.first == latestRelease) "${it.first}  •  Latest release" else it.first })
        }
        refreshList("")
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) { refreshList(text?.toString() ?: "") }
            override fun afterTextChanged(editable: android.text.Editable?) {}
        })
        panel.addView(panelCard().apply {
            addView(panelText("SELECT MINECRAFT VERSION", 12, Color.rgb(204, 91, 255), true))
            addView(versionSpinner, LinearLayout.LayoutParams(-1, dp(52)))
        })
        panel.addView(panelButton("SELECT PROFILE", "Save selected version and loader") {
            val chosen = filtered.getOrNull(versionSpinner.selectedItemPosition)
            if (chosen == null) showMessage("No matching version. Change your search.")
            else if (loader == "Vanilla") downloadVersionMetadata(chosen.first, chosen.second)
            else {
                preferences.edit().putString("selected_version", chosen.first).putString("selected_loader", loader).apply()
                refreshSelectedVersion()
                showMessage("$loader profile selection saved for Minecraft ${chosen.first}. Loader installation is not connected yet.")
            }
        })
        panel.addView(panelButton("BACK TO VERSION CENTER", "Choose another version type") { showVersionHub() })
        showPanel("VRX • VERSIONS", panel)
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
        if (resultCode == RESULT_OK && requestCode == REQUEST_MUSIC_FILE) {
            val uri = data?.data ?: return
            try {
                musicPlayer?.release()
                musicPlayer = MediaPlayer().apply {
                    setDataSource(this@MainActivity, uri)
                    prepare()
                    start()
                }
                selectedMusicName = uri.lastPathSegment?.substringAfterLast('/') ?: "Selected audio"
                showMessage("Music started.")
            } catch (_: Exception) { showMessage("This audio file could not be played.") }
            return
        }
        if (resultCode == RESULT_OK && requestCode == REQUEST_MODPACK_FILE) {
            val uri = data?.data ?: return
            installImportedModpack(uri)
            return
        }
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

    override fun onDestroy() {
        musicPlayer?.release()
        musicPlayer = null
        super.onDestroy()
    }
    private fun chooseSetting(title: String, options: Array<String>, onSelected: (String) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(options) { _, which -> onSelected(options[which]) }
            .setNegativeButton("CANCEL", null)
            .show()
    }

}
