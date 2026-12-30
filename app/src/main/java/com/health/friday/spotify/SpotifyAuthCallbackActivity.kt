package com.health.friday.spotify

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.health.friday.FridayApplication
import com.health.friday.MainActivity
import kotlinx.coroutines.launch

class SpotifyAuthCallbackActivity : ComponentActivity() {

    private var handled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleCallback(intent?.data)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleCallback(intent.data)
    }

    private fun handleCallback(callback: Uri?) {
        if (handled) return
        handled = true
        if (callback == null) {
            returnToApp()
            return
        }

        val auth = (application as FridayApplication).container.spotifyAuth
        lifecycleScope.launch {
            val result = auth.completeLogin(callback)
            Toast.makeText(applicationContext, result.message, Toast.LENGTH_LONG).show()
            returnToApp()
        }
    }

    private fun returnToApp() {
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        )
        finish()
    }
}
