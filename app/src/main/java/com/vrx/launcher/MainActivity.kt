package com.vrx.launcher

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import com.vrx.launcher.databinding.ActivityMainBinding
import java.io.File

class MainActivity : Activity() {
    companion object {
        private const val REQUEST_IMPORT_JAR = 1001
        private const val REQUEST_GAME_DIRECTORY = 1002
    }

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.versionSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf("No version installed")
        )

        binding.newsButton.setOnClickListener { showMessage("VRX News page is not configured yet.") }
        binding.discordButton.setOnClickListener { openLink("https://discord.gg/zFnTvZEu8e") }
        binding.customControls.setOnClickListener { showMessage("Custom Controls will be added in a later milestone.") }
        binding.installJar.setOnClickListener {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            startActivityForResult(intent, REQUEST_IMPORT_JAR)
        }
        binding.shareLogs.setOnClickListener { shareDiagnostics() }
        binding.openDirectory.setOnClickListener {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQUEST_GAME_DIRECTORY)
        }
        binding.staffButton.setOnClickListener { showMessage("Staff information is not configured yet.") }
        binding.editProfile.setOnClickListener { showMessage("Profiles will be added with version management.") }
        binding.playButton.setOnClickListener {
            showMessage("Minecraft runtime is not integrated yet. PLAY is not available in this starter build.")
        }
    }

    @Deprecated("Uses the Android document picker result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return

        when (requestCode) {
            REQUEST_IMPORT_JAR -> importJar(uri)
            REQUEST_GAME_DIRECTORY -> {
                try {
                    val flags = data.flags and (
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        )
                    contentResolver.takePersistableUriPermission(uri, flags)
                    getSharedPreferences("vrx_settings", MODE_PRIVATE)
                        .edit().putString("game_directory_uri", uri.toString()).apply()
                    showMessage("Game directory selected")
                } catch (_: Exception) {
                    showMessage("Could not save directory permission")
                }
            }
        }
    }

    private fun importJar(uri: Uri) {
        Thread {
            try {
                val folder = File(filesDir, "imported-jars").apply { mkdirs() }
                val destination = File(folder, "selected.jar")
                contentResolver.openInputStream(uri)?.use { input ->
                    destination.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Unable to read selected file")
                runOnUiThread { showMessage("JAR saved: " + destination.name) }
            } catch (_: Exception) {
                runOnUiThread { showMessage("JAR import failed") }
            }
        }.start()
    }

    private fun shareDiagnostics() {
        val message = "VRX Launcher diagnostic\nApp version: 0.1.0\nMinecraft runtime: not integrated yet"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "VRX Launcher diagnostics")
            putExtra(Intent.EXTRA_TEXT, message)
        }
        startActivity(Intent.createChooser(sendIntent, "Share diagnostics"))
    }

    private fun openLink(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            showMessage("Could not open link")
        }
    }

    private fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
