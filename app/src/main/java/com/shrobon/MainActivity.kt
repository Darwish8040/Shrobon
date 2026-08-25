package com.shrobon

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.shrobon.ui.ShrobonApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ShrobonApp()
        }
    }

    override fun onStart() {
        super.onStart()
        ShrobonAppVisibility.update(true)
    }

    override fun onStop() {
        ShrobonAppVisibility.update(false)
        super.onStop()
    }
}
