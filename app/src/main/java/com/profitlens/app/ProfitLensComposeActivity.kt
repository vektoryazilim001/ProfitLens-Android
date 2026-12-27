package com.profitlens.app

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.profitlens.app.ui.ProfitLensRoot
import com.profitlens.app.ui.theme.ProfitLensTheme

class ProfitLensComposeActivity : ComponentActivity() {
    private lateinit var repository: ProfitLensRepository
    private val authUri = mutableStateOf<android.net.Uri?>(null)
    private val sharedText = mutableStateOf<String?>(null)
    private val darkTheme = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        repository = ProfitLensRepository(applicationContext)
        authUri.value = intent?.data
        sharedText.value = extractSharedText(intent)
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val preferences = getSharedPreferences("profitlens_preferences", MODE_PRIVATE)
        darkTheme.value = preferences.getBoolean("dark_theme", systemDark)

        setContent {
            ProfitLensTheme(darkTheme = darkTheme.value) {
                ProfitLensRoot(
                    repository = repository,
                    authUri = authUri.value,
                    sharedText = sharedText.value,
                    onSharedTextConsumed = { sharedText.value = null },
                    darkTheme = darkTheme.value,
                    onToggleTheme = {
                        val next = !darkTheme.value
                        darkTheme.value = next
                        preferences.edit().putBoolean("dark_theme", next).apply()
                    },
                    onStartGoogleOAuth = { url ->
                        startActivity(android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(url)
                        ))
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        authUri.value = intent.data
        sharedText.value = extractSharedText(intent)
    }

    private fun extractSharedText(intent: android.content.Intent?): String? {
        if (intent?.action != android.content.Intent.ACTION_SEND || intent.type != "text/plain") return null
        return intent.getStringExtra(android.content.Intent.EXTRA_TEXT)?.trim()?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
    }
}
