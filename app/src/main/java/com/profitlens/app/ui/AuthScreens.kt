package com.profitlens.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.profitlens.app.ui.motion.AmbientLottieLayer
import com.profitlens.app.ui.theme.ProfitLensSpacing

enum class NativeAuthMode {
    LOGIN,
    SIGN_UP,
    RECOVER
}

@Composable
fun NativeAuthScreen(
    busy: Boolean,
    message: String,
    isError: Boolean,
    onSubmit: (NativeAuthMode, String, String) -> Unit,
    onGoogle: () -> Unit
) {
    var mode by rememberSaveable { mutableStateOf(NativeAuthMode.LOGIN) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmation by rememberSaveable { mutableStateOf("") }
    var localError by rememberSaveable { mutableStateOf("") }

    Box(Modifier.fillMaxSize()) {
        AmbientLottieLayer(Modifier.fillMaxSize())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ProfitLensSpacing.Page, vertical = 36.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.padding(bottom = ProfitLensSpacing.Medium)
            ) {
                Text(
                    "P",
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Text("ProfitLens", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.ExtraBold)
            Text(
                "SATIŞ ANALİZÖRÜ",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(ProfitLensSpacing.Section))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier.padding(ProfitLensSpacing.Card),
                    verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Medium)
                ) {
                    Text(
                        when (mode) {
                            NativeAuthMode.LOGIN -> "Tekrar hoş geldiniz"
                            NativeAuthMode.SIGN_UP -> "ProfitLens’e katılın"
                            NativeAuthMode.RECOVER -> "Şifrenizi yenileyin"
                        },
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        when (mode) {
                            NativeAuthMode.LOGIN -> "Kârlılık panelinize güvenle devam edin."
                            NativeAuthMode.SIGN_UP -> "Hesabınızı oluşturun ve analizlerinizi eşitleyin."
                            NativeAuthMode.RECOVER -> "Hesabınıza bağlı e-posta adresinizi girin."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it; localError = "" },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("E-posta") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                    if (mode != NativeAuthMode.RECOVER) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it; localError = "" },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Şifre") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                        )
                    }
                    if (mode == NativeAuthMode.SIGN_UP) {
                        OutlinedTextField(
                            value = confirmation,
                            onValueChange = { confirmation = it; localError = "" },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Şifre tekrar") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                        )
                    }
                    val shownMessage = localError.ifBlank { message }
                    if (shownMessage.isNotBlank()) {
                        Text(
                            shownMessage,
                            color = if (localError.isNotBlank() || isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Button(
                        onClick = {
                            when {
                                email.isBlank() -> localError = "E-posta adresinizi girin."
                                mode != NativeAuthMode.RECOVER && password.length < 8 -> localError = "Şifre en az 8 karakter olmalıdır."
                                mode == NativeAuthMode.SIGN_UP && password != confirmation -> localError = "Şifreler eşleşmiyor."
                                else -> {
                                    localError = ""
                                    onSubmit(mode, email.trim(), password)
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(ProfitLensSpacing.ButtonHeight)
                    ) {
                        if (busy) CircularProgressIndicator(strokeWidth = 2.dp)
                        else Text(
                            when (mode) {
                                NativeAuthMode.LOGIN -> "Giriş yap"
                                NativeAuthMode.SIGN_UP -> "Hesap oluştur"
                                NativeAuthMode.RECOVER -> "Sıfırlama bağlantısı gönder"
                            }
                        )
                    }
                    if (mode == NativeAuthMode.LOGIN) {
                        OutlinedButton(
                            onClick = onGoogle,
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().height(ProfitLensSpacing.ButtonHeight)
                        ) {
                            Text("Google ile devam et")
                        }
                    }
                    TextButton(
                        onClick = {
                            mode = when (mode) {
                                NativeAuthMode.LOGIN -> NativeAuthMode.SIGN_UP
                                NativeAuthMode.SIGN_UP -> NativeAuthMode.LOGIN
                                NativeAuthMode.RECOVER -> NativeAuthMode.LOGIN
                            }
                            localError = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            when (mode) {
                                NativeAuthMode.LOGIN -> "Hesabın yok mu? Kayıt ol"
                                NativeAuthMode.SIGN_UP -> "Zaten hesabın var mı? Giriş yap"
                                NativeAuthMode.RECOVER -> "Giriş ekranına dön"
                            }
                        )
                    }
                    if (mode == NativeAuthMode.LOGIN) {
                        TextButton(onClick = { mode = NativeAuthMode.RECOVER; localError = "" }, modifier = Modifier.fillMaxWidth()) {
                            Text("Şifremi unuttum")
                        }
                    }
                }
            }
            Spacer(Modifier.height(ProfitLensSpacing.Medium))
            Text(
                "Güvenli oturum · Kişisel verileriniz hesabınıza özeldir",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
fun NativePasswordResetScreen(
    busy: Boolean,
    message: String,
    isError: Boolean,
    onSave: (String) -> Unit
) {
    var password by rememberSaveable { mutableStateOf("") }
    var confirmation by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    Box(Modifier.fillMaxSize()) {
        AmbientLottieLayer(Modifier.fillMaxSize())
        Column(
            modifier = Modifier.align(Alignment.Center).padding(ProfitLensSpacing.Page),
            verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Medium)
        ) {
            Text("Yeni şifrenizi belirleyin", style = MaterialTheme.typography.headlineLarge)
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; error = "" },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Yeni şifre") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )
            OutlinedTextField(
                value = confirmation,
                onValueChange = { confirmation = it; error = "" },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Yeni şifre tekrar") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )
            if (error.isNotBlank() || message.isNotBlank()) {
                Text(
                    error.ifBlank { message },
                    color = if (error.isNotBlank() || isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                )
            }
            Button(
                onClick = {
                    when {
                        password.length < 8 -> error = "Şifre en az 8 karakter olmalıdır."
                        password != confirmation -> error = "Şifreler eşleşmiyor."
                        else -> onSave(password)
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(ProfitLensSpacing.ButtonHeight)
            ) {
                if (busy) CircularProgressIndicator(strokeWidth = 2.dp) else Text("Şifreyi güncelle")
            }
        }
    }
}
