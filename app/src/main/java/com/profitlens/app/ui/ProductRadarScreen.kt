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
fun NativeProductRadarScreen(result: JSONObject?, busy: Boolean, sharedText: String? = null, onSharedTextConsumed: () -> Unit = {}, onSearch: (JSONObject) -> Unit, onTransferToCalculator: (String, Double) -> Unit) {
 var query by rememberSaveable { mutableStateOf("") }; var category by rememberSaveable { mutableStateOf("Elektronik") }; var marketplace by rememberSaveable { mutableStateOf("general") }
 var unitCost by rememberSaveable { mutableStateOf("") }; var otherCosts by rememberSaveable { mutableStateOf("") }; var commission by rememberSaveable { mutableStateOf("15") }; var vat by rememberSaveable { mutableStateOf("20") }; var margin by rememberSaveable { mutableStateOf("20") }; var localError by remember { mutableStateOf("") }
 val clipboard= LocalClipboardManager.current; val uriHandler= LocalUriHandler.current; val sources=result?.optJSONArray("sources")?:JSONArray()
 val listings=buildList { for(i in 0 until sources.length()){ val item=sources.optJSONObject(i)?:continue; val url=item.optString("url"); if(runCatching { url.startsWith("https://") && java.net.URI(url).host!=null }.getOrDefault(false)) add(item) } }.sortedBy { it.optDouble("price",Double.MAX_VALUE).takeIf { p->p>0 }?:Double.MAX_VALUE }
 val summary=result?.optJSONObject("marketSummary")?:JSONObject(); val decision=result?.optJSONObject("profitDecision")?:JSONObject()
 val median=summary.optDouble("medianPrice",Double.NaN).takeIf { it.isFinite()&&it>0 }; val min=summary.optDouble("minPrice",Double.NaN).takeIf { it.isFinite()&&it>0 }?:listings.map{it.optDouble("price",Double.NaN)}.filter{it.isFinite()&&it>0}.minOrNull(); val max=summary.optDouble("maxPrice",Double.NaN).takeIf{it.isFinite()&&it>0}?:listings.map{it.optDouble("price",Double.NaN)}.filter{it.isFinite()&&it>0}.maxOrNull()
 val verdict=decision.optString("verdict"); val label=when(verdict){"profitable"->"KÂRLI FIRSAT";"low_margin"->"DÜŞÜK MARJ / DİKKAT";"loss_risk"->"ZARAR RİSKİ";else->"VERİ YETERSİZ"}; val color=when(verdict){"profitable"->MaterialTheme.colorScheme.tertiary;"low_margin"->MaterialTheme.colorScheme.secondary;"loss_risk"->MaterialTheme.colorScheme.error;else->MaterialTheme.colorScheme.outline}
 fun search(raw:String){ val text=raw.trim(); if(text.isBlank()){localError="Ürün adı veya ürün bağlantısı girin.";return}; val isUrl=text.startsWith("http://",true)||text.startsWith("https://",true); if(isUrl&&!runCatching{java.net.URI(text).scheme=="https"&&java.net.URI(text).host!=null}.getOrDefault(false)){localError="Geçerli bir HTTPS bağlantısı girin.";return}; localError=""; onSearch(JSONObject().apply{put("mode",if(isUrl)"url" else "search");if(isUrl)put("url",text)else put("query",text);put("category",category);put("marketplace",marketplace);put("matchMode","broad");put("unit_cost",unitCost.toDoubleOrNull()?:0.0);put("other_costs",otherCosts.toDoubleOrNull()?:0.0);put("commission_rate",commission.toDoubleOrNull()?:0.0);put("vat_rate",vat.toDoubleOrNull()?:0.0);put("target_margin",margin.toDoubleOrNull()?:20.0);put("currency","TRY")}) }
 LaunchedEffect(sharedText){val incoming=sharedText?.trim().orEmpty();if(incoming.startsWith("https://",true)||incoming.startsWith("http://",true)){query=incoming;search(incoming);onSharedTextConsumed()}}
 LazyColumn(Modifier.fillMaxWidth(),contentPadding=PaddingValues(ProfitLensSpacing.Page),verticalArrangement=Arrangement.spacedBy(ProfitLensSpacing.Medium)) {
 item { Column(verticalArrangement=Arrangement.spacedBy(ProfitLensSpacing.Tiny)){Text("Ürün fırsatlarını keşfedin",style=MaterialTheme.typography.headlineLarge);Text("Ürün adıyla arayın veya pazaryeri bağlantısını paylaşın. Türkiye pazarındaki fiyatları ve kârlılık alanını birlikte değerlendirin.",color=MaterialTheme.colorScheme.onSurfaceVariant)} }
 item { Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){Column(Modifier.fillMaxWidth().padding(ProfitLensSpacing.Card),verticalArrangement=Arrangement.spacedBy(ProfitLensSpacing.Small)){
 OutlinedTextField(query,{query=it;localError=""},Modifier.fillMaxWidth(),label={Text("Ürün adı veya ürün bağlantısı")},placeholder={Text("Örn. iPhone 15 128 GB veya ürün URL'si")},trailingIcon={IconButton(onClick={val text=clipboard.getText()?.text.orEmpty();if(text.isNotBlank()){query=text.trim();localError=""}}){Icon(Icons.Outlined.ContentPaste,contentDescription="Panodan yapıştır")}},minLines=1,maxLines=3)
 Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){listOf("general" to "Tümü","trendyol" to "Trendyol","hepsiburada" to "Hepsiburada","amazon_tr" to "Amazon","n11" to "n11").forEach{(key,name)->FilterChip(selected=marketplace==key,onClick={marketplace=key},label={Text(name)})}}
 OutlinedTextField(category,{category=it},Modifier.fillMaxWidth(),label={Text("Kategori")},singleLine=true)
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){RadarInput("Alış maliyeti ₺",unitCost,{unitCost=it},Modifier.weight(1f));RadarInput("Ek giderler ₺",otherCosts,{otherCosts=it},Modifier.weight(1f))}
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){RadarInput("Komisyon %",commission,{commission=it},Modifier.weight(1f));RadarInput("KDV %",vat,{vat=it},Modifier.weight(1f))};RadarInput("Hedef marj %",margin,{margin=it})
 if(localError.isNotBlank())Text(localError,color=MaterialTheme.colorScheme.error)
 Button(onClick={search(query)},enabled=!busy,modifier=Modifier.fillMaxWidth().height(ProfitLensSpacing.ButtonHeight)){if(busy)CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp)else Icon(Icons.Outlined.Search,contentDescription=null);Text(if(busy)"Pazar taranıyor…" else "Pazarı araştır")}
 }} }
 if(result!=null){item{Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)){Column(Modifier.fillMaxWidth().padding(ProfitLensSpacing.Card),verticalArrangement=Arrangement.spacedBy(ProfitLensSpacing.Small)){
 Text(label,color=color,style=MaterialTheme.typography.labelLarge);Text(decision.optString("message",result.optString("report","Finansal karar verisi bulunamadı.")),style=MaterialTheme.typography.bodyMedium)
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){RadarMetric("Başabaş fiyatı",decision.optDouble("breakEvenPrice",Double.NaN).takeIf{it.isFinite()&&it>0}?.let(::money)?:"—",Modifier.weight(1f));RadarMetric("Piyasa medyanı",median?.let(::money)?:"—",Modifier.weight(1f))}
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){RadarMetric("En düşük",min?.let(::money)?:"—",Modifier.weight(1f));RadarMetric("En yüksek",max?.let(::money)?:"—",Modifier.weight(1f))}
 Text("${summary.optInt("sampleCount",listings.count{it.optDouble("price",0.0)>0})} fiyat örneği · ${listings.size} satıcı/ilan",color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
 Button(onClick={if(median!=null)onTransferToCalculator(result.optString("query",query),median)},enabled=median!=null,modifier=Modifier.fillMaxWidth()){Text("Bu fiyatı hesaplayıcıya aktar")}
 }} };item{Text("Diğer satıcılar",style=MaterialTheme.typography.titleLarge)}
 if(listings.isEmpty())item{Text("Bu aramada fiyat içeren satıcı ilanı bulunamadı.",color=MaterialTheme.colorScheme.onSurfaceVariant)}else items(listings,key={it.optString("url")}){source->Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){Column(Modifier.fillMaxWidth().padding(ProfitLensSpacing.Medium),verticalArrangement=Arrangement.spacedBy(ProfitLensSpacing.Small)){Text(source.optString("marketplace","Web sonucu"),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelMedium);Text(source.optString("title","Ürün ilanı"),style=MaterialTheme.typography.titleMedium);Text(source.optDouble("price",Double.NaN).takeIf{it.isFinite()&&it>0}?.let(::money)?:"Fiyat belirtilmemiş",style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.secondary);OutlinedButton(onClick={uriHandler.openUri(source.optString("url"))}){Text("İlana git ↗")}}}} }
 }
}

@Composable private fun RadarInput(label:String,value:String,onValueChange:(String)->Unit,modifier:Modifier=Modifier){OutlinedTextField(value,onValueChange,modifier.fillMaxWidth(),label={Text(label)},singleLine=true)}
@Composable private fun RadarMetric(label:String,value:String,modifier:Modifier=Modifier){Card(modifier=modifier,colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){Text(label,color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.labelSmall);Text(value,style=MaterialTheme.typography.titleMedium)}}}
private fun money(value:Double):String=NumberFormat.getCurrencyInstance(Locale("tr","TR")).format(value)
