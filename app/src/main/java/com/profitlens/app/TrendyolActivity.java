package com.profitlens.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Locale;

public class TrendyolActivity extends Activity {
    private static final int BG=0xff09111f,SURFACE=0xff141f31,TEXT=0xfff1f5ff,MUTED=0xff9baac2,ACCENT=0xff8b7cff;
    private AuthStore authStore;
    private EditText supplierId,apiKey,apiSecret;
    private TextView status;
    private LinearLayout root;
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private void add(LinearLayout p,View v){p.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    private void gap(LinearLayout p,int n){p.addView(new View(this),new LinearLayout.LayoutParams(1,dp(n)));}
    private TextView label(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
    private LinearLayout card(){LinearLayout c=column();c.setBackground(shape(SURFACE,18));c.setPadding(dp(16),dp(16),dp(16),dp(16));c.setElevation(dp(8));return c;}
    private TextView button(String s,int color,Runnable action){TextView v=label(s,14,TEXT,true);v.setGravity(Gravity.CENTER);v.setPadding(dp(12),dp(13),dp(12),dp(13));v.setBackground(shape(color,12));v.setOnClickListener(w->action.run());return v;}
    private EditText field(String hint,int type){EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setHint(hint);e.setInputType(type);e.setBackground(shape(0xff202c41,10));e.setPadding(dp(12),dp(10),dp(12),dp(10));e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);return e;}

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);authStore=new AuthStore(this);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);render();refreshConnection();
    }
    private void render(){
        ScrollView scroll=new ScrollView(this);root=column();root.setBackgroundColor(BG);root.setPadding(dp(18),dp(18),dp(18),dp(24));scroll.addView(root);setContentView(scroll);
        add(root,label("Trendyol Satıcı Entegrasyonu",23,TEXT,true));gap(root,6);
        add(root,label("RESMÎ PARTNER API  ·  SALT OKUNUR VERİ",10,ACCENT,true));gap(root,16);
        LinearLayout info=card();add(root,info);
        add(info,label("Güvenli mağaza bağlantısı",17,TEXT,true));gap(info,7);
        add(info,label("Trendyol Supplier ID, API Key ve API Secret bilgileri sunucuya TLS üzerinden gönderilir ve sunucuda AES-256-GCM ile şifrelenir. Uygulamanın yerel depolamasına yazılmaz. Bu ekran yalnızca mağazanızın kendi ürün ve siparişlerini okur; fiyat/stok güncellemesi veya sipariş üzerinde değişiklik yapmaz.",13,MUTED,false));
        gap(root,14);
        LinearLayout credentials=card();add(root,credentials);
        add(credentials,label("Entegrasyon bilgileri",17,TEXT,true));gap(credentials,8);
        supplierId=field("Supplier ID / Satıcı ID",InputType.TYPE_CLASS_NUMBER);
        apiKey=field("API Key",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        apiSecret=field("API Secret",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        add(credentials,supplierId);gap(credentials,8);add(credentials,apiKey);gap(credentials,8);add(credentials,apiSecret);gap(credentials,10);
        add(credentials,button("Bağlantıyı güvenli kaydet",ACCENT,()->connect()));
        gap(root,14);
        LinearLayout connected=card();add(root,connected);
        add(connected,label("Mağaza verileri",17,TEXT,true));gap(connected,8);
        status=label("Bağlantı durumu kontrol ediliyor...",13,MUTED,false);add(connected,status);gap(connected,10);
        add(connected,button("Mağazamdaki onaylı ürünleri getir",0xff29324f,()->fetchProducts()));
        gap(connected,8);add(connected,button("Son 7 günlük sipariş özetini getir",0xff29324f,()->fetchOrders()));
        gap(connected,8);add(connected,button("Bağlantıyı kaldır ve anahtarları sil",0xff3a2637,()->disconnect()));
        gap(root,12);add(root,label("Trendyol API erişimi yalnızca yetkili satıcı hesabının kendi mağaza verilerini sağlar. Rakip satıcıların fiyatları bu API ile alınamaz. Sipariş sorgusu Trendyol Order V2 uç noktasını kullanır; ürün listesi Product V2 onaylı ürün uç noktasından alınır.",12,MUTED,false));
    }
    private JSONObject current(){return authStore.load();}
    private String freshAccess(JSONObject current)throws Exception{
        JSONObject fresh=SupabaseApi.refresh(current.getString("refresh"));
        String access=fresh.getString("access_token"),refresh=fresh.optString("refresh_token",current.getString("refresh"));
        JSONObject user=fresh.optJSONObject("user");String uid=user==null?current.getString("user_id"):user.optString("id",current.getString("user_id"));
        authStore.save(access,refresh,uid,current.optString("email"));return access;
    }
    private void withSession(java.util.function.BiConsumer<String,Exception> action){
        JSONObject s=current();if(s==null){showError("Önce ProfitLens hesabınızla giriş yapın.");return;}
        new Thread(()->{try{String access=freshAccess(s);action.accept(access,null);}catch(Exception e){action.accept(null,e);}}).start();
    }
    private void refreshConnection(){
        withSession((access,error)->{
            if(error!=null){runOnUiThread(()->status.setText("Oturum yenilenemedi."));return;}
            try{
                JSONObject data=SupabaseApi.trendyolConnection(access);
                runOnUiThread(()->status.setText(data.optBoolean("connected")?
                    "Bağlı mağaza ID: "+data.optString("supplier_id"):"Henüz bir Trendyol mağazası bağlanmadı."));
            }catch(Exception e){runOnUiThread(()->status.setText("Bağlantı bilgisi okunamadı."));}
        });
    }
    private void connect(){
        String seller=supplierId.getText().toString().trim(),key=apiKey.getText().toString().trim(),secret=apiSecret.getText().toString().trim();
        if(!seller.matches("\\d{1,20}")||key.length()<8||secret.length()<8){showError("Supplier ID ve API bilgilerini kontrol edin.");return;}
        withSession((access,error)->{
            if(error!=null){runOnUiThread(()->showError("Oturum yenilenemedi."));return;}
            try{
                SupabaseApi.connectTrendyol(access,seller,key,secret);
                runOnUiThread(()->{apiKey.setText("");apiSecret.setText("");status.setText("Trendyol mağazası güvenli şekilde bağlandı: "+seller);toast("Bağlantı kaydedildi.");});
            }catch(Exception e){String msg=e.getMessage()==null?"":e.getMessage();runOnUiThread(()->showError("Bağlantı kurulamadı: "+msg));}
        });
    }
    private void disconnect(){
        new AlertDialog.Builder(this).setTitle("Trendyol bağlantısını kaldır")
            .setMessage("Şifrelenmiş API bilgileri sunucudan silinecek. Devam edilsin mi?")
            .setNegativeButton("Vazgeç",null).setPositiveButton("Kaldır",(d,w)->withSession((access,error)->{
                if(error!=null){runOnUiThread(()->showError("Oturum yenilenemedi."));return;}
                try{SupabaseApi.disconnectTrendyol(access);runOnUiThread(()->{status.setText("Bağlantı kaldırıldı.");toast("API bilgileri silindi.");});}
                catch(Exception e){runOnUiThread(()->showError("Bağlantı kaldırılamadı."));}
            })).show();
    }
    private void fetchOrders(){
        withSession((access,error)->{
            if(error!=null){runOnUiThread(()->showError("Oturum yenilenemedi."));return;}
            try{
                long end=System.currentTimeMillis(),start=end-7L*24*60*60*1000;
                JSONObject data=SupabaseApi.trendyolOrders(access,start,end);JSONArray orders=data.optJSONArray("orders");
                double total=0;java.util.HashMap<String,Integer> states=new java.util.HashMap<>();
                if(orders!=null)for(int i=0;i<orders.length();i++){JSONObject o=orders.optJSONObject(i);if(o==null)continue;total+=o.optDouble("total_price",0);String state=o.optString("status","Bilinmiyor");states.put(state,states.getOrDefault(state,0)+1);}
                String message="Paket sayısı: "+data.optInt("count")+"\nToplam satış tutarı: "+String.format(Locale.US,"%.2f",total)+" TRY\nDurum dağılımı: "+states+
                    (data.optBoolean("truncated")?"\nNot: Sonuç 10.000 kayıt erişim penceresiyle sınırlı.":"");
                runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Trendyol · Son 7 gün").setMessage(message).setPositiveButton("Kapat",null).show());
            }catch(Exception e){String msg=e.getMessage()==null?"":e.getMessage();runOnUiThread(()->showError("Sipariş verisi alınamadı: "+msg));}
        });
    }
    private void fetchProducts(){
        withSession((access,error)->{
            if(error!=null){runOnUiThread(()->showError("Oturum yenilenemedi."));return;}
            try{
                JSONObject data=SupabaseApi.trendyolProducts(access);JSONArray products=data.optJSONArray("products");StringBuilder b=new StringBuilder("Onaylı ürün sayısı: "+data.optInt("count")+"\n\n");
                if(products!=null)for(int i=0;i<Math.min(40,products.length());i++){
                    JSONObject p=products.optJSONObject(i);if(p==null)continue;
                    b.append(p.optString("title",p.optString("barcode","Ürün"))).append("\nBarkod: ").append(p.optString("barcode","—"));
                    b.append("\nFiyat: ").append(p.opt("sale_price")).append(" TRY  ·  Stok: ").append(p.opt("stock_quantity")).append("\n\n");
                }
                if(data.optBoolean("truncated"))b.append("Liste ilk 1.000 ürünle sınırlandırıldı.");
                String message=b.toString();runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Trendyol · Mağaza ürünleri").setMessage(message).setPositiveButton("Kapat",null).show());
            }catch(Exception e){String msg=e.getMessage()==null?"":e.getMessage();runOnUiThread(()->showError("Ürün listesi alınamadı: "+msg));}
        });
    }
    private void showError(String m){new AlertDialog.Builder(this).setTitle("İşlem tamamlanamadı").setMessage(m).setPositiveButton("Kapat",null).show();}
    private void toast(String m){Toast.makeText(this,m,Toast.LENGTH_SHORT).show();}
}
