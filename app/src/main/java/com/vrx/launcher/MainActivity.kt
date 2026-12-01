package com.vrx.launcher

import android.app.Activity
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import com.vrx.launcher.databinding.ActivityMainBinding

class MainActivity : Activity() {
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

        binding.newsButton.setOnClickListener { showMessage("VRX News") }
        binding.discordButton.setOnClickListener { showMessage("VRX Discord") }
        binding.customControls.setOnClickListener { showMessage("Custom Controls") }
        binding.installJar.setOnClickListener { showMessage("Install JAR") }
        binding.shareLogs.setOnClickListener { showMessage("Share Logs") }
        binding.openDirectory.setOnClickListener { showMessage("Open Game Directory") }
        binding.staffButton.setOnClickListener { showMessage("VRX Staff") }
        binding.editProfile.setOnClickListener { showMessage("Edit Profile") }
        binding.playButton.setOnClickListener {
            showMessage("Minecraft launch engine will be integrated in a later milestone.")
        }
    }

    private fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
