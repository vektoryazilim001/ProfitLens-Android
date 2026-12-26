package com.profitlens.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Locale;

public class ResearchActivity extends Activity {
    private static final int BG=0xff09111f, SURFACE=0xff141f31, TEXT=0xfff1f5ff, MUTED=0xff9baac2;
    private static final int ACCENT=0xff8b7cff, GREEN=0xff45d6a4, RED=0xffff7185;
    private AuthStore authStore;
    private android.content.SharedPreferences prefs;
    private LinearLayout root, products;
    private EditText productUrl, productTitle;
    private JSONArray items=new JSONArray();

    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout row(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private TextView text(String value,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
    private void add(LinearLayout p,View v){p.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    private void gap(LinearLayout p,int n){p.addView(new View(this),new LinearLayout.LayoutParams(1,dp(n)));}
    private LinearLayout card(){LinearLayout c=column();c.setBackground(shape(SURFACE,18));c.setElevation(dp(8));c.setPadding(dp(16),dp(16),dp(16),dp(16));return c;}
    private TextView button(String label,int color,Runnable action){TextView v=text(label,14,TEXT,true);v.setGravity(Gravity.CENTER);v.setBackground(shape(color,12));v.setPadding(dp(14),dp(13),dp(14),dp(13));v.setOnClickListener(w->action.run());return v;}
    private EditText field(String hint,boolean numeric){EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setHint(hint);e.setPadding(dp(12),dp(10),dp(12),dp(10));e.setBackground(shape(0xff202c41,10));if(numeric)e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);return e;}

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        authStore=new AuthStore(this);
        JSONObject activeSession=authStore.load();
        String userId=activeSession==null?"":activeSession.optString("user_id","");
        prefs=getSharedPreferences(userId.isEmpty()?"profitlens":"profitlens_user_"+userId,MODE_PRIVATE);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        render();
        loadProducts();
    }
    private void render(){
        root=column();root.setBackgroundColor(BG);root.setPadding(dp(18),dp(14),dp(18),dp(20));setContentView(root);
        LinearLayout header=row();add(root,header);
        TextView logo=text("P",22,TEXT,true);logo.setGravity(Gravity.CENTER);logo.setBackground(shape(ACCENT,13));header.addView(logo,new LinearLayout.LayoutParams(dp(44),dp(44)));
        LinearLayout heading=column();heading.setPadding(dp(12),0,0,0);header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        add(heading,text("Pazar Araştırması",21,TEXT,true));add(heading,text("ÜRÜN TAKİBİ  ·  KÂRLILIK İSTİHBARATI",9,MUTED,true));
        gap(root,16);
        LinearLayout intro=card();add(root,intro);
        add(intro,text("Ürün fırsatlarını veriye dayalı değerlendirin",18,TEXT,true));gap(intro,7);
        add(intro,text("Trendyol, Hepsiburada, Amazon TR, n11, Pazarama, Çiçeksepeti ve idefix ürün bağlantılarını takip listenize ekleyin. Rakip fiyatlarını doğruladığınız gözlemlerle girin; AI yalnızca sağlanan verileri analiz eder.",13,MUTED,false));
        gap(intro,8);add(intro,text("Not: Pazaryeri rakip fiyatları otomatik kazınmaz. Resmî satıcı API'si yalnızca yetkili mağaza verilerini sağlar.",12,0xffffca75,true));
        gap(intro,12);add(intro,button("Ürün fikrini araştır  →",ACCENT,()->startActivity(new Intent(this,ProductRadarActivity.class))));
        gap(root,14);
        LinearLayout addCard=card();add(root,addCard);
        add(addCard,text("Takibe ürün ekle",17,TEXT,true));gap(addCard,8);
        productTitle=field("Ürün adı (isteğe bağlı)",false);add(addCard,productTitle);gap(addCard,8);
        productUrl=field("Ürün URL'si (https://...)",false);add(addCard,productUrl);gap(addCard,10);
        add(addCard,button("Ürünü takibe al",ACCENT,()->addProduct()));
        gap(root,18);
        LinearLayout titleRow=row();add(root,titleRow);
        titleRow.addView(text("Takip listen",19,TEXT,true),new LinearLayout.LayoutParams(0,-2,1));
        titleRow.addView(button("Yenile",0xff26344c,()->loadProducts()),new LinearLayout.LayoutParams(dp(90),-2));
        gap(root,10);
        ScrollView scroller=new ScrollView(this);scroller.setFillViewport(true);products=column();scroller.addView(products);
        root.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
    }

    private JSONObject session(){return authStore.load();}
    private String refreshAccess(JSONObject current)throws Exception{
        JSONObject fresh=authStore.refreshSession();
        return fresh.getString("access_token");
    }
    private void loadProducts(){
        JSONObject current=session();
        if(current==null){showLoginRequired();return;}
        new Thread(()->{
            try{
                String access=refreshAccess(current);
                JSONObject response=SupabaseApi.listTrackedProducts(access);
                JSONArray result=response.optJSONArray("products");if(result==null)result=new JSONArray();
                JSONArray finalResult=result;
                runOnUiThread(()->{items=finalResult;renderProducts();});
            }catch(Exception e){String msg=e.getMessage()==null?"":e.getMessage();runOnUiThread(()->showError(tr("Ürünler yüklenemedi: ","Products could not be loaded: ")+msg));}
        }).start();
    }
    private String tr(String a,String b){return "en".equals(prefs.getString("lang","tr"))?b:a;}
    private void showLoginRequired(){
        products.removeAllViews();LinearLayout c=card();add(products,c);
        add(c,text("Bulut hesabı gerekli",18,TEXT,true));gap(c,8);
        add(c,text("Pazar araştırma listenizi bulutta saklamak ve AI analizini kullanmak için ProfitLens hesabınızla giriş yapın.",13,MUTED,false));
        gap(c,12);add(c,button("Hesap ayarlarına git",ACCENT,()->{Intent i=new Intent(this,MainActivity.class);i.putExtra("open_tab","settings");startActivity(i);finish();}));
    }
    private void addProduct(){
        JSONObject current=session();if(current==null){showLoginRequired();return;}
        String url=productUrl.getText().toString().trim(),title=productTitle.getText().toString().trim();
        if(!url.startsWith("https://")){productUrl.setError("HTTPS ürün bağlantısı girin");return;}
        new Thread(()->{
            try{
                String access=refreshAccess(current);
                SupabaseApi.addTrackedProduct(access,url,title,prefs.getString("currency","TRY"));
                runOnUiThread(()->{productUrl.setText("");productTitle.setText("");toast("Ürün takibe eklendi.");loadProducts();});
            }catch(Exception e){String msg=e.getMessage()==null?"":e.getMessage();runOnUiThread(()->showError(msg));}
        }).start();
    }
    private void renderProducts(){
        products.removeAllViews();
        if(items.length()==0){LinearLayout empty=card();add(products,empty);add(empty,text("Henüz takip edilen ürün yok.",17,TEXT,true));add(empty,text("İlk ürün bağlantınızı yukarıdan ekleyin.",13,MUTED,false));return;}
        for(int i=0;i<items.length();i++){
            JSONObject product=items.optJSONObject(i);if(product==null)continue;
            final JSONObject selected=product;
            LinearLayout c=card();add(products,c);gap(products,10);
            String title=product.optString("title");if(title.isEmpty())title=product.optString("marketplace","Ürün")+" ürünü";
            add(c,text(title,16,TEXT,true));gap(c,4);
            add(c,text(product.optString("marketplace").toUpperCase(Locale.ROOT)+"  ·  "+product.optString("currency","TRY"),10,ACCENT,true));
            TextView url=text(product.optString("product_url"),11,MUTED,false);url.setMaxLines(2);add(c,url);
            gap(c,10);LinearLayout actions=row();add(c,actions);
            actions.addView(button("AI kârlılık analizi",ACCENT,()->showAnalysisForm(selected)),new LinearLayout.LayoutParams(0,-2,1));
            actions.addView(new View(this),new LinearLayout.LayoutParams(dp(6),1));
            actions.addView(button("Fiyat geçmişi",0xff29324f,()->showHistory(selected)),new LinearLayout.LayoutParams(dp(104),-2));
            actions.addView(new View(this),new LinearLayout.LayoutParams(dp(6),1));
            actions.addView(button("Sil",0xff3a2637,()->deleteProduct(selected)),new LinearLayout.LayoutParams(dp(58),-2));
        }
    }
    private void deleteProduct(JSONObject product){
        JSONObject current=session();if(current==null)return;
        new AlertDialog.Builder(this).setTitle("Takipten çıkar").setMessage("Bu ürün takip listenizden silinsin mi?")
            .setNegativeButton("Vazgeç",null).setPositiveButton("Sil",(d,w)->new Thread(()->{
                try{SupabaseApi.deleteTrackedProduct(refreshAccess(current),product.optString("id"));runOnUiThread(()->loadProducts());}
                catch(Exception e){runOnUiThread(()->showError(e.getMessage()));}
            }).start()).show();
    }
    private EditText dialogField(LinearLayout box,String hint,boolean numeric){
        EditText e=field(hint,numeric);add(box,e);gap(box,6);return e;
    }
    private void showHistory(JSONObject product){
        JSONObject current=session();if(current==null){showLoginRequired();return;}
        new Thread(()->{
            try{
                String access=refreshAccess(current);
                JSONObject response=SupabaseApi.productObservations(access,product.optString("id"));
                JSONArray observations=response.optJSONArray("observations");
                StringBuilder b=new StringBuilder();
                if(observations==null||observations.length()==0)b.append("Henüz fiyat gözlemi kaydedilmedi. AI analizinde rakip fiyatı eklediğinizde burada geçmiş oluşur.");
                else for(int i=0;i<observations.length();i++){
                    JSONObject o=observations.optJSONObject(i);if(o==null)continue;
                    b.append(o.optString("marketplace")).append("  ·  ")
                        .append(String.format(Locale.US,"%.2f %s",o.optDouble("price"),o.optString("currency","TRY"))).append("\\n")
                        .append(o.optString("observed_at")).append("\\n");
                    if(!o.optString("source_url").isEmpty())b.append(o.optString("source_url")).append("\\n");
                    b.append("\\n");
                }
                String report=b.toString();
                runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Rakip fiyat geçmişi").setMessage(report).setPositiveButton("Kapat",null).show());
            }catch(Exception e){String msg=e.getMessage()==null?"":e.getMessage();runOnUiThread(()->showError("Fiyat geçmişi yüklenemedi: "+msg));}
        }).start();
    }
    private void showAnalysisForm(JSONObject product){
        String currency=product.optString("currency","TRY");
        LinearLayout box=column();box.setPadding(dp(4),dp(4),dp(4),dp(4));
        EditText currentPrice=dialogField(box,"Mevcut satış fiyatı ("+currency+", isteğe bağlı)",true);
        EditText cost=dialogField(box,"Alış maliyeti ("+currency+")",true);
        EditText commission=dialogField(box,"Komisyon (%)",true);
        EditText shipping=dialogField(box,"Kargo gideri ("+currency+")",true);
        EditText advertising=dialogField(box,"Reklam gideri ("+currency+")",true);
        EditText tax=dialogField(box,"Vergi payı (%)",true);
        EditText other=dialogField(box,"Diğer giderler ("+currency+")",true);
        EditText reserve=dialogField(box,"İade / rezerv payı ("+currency+")",true);
        EditText target=dialogField(box,"Hedef net marj (%)",true);
        EditText competitors=field("Rakip gözlemleri: her satır Pazaryeri | fiyat | https://ürün-linki",false);
        competitors.setSingleLine(false);competitors.setMinLines(3);competitors.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);add(box,competitors);
        new AlertDialog.Builder(this).setTitle("AI ürün analizi").setView(box)
            .setNegativeButton("Vazgeç",null).setPositiveButton("Analizi başlat",(d,w)->{
                try{
                    JSONObject input=new JSONObject();input.put("product_id",product.optString("id"));
                    input.put("current_price",value(currentPrice));input.put("cost",value(cost));
                    input.put("commission",value(commission));input.put("shipping",value(shipping));
                    input.put("advertising",value(advertising));input.put("tax",value(tax));
                    input.put("other_costs",value(other));input.put("reserve",value(reserve));
                    input.put("target_margin",value(target));
                    JSONArray observations=new JSONArray();
                    for(String line:competitors.getText().toString().split("\\r?\\n")){
                        String[] parts=line.split("\\|",3);if(parts.length<2)continue;
                        JSONObject observation=new JSONObject();observation.put("marketplace",parts[0].trim());
                        observation.put("price",Double.parseDouble(parts[1].trim().replace(",",".")));
                        if(parts.length==3&&!parts[2].trim().isEmpty())observation.put("url",parts[2].trim());
                        observations.put(observation);
                    }
                    input.put("competitors",observations);input.put("currency",currency);runAnalysis(input);
                }catch(Exception e){showError("Analiz bilgilerini kontrol edin. "+e.getMessage());}
            }).show();
    }
    private double value(EditText e){String s=e.getText().toString().trim().replace(",",".");return s.isEmpty()?0:Double.parseDouble(s);}
    private void runAnalysis(JSONObject input){
        JSONObject current=session();if(current==null){showLoginRequired();return;}
        toast("AI analizi hazırlanıyor...");
        new Thread(()->{
            try{
                JSONObject response=SupabaseApi.analyzeProduct(refreshAccess(current),input);
                JSONObject report=response.optJSONObject("report");
                runOnUiThread(()->showReport(report,response.optString("model")));
            }catch(Exception e){String msg=e.getMessage()==null?"":e.getMessage();runOnUiThread(()->showError(msg));}
        }).start();
    }
    private void showReport(JSONObject report,String model){
        if(report==null){showError("AI raporu boş döndü.");return;}
        StringBuilder b=new StringBuilder();
        b.append(report.optString("summary")).append("\n\n");
        b.append("Pazar konumu: ").append(report.optString("market_position","Belirlenemedi")).append("\n");
        if(!report.isNull("recommended_price"))b.append("Piyasa önerisi: ").append(report.opt("recommended_price")).append("\n");
        if(!report.isNull("minimum_target_price"))b.append("Hedef marj taban fiyatı: ").append(report.opt("minimum_target_price")).append("\n");
        if(!report.isNull("estimated_net_profit"))b.append("Mevcut fiyatta tahmini net katkı: ").append(report.opt("estimated_net_profit")).append("\n");
        if(!report.isNull("estimated_net_margin"))b.append("Net marj: ").append(report.opt("estimated_net_margin")).append("%\n");
        b.append("\nKanıt kalitesi: ").append(report.optString("evidence_quality","Belirtilmedi"));
        appendArray(b,"Fırsatlar",report.optJSONArray("opportunities"));
        appendArray(b,"Riskler",report.optJSONArray("risks"));
        appendArray(b,"Sonraki adımlar",report.optJSONArray("next_actions"));
        b.append("\n\nModel: ").append(model);
        new AlertDialog.Builder(this).setTitle("ProfitLens AI raporu").setMessage(b.toString())
            .setPositiveButton("Kapat",null).show();
    }
    private void appendArray(StringBuilder b,String title,JSONArray a){
        if(a==null||a.length()==0)return;b.append("\n\n").append(title).append(":");
        for(int i=0;i<a.length();i++)b.append("\n• ").append(a.optString(i));
    }
    private void showError(String message){new AlertDialog.Builder(this).setTitle("İşlem tamamlanamadı").setMessage(message).setPositiveButton("Kapat",null).show();}
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_SHORT).show();}
}
