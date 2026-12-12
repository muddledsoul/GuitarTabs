package com.muddledsoul.guitartabs

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.muddledsoul.guitartabs.data.Repository
import com.muddledsoul.guitartabs.ui.App
import com.muddledsoul.guitartabs.ui.GuitarTabsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = Repository(this)
        setContent {
            GuitarTabsTheme {
                App(repository)
            }
        }
    }
}
