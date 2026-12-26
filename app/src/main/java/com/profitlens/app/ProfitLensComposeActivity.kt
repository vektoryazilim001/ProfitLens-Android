package com.profitlens.app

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        repository = ProfitLensRepository(applicationContext)
        authUri.value = intent?.data
        setContent {
            ProfitLensTheme {
                ProfitLensRoot(
                    repository = repository,
                    authUri = authUri.value,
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
    }
}
