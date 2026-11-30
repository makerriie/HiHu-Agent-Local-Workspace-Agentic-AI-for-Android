package com.local.hihuagent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.local.hihuagent.security.AppIntegrity
import com.local.hihuagent.ui.screen.ChatScreen
import com.local.hihuagent.ui.screen.TamperedScreen
import com.local.hihuagent.ui.theme.HiHuAgentTheme
import com.local.hihuagent.viewmodel.ChatViewModel
import kotlinx.coroutines.delay

/**
 * Single-Activity + MVVM: seluruh UI dibangun dengan Jetpack Compose,
 * tanpa framework cross-platform.
 *
 * Sebelum UI dirender, tanda tangan APK diverifikasi (signature pinning).
 * APK yang diubah atau ditandatangani ulang akan diblokir.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val signatureOk = BuildConfig.DEBUG || AppIntegrity.isSignatureValid(this)

        setContent {
            if (!signatureOk) {
                TamperedScreen()
                LaunchedEffect(Unit) {
                    delay(4000L)
                    finish()
                }
                return@setContent
            }

            val chatViewModel: ChatViewModel = viewModel(
                factory = ChatViewModel.factory(applicationContext)
            )
            val state by chatViewModel.uiState.collectAsStateWithLifecycle()

            HiHuAgentTheme(darkTheme = state.isDarkTheme) {
                ChatScreen(state = state, viewModel = chatViewModel)
            }
        }
    }
}