package com.profitlens.app.ui

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.profitlens.app.NativeSubscription
import com.profitlens.app.ProfitLensRepository
import com.profitlens.app.billing.GooglePlayBillingManager
import com.profitlens.app.ui.theme.ProfitLensSpacing

@Composable
fun NativeSubscriptionScreen(
    repository: ProfitLensRepository,
    subscription: NativeSubscription,
    onSubscriptionChanged: (NativeSubscription) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var manager by remember { mutableStateOf<GooglePlayBillingManager?>(null) }

    if (activity != null) {
        val currentManager = remember(activity, repository) {
            GooglePlayBillingManager(context, activity, repository, onSubscriptionChanged)
        }
        manager = currentManager
        DisposableEffect(currentManager) {
            currentManager.connect()
            onDispose { currentManager.close() }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(ProfitLensSpacing.Page),
        verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Medium)
    ) {
        Text("ProfitLens Pro", style = MaterialTheme.typography.headlineLarge)
        Text(
            "Tek hesapla web ve Android'de aynı Pro yetkileri.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(ProfitLensSpacing.Card),
                verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)
            ) {
                Text("Mevcut plan", style = MaterialTheme.typography.labelLarge)
                Text(
                    when (subscription.status) {
                        "pro" -> "Pro etkin"
                        "expired" -> "Pro süresi doldu"
                        else -> "Free"
                    },
                    style = MaterialTheme.typography.displayMedium,
                    color = if (subscription.status == "pro") MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                )
                Text(
                    when (subscription.sourcePlatform) {
                        "google_play" -> "Google Play üzerinden etkinleştirildi."
                        "web" -> "Web üzerinden etkinleştirildi."
                        else -> "Temel analiz özellikleri kullanılabilir."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                subscription.currentPeriodEnd?.takeIf { it.isNotBlank() }?.let {
                    Text("Dönem bitişi: $it", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(ProfitLensSpacing.Card),
                verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)
            ) {
                Text("Pro özellikleri", style = MaterialTheme.typography.titleLarge)
                Text("• Gelişmiş ürün ve rakip analizi")
                Text("• Detaylı raporlar ve karşılaştırmalar")
                Text("• Web ve Android'de ortak Pro erişimi")
                Text("• Bulut kayıtları ve gelişmiş analiz araçları")
            }
        }
        Text(manager?.displayPrice ?: "Google Play fiyatı yükleniyor…", style = MaterialTheme.typography.headlineMedium)
        Button(
            onClick = { manager?.launchPurchase() },
            enabled = manager?.productAvailable == true && manager?.busy != true,
            modifier = Modifier.fillMaxWidth().height(ProfitLensSpacing.ButtonHeight)
        ) {
            Text(if (manager?.busy == true) "Doğrulanıyor…" else "Google Play ile Pro'ya geç")
        }
        OutlinedButton(
            onClick = { manager?.restorePurchases() },
            enabled = manager?.busy != true,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Satın alımları geri yükle") }
        Text(
            manager?.statusMessage ?: "Google Play Billing bağlantısı hazırlanıyor.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            "Satın alma, Google Play ve Supabase sunucusunda doğrulanmadan Pro yetkisi verilmez.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun NativeAccountScreen(
    email: String,
    busy: Boolean,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(ProfitLensSpacing.Page),
        verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Medium)
    ) {
        Text("Hesap ve güvenlik", style = MaterialTheme.typography.headlineLarge)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(ProfitLensSpacing.Card),
                verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)
            ) {
                Text("Oturum açılmış hesap", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(email.ifBlank { "ProfitLens hesabı" }, style = MaterialTheme.typography.titleLarge)
                OutlinedButton(onClick = onSignOut, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Oturumu kapat")
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(ProfitLensSpacing.Card),
                verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)
            ) {
                Text("Veri ve gizlilik", style = MaterialTheme.typography.titleLarge)
                Text("Hesap silme isteği sunucuya iletilir ve hesabınıza bağlı bulut kayıtları kalıcı olarak silinir.")
                TextButton(onClick = { uriHandler.openUri("https://profitlens-web-public.vercel.app/privacy.html") }) {
                    Text("Gizlilik politikasını aç")
                }
            }
        }
        OutlinedButton(
            onClick = { confirmDelete = true },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Hesabımı kalıcı olarak sil", color = MaterialTheme.colorScheme.error)
        }
        Text(
            "Google Play aboneliğiniz varsa hesabı silmeden önce Google Play üzerinden ayrıca iptal edin. Hesap silme işlemi mağaza aboneliğini otomatik iptal etmez.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hesap kalıcı olarak silinsin mi?") },
            text = { Text("Hesabınız, kayıtlı ürün hesaplarınız ve bulut verileriniz silinecek. Bu işlem geri alınamaz. Google Play aboneliğinizi ayrıca iptal etmeniz gerekir.") },
            confirmButton = {
                Button(
                    onClick = { confirmDelete = false; onDeleteAccount() },
                    enabled = !busy
                ) { Text("Kalıcı olarak sil") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") }
            }
        )
    }
}
