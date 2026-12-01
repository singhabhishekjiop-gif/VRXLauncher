package com.vrx.launcher

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import com.vrx.launcher.databinding.ActivityMainBinding

class MainActivity : Activity() {
    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.playButton.setOnClickListener {
            Toast.makeText(this, "VRX Launcher: game engine integration is the next milestone.", Toast.LENGTH_LONG).show()
        }
        binding.openDirectory.setOnClickListener {
            Toast.makeText(this, "Game directory access will be added with storage setup.", Toast.LENGTH_SHORT).show()
        }
        binding.staffButton.setOnClickListener {
            Toast.makeText(this, "VRX Launcher Staff", Toast.LENGTH_SHORT).show()
        }
        binding.settingsButton.setOnClickListener {
            Toast.makeText(this, "Settings screen is coming in the next milestone.", Toast.LENGTH_SHORT).show()
        }
    }
}
