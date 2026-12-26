package com.profitlens.app;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.NumberFormat;
import java.util.Locale;

public class ProductRadarActivity extends Activity {
    private AuthStore authStore;
    private EditText query, category, budget, unitCost, salePrice, otherCosts, margin;
    private Spinner marketplace;
    private TextView status, report, sources, decisionTitle, decisionCopy, confidence;
    private TextView buyValue, buyNote, saleValue, saleNote, contributionLabel, contributionValue, contributionNote;
    private TextView riskLevel, riskText, keywordText, marketplaceText, listingText, technicalToggle, runButton;
    private LinearLayout technicalContent;
    private boolean technicalExpanded = false;

    private int color(int resourceId) {
        return getResources().getColor(resourceId, getTheme());
    }
    private int dim(int resourceId) {
        return getResources().getDimensionPixelSize(resourceId);
    }
    private GradientDrawable shape(int colorResource, int radiusResource) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color(colorResource));
        drawable.setCornerRadius(dim(radiusResource));
        return drawable;
    }
    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }
    private TextView text(String value, int sizeResource, int colorResource, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimension(sizeResource));
        view.setTextColor(color(colorResource));
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }
    private void add(LinearLayout parent, View child) {
        parent.addView(child, new LinearLayout.LayoutParams(-1, -2));
    }
    private void addWeighted(LinearLayout parent, View child, float weight) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, weight);
        params.setMargins(0, 0, dim(R.dimen.radar_gap_xs), 0);
        parent.addView(child, params);
    }
    private void gap(LinearLayout parent, int dimensionResource) {
        parent.addView(new View(this), new LinearLayout.LayoutParams(1, dim(dimensionResource)));
    }
    private LinearLayout card() {
        LinearLayout view = column();
        view.setBackground(shape(R.color.radar_surface, R.dimen.radar_card_radius));
        view.setPadding(dim(R.dimen.radar_card_padding), dim(R.dimen.radar_card_padding),
            dim(R.dimen.radar_card_padding), dim(R.dimen.radar_card_padding));
        return view;
    }
    private EditText field(String hint, boolean numeric) {
        EditText edit = new EditText(this);
        edit.setSingleLine(true);
        edit.setTextColor(color(R.color.radar_text_primary));
        edit.setHintTextColor(color(R.color.radar_text_secondary));
        edit.setHint(hint);
        edit.setPadding(dim(R.dimen.radar_field_padding_horizontal), dim(R.dimen.radar_field_padding_vertical),
            dim(R.dimen.radar_field_padding_horizontal), dim(R.dimen.radar_field_padding_vertical));
        edit.setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimension(R.dimen.radar_input_text));
        edit.setBackground(shape(R.color.radar_input_surface, R.dimen.radar_input_radius));
        if (numeric) edit.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        return edit;
    }
    private LinearLayout metricCard(TextView title, TextView value, TextView note, boolean highlighted) {
        LinearLayout metric = column();
        metric.setBackground(shape(highlighted ? R.color.radar_surface_emphasis : R.color.radar_surface_subtle,
            R.dimen.radar_metric_radius));
        metric.setPadding(dim(R.dimen.radar_metric_padding), dim(R.dimen.radar_metric_padding),
            dim(R.dimen.radar_metric_padding), dim(R.dimen.radar_metric_padding));
        add(metric, title);
        gap(metric, R.dimen.radar_gap_xs);
        add(metric, value);
        gap(metric, R.dimen.radar_gap_xs);
        add(metric, note);
        return metric;
    }
    private Double number(EditText edit) {
        String value = edit.getText().toString().trim();
        if (value.isEmpty()) return null;
        try {
            double parsed = Double.parseDouble(value.replace(',', '.'));
            return Double.isFinite(parsed) && parsed >= 0 ? parsed : null;
        } catch (Exception ignored) {
            return null;
        }
    }
    private String money(double value) {
        NumberFormat format = NumberFormat.getCurrencyInstance(new Locale("tr", "TR"));
        return format.format(value);
    }
    private String sectionItems(String source, String heading, int limit) {
        if (source == null) return "";
        String[] lines = source.split("\\r?\n");
        StringBuilder output = new StringBuilder();
        boolean active = false;
        int count = 0;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.equalsIgnoreCase("## " + heading)) {
                active = true;
                continue;
            }
            if (active && line.startsWith("## ")) break;
            if (active && line.startsWith("- ") && count < limit) {
                if (output.length() > 0) output.append("\n");
                output.append("• ").append(line.substring(2));
                count++;
            }
        }
        return output.toString();
    }
    private void buildMetricCards(LinearLayout parent) {
        LinearLayout metrics = new LinearLayout(this);
        metrics.setOrientation(LinearLayout.HORIZONTAL);
        buyValue = text("Girilmedi", R.dimen.radar_metric_value, R.color.radar_text_primary, true);
        buyNote = text("Birim tedarik maliyeti", R.dimen.radar_caption_text, R.color.radar_text_secondary, false);
        saleValue = text("Doğrulanmadı", R.dimen.radar_metric_value, R.color.radar_text_primary, true);
        saleNote = text("Kaynak fiyatı doğrulanmadı", R.dimen.radar_caption_text, R.color.radar_text_secondary, false);
        contributionLabel = text("Tahmini kazanç", R.dimen.radar_label_text, R.color.radar_text_secondary, true);
        contributionValue = text("Hesaplanamıyor", R.dimen.radar_metric_value, R.color.radar_status_success, true);
        contributionNote = text("Alış ve satış fiyatı gerekli", R.dimen.radar_caption_text, R.color.radar_text_secondary, false);
        TextView buyLabel = text("ALIŞ MALİYETİ", R.dimen.radar_label_text, R.color.radar_text_secondary, true);
        TextView saleLabel = text("SATIŞ FİYATI", R.dimen.radar_label_text, R.color.radar_text_secondary, true);
        addWeighted(metrics, metricCard(buyLabel, buyValue, buyNote, false), 1f);
        addWeighted(metrics, metricCard(saleLabel, saleValue, saleNote, false), 1f);
        addWeighted(metrics, metricCard(contributionLabel, contributionValue, contributionNote, true), 1f);
        add(parent, metrics);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        authStore = new AuthStore(this);
        getWindow().setStatusBarColor(color(R.color.radar_background));
        getWindow().setNavigationBarColor(color(R.color.radar_background));

        LinearLayout root = column();
        root.setBackgroundColor(color(R.color.radar_background));
        root.setPadding(dim(R.dimen.radar_page_padding), dim(R.dimen.radar_page_padding_top),
            dim(R.dimen.radar_page_padding), dim(R.dimen.radar_page_padding_bottom));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = column();
        scroll.addView(content);
        add(root, scroll);
        setContentView(root);

        add(content, text("ÜRÜN RADARI  /  ÜRÜN SAYFASI DOĞRULAMA", R.dimen.radar_eyebrow_text, R.color.radar_accent, true));
        gap(content, R.dimen.radar_gap_xs);
        add(content, text("Pazar fırsatını keşfet", R.dimen.radar_heading_text, R.color.radar_text_primary, true));
        gap(content, R.dimen.radar_gap_xs);
        add(content, text("Ürün fikrini araştır. Alış-satış varsayımlarını, ilk riskleri ve kaynakları tek ekranda gör.",
            R.dimen.radar_body_text, R.color.radar_text_secondary, false));
        gap(content, R.dimen.radar_gap_section);

        LinearLayout form = card();
        add(content, form);
        add(form, text("Araştırma girdileri", R.dimen.radar_card_heading, R.color.radar_text_primary, true));
        gap(form, R.dimen.radar_gap_small);
        query = field("Ürün veya anahtar kelime", false); add(form, query); gap(form, R.dimen.radar_gap_small);
        category = field("Kategori (isteğe bağlı)", false); add(form, category); gap(form, R.dimen.radar_gap_small);
        marketplace = new Spinner(this);
        String[] markets = {"Trendyol Türkiye", "Hepsiburada", "Amazon Türkiye", "n11", "Pazarama", "Genel pazar"};
        marketplace.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, markets));
        add(form, marketplace); gap(form, R.dimen.radar_gap_small);
        budget = field("Toplam bütçe (₺) - isteğe bağlı", true); add(form, budget); gap(form, R.dimen.radar_gap_small);
        unitCost = field("Birim alış maliyeti (₺)", true); add(form, unitCost); gap(form, R.dimen.radar_gap_small);
        salePrice = field("Hedef / gördüğün satış fiyatı (₺)", true); add(form, salePrice); gap(form, R.dimen.radar_gap_small);
        otherCosts = field("Birim ek giderler (₺) - komisyon, kargo, reklam, vergi", true); add(form, otherCosts); gap(form, R.dimen.radar_gap_small);
        margin = field("Hedef net marj (%) - isteğe bağlı", true); add(form, margin); gap(form, R.dimen.radar_gap_medium);
        runButton = text("Pazarı araştır  →", R.dimen.radar_button_text, R.color.radar_text_primary, true);
        runButton.setGravity(Gravity.CENTER);
        runButton.setPadding(dim(R.dimen.radar_button_padding_horizontal), dim(R.dimen.radar_button_padding_vertical),
            dim(R.dimen.radar_button_padding_horizontal), dim(R.dimen.radar_button_padding_vertical));
        runButton.setBackground(shape(R.color.radar_accent, R.dimen.radar_input_radius));
        runButton.setOnClickListener(view -> runResearch());
        add(form, runButton);

        gap(content, R.dimen.radar_gap_medium);
        status = text("Ürün adı ve model eşleşmesi yapılır. Okunamayan fiyat veya stok bilgisi tahmin edilmez.",
            R.dimen.radar_caption_text, R.color.radar_text_secondary, false);
        add(content, status);
        gap(content, R.dimen.radar_gap_medium);

        LinearLayout result = card();
        add(content, result);
        add(result, text("PROFITLENS / ÜRÜN FIRSAT ÖZETİ", R.dimen.radar_eyebrow_text, R.color.radar_accent, true));
        gap(result, R.dimen.radar_gap_small);
        decisionTitle = text("Sonuçlar inceleniyor", R.dimen.radar_card_heading, R.color.radar_text_primary, true);
        add(result, decisionTitle);
        gap(result, R.dimen.radar_gap_xs);
        decisionCopy = text("Ürünle eşleşen kaynaklar ve maliyet girdileri değerlendirilecek.",
            R.dimen.radar_caption_text, R.color.radar_text_secondary, false);
        add(result, decisionCopy);
        gap(result, R.dimen.radar_gap_small);
        confidence = text("Kanıt bekleniyor", R.dimen.radar_label_text, R.color.radar_status_warning, true);
        add(result, confidence);
        gap(result, R.dimen.radar_gap_medium);
        buildMetricCards(result);

        gap(result, R.dimen.radar_gap_section);
        add(result, text("DİKKAT EDİLMESİ GEREKENLER", R.dimen.radar_eyebrow_text, R.color.radar_accent, true));
        riskLevel = text("Risk değerlendiriliyor", R.dimen.radar_label_text, R.color.radar_status_warning, true);
        gap(result, R.dimen.radar_gap_xs); add(result, riskLevel);
        riskText = text("Araştırma tamamlandığında önemli belirsizlikler burada gösterilecek.",
            R.dimen.radar_caption_text, R.color.radar_text_secondary, false);
        gap(result, R.dimen.radar_gap_xs); add(result, riskText);

        gap(result, R.dimen.radar_gap_section);
        add(result, text("İLGİLİ ARAMALAR", R.dimen.radar_eyebrow_text, R.color.radar_accent, true));
        keywordText = text("Araştırma tamamlandığında ilgili arama önerileri gösterilecek.",
            R.dimen.radar_caption_text, R.color.radar_text_secondary, false);
        gap(result, R.dimen.radar_gap_xs); add(result, keywordText);

        gap(result, R.dimen.radar_gap_section);
        add(result, text("PAZARYERİ GÖRÜNÜRLÜĞÜ", R.dimen.radar_eyebrow_text, R.color.radar_accent, true));
        marketplaceText = text("Yalnızca ürün adı/modeliyle eşleşen ürün sayfaları gösterilir.",
            R.dimen.radar_caption_text, R.color.radar_text_secondary, false);
        gap(result, R.dimen.radar_gap_xs); add(result, marketplaceText);
        gap(result, R.dimen.radar_gap_small);
        add(result, text("ÜRÜN LİSTELEMELERİ VE FİYAT KANITI", R.dimen.radar_eyebrow_text, R.color.radar_accent, true));
        listingText = text("Araştırma tamamlandığında doğrulanmış ürün bağlantıları burada gösterilecek.", R.dimen.radar_caption_text, R.color.radar_text_secondary, false);
        Linkify.addLinks(listingText, Linkify.WEB_URLS);
        listingText.setMovementMethod(LinkMovementMethod.getInstance());
        add(result, listingText);

        gap(result, R.dimen.radar_gap_section);
        technicalToggle = text("Teknik araştırma ayrıntılarını göster  +", R.dimen.radar_label_text, R.color.radar_accent, true);
        technicalToggle.setOnClickListener(view -> {
            technicalExpanded = !technicalExpanded;
            technicalContent.setVisibility(technicalExpanded ? View.VISIBLE : View.GONE);
            technicalToggle.setText(technicalExpanded ? "Teknik araştırma ayrıntılarını gizle  −" : "Teknik araştırma ayrıntılarını göster  +");
        });
        add(result, technicalToggle);
        technicalContent = column();
        technicalContent.setVisibility(View.GONE);
        gap(technicalContent, R.dimen.radar_gap_small);
        report = text("Ham araştırma çıktısı burada görüntülenecek.", R.dimen.radar_caption_text, R.color.radar_text_secondary, false);
        report.setTextIsSelectable(true);
        add(technicalContent, report);
        gap(technicalContent, R.dimen.radar_gap_medium);
        add(technicalContent, text("KAYNAKLAR", R.dimen.radar_eyebrow_text, R.color.radar_accent, true));
        gap(technicalContent, R.dimen.radar_gap_xs);
        sources = text("Henüz kaynak yok.", R.dimen.radar_caption_text, R.color.radar_text_secondary, false);
        Linkify.addLinks(sources, Linkify.WEB_URLS);
        sources.setMovementMethod(LinkMovementMethod.getInstance());
        add(technicalContent, sources);
        add(result, technicalContent);
    }

    private void updateExecutiveSummary(JSONObject response) {
        JSONObject metadata = response.optJSONObject("metadata");
        int resultCount = metadata == null ? 0 : metadata.optInt("search_results", 0);
        int verifiedCount = metadata == null ? 0 : metadata.optInt("verified_product_pages", 0);
        decisionTitle.setText(resultCount == 0 ? "Eşleşme bulunamadı" : resultCount < 3 ? "Sınırlı ürün verisi" : "Ürünler karşılaştırılabilir");
        decisionCopy.setText(resultCount == 0
            ? "Ürün adı/modeliyle eşleşen pazaryeri ürün sayfası bulunamadı. Bu sonuçla alım kararı vermeyin."
            : resultCount < 3
                ? "Az sayıda ürün sayfası eşleşti. Satıcı, fiyat ve ürün varyantını manuel doğrulayın."
                : "Ürün detay sayfaları eşleşti. Bu, satış hacmi veya talep kanıtı değildir.");
        confidence.setText(resultCount == 0 ? "Kanıt yok" :
            verifiedCount == 0 ? "Listeleme eşleşti · sayfa verisi yok" : verifiedCount + " sayfa verisi doğrulandı");

        Double buy = number(unitCost);
        Double userSale = number(salePrice);
        Double extras = number(otherCosts);
        java.util.ArrayList<Double> observedPrices = new java.util.ArrayList<>();
        JSONArray sourcesArray = response.optJSONArray("sources");
        if (sourcesArray != null) {
            for (int i = 0; i < sourcesArray.length(); i++) {
                JSONObject source = sourcesArray.optJSONObject(i);
                if (source == null || !source.has("price") || source.isNull("price")) continue;
                if (!"TRY".equalsIgnoreCase(source.optString("currency", "TRY"))) continue;
                double value = source.optDouble("price", Double.NaN);
                if (Double.isFinite(value) && value > 0) observedPrices.add(value);
            }
        }
        java.util.Collections.sort(observedPrices);
        Double observedSale = null;
        if (!observedPrices.isEmpty()) {
            int middle = observedPrices.size() / 2;
            observedSale = observedPrices.size() % 2 == 1 ? observedPrices.get(middle)
                : (observedPrices.get(middle - 1) + observedPrices.get(middle)) / 2.0;
        }
        Double sale = userSale != null && userSale > 0 ? userSale : observedSale;
        buyValue.setText(buy == null ? "Girilmedi" : money(buy));
        buyNote.setText(buy == null ? "Birim tedarik maliyeti gerekli" : "Kullanıcının girdiği alış maliyeti");
        saleValue.setText(sale == null ? "Doğrulanmadı" : money(sale));
        saleNote.setText(userSale != null && userSale > 0 ? "Kullanıcının girdiği satış varsayımı"
            : observedSale != null ? observedPrices.size() + " ürün sayfasından okunan listeleme fiyatı"
            : "Erişilebilen sayfalardan fiyat okunamadı");
        if (buy != null && sale != null && sale > 0) {
            double spread = sale - buy - (extras == null ? 0 : extras);
            contributionLabel.setText(extras == null ? "ALIŞ-SATIŞ FARKI" : "TAHMİNİ BİRİM KATKI");
            contributionValue.setText(money(spread));
            contributionNote.setText(extras == null
                ? "Ek giderler düşülmedi; net kâr değildir."
                : "Girilen ek giderler düşüldü; eksik komisyon/vergi sonucu değiştirir.");
        } else {
            contributionLabel.setText("TAHMİNİ KAZANÇ");
            contributionValue.setText("Hesaplanamıyor");
            contributionNote.setText("Alış maliyeti ve satış fiyatı gerekli.");
        }

        StringBuilder risks = new StringBuilder();
        if (resultCount == 0) risks.append("• Ürün kimliğiyle eşleşen ürün sayfası bulunamadı; marka/model yazımını kontrol edin.\n");
        if (resultCount > 0 && verifiedCount == 0) risks.append("• Ürün bağlantıları eşleşti ancak sayfadan fiyat/stok verisi okunamadı.\n");
        if (buy == null) risks.append("• Alış maliyeti girilmediği için kârlılık hesaplanamıyor.\n");
        if (sale == null || sale <= 0) risks.append("• Doğrulanabilir listeleme fiyatı bulunamadı; satış fiyatı varsayımı girin.\n");
        if (buy != null && sale != null && sale > 0 && extras == null) risks.append("• Ek giderler düşülmedi; gösterilen fark net kâr değildir.\n");
        if (resultCount > 0) risks.append("• Listeleme fiyatı satış adedi veya gerçek talep ölçümü değildir.");
        riskLevel.setText(resultCount == 0 || buy == null || sale == null || sale <= 0
            ? "Yüksek belirsizlik" : resultCount < 3 ? "Orta-yüksek belirsizlik" : "Ek doğrulama gerekli");
        riskText.setText(risks.length() == 0 ? "Önemli bir veri bulunamadı; karar vermeden önce kaynakları inceleyin." : risks.toString());

        String raw = response.optString("report", "");
        String keywords = sectionItems(raw, "İlgili aramalar", 5);
        keywordText.setText(keywords.isEmpty() ? "Ürün kimliğiyle eşleşen arama önerisi bulunamadı." : keywords);
        JSONArray coverage = metadata == null ? null : metadata.optJSONArray("marketplace_coverage");
        StringBuilder marketSummary = new StringBuilder();
        if (coverage != null) {
            for (int i = 0; i < coverage.length(); i++) {
                JSONObject item = coverage.optJSONObject(i);
                if (item == null) continue;
                if (marketSummary.length() > 0) marketSummary.append("   ·   ");
                marketSummary.append(item.optString("label", "Pazaryeri"))
                    .append(": ").append(item.optInt("resultCount", 0)).append(" eşleşen ürün");
            }
        }
        marketplaceText.setText(marketSummary.length() == 0
            ? "Eşleşen ürün sayfası bulunamadı."
            : marketSummary + "\nÜrün bağlantısı satış veya talep adedi değildir.");
        StringBuilder listingSummary = new StringBuilder();
        java.util.ArrayList<Double> listingPrices = new java.util.ArrayList<>();
        int listingCount = 0;
        if (sourcesArray != null) {
            for (int i = 0; i < sourcesArray.length(); i++) {
                JSONObject source = sourcesArray.optJSONObject(i);
                if (source == null) continue;
                String url = source.optString("url", "");
                if (!url.startsWith("https://")) continue;
                listingCount++;
                String title = source.optString("title", url);
                listingSummary.append("• ").append(source.optString("marketplace", "Pazaryeri"))
                    .append(" — ").append(title);
                if (source.has("price") && !source.isNull("price")
                    && "TRY".equalsIgnoreCase(source.optString("currency", "TRY"))) {
                    double price = source.optDouble("price", Double.NaN);
                    if (Double.isFinite(price) && price > 0) {
                        listingPrices.add(price);
                        listingSummary.append(" — ").append(money(price));
                    }
                } else {
                    listingSummary.append(" — Fiyat okunamadı");
                }
                if (source.optDouble("rating", 0) > 0)
                    listingSummary.append(" — Puan ").append(source.optDouble("rating"));
                if (source.optInt("review_count", 0) > 0)
                    listingSummary.append(" — ").append(source.optInt("review_count")).append(" yorum");
                if (source.has("availability") && !source.isNull("availability"))
                    listingSummary.append(" — ").append(source.optString("availability"));
                listingSummary.append("\n").append(url).append("\n\n");
            }
        }
        java.util.Collections.sort(listingPrices);
        if (listingCount == 0) {
            listingSummary.append("Ürün kimliğiyle eşleşen doğrulanabilir ürün sayfası bulunamadı.");
        } else if (!listingPrices.isEmpty()) {
            int middle = listingPrices.size() / 2;
            double median = listingPrices.size() % 2 == 1 ? listingPrices.get(middle)
                : (listingPrices.get(middle - 1) + listingPrices.get(middle)) / 2.0;
            listingSummary.insert(0, "Fiyat aralığı: " + money(listingPrices.get(0))
                + " · Medyan: " + money(median) + " · " + money(listingPrices.get(listingPrices.size() - 1))
                + " (en yüksek)\n\n");
        } else {
            listingSummary.insert(0, "Karşılaştırılabilir fiyat verisi okunamadı.\n\n");
        }
                listingText.setText(listingSummary.toString());
        Linkify.addLinks(listingText, Linkify.WEB_URLS);
        listingText.setMovementMethod(LinkMovementMethod.getInstance());
    }

    private void runResearch() {
        JSONObject session = authStore.load();
        if (session == null) {
            status.setText("Önce ProfitLens hesabınızla giriş yapın.");
            return;
        }
        String searchTerm = query.getText().toString().trim();
        if (searchTerm.length() < 2) {
            query.setError("En az 2 karakter girin");
            return;
        }
        String[] keys = {"trendyol", "hepsiburada", "amazon_tr", "n11", "pazarama", "general"};
        JSONObject body = new JSONObject();
        try {
            body.put("query", searchTerm);
            body.put("category", category.getText().toString().trim());
            body.put("marketplace", keys[marketplace.getSelectedItemPosition()]);
            body.put("currency", "TRY");
            putNumber(body, "budget", budget);
            putNumber(body, "unit_cost", unitCost);
            putNumber(body, "target_margin", margin);
        } catch (Exception ignored) { }

        runButton.setEnabled(false);
        runButton.setText("Araştırılıyor…");
        status.setText("İlgili ürün sayfaları aranıyor. Teknik sonuçlar arka planda filtreleniyor.");
        new Thread(() -> {
            try {
                JSONObject fresh = authStore.refreshSession();
                String access = fresh.getString("access_token");
                JSONObject response = SupabaseApi.productRadar(access, body);
                String rawReport = response.optString("report", "Rapor içeriği bulunamadı.");
                JSONArray found = response.optJSONArray("sources");
                StringBuilder links = new StringBuilder();
                if (found != null) {
                    for (int i = 0; i < found.length(); i++) {
                        JSONObject item = found.optJSONObject(i);
                        if (item == null) continue;
                        String title = item.optString("title", item.optString("url"));
                        String url = item.optString("url");
                        if (url.startsWith("https://")) links.append("• ").append(title).append("\n").append(url).append("\n\n");
                    }
                }
                runOnUiThread(() -> {
                    updateExecutiveSummary(response);
                    report.setText(rawReport);
                    sources.setText(links.length() == 0 ? "Kaynak bağlantısı bulunamadı." : links.toString());
                    Linkify.addLinks(sources, Linkify.WEB_URLS);
                    sources.setMovementMethod(LinkMovementMethod.getInstance());
                    status.setText("Araştırma tamamlandı. Kısa özet hazır; teknik ayrıntılar isteğe bağlı.");
                    runButton.setEnabled(true);
                    runButton.setText("Yeniden araştır  →");
                });
            } catch (Exception error) {
                String message = error.getMessage() == null ? "Araştırma tamamlanamadı." : error.getMessage();
                runOnUiThread(() -> {
                    status.setText(message);
                    runButton.setEnabled(true);
                    runButton.setText("Tekrar dene  →");
                });
            }
        }).start();
    }

    private void putNumber(JSONObject body, String key, EditText field) throws Exception {
        String value = field.getText().toString().trim();
        if (!value.isEmpty()) body.put(key, Double.parseDouble(value.replace(',', '.')));
    }
}
