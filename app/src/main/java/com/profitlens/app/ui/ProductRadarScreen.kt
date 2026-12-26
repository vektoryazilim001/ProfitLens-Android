package com.profitlens.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.profitlens.app.ui.theme.ProfitLensSpacing
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

@Composable
fun NativeProductRadarScreen(result: JSONObject?, busy: Boolean, onSearch: (JSONObject) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Elektronik") }
    var marketplace by rememberSaveable { mutableStateOf("all") }
    var budget by rememberSaveable { mutableStateOf("") }
    var unitCost by rememberSaveable { mutableStateOf("") }
    var salePrice by rememberSaveable { mutableStateOf("") }
    var otherCosts by rememberSaveable { mutableStateOf("") }
    var targetMargin by rememberSaveable { mutableStateOf("20") }
    var localError by remember { mutableStateOf("") }
    val uriHandler = LocalUriHandler.current
    val sources = result?.optJSONArray("sources") ?: JSONArray()
    val listings = buildList {
        for (index in 0 until sources.length()) {
            val source = sources.optJSONObject(index) ?: continue
            if (source.optString("url").startsWith("https://")) add(source)
        }
    }
    val prices = listings.mapNotNull { source ->
        val price = source.optDouble("price", 0.0)
        if (source.optString("currency", "TRY").uppercase() == "TRY" && price > 0.0) price else null
    }.sorted()
    val median = when {
        prices.isEmpty() -> null
        prices.size % 2 == 1 -> prices[prices.size / 2]
        else -> (prices[prices.size / 2 - 1] + prices[prices.size / 2]) / 2.0
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(ProfitLensSpacing.Page),
        verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Medium)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Tiny)) {
                Text("Ürün fırsatlarını araştırın", style = MaterialTheme.typography.headlineLarge)
                Text("Yalnızca ürün kimliğiyle eşleşen ve doğrulanabilir sayfa verileri sonuçlara eklenir.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(ProfitLensSpacing.Card),
                    verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)
                ) {
                    OutlinedTextField(query, { query = it; localError = "" }, modifier = Modifier.fillMaxWidth(), label = { Text("Ürün veya anahtar kelime") }, singleLine = true)
                    OutlinedTextField(category, { category = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Kategori") }, singleLine = true)
                    Text("Pazaryeri", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Tiny)) {
                        listOf("all" to "Tümü", "trendyol" to "Trendyol", "hepsiburada" to "Hepsiburada", "amazon_tr" to "Amazon").forEach { (key, label) ->
                            FilterChip(selected = marketplace == key, onClick = { marketplace = key }, label = { Text(label) })
                        }
                    }
                    RadarInput("Bütçe ₺", budget, { budget = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)) {
                        RadarInput("Alış maliyeti ₺", unitCost, { unitCost = it }, Modifier.weight(1f))
                        RadarInput("Satış fiyatı ₺", salePrice, { salePrice = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)) {
                        RadarInput("Diğer gider ₺", otherCosts, { otherCosts = it }, Modifier.weight(1f))
                        RadarInput("Hedef marj %", targetMargin, { targetMargin = it }, Modifier.weight(1f))
                    }
                    if (localError.isNotBlank()) Text(localError, color = MaterialTheme.colorScheme.error)
                    Button(
                        onClick = {
                            if (query.isBlank()) {
                                localError = "Araştırılacak ürün adını girin."
                            } else {
                                localError = ""
                                onSearch(JSONObject().apply {
                                    put("query", query.trim())
                                    put("category", category.trim())
                                    put("marketplace", marketplace)
                                    put("currency", "TRY")
                                    optionalNumber("budget", budget)
                                    optionalNumber("unit_cost", unitCost)
                                    optionalNumber("sale_price", salePrice)
                                    optionalNumber("other_costs", otherCosts)
                                    optionalNumber("target_margin", targetMargin)
                                })
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(ProfitLensSpacing.ButtonHeight)
                    ) { Text(if (busy) "Araştırılıyor…" else "Pazarı tara") }
                }
            }
        }
        if (result != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(ProfitLensSpacing.Card),
                        verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)
                    ) {
                        Text("Araştırma özeti", style = MaterialTheme.typography.titleLarge)
                        Text(result.optString("report", "Araştırma raporu bulunamadı."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${listings.size} doğrulanabilir ürün bağlantısı", style = MaterialTheme.typography.labelLarge)
                        if (median != null) {
                            RadarStat("En düşük TRY fiyat", money(prices.first()))
                            RadarStat("Medyan TRY fiyat", money(median))
                            RadarStat("En yüksek TRY fiyat", money(prices.last()))
                        } else {
                            Text("Karşılaştırılabilir TRY fiyatı bulunamadı; fiyat aralığı üretilmedi.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (listings.isEmpty()) {
                item { Text("Bu arama için ürün kimliğiyle eşleşen, doğrulanabilir ürün sayfası bulunamadı.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(listings, key = { it.optString("url") }) { source ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(ProfitLensSpacing.Medium),
                            verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)
                        ) {
                            Text(source.optString("marketplace", "Pazaryeri"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                            Text(source.optString("title", "Ürün sayfası"), style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (source.optDouble("price", 0.0) > 0.0) money(source.optDouble("price")) else "Fiyat okunamadı",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            val details = buildList {
                                source.optString("availability").takeIf { it.isNotBlank() }?.let(::add)
                                source.optDouble("rating", 0.0).takeIf { it > 0.0 }?.let { add("Puan $it") }
                                source.optInt("review_count", 0).takeIf { it > 0 }?.let { add("$it yorum/değerlendirme") }
                            }
                            Text(details.ifEmpty { listOf("Sayfa verisi sınırlı") }.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            Button(onClick = { uriHandler.openUri(source.optString("url")) }) { Text("Ürün sayfasını aç") }
                        }
                    }
                }
            }
        } else {
            item {
                Text("Satış adedi, satıcı sayısı veya talep verisi kaynak tarafından sağlanmadıkça gösterilmez.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun RadarInput(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value, onValueChange, modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = true
    )
}

@Composable
private fun RadarStat(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge)
    }
}

private fun JSONObject.optionalNumber(key: String, value: String) {
    value.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0.0 }?.let { put(key, it) }
}

private fun money(value: Double): String = NumberFormat.getCurrencyInstance(Locale("tr", "TR")).format(value)
