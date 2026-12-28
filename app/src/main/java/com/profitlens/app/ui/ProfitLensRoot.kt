package com.profitlens.app.ui

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.sharedBounds
import androidx.compose.animation.rememberSharedContentState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import com.profitlens.app.NativeAuthResult
import com.profitlens.app.NativeSession
import com.profitlens.app.NativeSubscription
import com.profitlens.app.ProfitLensRepository
import com.profitlens.app.SavedCalculation
import com.profitlens.app.ui.motion.AmbientLottieLayer
import com.profitlens.app.ui.theme.ProfitLensSpacing
import kotlinx.coroutines.launch
import org.json.JSONObject

enum class AppTab(val label: String) {
    DASHBOARD("Genel bakış"),
    CALCULATOR("Hesaplayıcı"),
    RADAR("Ürün Radarı"),
    PLANS("Pro"),
    ACCOUNT("Hesap")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun ProfitLensRoot(
    repository: ProfitLensRepository,
    authUri: Uri?,
    sharedText: String?,
    onSharedTextConsumed: () -> Unit,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onStartGoogleOAuth: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf<NativeSession?>(null) }
    var subscription by remember { mutableStateOf(NativeSubscription()) }
    var records by remember { mutableStateOf(emptyList<SavedCalculation>()) }
    var radarResult by remember { mutableStateOf<JSONObject?>(null) }
    var incomingShare by remember { mutableStateOf<String?>(null) }
    var calculatorPrefillName by remember { mutableStateOf("") }
    var calculatorPrefillPrice by remember { mutableStateOf<String?>(null) }
    var calculatorPrefillValues by remember { mutableStateOf(emptyMap<String, String>()) }
    var activeTab by remember { mutableStateOf(if (sharedText.isNullOrBlank()) AppTab.DASHBOARD else AppTab.RADAR) }
    LaunchedEffect(sharedText) { if (!sharedText.isNullOrBlank()) { incomingShare = sharedText; activeTab = AppTab.RADAR } }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var authMessage by remember { mutableStateOf("") }
    var authError by remember { mutableStateOf(false) }
    var passwordResetMode by remember { mutableStateOf(false) }

    suspend fun refreshWorkspace() {
        records = runCatching { repository.loadCalculations() }.getOrDefault(emptyList())
        subscription = runCatching { repository.loadSubscription() }.getOrDefault(NativeSubscription())
    }

    LaunchedEffect(Unit) {
        session = repository.restoreSession()
        if (session != null) refreshWorkspace()
        loading = false
    }

    LaunchedEffect(authUri) {
        if (authUri != null && authUri.scheme == "profitlens" && authUri.host == "auth") {
            val result = repository.completeAuthCallback(authUri)
            authMessage = result.message
            authError = result.error
            if (result.session != null) {
                session = result.session
                passwordResetMode = result.requiresPasswordReset
                if (!passwordResetMode) refreshWorkspace()
            }
        }
    }

    if (loading) {
        NativeLoadingScreen()
        return
    }

    if (session == null) {
        NativeAuthScreen(
            busy = busy,
            message = authMessage,
            isError = authError,
            onSubmit = { mode, email, password ->
                scope.launch {
                    busy = true
                    val result = when (mode) {
                        NativeAuthMode.LOGIN -> repository.signIn(email, password)
                        NativeAuthMode.SIGN_UP -> repository.signUp(email, password)
                        NativeAuthMode.RECOVER -> repository.requestPasswordReset(email)
                    }
                    applyAuthResult(result, { session = it }, { authMessage = it }, { authError = it })
                    if (result.session != null) refreshWorkspace()
                    busy = false
                }
            },
            onGoogle = {
                scope.launch {
                    busy = true
                    try {
                        onStartGoogleOAuth(repository.startGoogleOAuth())
                        authMessage = "Google hesabınızın güvenli doğrulaması açılıyor."
                        authError = false
                    } catch (error: Exception) {
                        authMessage = error.message ?: "Google girişi başlatılamadı."
                        authError = true
                    } finally {
                        busy = false
                    }
                }
            }
        )
        return
    }

    if (passwordResetMode) {
        NativePasswordResetScreen(
            busy = busy,
            message = authMessage,
            isError = authError,
            onSave = { password ->
                scope.launch {
                    busy = true
                    val result = repository.updatePassword(password)
                    authMessage = result.message
                    authError = result.error
                    if (!result.error) passwordResetMode = false
                    busy = false
                }
            }
        )
        return
    }

    SharedTransitionLayout { sharedTransitionScope ->
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                actions = {
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            imageVector = if (darkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = if (darkTheme) "Açık temaya geç" else "Koyu temaya geç"
                        )
                    }
                },
                title = {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)))
                                .padding(7.dp)
                        ) {
                            ProfitLensMark()
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Micro)) {
                            Text("ProfitLens", style = MaterialTheme.typography.titleLarge)
                            AnimatedContent(
                                targetState = activeTab,
                                transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
                                label = "ProfitLens shared page title"
                            ) { tab ->
                                with(sharedTransitionScope) {
                                    Text(
                                        tab.label.uppercase(),
                                        modifier = Modifier.sharedBounds(
                                            rememberSharedContentState(key = "profitlens-page-title"),
                                            animatedVisibilityScope = this@AnimatedContent
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        icon = {
                            Icon(
                                imageVector = when (tab) {
                                    AppTab.DASHBOARD -> Icons.Outlined.Dashboard
                                    AppTab.CALCULATOR -> Icons.Outlined.Calculate
                                    AppTab.RADAR -> Icons.Outlined.Search
                                    AppTab.PLANS -> Icons.Outlined.WorkspacePremium
                                    AppTab.ACCOUNT -> Icons.Outlined.Person
                                },
                                contentDescription = tab.label
                            )
                        },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AmbientLottieLayer(Modifier.fillMaxSize())
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
                label = "ProfitLens native screen transition"
            ) { tab ->
                when (tab) {
                    AppTab.DASHBOARD -> NativeDashboardScreen(
                        records = records,
                        subscription = subscription,
                        onNavigate = { activeTab = it }
                    )
                    AppTab.CALCULATOR -> NativeCalculatorScreen(
                        busy = busy,
                        prefillName = calculatorPrefillName,
                        prefillSalePrice = calculatorPrefillPrice,
                        prefillValues = calculatorPrefillValues,
                        onSave = { name, currency, values, reserveMode, vatMode, marketplace ->
                            scope.launch {
                                busy = true
                                try {
                                    val saved = repository.saveCalculation(name, currency, values, reserveMode, vatMode, marketplace)
                                    records = listOf(saved) + records
                                    authMessage = "Hesap buluta kaydedildi."
                                    authError = false
                                } catch (error: Exception) {
                                    authMessage = error.message ?: "Kayıt kaydedilemedi."
                                    authError = true
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    )
                    AppTab.RADAR -> NativeProductRadarScreen(
                        result = radarResult,
                        busy = busy,
                        sharedText = incomingShare,
                        onSharedTextConsumed = { incomingShare = null; onSharedTextConsumed() },
                        onTransferToCalculator = { name, price, settings ->
                            calculatorPrefillName = name
                            calculatorPrefillPrice = price.toString()
                            calculatorPrefillValues = mapOf(
                                "cost" to settings.optString("unit_cost", "0"),
                                "fee" to settings.optString("commission_rate", "15"),
                                "shipping" to settings.optString("other_costs", "0"),
                                "advertising" to "0",
                                "tax" to settings.optString("tax_rate", "0"),
                                "withholding" to settings.optString("withholding_rate", "1"),
                                "vatRate" to settings.optString("vat_rate", "20"),
                                "vatMode" to settings.optString("vat_mode", "excluded"),
                                "other" to "0",
                                "target" to settings.optString("target_margin", "20"),
                                "marketplace" to when (settings.optString("marketplace", "")) { "trendyol" -> "Trendyol"; "hepsiburada" -> "Hepsiburada"; "amazon_tr" -> "Amazon TR"; "n11" -> "n11"; else -> "" }
                            )
                            activeTab = AppTab.CALCULATOR
                        },
                        onSearch = { payload ->
                            scope.launch {
                                busy = true
                                try {
                                    radarResult = repository.runProductRadar(payload)
                                    authMessage = "Ürün araştırması tamamlandı."
                                    authError = false
                                } catch (error: Exception) {
                                    authMessage = error.message ?: "Ürün araştırması başarısız."
                                    authError = true
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    )
                    AppTab.PLANS -> NativeSubscriptionScreen(
                        repository = repository,
                        subscription = subscription,
                        onSubscriptionChanged = { subscription = it }
                    )
                    AppTab.ACCOUNT -> NativeAccountScreen(
                        email = session?.email.orEmpty(),
                        busy = busy,
                        onSignOut = {
                            scope.launch {
                                busy = true
                                repository.signOut()
                                session = null
                                records = emptyList()
                                radarResult = null
                                authMessage = "Oturum kapatıldı."
                                authError = false
                                busy = false
                            }
                        },
                        onDeleteAccount = {
                            scope.launch {
                                busy = true
                                try {
                                    repository.deleteAccount()
                                    session = null
                                    records = emptyList()
                                    radarResult = null
                                    authMessage = "Hesap silme işlemi tamamlandı."
                                    authError = false
                                } catch (error: Exception) {
                                    authMessage = error.message ?: "Hesap silinemedi."
                                    authError = true
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    )
                }
            }
        }
    }
    }
}


@Composable
private fun ProfitLensMark() {
    val primary = MaterialTheme.colorScheme.onPrimary
    val accent = MaterialTheme.colorScheme.secondary
    Canvas(Modifier.size(30.dp)) {
        val side = size.minDimension
        val line = side * .075f
        drawArc(
            color = primary,
            startAngle = -42f,
            sweepAngle = 292f,
            useCenter = false,
            topLeft = Offset(side * .10f, side * .08f),
            size = Size(side * .68f, side * .68f),
            style = Stroke(width = line, cap = StrokeCap.Round)
        )
        drawLine(primary, Offset(side * .64f, side * .64f), Offset(side * .91f, side * .91f), line, cap = StrokeCap.Round)
        val trend = Path().apply {
            moveTo(side * .19f, side * .58f)
            lineTo(side * .34f, side * .42f)
            lineTo(side * .47f, side * .51f)
            lineTo(side * .66f, side * .29f)
        }
        drawPath(trend, primary, style = Stroke(width = line * .68f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(accent, Offset(side * .56f, side * .29f), Offset(side * .67f, side * .28f), line * .68f, cap = StrokeCap.Round)
        drawLine(accent, Offset(side * .67f, side * .28f), Offset(side * .66f, side * .39f), line * .68f, cap = StrokeCap.Round)
        drawCircle(accent, radius = side * .055f, center = Offset(side * .43f, side * .49f))
    }
}

private fun applyAuthResult(
    result: NativeAuthResult,
    setSession: (NativeSession) -> Unit,
    setMessage: (String) -> Unit,
    setError: (Boolean) -> Unit
) {
    setMessage(result.message)
    setError(result.error)
    result.session?.let(setSession)
}

@Composable
private fun NativeLoadingScreen() {
    Box(
        Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        AmbientLottieLayer(Modifier.fillMaxSize())
        Text("ProfitLens hazırlanıyor…", color = MaterialTheme.colorScheme.onBackground)
    }
}
