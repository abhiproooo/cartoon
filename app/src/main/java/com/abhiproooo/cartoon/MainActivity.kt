package com.abhiproooo.cartoon

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.abhiproooo.cartoon.engine.CartoonState
import com.abhiproooo.cartoon.ui.CartoonApp
import com.abhiproooo.cartoon.ui.CartoonTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state = CartoonState()
        setContent {
            CartoonTheme {
                Surface(Modifier.fillMaxSize()) {
                    CartoonApp(state)
                }
            }
        }
    }
}
