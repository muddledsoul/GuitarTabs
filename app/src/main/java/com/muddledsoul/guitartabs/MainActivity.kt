package com.muddledsoul.guitartabs

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.muddledsoul.guitartabs.data.Repository
import com.muddledsoul.guitartabs.ui.App
import com.muddledsoul.guitartabs.ui.GuitarTabsTheme

class MainActivity : ComponentActivity() {
    /** Text shared to the app from a browser or another app, waiting to be saved as a song. */
    private val sharedText = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = Repository(this)
        if (savedInstanceState == null) readShare(intent)
        setContent {
            GuitarTabsTheme {
                App(repository, sharedText.value) { sharedText.value = null }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readShare(intent)
    }

    private fun readShare(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { sharedText.value = it }
        }
    }
}
