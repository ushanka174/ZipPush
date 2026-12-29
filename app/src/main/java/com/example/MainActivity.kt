package com.example

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import com.example.ui.GitCliViewModel
import com.example.ui.RepoEditorViewModel
import com.example.ui.ZipPushApp
import com.example.ui.ZipPushViewModel
import com.example.ui.theme.ZipPushTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ZipPushViewModel by viewModels()
    private val repoEditorViewModel: RepoEditorViewModel by viewModels()
    private val gitCliViewModel: GitCliViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        // Only handle incoming ACTION_SEND once on cold launch (not on configuration change)
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            ZipPushTheme {
                ZipPushApp(
                    viewModel = viewModel,
                    repoEditorViewModel = repoEditorViewModel,
                    gitCliViewModel = gitCliViewModel,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val streamUri: Uri? = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        if (streamUri != null) {
            viewModel.onZipSelected(streamUri, isShared = true)
        }
    }
}
