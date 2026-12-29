package com.profitlens.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import com.profitlens.app.NativeSubscription
import com.profitlens.app.ProfitCalculationEngine
import com.profitlens.app.ProfitInputs
import com.profitlens.app.ReturnReserveMode
import com.profitlens.app.SavedCalculation
import com.profitlens.app.VatMode
import com.profitlens.app.ui.theme.ProfitLensSpacing
import java.text.NumberFormat
import java.util.Locale

@Composable
fun NativeDashboardScreen(
    records: List<SavedCalculation>,
    subscription: NativeSubscription,
    onNavigate: (AppTab) -> Unit
) {
    val totalContribution = records.sumOf { it.contribution * it.quantity }
    val averageMargin = records.map { it.marginPercent }.average().takeIf { it.isFinite() } ?: 0.0
    val totalItems = records.sumOf { it.quantity }
    val pagerState = rememberPagerState(pageCount = { 3 })

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(ProfitLensSpacing.Page),
        verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Medium)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Tiny)) {
                Text("Satış performansınız", style = MaterialTheme.typography.headlineLarge)
                Text(
                    if (subscription.status == "pro") "Pro erişiminiz etkin." else "Analizlerinizi tek merkezden yönetin.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            HorizontalPager(state = pagerState, pageSpacing = ProfitLensSpacing.Small) { page ->
                val (title, value, note) = when (page) {
                    0 -> Triple("Toplam net katkı", money(totalContribution), "Kayıtlı ürünlerin adet toplamı")
                    1 -> Triple("Kayıtlı ürün adedi", totalItems.toString(), "Bulut kayıtlarındaki toplam miktar")
                    else -> Triple("Ortalama net marj", "${averageMargin.format(1)}%", "Kaydedilmiş hesaplamaların ortalaması")
                }
                Card(
                    modifier = Modifier.fillMaxWidth().height(ProfitLensSpacing.DashboardMetricHeight),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(ProfitLensSpacing.Card),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                        Text(value, style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
                        Text(note, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Tiny)) {
                repeat(3) { index ->
                    val selected = pagerState.currentPage == index
                    androidx.compose.foundation.layout.Box(
                        Modifier
                            .width(if (selected) ProfitLensSpacing.PagerIndicatorActiveWidth else ProfitLensSpacing.PagerIndicatorWidth)
                            .height(ProfitLensSpacing.PagerIndicatorHeight)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(ProfitLensSpacing.PagerIndicatorRadius)
                            )
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)
            ) {
                Button(onClick = { onNavigate(AppTab.CALCULATOR) }, modifier = Modifier.weight(1f)) {
                    Text("Kâr hesapla")
                }
                OutlinedButton(onClick = { onNavigate(AppTab.RADAR) }, modifier = Modifier.weight(1f)) {
                    Text("Ürün ara")
                }
            }
        }
        item { Text("Son hesaplamalar", style = MaterialTheme.typography.titleLarge) }
        if (records.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(
                        modifier = Modifier.padding(ProfitLensSpacing.Card),
                        verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)
                    ) {
                        Text("Henüz kayıtlı hesap yok", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "İlk ürününüzün maliyet ve satış bilgilerini hesaplayarak buluta kaydedin.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { onNavigate(AppTab.CALCULATOR) }) { Text("İlk hesabı oluştur") }
                    }
                }
            }
        } else {
            items(records.take(6), key = { it.id }) { record ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(ProfitLensSpacing.Medium),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Compact)) {
                            Text(record.name, style = MaterialTheme.typography.titleMedium)
                            Text("${record.quantity} adet · ${money(record.price)} satış", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.width(ProfitLensSpacing.Small))
                        Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                            Text(money(record.contribution * record.quantity), color = if (record.contribution >= 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                            Text("${record.marginPercent.format(1)}%", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeCalculatorScreen(
    busy: Boolean,
    prefillName: String = "",
    prefillSalePrice: String? = null,
    prefillValues: Map<String, String> = emptyMap(),
    onSave: (String, String, Map<String, Double>, String, String, String) -> Unit
) {
    var name by rememberSaveable(prefillName) { mutableStateOf(prefillName) }
    var price by rememberSaveable(prefillSalePrice) { mutableStateOf(prefillSalePrice ?: "1000") }
    var cost by rememberSaveable(prefillValues) { mutableStateOf(prefillValues["cost"] ?: "500") }
    var fee by rememberSaveable(prefillValues) { mutableStateOf(prefillValues["fee"] ?: "15") }
    var shipping by rememberSaveable(prefillValues) { mutableStateOf(prefillValues["shipping"] ?: "45") }
    var advertising by rememberSaveable(prefillValues) { mutableStateOf(prefillValues["advertising"] ?: "20") }
    var tax by rememberSaveable(prefillValues) { mutableStateOf(prefillValues["tax"] ?: "0") }
    var withholding by rememberSaveable(prefillValues) { mutableStateOf(prefillValues["withholding"] ?: "1") }
    var other by rememberSaveable(prefillValues) { mutableStateOf(prefillValues["other"] ?: "0") }
    var reserve by rememberSaveable { mutableStateOf("0") }
    var vatRate by rememberSaveable(prefillValues) { mutableStateOf(prefillValues["vatRate"] ?: "20") }
    var quantity by rememberSaveable { mutableStateOf("1") }
    var target by rememberSaveable(prefillValues) { mutableStateOf(prefillValues["target"] ?: "20") }
    var reserveMode by rememberSaveable { mutableStateOf(ReturnReserveMode.FIXED) }
    var vatMode by rememberSaveable(prefillValues) { mutableStateOf(if (prefillValues["vatMode"] == "included") VatMode.INCLUDED else VatMode.EXCLUDED) }
    var marketplace by rememberSaveable(prefillValues) { mutableStateOf(prefillValues["marketplace"] ?: "") }
    var showPresets by remember { mutableStateOf(false) }
    var localMessage by remember { mutableStateOf("") }
    val haptic = LocalHapticFeedback.current

    fun value(text: String) = text.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val inputs = ProfitInputs(
        price = value(price),
        cost = value(cost),
        commissionPercent = value(fee),
        shipping = value(shipping),
        advertising = value(advertising),
        taxSharePercent = value(tax),
        withholdingPercent = value(withholding),
        otherCosts = value(other),
        returnReserveValue = value(reserve),
        returnReserveMode = reserveMode,
        vatMode = vatMode,
        vatRatePercent = value(vatRate),
        quantity = value(quantity).toInt().coerceAtLeast(1),
        targetMarginPercent = value(target)
    )
    val result = ProfitCalculationEngine.calculate(inputs)

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(ProfitLensSpacing.Page),
        verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Medium)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Tiny)) {
                Text("Ürün kârlılığı", style = MaterialTheme.typography.headlineLarge)
                Text("Tüm değerler değiştikçe sonuçlar anında hesaplanır.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { NativeInput("Ürün adı", name, { name = it }, numeric = false) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)) {
                OutlinedButton(onClick = { showPresets = true }, modifier = Modifier.weight(1f)) {
                    Text(if (marketplace.isBlank()) "Pazaryeri şablonu" else marketplaceLabel(marketplace))
                }
                NativeInput("Komisyon %", fee, { fee = it }, modifier = Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)) {
                NativeInput("Satış fiyatı ₺", price, { price = it }, modifier = Modifier.weight(1f))
                NativeInput("Alış maliyeti (KDV hariç) ₺", cost, { cost = it }, modifier = Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)) {
                NativeInput("Kargo ₺", shipping, { shipping = it }, modifier = Modifier.weight(1f))
                NativeInput("Reklam ₺", advertising, { advertising = it }, modifier = Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)) {
                NativeInput("Ek vergi payı %", tax, { tax = it }, modifier = Modifier.weight(1f))
                NativeInput("Stopaj %", withholding, { withholding = it }, modifier = Modifier.weight(1f))
            }
        }
        item {
            Text("İade / fire hesabı", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)) {
                FilterChip(selected = reserveMode == ReturnReserveMode.FIXED, onClick = { reserveMode = ReturnReserveMode.FIXED }, label = { Text("Sabit ₺") })
                FilterChip(selected = reserveMode == ReturnReserveMode.PERCENT, onClick = { reserveMode = ReturnReserveMode.PERCENT }, label = { Text("Satış %") })
            }
            NativeInput("Diğer gider ₺", other, { other = it })
            NativeInput("İade / fire değeri", reserve, { reserve = it })
        }
        item {
            Text("KDV modeli", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)) {
                FilterChip(selected = vatMode == VatMode.EXCLUDED, onClick = { vatMode = VatMode.EXCLUDED }, label = { Text("KDV hariç") })
                FilterChip(selected = vatMode == VatMode.INCLUDED, onClick = { vatMode = VatMode.INCLUDED }, label = { Text("KDV dahil") })
            }
            NativeInput("KDV oranı %", vatRate, { vatRate = it })
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)) {
                NativeInput("Satış adedi", quantity, { quantity = it }, modifier = Modifier.weight(1f))
                NativeInput("Hedef marj %", target, { target = it }, modifier = Modifier.weight(1f))
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(ProfitLensSpacing.Card),
                    verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)
                ) {
                    Text("Canlı sonuç", style = MaterialTheme.typography.titleLarge)
                    Text(money(result.unitContribution), style = MaterialTheme.typography.displayMedium, color = if (result.unitContribution >= 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error)
                    Text("Net katkı / adet · Net marj ${result.marginPercent.format(1)}%", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ResultLine("Toplam net katkı · ${result.quantity} adet", money(result.totalContribution))
                    ResultLine("Başabaş satış fiyatı", result.breakEvenPrice?.let(::money) ?: "Hesaplanamıyor")
                    ResultLine("Hedef satış fiyatı", result.targetPrice?.let(::money) ?: "Hesaplanamıyor")
                    ResultLine("Net gelir / adet", money(result.netRevenue))
                    ResultLine("Giderler / adet", money(result.unitExpenses))
                }
            }
        }
        item {
            Text(
                "Komisyon ve ek vergi oranları planlama varsayımlarıdır. Alış ve giderler KDV hariç girilmelidir; indirilecek alış KDV’si ile gerçek gelir/kurumlar vergisi matrahı hesaplanmaz.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        item {
            if (localMessage.isNotBlank()) Text(localMessage, color = MaterialTheme.colorScheme.secondary)
            Button(
                onClick = {
                    if (name.isBlank() || value(price) <= 0.0 || value(fee) >= 100.0 || value(tax) >= 100.0 || value(withholding) > 100.0 || value(vatRate) > 100.0 || (reserveMode == ReturnReserveMode.PERCENT && value(reserve) > 100.0)) {
                        localMessage = "Ürün adı, fiyat ve yüzde alanlarını kontrol edin."
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        localMessage = "Buluta kaydediliyor…"
                        onSave(
                            name, "TRY",
                            mapOf(
                                "price" to value(price), "cost" to value(cost), "fee" to value(fee),
                                "shipping" to value(shipping), "advertising" to value(advertising),
                                "tax" to value(tax), "withholding" to value(withholding), "extra" to value(other), "reserve" to value(reserve),
                                "target" to value(target), "vatRate" to value(vatRate),
                                "quantity" to value(quantity), "net_contribution" to result.unitContribution,
                                "net_margin" to result.marginPercent
                            ),
                            reserveMode.name.lowercase(), vatMode.name.lowercase(), marketplace
                        )
                        localMessage = "Kayıt isteği gönderildi."
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(ProfitLensSpacing.ButtonHeight)
            ) {
                Text(if (busy) "Kaydediliyor…" else "Hesabı buluta kaydet")
            }
        }
    }

    if (showPresets) {
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { showPresets = false }) {
            Column(
                modifier = Modifier.padding(ProfitLensSpacing.Card),
                verticalArrangement = Arrangement.spacedBy(ProfitLensSpacing.Small)
            ) {
                Text("Pazaryeri komisyon şablonları", style = MaterialTheme.typography.titleLarge)
                Text("Oranlar düzenlenebilir örnek varsayımlardır; güncel resmî tarife değildir.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                listOf("Trendyol" to 18.0, "Hepsiburada" to 15.0, "Amazon TR" to 12.0, "n11" to 15.0).forEach { (label, percent) ->
                    OutlinedButton(
                        onClick = {
                            marketplace = label
                            fee = percent.toString()
                            showPresets = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("$label · %${percent.toInt()}") }
                }
                Spacer(Modifier.height(ProfitLensSpacing.Section))
            }
        }
    }
}

@Composable
private fun NativeInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    numeric: Boolean = true
) {
    androidx.compose.material3.OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = if (numeric) androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Text
        )
    )
}

@Composable
private fun ResultLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.labelLarge)
    }
}

private fun money(value: Double): String = NumberFormat.getCurrencyInstance(Locale("tr", "TR")).format(value)
private fun Double.format(digits: Int): String = "%.${digits}f".format(Locale("tr", "TR"), this)
private fun marketplaceLabel(value: String): String = value
