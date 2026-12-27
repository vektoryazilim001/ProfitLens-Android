package com.profitlens.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.profitlens.app.ui.theme.ProfitLensSpacing
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

@Composable
fun NativeProductRadarScreen(
    result: JSONObject?,
    busy: Boolean,
    sharedText: String? = null,
    onSharedTextConsumed: () -> Unit = {},
    onSearch: (JSONObject) -> Unit,
    onTransferToCalculator: (String, Double, JSONObject) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var marketplace by rememberSaveable { mutableStateOf("general") }
    var unitCost by rememberSaveable { mutableStateOf("") }
    var otherCosts by rememberSaveable { mutableStateOf("45") }
    var commission by rememberSaveable { mutableStateOf("15") }
    var vat by rememberSaveable { mutableStateOf("20") }
    var vatModeKey by rememberSaveable { mutableStateOf("excluded") }
    var tax by rememberSaveable { mutableStateOf("0") }
    var withholding by rememberSaveable { mutableStateOf("1") }
    var margin by rememberSaveable { mutableStateOf("20") }
    var localError by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val listings = result?.optJSONArray("listings") ?: result?.optJSONArray("sources") ?: JSONArray()
    val sortedListings = buildList {
        for (index in 0 until listings.length()) {
            val item = listings.optJSONObject(index) ?: continue
            val url = item.optString("url")
            if (runCatching { url.startsWith("https://") && java.net.URI(url).host != null }.getOrDefault(false)) add(item)
        }
    }.sortedBy { it.optDouble("price", Double.MAX_VALUE).takeIf { price -> price > 0 } ?: Double.MAX_VALUE }
    val queryIntent = result?.optString("queryIntent", "").orEmpty()
    val summary = result?.optJSONObject("marketSummary") ?: JSONObject()
    val decision = result?.optJSONObject("profitDecision") ?: JSONObject()
    val signals = result?.optJSONObject("marketSignals") ?: JSONObject()
    val segments = result?.optJSONArray("segments") ?: JSONArray()
    val median = summary.optDouble("medianPrice", Double.NaN).takeIf { it.isFinite() && it > 0 }
    val verdict = decision.optString("verdict")
    val verdictLabel = when (verdict) {
        "profitable" -> "KÂRLI FIRSAT"
        "low_margin" -> "DÜŞÜK MARJ"
        "loss_risk" -> "ZARAR RİSKİ"
        else -> "VERİ YETERSİZ"
    }
    val verdictColor = when (verdict) {
        "profitable" -> MaterialTheme.colorScheme.tertiary
        "low_margin" -> MaterialTheme.colorScheme.secondary
        "loss_risk" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.outline
    }

    fun makePayload(text: String): JSONObject {
        val isUrl = text.startsWith("http://", true) || text.startsWith("https://", true)
        return JSONObject().apply {
            put("mode", if (isUrl) "url" else "search")
            if (isUrl) put("url", text) else put("query", text)
            put("category", category)
            put("marketplace", marketplace)
            put("matchMode", "broad")
            put("unit_cost", unitCost.toDoubleOrNull() ?: 0.0)
            put("other_costs", otherCosts.toDoubleOrNull() ?: 0.0)
            put("commission_rate", commission.toDoubleOrNull() ?: 0.0)
            put("vat_rate", vat.toDoubleOrNull() ?: 0.0)
            put("vat_mode", vatModeKey)
            put("tax_rate", tax.toDoubleOrNull() ?: 0.0)
            put("withholding_rate", withholding.toDoubleOrNull() ?: 1.0)
            put("target_margin", margin.toDoubleOrNull() ?: 20.0)
            put("currency", "TRY")
        }
    }

    fun search(raw: String) {
        val text = raw.trim()
        if (text.isBlank()) { localError = "Ürün adı veya ürün bağlantısı girin."; return }
        val isUrl = text.startsWith("http://", true) || text.startsWith("https://", true)
        if (isUrl && !runCatching { java.net.URI(text).scheme == "https" && java.net.URI(text).host != null }.getOrDefault(false)) {
            localError = "Geçerli bir HTTPS bağlantısı girin."; return
        }
        localError = ""
        onSearch(makePayload(text))
    }

    LaunchedEffect(sharedText) {
        val incoming = sharedText?.trim().orEmpty()
        if (incoming.startsWith("https://", true) || incoming.startsWith("http://", true)) {
            query = incoming
            search(incoming)
            onSharedTextConsumed()
        }
    }

    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(ProfitLensSpacing.Page),
        verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Medium)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Tiny)) {
                Text("Ürün fırsatlarını keşfedin", style = MaterialTheme.typography.headlineLarge)
                if (queryIntent.isNotBlank()) Text("Arama türü: " + when (queryIntent) { "category" -> "Genel kategori"; "branded_product" -> "Markalı / modelli ürün"; "url" -> "Ürün bağlantısı"; else -> queryIntent }, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                Text("Tek arama kutusundan kategori, model veya ürün bağlantısı araştırın. Fiyat, talep sinyali ve kesintiler aynı sözleşmeden gelir.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(ProfitLensSpacing.Card), verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)) {
                    OutlinedTextField(
                        query, { query = it; localError = "" }, Modifier.fillMaxWidth(),
                        label = { Text("Ürün / kategori veya ürün bağlantısı") },
                        placeholder = { Text("RAM, Corsair 16GB RAM veya ürün URL'si") },
                        trailingIcon = {
                            IconButton(onClick = {
                                val text = clipboard.getText()?.text.orEmpty()
                                if (text.isNotBlank()) { query = text.trim(); localError = "" }
                            }) { Icon(Icons.Outlined.ContentPaste, contentDescription = "Panodan yapıştır") }
                        }, minLines = 1, maxLines = 3
                    )
                    Text("Pazaryeri", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("general" to "Tümü", "trendyol" to "Trendyol", "hepsiburada" to "Hepsiburada", "amazon_tr" to "Amazon", "n11" to "n11").forEach { (key, label) ->
                            FilterChip(selected = marketplace == key, onClick = { marketplace = key }, label = { Text(label) })
                        }
                    }
                    Text("Hızlı komisyon", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Trendyol" to "18", "Hepsiburada" to "15", "Amazon TR" to "12", "n11" to "15").forEach { (label, rate) ->
                            FilterChip(selected = commission == rate, onClick = { commission = rate }, label = { Text("$label %$rate") })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RadarInput("Alış maliyeti (KDV hariç) ₺", unitCost, { unitCost = it }, Modifier.weight(1f))
                        RadarInput("Kargo / ek gider ₺", otherCosts, { otherCosts = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RadarInput("Komisyon %", commission, { commission = it }, Modifier.weight(1f))
                        RadarInput("KDV %", vat, { vat = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RadarInput("Ek vergi %", tax, { tax = it }, Modifier.weight(1f))
                        RadarInput("E-ticaret stopajı %", withholding, { withholding = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = vatModeKey == "excluded", onClick = { vatModeKey = "excluded" }, label = { Text("KDV hariç") })
                        FilterChip(selected = vatModeKey == "included", onClick = { vatModeKey = "included" }, label = { Text("KDV dahil") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = vat == "20", onClick = { vat = "20" }, label = { Text("%20 KDV") })
                        FilterChip(selected = vat == "10", onClick = { vat = "10" }, label = { Text("%10 KDV") })
                        FilterChip(selected = vat == "1", onClick = { vat = "1" }, label = { Text("%1 KDV") })
                        FilterChip(selected = withholding == "1", onClick = { withholding = "1" }, label = { Text("%1 Stopaj") })
                    }
                    RadarInput("Hedef net marj %", margin, { margin = it })
                    if (localError.isNotBlank()) Text(localError, color = MaterialTheme.colorScheme.error)
                    Button(onClick = { search(query) }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(ProfitLensSpacing.ButtonHeight)) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Outlined.Search, contentDescription = null)
                        Text(if (busy) "Pazar taranıyor…" else "Pazarı araştır")
                    }
                }
            }
        }
        if (result != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.fillMaxWidth().padding(ProfitLensSpacing.Card), verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)) {
                        Text(verdictLabel, color = verdictColor, style = MaterialTheme.typography.labelLarge)
                        Text(decision.optString("message", "Finansal karar verisi bulunamadı."), style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RadarMetric("Başabaş fiyatı", decision.optDouble("breakEvenPrice", Double.NaN).takeIf { it.isFinite() && it > 0 }?.let(::money) ?: "—", Modifier.weight(1f))
                            RadarMetric("Hedef fiyat", decision.optDouble("targetPrice", Double.NaN).takeIf { it.isFinite() && it > 0 }?.let(::money) ?: "—", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RadarMetric("Piyasa medyanı", median?.let(::money) ?: "—", Modifier.weight(1f))
                            RadarMetric("Net kâr / medyan", decision.optDouble("estimatedNetProfitAtMedian", Double.NaN).takeIf { it.isFinite() }?.let(::money) ?: "—", Modifier.weight(1f))
                        }
                        Text(decision.optString("formulaNote", "Kesintiler varsayımsal oranlardır; muhasebe hesabı değildir."), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        Button(
                            onClick = { if (median != null) onTransferToCalculator(result.optString("query", query), median, makePayload(query)) },
                            enabled = median != null,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Medyanı hesaplayıcıya aktar") }
                    }
                }
            }
            item {
                Text("Talep ve rekabet sinyalleri", style = MaterialTheme.typography.titleLarge)
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(ProfitLensSpacing.Medium), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Talep: " + signals.optString("demand", "Veri yetersiz"), style = MaterialTheme.typography.titleMedium)
                        Text("Rekabet: " + signals.optString("competition", "Veri yetersiz"), style = MaterialTheme.typography.titleMedium)
                        Text("Farklı kaynak: " + signals.optInt("sellerSourceCount", signals.optInt("sellerCount", 0)) + " · Gözlenen yorum: " + signals.optInt("observedReviewCount", 0), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(signals.optString("basis", "Yorum, puan ve farklı satıcı sinyalleri kullanılır; satış adedi tahmini değildir."), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (segments.length() > 0) {
                item { Text("Pazar fiyat segmentleri", style = MaterialTheme.typography.titleLarge) }
                items((0 until segments.length()).mapNotNull { segments.optJSONObject(it) }) { segment ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(ProfitLensSpacing.Medium)) {
                            Text(segment.optString("label"), style = MaterialTheme.typography.titleMedium)
                            Text(money(segment.optDouble("minPrice")) + " – " + money(segment.optDouble("maxPrice")), color = MaterialTheme.colorScheme.primary)
                            Text(segment.optInt("sampleCount", 0).toString() + " gözlenen ilan", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            val brands = result.optJSONArray("topBrands") ?: JSONArray()
            val refined = result.optJSONArray("refinedQueries") ?: JSONArray()
            if (brands.length() + refined.length() > 0) {
                item { Text("Markalar ve ilgili aramalar", style = MaterialTheme.typography.titleLarge) }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (index in 0 until brands.length()) {
                                val brand = brands.optJSONObject(index)?.optString("name").orEmpty()
                                if (brand.isNotBlank()) FilterChip(selected = false, onClick = { query = brand; search(brand) }, label = { Text(brand) })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (index in 0 until refined.length()) {
                                val term = refined.optString(index)
                                if (term.isNotBlank()) FilterChip(selected = false, onClick = { query = term; search(term) }, label = { Text(term) })
                            }
                        }
                    }
                }
            }
            item { Text("Satıcı teklifleri", style = MaterialTheme.typography.titleLarge) }
            if (sortedListings.isEmpty()) item { Text("Bu aramada fiyat içeren satıcı ilanı bulunamadı.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            else items(sortedListings, key = { it.optString("url") }) { source ->
                val price = source.optDouble("price", Double.NaN).takeIf { it.isFinite() && it > 0 }
                val net = source.optDouble("estimatedNetProfit", Double.NaN).takeIf { it.isFinite() }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(ProfitLensSpacing.Medium), verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)) {
                        Text(source.optString("marketplace", "Web sonucu"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                        Text(source.optString("title", "Ürün ilanı"), style = MaterialTheme.typography.titleMedium)
                        Text(price?.let(::money) ?: source.optDouble("price_hint", Double.NaN).takeIf { it.isFinite() && it > 0 }?.let { "Arama ipucu: ${money(it)} (doğrulanmadı)" } ?: "Fiyat belirtilmemiş", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.secondary)
                        if (net != null) Text("Bu fiyattan tahmini net " + if (net >= 0) "kâr: +" + money(net) else "zarar: " + money(net), color = if (net >= 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { runCatching { uriHandler.openUri(source.optString("url")) } }, modifier = Modifier.weight(1f)) { Text("İlana git ↗") }
                            Button(
                                onClick = { if (price != null) onTransferToCalculator(source.optString("title", query), price, makePayload(query)) },
                                enabled = price != null,
                                modifier = Modifier.weight(1f)
                            ) { Text("Hesaplayıcıya aktar") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RadarInput(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(value, onValueChange, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true)
}
@Composable
private fun RadarMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
    }
}
private fun money(value: Double): String = NumberFormat.getCurrencyInstance(Locale("tr", "TR")).format(value)
