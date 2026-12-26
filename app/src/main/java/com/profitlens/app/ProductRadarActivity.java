package com.profitlens.app;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.util.Linkify;
import android.text.method.LinkMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;

public class ProductRadarActivity extends Activity {
    private static final int BG=0xff09111f, SURFACE=0xff141f31, TEXT=0xfff1f5ff, MUTED=0xff9baac2, ACCENT=0xff8b7cff;
    private AuthStore authStore;
    private EditText query, category, budget, unitCost, margin;
    private Spinner marketplace;
    private TextView status, report, sources;
    private TextView runButton;

    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private TextView text(String value,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
    private void add(LinearLayout p,View v){p.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    private void gap(LinearLayout p,int n){p.addView(new View(this),new LinearLayout.LayoutParams(1,dp(n)));}
    private LinearLayout card(){LinearLayout c=column();c.setBackground(shape(SURFACE,18));c.setPadding(dp(16),dp(16),dp(16),dp(16));return c;}
    private EditText field(String hint,boolean numeric){EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setHint(hint);e.setPadding(dp(12),dp(10),dp(12),dp(10));e.setBackground(shape(0xff202c41,10));if(numeric)e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);return e;}

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);authStore=new AuthStore(this);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        LinearLayout root=column();root.setBackgroundColor(BG);root.setPadding(dp(18),dp(16),dp(18),dp(22));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);LinearLayout content=column();scroll.addView(content);
        add(root,scroll);setContentView(root);
        add(content,text("ÜRÜN RADARI  /  ÜCRETSİZ WEB ARAŞTIRMASI",10,ACCENT,true));gap(content,5);
        add(content,text("Pazar fırsatını keşfet",25,TEXT,true));gap(content,7);
        add(content,text("Ürün fikrini gir. Ücretsiz anahtar kelime önerileri, beş pazaryerinde rakip bağlantıları ve kaynaklı pazar sinyallerini keşfet.",13,MUTED,false));gap(content,16);

        LinearLayout form=card();add(content,form);
        add(form,text("Araştırma girdileri",17,TEXT,true));gap(form,10);
        query=field("Ürün veya anahtar kelime",false);add(form,query);gap(form,8);
        category=field("Kategori (isteğe bağlı)",false);add(form,category);gap(form,8);
        marketplace=new Spinner(this);
        String[] markets={"Trendyol Türkiye","Hepsiburada","Amazon Türkiye","n11","Pazarama","Genel pazar"};
        marketplace.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,markets));
        add(form,marketplace);gap(form,8);
        budget=field("Toplam bütçe (₺) - isteğe bağlı",true);add(form,budget);gap(form,8);
        unitCost=field("Birim tedarik maliyeti (₺) - isteğe bağlı",true);add(form,unitCost);gap(form,8);
        margin=field("Hedef net marj (%) - isteğe bağlı",true);add(form,margin);gap(form,12);
        runButton=text("Pazarı araştır  →",14,TEXT,true);runButton.setGravity(Gravity.CENTER);runButton.setPadding(dp(14),dp(14),dp(14),dp(14));runButton.setBackground(shape(ACCENT,12));runButton.setOnClickListener(v->runResearch());add(form,runButton);
        gap(content,12);
        status=text("Rapor yalnızca erişilebilir herkese açık kaynaklara dayanır. Özel mağaza verileri veya doğrulanmamış satış adetleri gösterilmez.",12,MUTED,false);add(content,status);
        gap(content,12);
        LinearLayout result=card();add(content,result);
        add(result,text("ARAŞTIRMA RAPORU",10,ACCENT,true));gap(result,8);
        report=text("Araştırma raporunuz burada görüntülenecek.",13,TEXT,false);report.setTextIsSelectable(true);add(result,report);
        gap(result,14);add(result,text("KAYNAKLAR",10,ACCENT,true));gap(result,6);
        sources=text("Henüz kaynak yok.",12,MUTED,false);Linkify.addLinks(sources,Linkify.WEB_URLS);sources.setMovementMethod(LinkMovementMethod.getInstance());add(result,sources);
    }

    private void runResearch(){
        JSONObject session=authStore.load();
        if(session==null){status.setText("Önce ProfitLens hesabınızla giriş yapın.");return;}
        String q=query.getText().toString().trim();
        if(q.length()<2){query.setError("En az 2 karakter girin");return;}
        String[] keys={"trendyol","hepsiburada","amazon_tr","n11","pazarama","general"};
        JSONObject body=new JSONObject();
        try{
            body.put("query",q);body.put("category",category.getText().toString().trim());
            body.put("marketplace",keys[marketplace.getSelectedItemPosition()]);body.put("currency","TRY");
            putNumber(body,"budget",budget);putNumber(body,"unit_cost",unitCost);putNumber(body,"target_margin",margin);
        }catch(Exception ignored){}
        runButton.setEnabled(false);runButton.setText("Araştırılıyor…");status.setText("Güncel web kaynakları taranıyor. Bu işlem 1 dakikaya kadar sürebilir.");
        new Thread(()->{
            try{
                JSONObject fresh=authStore.refreshSession();String access=fresh.getString("access_token");
                JSONObject response=SupabaseApi.productRadar(access,body);
                String result=response.optString("report","Rapor içeriği bulunamadı.");
                JSONArray found=response.optJSONArray("sources");StringBuilder links=new StringBuilder();
                if(found!=null)for(int i=0;i<found.length();i++){
                    JSONObject item=found.optJSONObject(i);if(item==null)continue;
                    String title=item.optString("title",item.optString("url"));
                    String url=item.optString("url");if(url.startsWith("https://"))links.append("• ").append(title).append("\n").append(url).append("\n\n");
                }
                runOnUiThread(()->{
                    report.setText(result);sources.setText(links.length()==0?"Kaynak bağlantıları rapor metninde yer alıyor.":links.toString());
                    Linkify.addLinks(sources,Linkify.WEB_URLS);sources.setMovementMethod(LinkMovementMethod.getInstance());status.setText("Araştırma tamamlandı. Karar vermeden önce kaynakları ve kanıt seviyesini inceleyin.");
                    runButton.setEnabled(true);runButton.setText("Yeniden araştır  →");
                });
            }catch(Exception e){
                String message=e.getMessage()==null?"Araştırma tamamlanamadı.":e.getMessage();
                runOnUiThread(()->{status.setText(message);runButton.setEnabled(true);runButton.setText("Tekrar dene  →");});
            }
        }).start();
    }
    private void putNumber(JSONObject body,String key,EditText field)throws Exception{
        String value=field.getText().toString().trim();if(!value.isEmpty())body.put(key,Double.parseDouble(value.replace(',', '.')));
    }
}
