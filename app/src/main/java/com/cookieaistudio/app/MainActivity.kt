package com.cookieaistudio.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cookieaistudio.app.ui.AppViewModel
import com.cookieaistudio.app.ui.CookieAIApp
import com.cookieaistudio.app.ui.CookieAITheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CookieAITheme {
                val vm: AppViewModel = viewModel()
                CookieAIApp(viewModel = vm)
            }
        }
    }
}
