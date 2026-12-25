package com.profitlens.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.OutputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.UUID;

public class MainActivity extends Activity {
    static final int BG=0xfff5f6fb, WHITE=0xffffffff, INK=0xff19233b, MUTED=0xff65718a,
        PRIMARY=0xff4f46e5, DARK=0xff29246e, LIGHT=0xffeeedff, GREEN=0xff087f65, RED=0xffb42335;
    static final int EXPORT=10, IMPORT=11;
    SharedPreferences prefs;
    AuthStore authStore;
    EditText cloudEmail, cloudPassword;
    LinearLayout root, body, nav;
    ScrollView scroll;
    TextView result, marginView, targetView, detail, heroCaption;
    SegmentBar bar;
    EditText name, cost, price, fee, shipping, extra, reserve, target;
    JSONArray records;
    JSONObject deletedIds;
    String currency, lang, tab="calc", editing=null, editingCurrency=null;
    boolean updating=false, syncInProgress=false;
    long localRevision=0;

    String tr(String a,String b){return "en".equals(lang)?b:a;}
    int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+0.5f);}
    GradientDrawable bg(int color,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView label(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
    void pad(View v,int n){v.setPadding(dp(n),dp(n),dp(n),dp(n));}
    void gap(LinearLayout l,int n){l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(n)));}
    void add(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    TextView button(String text,int color,int textColor,Runnable action){
        TextView v=label(text,15,textColor,true);v.setGravity(Gravity.CENTER);v.setBackground(bg(color,13));v.setMinHeight(dp(48));v.setPadding(dp(12),dp(8),dp(12),dp(8));v.setOnClickListener(w->action.run());return v;
    }
    LinearLayout card(){LinearLayout l=column();l.setBackground(bg(WHITE,20));pad(l,18);return l;}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("profitlens",MODE_PRIVATE);
        authStore=new AuthStore(this);
        currency=prefs.getString("currency","TRY");lang=prefs.getString("lang","tr");
        try{records=new JSONArray(prefs.getString("records","[]"));}catch(Exception e){records=new JSONArray();}
        try{deletedIds=new JSONObject(prefs.getString("deleted_ids","{}"));}catch(Exception e){deletedIds=new JSONObject();}
        if(state!=null){tab=state.getString("tab","calc");editing=state.getString("editing");}
        render();
    }
    @Override protected void onResume(){
        super.onResume();
        if(authStore!=null && authStore.load()!=null){
            long last=prefs.getLong("last_sync_at",0L);
            if(System.currentTimeMillis()-last>15L*60L*1000L) syncCloud(true);
        }
    }
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("tab",tab);b.putString("editing",editing);}
    void persist(){prefs.edit().putString("records",records.toString()).putString("deleted_ids",deletedIds.toString()).putString("currency",currency).putString("lang",lang).apply();}
    void render(){
        root=column();root.setBackgroundColor(BG);setContentView(root);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(WHITE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());
                v.setPadding(i.left,i.top,i.right,i.bottom);return WindowInsets.CONSUMED;
            }
            return insets;
        });
        LinearLayout header=row();header.setPadding(dp(20),dp(12),dp(20),dp(12));
        TextView mark=label("▥",24,WHITE,true);mark.setGravity(Gravity.CENTER);mark.setBackground(bg(PRIMARY,13));header.addView(mark,dp(43),dp(43));
        LinearLayout titles=column();titles.setPadding(dp(11),0,0,0);
        add(titles,label("ProfitLens",21,INK,true));add(titles,label(tr("Satış kârı analizörü","Sales profit analyzer"),12,MUTED,false));
        header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        add(root,header);
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        body=column();body.setPadding(dp(18),dp(8),dp(18),dp(24));scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        nav=row();nav.setBackgroundColor(WHITE);nav.setPadding(dp(8),dp(7),dp(8),dp(7));add(root,nav);
        if(tab.equals("calc")) calculator();else if(tab.equals("saved")) saved();else settings();
        navigation();
    }
    void navigation(){
        nav.removeAllViews();
        String[] ids={"calc","saved","settings"};
        String[] titles={tr("Hesapla","Calculate"),tr("Kayıtlar","Saved"),tr("Ayarlar","Settings")};
        String[] icons={"◈","▤","⚙"};
        for(int i=0;i<3;i++){
            String id=ids[i];LinearLayout item=column();item.setGravity(Gravity.CENTER);item.setPadding(0,dp(5),0,dp(5));
            if(tab.equals(id))item.setBackground(bg(LIGHT,13));
            add(item,center(icons[i],21,tab.equals(id)?PRIMARY:MUTED,true));
            add(item,center(titles[i],12,tab.equals(id)?PRIMARY:MUTED,true));
            item.setOnClickListener(v->{hideKeyboard();tab=id;render();});
            nav.addView(item,new LinearLayout.LayoutParams(0,-2,1));
        }
    }
    TextView center(String s,int size,int color,boolean bold){TextView v=label(s,size,color,bold);v.setGravity(Gravity.CENTER);return v;}
    void hideKeyboard(){View v=getCurrentFocus();if(v!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(),0);}
    String activeCurrency(){return editing!=null&&editingCurrency!=null?editingCurrency:currency;}
    String money(double n){NumberFormat f=NumberFormat.getCurrencyInstance("tr".equals(lang)?Locale.forLanguageTag("tr-TR"):Locale.US);f.setCurrency(java.util.Currency.getInstance(activeCurrency()));f.setMaximumFractionDigits(2);return f.format(n);}
    String pct(double n){return String.format("tr".equals(lang)?Locale.forLanguageTag("tr-TR"):Locale.US,"%.1f%%",n);}
    void calculator(){
        add(body,label(editing==null?tr("Kâr hesaplayıcı","Profit calculator"):tr("Kaydı düzenle","Edit record"),27,INK,true));
        add(body,label(tr("Her satışta elinizde kalan tutarı hesaplayın.","Calculate the amount left from each sale."),14,MUTED,false));gap(body,16);
        LinearLayout hero=column();hero.setBackground(bg(DARK,22));pad(hero,20);add(body,hero);
        add(hero,label(tr("TAHMİNİ SATIŞ KATKISI","ESTIMATED SALE CONTRIBUTION"),11,0xffc8c5ff,true));
        gap(hero,5);result=label("—",36,WHITE,true);add(hero,result);
        heroCaption=label(tr("Vergi ve genel giderler hariç","Excludes tax and overhead"),12,0xffd8d6ff,false);add(hero,heroCaption);
        gap(hero,14);bar=new SegmentBar();hero.addView(bar,new LinearLayout.LayoutParams(-1,dp(12)));
        gap(hero,5);add(hero,label(tr("Maliyet · Komisyon · Diğer giderler · Katkı","Cost · Commission · Other costs · Contribution"),11,0xffd8d6ff,false));
        gap(hero,12);LinearLayout pair=row();add(hero,pair);
        marginView=label("—",16,WHITE,true);targetView=label("—",16,WHITE,true);
        pair.addView(marginView,new LinearLayout.LayoutParams(0,-2,1));pair.addView(targetView,new LinearLayout.LayoutParams(0,-2,1));
        gap(body,16);LinearLayout form=card();add(body,form);
        add(form,label(tr("Ürün ve giderler","Product and costs"),19,INK,true));
        add(form,label(activeCurrency(),12,MUTED,false));gap(form,12);
        JSONObject old=find(editing);
        name=field(form,tr("Ürün adı","Product name"),old==null?"":old.optString("name"),false);
        cost=field(form,tr("Alış maliyeti","Product cost"),value(old,"cost","450"),true);
        price=field(form,tr("Satış fiyatı","Sale price"),value(old,"price","1000"),true);
        fee=field(form,tr("Komisyon (%)","Commission (%)"),value(old,"fee","15"),true);
        shipping=field(form,tr("Kargo gideri","Shipping cost"),value(old,"shipping","75"),true);
        extra=field(form,tr("Diğer giderler","Other costs"),value(old,"extra","50"),true);
        reserve=field(form,tr("İade payı / satış","Return allowance / sale"),value(old,"reserve","0"),true);
        target=field(form,tr("Hedef katkı marjı (%)","Target contribution margin (%)"),value(old,"target","25"),true);
        gap(form,8);detail=label("",13,MUTED,false);add(form,detail);gap(form,14);
        add(form,button(tr("Hesabı kaydet","Save calculation"),PRIMARY,WHITE,()->saveRecord()));
        if(editing!=null){gap(form,8);add(form,button(tr("Düzenlemeyi bırak","Cancel editing"),LIGHT,PRIMARY,()->{editing=null;render();}));}
        TextWatcher watch=new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){calculate();}
            public void afterTextChanged(Editable e){}
        };
        for(EditText e:new EditText[]{cost,price,fee,shipping,extra,reserve,target})e.addTextChangedListener(watch);
        calculate();
    }
    String value(JSONObject o,String key,String fallback){return o==null?fallback:o.optString(key,fallback);}
    EditText field(LinearLayout parent,String title,String value,boolean numeric){
        add(parent,label(title,13,INK,true));gap(parent,5);
        EditText e=new EditText(this);e.setTextSize(16);e.setTextColor(INK);e.setSingleLine(true);
        e.setInputType(numeric?InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setBackground(bg(BG,11));e.setPadding(dp(12),dp(9),dp(12),dp(9));e.setText(value);add(parent,e);gap(parent,11);return e;
    }
    double number(EditText e){try{return Double.parseDouble(e.getText().toString().trim().replace(',','.'));}catch(Exception ex){return 0;}}
    double contribution(){return ProfitMath.contribution(number(price),number(cost),number(fee),number(shipping),number(extra),number(reserve));}
    boolean valid(){return number(price)>0 && number(fee)>=0 && number(fee)<100 && number(target)>=0 && number(target)<100 &&
        number(cost)>=0 && number(shipping)>=0 && number(extra)>=0 && number(reserve)>=0 &&
        Double.isFinite(contribution());}
    void calculate(){
        if(result==null || cost==null || target==null)return;
        if(!valid()){result.setText("—");marginView.setText("—");targetView.setText("—");bar.update(0,0,0,0);detail.setText(tr("Tutarları ve yüzdeleri kontrol edin.","Check amounts and percentages."));return;}
        double p=number(price), c=contribution(), m=c/p*100, denominator=1-number(fee)/100-number(target)/100;
        result.setText(money(c));marginView.setText(String.format(Locale.ROOT,tr("Marj %s","Margin %s"),pct(m)));
        targetView.setText(String.format(Locale.ROOT,tr("Hedef %s","Target %s"),pct(number(target))));
        detail.setText(denominator>1e-10?tr("Hedef marj için fiyat  ","Price for target margin  ")+money(ProfitMath.targetPrice(number(cost),number(fee),number(shipping),number(extra),number(reserve),number(target))):tr("Bu komisyon ve hedef marj birlikte mümkün değil.","This fee and target margin cannot be combined."));
        bar.update(number(cost),p*number(fee)/100,number(shipping)+number(extra)+number(reserve),Math.max(0,c));
    }
    class SegmentBar extends View{
        Paint paint=new Paint(1);double[] parts={1,1,1,1};
        SegmentBar(){super(MainActivity.this);}
        void update(double a,double b,double c,double d){parts=new double[]{a,b,c,d};invalidate();}
        protected void onDraw(Canvas canvas){float w=getWidth(),h=getHeight(),x=0;double total=0;for(double p:parts)total+=p;if(total<=0)return;
            int[] colors={0xff9c97ff,0xfff5b95c,0xff8ca8e8,0xff59d6b0};
            for(int i=0;i<4;i++){float next=x+(float)(w*parts[i]/total);paint.setColor(colors[i]);canvas.drawRect(x,0,next,h,paint);x=next;}
        }
    }
    JSONObject find(String id){if(id==null)return null;for(int i=0;i<records.length();i++){JSONObject o=records.optJSONObject(i);if(o!=null&&id.equals(o.optString("id")))return o;}return null;}
    void saveRecord(){
        if(name.getText().toString().trim().isEmpty()){name.setError(tr("Ürün adı gerekli","Product name required"));return;}
        if(!valid()){toast(tr("Tutarları ve yüzdeleri kontrol edin.","Check amounts and percentages."));return;}
        try{
            JSONObject o=new JSONObject();o.put("id",editing==null?UUID.randomUUID().toString():editing);
            o.put("name",name.getText().toString().trim());o.put("currency",activeCurrency());o.put("date",System.currentTimeMillis());
            String[] keys={"cost","price","fee","shipping","extra","reserve","target"};EditText[] fields={cost,price,fee,shipping,extra,reserve,target};
            for(int i=0;i<keys.length;i++)o.put(keys[i],number(fields[i]));
            deletedIds.remove(o.optString("id"));
            localRevision++;
            JSONArray next=new JSONArray();for(int i=0;i<records.length();i++){JSONObject r=records.optJSONObject(i);if(r!=null&&!r.optString("id").equals(editing))next.put(r);}
            next.put(o);records=next;persist();editing=null;hideKeyboard();tab="saved";render();toast(tr("Hesap kaydedildi.","Calculation saved."));syncCloud(true);
        }catch(Exception e){toast(tr("Kayıt yapılamadı.","Could not save."));}
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    void saved(){
        add(body,label(tr("Kayıtlı hesaplar","Saved calculations"),27,INK,true));
        add(body,label(tr("Ürün hesaplarınızı karşılaştırın.","Compare your product calculations."),14,MUTED,false));gap(body,16);
        if(records.length()==0){LinearLayout c=card();add(body,c);add(c,label(tr("Henüz kayıt yok","No saved calculations yet"),20,INK,true));gap(c,10);add(c,label(tr("İlk ürününüzün kârını hesaplayıp kaydedin.","Calculate and save your first product."),15,MUTED,false));gap(c,14);add(c,button(tr("Hesaplayıcıya git","Open calculator"),PRIMARY,WHITE,()->{editing=null;tab="calc";render();}));return;}
        for(int i=records.length()-1;i>=0;i--){
            JSONObject o=records.optJSONObject(i);if(o==null)continue;
            LinearLayout c=card();add(body,c);gap(body,10);
            add(c,label(o.optString("name"),19,INK,true));double p=o.optDouble("price"),con=p*(1-o.optDouble("fee")/100)-o.optDouble("cost")-o.optDouble("shipping")-o.optDouble("extra")-o.optDouble("reserve");
            String unit=o.optString("currency",currency);
            add(c,label(String.format(Locale.US,"%.2f %s  ·  %s",con,unit,p>0?pct(con/p*100):"—"),19,con>=0?GREEN:RED,true));
            gap(c,10);LinearLayout actions=row();add(c,actions);
            actions.addView(button(tr("Düzenle","Edit"),LIGHT,PRIMARY,()->{editing=o.optString("id");editingCurrency=o.optString("currency",currency);tab="calc";render();}),new LinearLayout.LayoutParams(0,-2,1));
            actions.addView(new View(this),dp(8),1);
            actions.addView(button(tr("Sil","Delete"),BG,MUTED,()->confirmDelete(o)),new LinearLayout.LayoutParams(0,-2,1));
        }
    }
    void confirmDelete(JSONObject o){
        new AlertDialog.Builder(this).setTitle(tr("Kaydı sil","Delete record")).setMessage(tr("Bu hesap kalıcı olarak silinsin mi?","Permanently delete this calculation?"))
            .setNegativeButton(tr("Vazgeç","Cancel"),null).setPositiveButton(tr("Sil","Delete"),(d,w)->{
                String id=o.optString("id");
                for(int i=0;i<records.length();i++)if(records.optJSONObject(i)==o){records.remove(i);break;}
                try{deletedIds.put(id,System.currentTimeMillis());}catch(Exception ignored){}
                localRevision++;persist();render();syncCloud(true);
            }).show();
    }
    void settings(){
        add(body,label(tr("Ayarlar","Settings"),27,INK,true));gap(body,16);
        LinearLayout c=card();add(body,c);
        add(c,label(tr("Dil","Language"),16,INK,true));
        Spinner language=spinner(c,new String[]{"Türkçe","English"},lang.equals("en")?1:0);
        gap(c,14);add(c,label(tr("Para birimi","Currency"),16,INK,true));
        String[] codes={"TRY","USD","EUR","GBP"};int index=java.util.Arrays.asList(codes).indexOf(currency);
        Spinner currencies=spinner(c,codes,Math.max(0,index));gap(c,8);
        add(c,label(tr("Para birimi seçimi tutarları dönüştürmez. Kayıtlı hesapların para birimi korunur.","Changing currency does not convert amounts. Saved calculations retain their currency."),13,MUTED,false));
        gap(c,14);add(c,button(tr("Ayarları kaydet","Save settings"),PRIMARY,WHITE,()->{lang=language.getSelectedItemPosition()==1?"en":"tr";currency=codes[currencies.getSelectedItemPosition()];persist();render();toast(tr("Ayarlar kaydedildi.","Settings saved."));}));
        gap(body,16);LinearLayout cloud=card();add(body,cloud);
        add(cloud,label(tr("Hesap ve bulut senkronizasyonu","Account & cloud sync"),19,INK,true));
        JSONObject session=authStore.load();
        if(session==null){
            add(cloud,label(tr("Hesabınızla giriş yaparak hesaplarınızı cihazlar arasında eşitleyin.","Sign in to sync your calculations across devices."),13,MUTED,false));gap(cloud,10);
            cloudEmail=new EditText(this);cloudEmail.setSingleLine(true);cloudEmail.setHint(tr("E-posta adresi","Email address"));cloudEmail.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);add(cloud,cloudEmail);
            cloudPassword=new EditText(this);cloudPassword.setSingleLine(true);cloudPassword.setHint(tr("Şifre (en az 8 karakter)","Password (at least 8 characters)"));cloudPassword.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);add(cloud,cloudPassword);gap(cloud,10);
            add(cloud,button(tr("Giriş yap","Sign in"),PRIMARY,WHITE,()->authenticate(false)));
            gap(cloud,8);add(cloud,button(tr("Yeni hesap oluştur","Create account"),LIGHT,PRIMARY,()->authenticate(true)));
            gap(cloud,8);add(cloud,button(tr("Şifremi unuttum","Forgot password"),BG,MUTED,()->recoverPassword()));
        }else{
            add(cloud,label(tr("Bağlı hesap","Signed in"),12,MUTED,false));
            add(cloud,label(session.optString("email"),16,INK,true));gap(cloud,10);
            add(cloud,button(tr("Şimdi eşitle","Sync now"),PRIMARY,WHITE,()->syncCloud()));
            gap(cloud,8);add(cloud,button(tr("Oturumu kapat","Sign out"),BG,MUTED,()->signOut()));
        }
        gap(cloud,8);add(cloud,label(tr("Yerel kayıtlarınız silinmez. Bulut eşitlemesi yalnızca hesap kayıtlarını kopyalar.","Local records are never deleted. Cloud sync copies calculation records only."),12,MUTED,false));
        gap(body,16);LinearLayout backup=card();add(body,backup);
        add(backup,label(tr("Veriler","Data"),19,INK,true));add(backup,label(tr("Kayıtlar cihazda saklanır; bulut eşitlemesi isteğe bağlıdır. Yedek dosyanızı seçtiğiniz konuma kaydedebilirsiniz.","Records stay on this device by default; cloud sync is optional. Save a backup to a location you choose."),14,MUTED,false));
        gap(backup,12);add(backup,button(tr("JSON yedeği oluştur","Export JSON backup"),LIGHT,PRIMARY,()->exportFile(false)));
        gap(backup,8);add(backup,button(tr("CSV dışa aktar","Export CSV"),LIGHT,PRIMARY,()->exportFile(true)));
        gap(backup,8);add(backup,button(tr("Yedek içe aktar","Import backup"),BG,INK,()->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");startActivityForResult(i,IMPORT);
        }));
        gap(backup,8);add(backup,button(tr("Gizlilik politikası","Privacy policy"),BG,INK,()->
            new AlertDialog.Builder(this).setTitle(tr("ProfitLens Gizlilik Politikası","ProfitLens Privacy Policy"))
                .setMessage(tr("Yayıncı: Abdussamed Talha ASLAN\nİletişim: vektoryazilimtasarim@gmail.com\n\nÜrün adları ve hesaplar varsayılan olarak cihazda saklanır. İsteğe bağlı hesap ve bulut eşitleme kullanılırsa hesap kayıtları Supabase üzerinde kullanıcı bazlı erişim kurallarıyla saklanır. Oturum anahtarları Android Keystore ile şifrelenir; şifreler açık metin tutulmaz. Yerel kayıtları uygulamadan silebilirsiniz. Bulut verilerinin silinmesini istemek için destek adresine başvurun. Uygulamayı kaldırmak bulut verilerini otomatik silmez. Dışa aktarılan dosyalar seçtiğiniz konumda kalabilir.",
                    "Publisher: Abdussamed Talha ASLAN\nContact: vektoryazilimtasarim@gmail.com\n\nProduct names and calculations are stored on the device by default. If you choose account and cloud sync, calculation records are stored on Supabase with user-scoped access controls. Session tokens are encrypted with Android Keystore; passwords are not stored in plaintext. Contact support to request cloud data deletion. Uninstalling does not automatically delete cloud data. Exported files may remain at the selected location."))
                .setPositiveButton(tr("Kapat","Close"),null).show()));
        gap(body,16);add(body,label("ProfitLens · 1.0.0",12,MUTED,false));
    }
    void authenticate(boolean create){
        String email=cloudEmail==null?"":cloudEmail.getText().toString().trim();
        String password=cloudPassword==null?"":cloudPassword.getText().toString();
        if(!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()){toast(tr("Geçerli bir e-posta girin.","Enter a valid email address."));return;}
        if(password.length()<8){toast(tr("Şifre en az 8 karakter olmalı.","Password must be at least 8 characters."));return;}
        toast(tr("Hesap işlemi başlatıldı...","Account request started..."));
        new Thread(()->{try{
            JSONObject response=create?SupabaseApi.signUp(email,password):SupabaseApi.signIn(email,password);
            JSONObject user=response.optJSONObject("user");
            String access=response.optString("access_token"),refresh=response.optString("refresh_token");
            if(access.isEmpty()||refresh.isEmpty()){
                runOnUiThread(()->toast(tr("Kayıt isteği alındı. E-posta doğrulaması gerekiyorsa gelen kutunuzu kontrol edin.","Signup accepted. If email confirmation is required, check your inbox.")));
                return;
            }
            if(user==null)user=new JSONObject();
            String uid=user.optString("id"); if(uid.isEmpty())throw new Exception("User id missing");
            authStore.save(access,refresh,uid,email);
            runOnUiThread(()->{render();toast(tr("Giriş başarılı. Bulut eşitlemesi başlatılıyor.","Signed in. Cloud sync is starting."));syncCloud(true);});
        }catch(Exception e){String msg=e.getMessage()==null?"":e.getMessage();runOnUiThread(()->toast(tr("Hesap işlemi başarısız: ","Account request failed: ")+msg));}}).start();
    }
    void syncCloud(){syncCloud(false);}
    void syncCloud(boolean silent){
        JSONObject current=authStore.load();
        if(current==null){if(!silent)toast(tr("Önce giriş yapın.","Please sign in first."));return;}
        if(syncInProgress)return;
        syncInProgress=true;
        final long revision=localRevision;
        final JSONArray localCopy;
        final JSONObject localDeleted;
        try{localCopy=new JSONArray(records.toString());localDeleted=new JSONObject(deletedIds.toString());}
        catch(Exception e){syncInProgress=false;if(!silent)toast(tr("Yerel kayıtlar okunamadı.","Could not read local records."));return;}
        if(!silent)toast(tr("Bulut kayıtları eşitleniyor...","Syncing cloud records..."));
        new Thread(()->{
            try{
                JSONObject refreshed=SupabaseApi.refresh(current.getString("refresh"));
                String access=refreshed.getString("access_token");
                String refresh=refreshed.optString("refresh_token",current.getString("refresh"));
                JSONObject user=refreshed.optJSONObject("user");
                String uid=user==null?current.getString("user_id"):user.optString("id",current.getString("user_id"));
                authStore.save(access,refresh,uid,current.optString("email"));

                JSONArray remote=SupabaseApi.downloadRecords(access,uid);
                java.util.LinkedHashMap<String,JSONObject> merged=new java.util.LinkedHashMap<>();
                JSONObject tombstones=new JSONObject(localDeleted.toString());

                for(int i=0;i<remote.length();i++){
                    JSONObject row=remote.optJSONObject(i);if(row==null)continue;
                    String id=row.optString("record_id");
                    if(id.isEmpty())continue;
                    String deletedAt=row.optString("deleted_at","");
                    if(!deletedAt.isEmpty()&&!"null".equals(deletedAt)){
                        long stamp=parseIso(deletedAt);
                        if(stamp<=0)stamp=parseIso(row.optString("updated_at",""));
                        long old=tombstones.optLong(id,Long.MIN_VALUE);
                        if(stamp>old)tombstones.put(id,stamp);
                        merged.remove(id);
                    }else{
                        JSONObject payload=row.optJSONObject("payload");
                        if(payload==null||payload.length()==0)continue;
                        long remoteStamp=payload.optLong("date",parseIso(row.optString("updated_at","")));
                        long deletedStamp=tombstones.optLong(id,Long.MIN_VALUE);
                        if(remoteStamp>deletedStamp){tombstones.remove(id);merged.put(id,payload);}
                    }
                }

                for(int i=0;i<localCopy.length();i++){
                    JSONObject local=localCopy.optJSONObject(i);if(local==null)continue;
                    String id=local.optString("id");if(id.isEmpty())continue;
                    long localStamp=local.optLong("date",0L);
                    long deletedStamp=tombstones.optLong(id,Long.MIN_VALUE);
                    if(localStamp>deletedStamp){
                        tombstones.remove(id);
                        JSONObject remoteItem=merged.get(id);
                        if(remoteItem==null||localStamp>=remoteItem.optLong("date",0L))merged.put(id,local);
                    }else if(deletedStamp!=Long.MIN_VALUE){
                        merged.remove(id);
                    }
                }

                JSONArray result=new JSONArray();
                JSONArray rowsToUpload=new JSONArray();
                for(java.util.Map.Entry<String,JSONObject> entry:merged.entrySet()){
                    JSONObject item=entry.getValue();result.put(item);
                    JSONObject row=new JSONObject();
                    row.put("user_id",uid);row.put("record_id",entry.getKey());row.put("payload",item);
                    long stamp=item.optLong("date",System.currentTimeMillis());
                    row.put("updated_at",iso(stamp));row.put("deleted_at",JSONObject.NULL);
                    rowsToUpload.put(row);
                }
                java.util.Iterator<String> ids=tombstones.keys();
                while(ids.hasNext()){
                    String id=ids.next();long stamp=tombstones.optLong(id,0L);
                    JSONObject row=new JSONObject();
                    row.put("user_id",uid);row.put("record_id",id);row.put("payload",new JSONObject());
                    row.put("updated_at",iso(stamp));row.put("deleted_at",iso(stamp));
                    rowsToUpload.put(row);
                }
                SupabaseApi.uploadRows(access,rowsToUpload);
                runOnUiThread(()->{
                    syncInProgress=false;
                    prefs.edit().putLong("last_sync_at",System.currentTimeMillis()).apply();
                    if(revision==localRevision){
                        records=result;deletedIds=tombstones;persist();render();
                        if(!silent)toast(tr("Senkronizasyon tamamlandı.","Sync completed."));
                    }else{
                        if(!silent)toast(tr("Yeni değişiklikler bulundu; eşitleme tekrarlanıyor.","New changes detected; syncing again."));
                        syncCloud(true);
                    }
                });
            }catch(Exception e){
                String msg=e.getMessage()==null?"":e.getMessage();
                runOnUiThread(()->{
                    syncInProgress=false;
                    if(!silent)toast(tr("Senkronizasyon başarısız: ","Sync failed: ")+msg);
                });
            }
        }).start();
    }
    long parseIso(String value){
        try{return java.time.Instant.parse(value).toEpochMilli();}catch(Exception e){return 0L;}
    }
    String iso(long millis){return java.time.Instant.ofEpochMilli(Math.max(0L,millis)).toString();}
    void recoverPassword(){
        String email=cloudEmail==null?"":cloudEmail.getText().toString().trim();
        if(!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()){
            toast(tr("Önce geçerli e-posta adresinizi girin.","Enter your valid email address first."));return;
        }
        new Thread(()->{
            try{
                SupabaseApi.recoverPassword(email);
                runOnUiThread(()->toast(tr("E-posta hesabı için sıfırlama bağlantısı gönderildiyse gelen kutunuzu kontrol edin.","If a reset link was sent, check your inbox.")));
            }catch(Exception e){
                String msg=e.getMessage()==null?"":e.getMessage();
                runOnUiThread(()->toast(tr("Şifre sıfırlama isteği başarısız: ","Password reset request failed: ")+msg));
            }
        }).start();
    }
    void signOut(){
        JSONObject session=authStore.load();
        String access=session==null?"":session.optString("access","");
        authStore.clear();render();
        toast(tr("Oturum bu cihazda kapatıldı.","Signed out on this device."));
        if(session!=null&&!access.isEmpty())new Thread(()->{
            try{SupabaseApi.signOut(access);}
            catch(Exception first){
                try{
                    JSONObject refreshed=SupabaseApi.refresh(session.getString("refresh"));
                    String freshAccess=refreshed.optString("access_token","");
                    if(!freshAccess.isEmpty())SupabaseApi.signOut(freshAccess);
                }catch(Exception ignored){}
            }
        }).start();
    }
    Spinner spinner(LinearLayout c,String[] items,int selected){Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,items);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setSelection(selected);add(c,s);return s;}
    void exportFile(boolean csv){Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(csv?"text/csv":"application/json");i.putExtra(Intent.EXTRA_TITLE,csv?"profitlens.csv":"profitlens-backup.json");startActivityForResult(i,csv?EXPORT+2:EXPORT);}
    String csvCell(String s){if(s.matches("^[=+@\\-\\t\\r].*"))s="'"+s;return "\""+s.replace("\"","\"\"")+"\"";}
    String csv(){
        StringBuilder b=new StringBuilder("name,currency,cost,price,fee,shipping,extra,reserve,target\n");
        String[] keys={"name","currency","cost","price","fee","shipping","extra","reserve","target"};
        for(int i=0;i<records.length();i++){JSONObject o=records.optJSONObject(i);if(o==null)continue;for(int k=0;k<keys.length;k++){if(k>0)b.append(",");b.append(csvCell(o.optString(keys[k])));}b.append("\n");}return b.toString();
    }
    @Override protected void onActivityResult(int request,int resultCode,Intent data){
        super.onActivityResult(request,resultCode,data);if(resultCode!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();
        try{
            if(request==EXPORT||request==EXPORT+2){
                try(OutputStream out=getContentResolver().openOutputStream(uri)){out.write((request==EXPORT?records.toString(2):csv()).getBytes(StandardCharsets.UTF_8));}
                toast(tr("Dosya kaydedildi.","File saved."));
            }else if(request==IMPORT){
                String raw;try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(out.size()+n>5000000)throw new Exception();out.write(buf,0,n);}raw=out.toString("UTF-8");
                }
                JSONArray incoming=new JSONArray(raw);
                for(int i=0;i<incoming.length();i++){JSONObject o=incoming.getJSONObject(i);if(o.optString("name").trim().isEmpty()||!java.util.Arrays.asList("TRY","USD","EUR","GBP").contains(o.optString("currency")))throw new Exception();
                    for(String k:new String[]{"cost","price","fee","shipping","extra","reserve","target"}){double v=o.getDouble(k);if(!Double.isFinite(v)||v<0)throw new Exception();}
                    if(o.getDouble("price")<=0||o.getDouble("fee")>=100||o.getDouble("target")>=100)throw new Exception();
                }
                new AlertDialog.Builder(this).setTitle(tr("Yedeği yükle","Import backup")).setMessage(tr("Yedekteki hesaplar mevcut kayıtlara eklensin mi?","Add backup calculations to existing records?"))
                    .setNegativeButton(tr("Vazgeç","Cancel"),null).setPositiveButton(tr("Ekle","Add"),(d,w)->{
                        for(int i=0;i<incoming.length();i++){JSONObject o=incoming.optJSONObject(i);try{o.put("id",UUID.randomUUID().toString());records.put(o);}catch(Exception ignored){}}
                        localRevision++;persist();render();toast(tr("Yedek yüklendi.","Backup imported."));syncCloud(true);
                    }).show();
            }
        }catch(Exception e){toast(tr("Dosya işlenemedi.","Could not process file."));}
    }
}
