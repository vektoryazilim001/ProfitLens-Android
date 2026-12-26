package com.profitlens.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.profitlens.app.ui.ProfitLensRoot
import com.profitlens.app.ui.theme.ProfitLensTheme
import kotlinx.coroutines.launch

class ProfitLensComposeActivity : ComponentActivity() {
    private lateinit var repository: ProfitLensRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        repository = ProfitLensRepository(applicationContext)
        setContent {
            ProfitLensTheme {
                ProfitLensRoot(
                    repository = repository,
                    initialIntent = intent,
                    onStartGoogleOAuth = { url -> startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                )
            }
        }
        handleAuthIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAuthIntent(intent)
    }

    private fun handleAuthIntent(intent: Intent?) {
        if (intent?.data == null || !::repository.isInitialized) return
        lifecycleScope.launch {
            repository.completeAuthCallback(intent.data!!)
        }
    }
}
