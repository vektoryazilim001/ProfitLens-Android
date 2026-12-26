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
import java.security.SecureRandom;
import java.security.MessageDigest;

public class MainActivity extends Activity {
    static final int BG=0xff09111f, SURFACE=0xff141f31, WHITE=0xffffffff, INK=0xfff1f5ff, MUTED=0xff9baac2,
        PRIMARY=0xff8b7cff, DARK=0xff171d3b, LIGHT=0xff292849, GREEN=0xff45d6a4, RED=0xffff7185;
    static final int EXPORT=10, IMPORT=11;
    SharedPreferences prefs, authPrefs;
    AuthStore authStore;
    EditText cloudEmail, cloudPassword;
    TextView authMessageView, authSubmitView, authLoginTab, authSignupTab, authHeadingView, authSubheadingView, authForgotView, authPasswordToggle, authGoogleView;
    boolean authSignupMode=false, authBusy=false, authPasswordVisible=false;
    LinearLayout root, body, nav;
    ScrollView scroll;
    TextView result, marginView, targetView, detail, heroCaption;
    SegmentBar bar;
    EditText name, cost, price, fee, shipping, advertising, tax, extra, reserve, target;
    TextView grossView, expensesView;
    String savedQuery="";
    int savedSortMode=0, savedFilterMode=0;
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
    LinearLayout card(){LinearLayout l=column();l.setBackground(bg(SURFACE,20));l.setElevation(dp(9));l.setTranslationZ(dp(1));pad(l,18);return l;}
    GradientDrawable gradient(int start,int end,float radius){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{start,end});d.setCornerRadius(dp(radius));return d;}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("profitlens",MODE_PRIVATE);
        authPrefs=getSharedPreferences("profitlens_auth",MODE_PRIVATE);
        authStore=new AuthStore(this);
        JSONObject existingSession=authStore.load();
        if(existingSession!=null)activateUserScope(existingSession.optString("user_id"));
        currency=prefs.getString("currency","TRY");lang=prefs.getString("lang","tr");
        try{records=new JSONArray(prefs.getString("records","[]"));}catch(Exception e){records=new JSONArray();}
        try{deletedIds=new JSONObject(prefs.getString("deleted_ids","{}"));}catch(Exception e){deletedIds=new JSONObject();}
        if(state!=null){tab=state.getString("tab","calc");editing=state.getString("editing");}
        else if(getIntent()!=null&&getIntent().hasExtra("open_tab"))tab=getIntent().getStringExtra("open_tab");
        if(authStore.load()==null) renderAuthScreen(); else render();
        handleAuthIntent(getIntent());
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        setIntent(intent);
        handleAuthIntent(intent);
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
    void activateUserScope(String userId){
        if(userId==null||userId.trim().isEmpty())return;
        SharedPreferences legacy=getSharedPreferences("profitlens",MODE_PRIVATE);
        SharedPreferences scoped=getSharedPreferences("profitlens_user_"+userId,MODE_PRIVATE);
        if(!legacy.getBoolean("legacy_data_migrated",false)){
            if(!scoped.contains("records")){
                scoped.edit()
                    .putString("records",legacy.getString("records","[]"))
                    .putString("deleted_ids",legacy.getString("deleted_ids","{}"))
                    .putString("currency",legacy.getString("currency","TRY"))
                    .putString("lang",legacy.getString("lang","tr"))
                    .apply();
            }
            legacy.edit().putBoolean("legacy_data_migrated",true).apply();
        }
        prefs=scoped;
        currency=prefs.getString("currency","TRY");lang=prefs.getString("lang","tr");
        try{records=new JSONArray(prefs.getString("records","[]"));}catch(Exception e){records=new JSONArray();}
        try{deletedIds=new JSONObject(prefs.getString("deleted_ids","{}"));}catch(Exception e){deletedIds=new JSONObject();}
    }

    void renderAuthScreen(){
        authBusy=false;authPasswordVisible=false;
        root=column();root.setBackground(gradient(0xff0b1425,0xff070d18,0));setContentView(root);
        getWindow().setStatusBarColor(0xff0b1425);getWindow().setNavigationBarColor(0xff070d18);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        ScrollView page=new ScrollView(this);page.setFillViewport(true);page.setClipToPadding(false);
        root.addView(page,new LinearLayout.LayoutParams(-1,-1));
        LinearLayout content=column();content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(22),dp(30),dp(22),dp(28));page.addView(content);
        gap(content,8);
        LinearLayout brand=row();brand.setGravity(Gravity.CENTER);
        TextView emblem=label("P",34,WHITE,true);emblem.setGravity(Gravity.CENTER);
        emblem.setBackground(gradient(0xffd8d2ff,0xff5144d7,22));emblem.setElevation(dp(18));
        brand.addView(emblem,new LinearLayout.LayoutParams(dp(66),dp(66)));
        LinearLayout brandWords=column();brandWords.setPadding(dp(13),0,0,0);
        add(brandWords,label("ProfitLens",31,INK,true));
        add(brandWords,label("SATIŞ ANALİZÖRÜ",10,0xffaaa1ff,true));
        brand.addView(brandWords);add(content,brand);
        gap(content,14);
        add(content,center(tr("Kârı görün. Veriye güvenin. Büyümeyi yönetin.","See profit. Trust the data. Manage growth."),14,MUTED,false));
        gap(content,22);
        LinearLayout preview=column();preview.setBackground(gradient(0xff242b59,0xff111c31,22));preview.setElevation(dp(10));pad(preview,18);
        LinearLayout previewTop=row();add(preview,previewTop);
        previewTop.addView(label("PERFORMANS ÖNİZLEMESİ",10,0xffd2ceff,true),new LinearLayout.LayoutParams(0,-2,1));
        add(previewTop,label("●  ANALİZ",10,GREEN,true));
        gap(preview,14);
        LinearLayout stats=row();add(preview,stats);
        LinearLayout statA=column(),statB=column();
        add(statA,label("NET KATKI",9,0xffb8c4df,true));add(statA,label("+24,8%",23,WHITE,true));
        add(statB,label("ÜRÜN EKONOMİSİ",9,0xffb8c4df,true));add(statB,label("OPTİMİZE",18,0xffb8e9df,true));
        stats.addView(statA,new LinearLayout.LayoutParams(0,-2,1));stats.addView(statB,new LinearLayout.LayoutParams(0,-2,1));
        gap(preview,12);
        LinearLayout chart=row();chart.setGravity(Gravity.BOTTOM);
        int[] heights={20,30,25,43,36,54,48,68,60,82};
        for(int h:heights){View line=new View(this);line.setBackground(bg(0xff8e82ff,4));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(h),1);lp.setMargins(dp(2),0,dp(2),0);chart.addView(line,lp);}
        add(preview,chart);gap(preview,10);
        add(preview,label("KÂR  ·  ANALİZ  ·  BÜYÜME",9,0xffc4c8e9,true));add(content,preview);
        gap(content,20);
        LinearLayout auth=column();auth.setBackground(bg(0xff121e30,24));auth.setElevation(dp(16));auth.setPadding(dp(20),dp(22),dp(20),dp(20));add(content,auth);
        add(auth,label(tr("HESABINIZA GÜVENLİ ERİŞİM","SECURE ACCOUNT ACCESS"),9,0xffa99fff,true));gap(auth,6);
        authHeadingView=label("",24,INK,true);add(auth,authHeadingView);
        authSubheadingView=label("",13,MUTED,false);add(auth,authSubheadingView);gap(auth,18);
        LinearLayout tabs=row();tabs.setBackground(bg(0xff0b1422,13));tabs.setPadding(dp(4),dp(4),dp(4),dp(4));add(auth,tabs);
        authLoginTab=label(tr("Giriş yap","Sign in"),13,WHITE,true);authLoginTab.setGravity(Gravity.CENTER);
        authSignupTab=label(tr("Hesap oluştur","Create account"),13,MUTED,true);authSignupTab.setGravity(Gravity.CENTER);
        tabs.addView(authLoginTab,new LinearLayout.LayoutParams(0,dp(42),1));tabs.addView(authSignupTab,new LinearLayout.LayoutParams(0,dp(42),1));
        authLoginTab.setOnClickListener(v->{authSignupMode=false;updateAuthMode();});
        authSignupTab.setOnClickListener(v->{authSignupMode=true;updateAuthMode();});
        gap(auth,17);
        add(auth,label(tr("E-POSTA ADRESİ","EMAIL ADDRESS"),10,0xffc7d0e2,true));gap(auth,6);
        cloudEmail=new EditText(this);cloudEmail.setSingleLine(true);cloudEmail.setTextSize(15);cloudEmail.setTextColor(INK);cloudEmail.setHintTextColor(0xff77869f);
        cloudEmail.setHint("ornek@eposta.com");cloudEmail.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        cloudEmail.setAutofillHints("emailAddress");cloudEmail.setPadding(dp(14),dp(13),dp(14),dp(13));cloudEmail.setBackground(bg(0xff0a1423,12));add(auth,cloudEmail);
        gap(auth,14);add(auth,label(tr("ŞİFRE","PASSWORD"),10,0xffc7d0e2,true));gap(auth,6);
        LinearLayout passwordWrap=row();passwordWrap.setBackground(bg(0xff0a1423,12));passwordWrap.setPadding(dp(4),0,dp(8),0);
        cloudPassword=new EditText(this);cloudPassword.setSingleLine(true);cloudPassword.setTextSize(15);cloudPassword.setTextColor(INK);cloudPassword.setHintTextColor(0xff77869f);
        cloudPassword.setHint(tr("En az 8 karakter","At least 8 characters"));cloudPassword.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        cloudPassword.setAutofillHints("password");cloudPassword.setPadding(dp(10),dp(13),dp(6),dp(13));cloudPassword.setBackgroundColor(0x00000000);
        passwordWrap.addView(cloudPassword,new LinearLayout.LayoutParams(0,-2,1));
        authPasswordToggle=label(tr("Göster","Show"),11,0xffb3aaff,true);authPasswordToggle.setGravity(Gravity.CENTER);
        passwordWrap.addView(authPasswordToggle,new LinearLayout.LayoutParams(dp(52),dp(46)));
        authPasswordToggle.setOnClickListener(v->{authPasswordVisible=!authPasswordVisible;cloudPassword.setInputType(InputType.TYPE_CLASS_TEXT|(authPasswordVisible?InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD:InputType.TYPE_TEXT_VARIATION_PASSWORD));cloudPassword.setSelection(cloudPassword.length());authPasswordToggle.setText(authPasswordVisible?tr("Gizle","Hide"):tr("Göster","Show"));});
        add(auth,passwordWrap);gap(auth,16);
        authSubmitView=button("",PRIMARY,WHITE,()->authenticate(authSignupMode));authSubmitView.setBackground(gradient(0xff7668ed,0xff39bfae,14));add(auth,authSubmitView);
        gap(auth,9);authGoogleView=button(tr("Google ile devam et","Continue with Google"),0xff1c2a40,INK,()->startGoogleSignIn());add(auth,authGoogleView);
        authForgotView=label(tr("Şifremi unuttum","Forgot password"),12,0xffb3aaff,true);authForgotView.setGravity(Gravity.CENTER);authForgotView.setPadding(0,dp(15),0,dp(8));add(auth,authForgotView);
        authForgotView.setOnClickListener(v->recoverPassword());
        authMessageView=label("",12,MUTED,false);authMessageView.setGravity(Gravity.CENTER);authMessageView.setPadding(dp(4),dp(8),dp(4),dp(2));add(auth,authMessageView);
        gap(content,14);
        add(content,center(tr("Güvenli oturum  ·  Kişisel verileriniz hesabınıza özeldir","Secure session  ·  Your personal data stays private to your account"),10,0xff7e8ca5,false));
        updateAuthMode();
    }
    void updateAuthMode(){
        if(authHeadingView==null)return;
        authHeadingView.setText(authSignupMode?tr("ProfitLens’e katılın","Join ProfitLens"):tr("Tekrar hoş geldiniz","Welcome back"));
        authSubheadingView.setText(authSignupMode?tr("Hesabınızı oluşturun ve kârlılığınızı yönetin.","Create your account and manage profitability."):tr("Kârlılık panelinize güvenle devam edin.","Securely continue to your profit dashboard."));
        authLoginTab.setBackground(authSignupMode?bg(0x00000000,11):bg(0xff34305f,11));
        authSignupTab.setBackground(authSignupMode?bg(0xff34305f,11):bg(0x00000000,11));
        authLoginTab.setTextColor(authSignupMode?MUTED:WHITE);authSignupTab.setTextColor(authSignupMode?WHITE:MUTED);
        authSubmitView.setText(authSignupMode?tr("Hesap oluştur  →","Create account  →"):tr("Giriş yap  →","Sign in  →"));
        authForgotView.setVisibility(authSignupMode?View.GONE:View.VISIBLE);
        if(authMessageView!=null){authMessageView.setText("");authMessageView.setTextColor(MUTED);}
    }
    void setAuthBusy(boolean busy){
        authBusy=busy;
        if(authSubmitView!=null){authSubmitView.setEnabled(!busy);authSubmitView.setAlpha(busy?0.65f:1f);authSubmitView.setText(busy?tr("Bağlanıyor…","Connecting…"):(authSignupMode?tr("Hesap oluştur  →","Create account  →"):tr("Giriş yap  →","Sign in  →")));}
        if(authGoogleView!=null){authGoogleView.setEnabled(!busy);authGoogleView.setAlpha(busy?0.65f:1f);}
    }
    void setAuthMessage(String message,boolean error){
        if(authMessageView!=null){authMessageView.setText(message);authMessageView.setTextColor(error?RED:0xff9fe3ce);}
    }

    void render(){
        root=column();root.setBackgroundColor(BG);setContentView(root);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(SURFACE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());
                v.setPadding(i.left,i.top,i.right,i.bottom);return WindowInsets.CONSUMED;
            }
            return insets;
        });
        LinearLayout header=row();header.setPadding(dp(20),dp(12),dp(20),dp(12));
        TextView mark=label("P",25,WHITE,true);mark.setGravity(Gravity.CENTER);mark.setBackground(gradient(0xffa397ff,0xff5144d7,14));mark.setElevation(dp(12));header.addView(mark,dp(46),dp(46));
        LinearLayout titles=column();titles.setPadding(dp(11),0,0,0);
        add(titles,label("ProfitLens",22,INK,true));add(titles,label(tr("SATIŞ ANALİZÖRÜ  ·  AKILLI KÂR PANELİ","SALES ANALYTICS  ·  SMART PROFIT PANEL"),10,MUTED,true));
        header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        add(root,header);
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        body=column();body.setPadding(dp(18),dp(8),dp(18),dp(24));scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        nav=row();nav.setBackgroundColor(SURFACE);nav.setPadding(dp(8),dp(7),dp(8),dp(7));add(root,nav);
        if(tab.equals("calc")) calculator();else if(tab.equals("saved")) saved();else settings();
        navigation();
    }
    void navigation(){
        nav.removeAllViews();
        String[] ids={"calc","saved","research","settings"};
        String[] titles={tr("Hesapla","Calculate"),tr("Kayıtlar","Saved"),tr("Pazar","Market"),tr("Ayarlar","Settings")};
        String[] icons={"◈","▤","⌕","⚙"};
        for(int i=0;i<ids.length;i++){
            String id=ids[i];LinearLayout item=column();item.setGravity(Gravity.CENTER);item.setPadding(0,dp(5),0,dp(5));
            if(tab.equals(id))item.setBackground(bg(LIGHT,13));
            add(item,center(icons[i],21,tab.equals(id)?PRIMARY:MUTED,true));
            add(item,center(titles[i],12,tab.equals(id)?PRIMARY:MUTED,true));
            item.setOnClickListener(v->{hideKeyboard();if("research".equals(id)){startActivity(new Intent(this,ResearchActivity.class));return;}tab=id;render();});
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
        LinearLayout hero=column();hero.setBackground(gradient(0xff292b68,0xff111b36,22));hero.setElevation(dp(14));hero.setTranslationZ(dp(2));pad(hero,20);add(body,hero);
        add(hero,label(tr("TAHMİNİ SATIŞ KATKISI","ESTIMATED SALE CONTRIBUTION"),11,0xffc8c5ff,true));
        gap(hero,5);result=label("—",36,WHITE,true);add(hero,result);
        heroCaption=label(tr("Girilen tüm giderlerden sonraki net katkı","Net contribution after all entered costs"),12,0xffd8d6ff,false);add(hero,heroCaption);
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
        fee=field(form,tr("Pazaryeri komisyonu (%)","Marketplace commission (%)"),value(old,"fee","15"),true);
        shipping=field(form,tr("Kargo gideri","Shipping cost"),value(old,"shipping","75"),true);
        advertising=field(form,tr("Reklam gideri","Advertising spend"),value(old,"advertising","0"),true);
        tax=field(form,tr("Vergi payı (%)","Tax rate (%)"),value(old,"tax","0"),true);
        extra=field(form,tr("Diğer işletme giderleri","Other operating costs"),value(old,"extra","50"),true);
        reserve=field(form,tr("İade / hasar payı","Returns / damage allowance"),value(old,"reserve","0"),true);
        target=field(form,tr("Hedef net katkı marjı (%)","Target net contribution margin (%)"),value(old,"target","25"),true);
        gap(form,8);
        LinearLayout metrics=row();add(form,metrics);
        grossView=label("Brüt kâr —",13,INK,true);expensesView=label("Toplam gider —",13,MUTED,true);
        metrics.addView(grossView,new LinearLayout.LayoutParams(0,-2,1));
        metrics.addView(expensesView,new LinearLayout.LayoutParams(0,-2,1));
        gap(form,8);detail=label("",13,MUTED,false);add(form,detail);gap(form,14);
        add(form,button(tr("Hesabı kaydet","Save calculation"),PRIMARY,WHITE,()->saveRecord()));
        if(editing!=null){gap(form,8);add(form,button(tr("Düzenlemeyi bırak","Cancel editing"),LIGHT,PRIMARY,()->{editing=null;render();}));}
        TextWatcher watch=new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){calculate();}
            public void afterTextChanged(Editable e){}
        };
        for(EditText e:new EditText[]{cost,price,fee,shipping,advertising,tax,extra,reserve,target})e.addTextChangedListener(watch);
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
    double contribution(){return ProfitMath.contribution(number(price),number(cost),number(fee),number(shipping),number(advertising),number(tax),number(extra),number(reserve));}
    boolean valid(){return number(price)>0 && number(fee)>=0 && number(fee)<100 && number(tax)>=0 && number(tax)<100 && number(target)>=0 && number(target)<100 &&
        number(cost)>=0 && number(shipping)>=0 && number(advertising)>=0 && number(extra)>=0 && number(reserve)>=0 &&
        Double.isFinite(contribution());}
    void calculate(){
        if(result==null || cost==null || target==null)return;
        if(!valid()){result.setText("—");marginView.setText("—");targetView.setText("—");grossView.setText(tr("Brüt kâr —","Gross profit —"));expensesView.setText(tr("Toplam gider —","Total expenses —"));bar.update(0,0,0,0);detail.setText(tr("Tutarları ve yüzdeleri kontrol edin.","Check amounts and percentages."));return;}
        double p=number(price), c=contribution(), m=c/p*100;
        double targetPrice=ProfitMath.targetPrice(number(cost),number(fee),number(shipping),number(advertising),number(tax),number(extra),number(reserve),number(target));
        double gross=ProfitMath.grossProfit(p,number(cost));
        double expenses=ProfitMath.totalExpenses(p,number(cost),number(fee),number(shipping),number(advertising),number(tax),number(extra),number(reserve));
        result.setText(money(c));marginView.setText(String.format(Locale.ROOT,tr("Net marj %s","Net margin %s"),pct(m)));
        targetView.setText(String.format(Locale.ROOT,tr("Hedef %s","Target %s"),pct(number(target))));
        grossView.setText(tr("Brüt kâr  ","Gross profit  ")+money(gross));
        expensesView.setText(tr("Toplam gider  ","Total expenses  ")+money(expenses));
        detail.setText(Double.isFinite(targetPrice)?tr("Hedef net marj için önerilen satış fiyatı  ","Suggested sale price for target net margin  ")+money(targetPrice):tr("Bu komisyon, vergi ve hedef marj birlikte mümkün değil.","This commission, tax and target margin combination is not feasible."));
        bar.update(number(cost),p*number(fee)/100,p*number(tax)/100+number(shipping)+number(advertising)+number(extra)+number(reserve),Math.max(0,c));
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
            String[] keys={"cost","price","fee","shipping","advertising","tax","extra","reserve","target"};EditText[] fields={cost,price,fee,shipping,advertising,tax,extra,reserve,target};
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
        add(body,label(tr("Kârlılığı arayın, sıralayın ve karşılaştırın.","Search, sort and compare profitability."),14,MUTED,false));gap(body,14);
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextColor(INK);search.setHintTextColor(MUTED);
        search.setHint(tr("Ürün adına göre ara...","Search product name..."));search.setText(savedQuery);
        search.setBackground(bg(SURFACE,13));search.setPadding(dp(14),dp(10),dp(14),dp(10));add(body,search);gap(body,8);
        Spinner sort=spinner(body,new String[]{tr("En yeni","Newest"),tr("En yüksek net kâr","Highest net profit"),tr("En yüksek marj","Highest margin"),tr("Ürün adı A–Z","Name A–Z")},savedSortMode);
        gap(body,8);
        Spinner filter=spinner(body,new String[]{tr("Tüm kayıtlar","All records"),tr("Kârlı kayıtlar","Profitable"),tr("Zarardaki kayıtlar","Loss-making"),tr("Net marj %20 ve üzeri","Net margin 20%+")},savedFilterMode);
        gap(body,12);LinearLayout list=column();add(body,list);renderSavedList(list);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){savedQuery=s.toString();renderSavedList(list);}public void afterTextChanged(Editable e){}});
        sort.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> p){}
            public void onItemSelected(android.widget.AdapterView<?> p,View v,int position,long id){if(savedSortMode!=position){savedSortMode=position;renderSavedList(list);}}
        });
        filter.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> p){}
            public void onItemSelected(android.widget.AdapterView<?> p,View v,int position,long id){if(savedFilterMode!=position){savedFilterMode=position;renderSavedList(list);}}
        });
    }
    void renderSavedList(LinearLayout list){
        list.removeAllViews();
        java.util.ArrayList<JSONObject> filtered=new java.util.ArrayList<>();
        for(int i=0;i<records.length();i++){
            JSONObject o=records.optJSONObject(i);
            if(o==null||!o.optString("name").toLowerCase(Locale.ROOT).contains(savedQuery.toLowerCase(Locale.ROOT)))continue;
            double contribution=recordContribution(o),margin=recordMargin(o);
            if(savedFilterMode==1&&contribution<0)continue;
            if(savedFilterMode==2&&contribution>=0)continue;
            if(savedFilterMode==3&&margin<20)continue;
            filtered.add(o);
        }
        if(savedSortMode==1)java.util.Collections.sort(filtered,(a,b)->Double.compare(recordContribution(b),recordContribution(a)));
        else if(savedSortMode==2)java.util.Collections.sort(filtered,(a,b)->Double.compare(recordMargin(b),recordMargin(a)));
        else if(savedSortMode==3)java.util.Collections.sort(filtered,(a,b)->a.optString("name").compareToIgnoreCase(b.optString("name")));
        else java.util.Collections.sort(filtered,(a,b)->Long.compare(b.optLong("date"),a.optLong("date")));
        if(filtered.isEmpty()){
            LinearLayout empty=card();add(list,empty);
            add(empty,label(records.length()==0?tr("Henüz kayıt yok","No saved calculations yet"):tr("Aramanızla eşleşen kayıt yok.","No matching calculations."),18,INK,true));
            add(empty,label(tr("Yeni hesap oluşturabilir veya arama ifadesini değiştirebilirsiniz.","Create a calculation or change your search."),13,MUTED,false));
            add(empty,button(tr("Hesaplayıcıya git","Open calculator"),PRIMARY,WHITE,()->{editing=null;tab="calc";render();}));
            return;
        }
        for(JSONObject o:filtered){
            LinearLayout c=card();add(list,c);gap(list,10);
            add(c,label(o.optString("name"),18,INK,true));
            double con=recordContribution(o),p=o.optDouble("price");String unit=o.optString("currency",currency);
            add(c,label(String.format(Locale.US,"%.2f %s  ·  %s",con,unit,p>0?pct(recordMargin(o)):"—"),19,con>=0?GREEN:RED,true));
            add(c,label(tr("Brüt kâr: ","Gross profit: ")+String.format(Locale.US,"%.2f %s",ProfitMath.grossProfit(p,o.optDouble("cost")),unit)
                +"   "+tr("Gider: ","Expenses: ")+String.format(Locale.US,"%.2f %s",p-con,unit),12,MUTED,false));
            gap(c,10);LinearLayout actions=row();add(c,actions);
            actions.addView(button(tr("Düzenle","Edit"),LIGHT,PRIMARY,()->{editing=o.optString("id");editingCurrency=o.optString("currency",currency);tab="calc";render();}),new LinearLayout.LayoutParams(0,-2,1));
            actions.addView(new View(this),dp(8),1);
            actions.addView(button(tr("Sil","Delete"),BG,MUTED,()->confirmDelete(o)),new LinearLayout.LayoutParams(0,-2,1));
        }
    }
    double recordContribution(JSONObject o){return ProfitMath.contribution(o.optDouble("price"),o.optDouble("cost"),o.optDouble("fee"),o.optDouble("shipping"),o.optDouble("advertising"),o.optDouble("tax"),o.optDouble("extra"),o.optDouble("reserve"));}
    double recordMargin(JSONObject o){double p=o.optDouble("price");return p>0?recordContribution(o)/p*100:Double.NEGATIVE_INFINITY;}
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
            gap(cloud,8);add(cloud,button(tr("Google ile devam et","Continue with Google"),LIGHT,PRIMARY,()->startGoogleSignIn()));
        }else{
            add(cloud,label(tr("Bağlı hesap","Signed in"),12,MUTED,false));
            add(cloud,label(session.optString("email"),16,INK,true));gap(cloud,10);
            add(cloud,button(tr("Şimdi eşitle","Sync now"),PRIMARY,WHITE,()->syncCloud()));
            gap(cloud,8);add(cloud,button(tr("Oturumu kapat","Sign out"),BG,MUTED,()->signOut()));
        }
        gap(cloud,8);add(cloud,label(tr("Yerel kayıtlarınız silinmez. Bulut eşitlemesi yalnızca hesap kayıtlarını kopyalar.","Local records are never deleted. Cloud sync copies calculation records only."),12,MUTED,false));
        gap(body,16);LinearLayout marketplace=card();add(body,marketplace);
        add(marketplace,label(tr("Pazaryeri entegrasyonları","Marketplace integrations"),19,INK,true));
        add(marketplace,label(tr("Trendyol satıcı hesabınızı güvenli bağlayın; kendi mağazanızın ürün ve sipariş verilerini görüntüleyin.","Securely connect your Trendyol seller account and view your own products and orders."),13,MUTED,false));
        gap(marketplace,10);add(marketplace,button(tr("Trendyol API ayarları","Trendyol API settings"),PRIMARY,WHITE,()->startActivity(new Intent(this,TrendyolActivity.class))));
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
        gap(body,16);add(body,label("ProfitLens · 1.1.0",12,MUTED,false));
    }
    void authenticate(boolean create){
        String email=cloudEmail==null?"":cloudEmail.getText().toString().trim();
        String password=cloudPassword==null?"":cloudPassword.getText().toString();
        if(!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()){toast(tr("Geçerli bir e-posta girin.","Enter a valid email address."));return;}
        if(password.length()<8){toast(tr("Şifre en az 8 karakter olmalı.","Password must be at least 8 characters."));return;}
        if(authBusy)return;
        setAuthBusy(true);setAuthMessage(tr("Hesabınız doğrulanıyor…","Verifying your account…"),false);
        new Thread(()->{try{
            String verifier="",challenge="";
            if(create){verifier=createVerifier();challenge=challengeFor(verifier);authPrefs.edit().putString("pkce_verifier",verifier).apply();}
            JSONObject response=create?SupabaseApi.signUp(email,password,challenge):SupabaseApi.signIn(email,password);
            JSONObject user=response.optJSONObject("user");
            String access=response.optString("access_token"),refresh=response.optString("refresh_token");
            if(access.isEmpty()||refresh.isEmpty()){
                runOnUiThread(()->{setAuthBusy(false);setAuthMessage(tr("Kayıt alındı. E-posta adresinize gönderilen doğrulama bağlantısını açın, ardından giriş yapın.","Account created. Open the verification link sent to your email, then sign in."),false);});
                return;
            }
            if(create)authPrefs.edit().remove("pkce_verifier").apply();
            if(user==null)user=new JSONObject();
            String uid=user.optString("id"); if(uid.isEmpty())throw new Exception("User id missing");
            authStore.save(access,refresh,uid,email);
            activateUserScope(uid);
            runOnUiThread(()->{authBusy=false;render();toast(tr("Giriş başarılı. Bulut eşitlemesi başlatılıyor.","Signed in. Cloud sync is starting."));syncCloud(true);});
        }catch(Exception e){String msg=e.getMessage()==null?"":e.getMessage();runOnUiThread(()->{setAuthBusy(false);setAuthMessage(tr("Giriş yapılamadı: ","Sign-in failed: ")+msg,true);});}}).start();
    }
    void syncCloud(){syncCloud(false);}
    void syncCloud(boolean silent){
        JSONObject current=authStore.load();
        if(current==null){if(!silent)toast(tr("Önce giriş yapın.","Please sign in first."));return;}
        if(syncInProgress)return;
        final String expectedUserId=current.optString("user_id","");
        if(expectedUserId.isEmpty()){if(!silent)toast(tr("Oturum bilgisi geçersiz.","The session is invalid."));return;}
        syncInProgress=true;
        final long revision=localRevision;
        final JSONArray localCopy;
        final JSONObject localDeleted;
        try{localCopy=new JSONArray(records.toString());localDeleted=new JSONObject(deletedIds.toString());}
        catch(Exception e){syncInProgress=false;if(!silent)toast(tr("Yerel kayıtlar okunamadı.","Could not read local records."));return;}
        if(!silent)toast(tr("Bulut kayıtları eşitleniyor...","Syncing cloud records..."));
        new Thread(()->{
            try{
                JSONObject refreshed=authStore.refreshSession();
                String access=refreshed.getString("access_token");
                JSONObject stored=authStore.load();
                if(stored==null||!expectedUserId.equals(stored.optString("user_id")))
                    throw new Exception("Account changed during synchronization");
                String uid=stored.getString("user_id");

                JSONArray remote=SupabaseApi.downloadRecords(access,uid);
                SyncMerger.Result mergeResult=SyncMerger.merge(localCopy,localDeleted,remote);
                JSONArray result=mergeResult.records;
                JSONObject tombstones=mergeResult.deletedIds;

                JSONArray rowsToUpload=new JSONArray();
                for(int i=0;i<result.length();i++){
                    JSONObject item=result.getJSONObject(i);
                    String recordId=item.optString("id");
                    if(recordId.isEmpty())continue;
                    JSONObject row=new JSONObject();
                    row.put("user_id",uid);row.put("record_id",recordId);row.put("payload",item);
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
                JSONObject beforeUpload=authStore.load();
                if(beforeUpload==null||!uid.equals(beforeUpload.optString("user_id")))
                    throw new Exception("Account changed before cloud upload");
                SupabaseApi.uploadRows(access,rowsToUpload);
                runOnUiThread(()->{
                    syncInProgress=false;
                    JSONObject active=authStore.load();
                    if(active==null||!uid.equals(active.optString("user_id"))){
                        if(active!=null)syncCloud(true);
                        return;
                    }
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
                    JSONObject active=authStore.load();
                    if(active!=null&&!expectedUserId.equals(active.optString("user_id"))){
                        syncCloud(true);
                        return;
                    }
                    if(!silent)toast(tr("Senkronizasyon başarısız: ","Sync failed: ")+msg);
                });
            }
        }).start();
    }
    long parseIso(String value){
        try{return java.time.Instant.parse(value).toEpochMilli();}catch(Exception e){return 0L;}
    }
    String iso(long millis){return java.time.Instant.ofEpochMilli(Math.max(0L,millis)).toString();}
    String createVerifier(){
        byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);
        return android.util.Base64.encodeToString(bytes,android.util.Base64.URL_SAFE|android.util.Base64.NO_PADDING|android.util.Base64.NO_WRAP);
    }
    String challengeFor(String verifier)throws Exception{
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.UTF_8));
        return android.util.Base64.encodeToString(hash,android.util.Base64.URL_SAFE|android.util.Base64.NO_PADDING|android.util.Base64.NO_WRAP);
    }
    void startGoogleSignIn(){
        try{
            String verifier=createVerifier(),challenge=challengeFor(verifier);
            authPrefs.edit().putString("pkce_verifier",verifier).apply();
            startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(SupabaseApi.googleOAuthUrl(verifier,challenge))));
        }catch(Exception e){toast(tr("Google girişi başlatılamadı.","Could not start Google sign-in."));}
    }
    void handleAuthIntent(Intent intent){
        if(intent==null||intent.getData()==null)return;
        Uri uri=intent.getData();
        if(!"profitlens".equals(uri.getScheme())||!"auth".equals(uri.getHost()))return;
        String authError=uri.getQueryParameter("error");
        if(authError!=null&&!authError.isEmpty()){
            String description=uri.getQueryParameter("error_description");
            authPrefs.edit().remove("pkce_verifier").apply();
            if(authStore.load()==null)renderAuthScreen();
            setAuthMessage(tr("Giriş bağlantısı tamamlanamadı: ","Sign-in could not be completed: ")+(description==null?authError:description),true);
            return;
        }
        String code=uri.getQueryParameter("code");
        if(code==null||code.isEmpty())return;
        boolean recovery="/reset".equals(uri.getPath());
        String verifier=authPrefs.getString("pkce_verifier","");
        if(verifier.isEmpty()){toast(tr("Güvenli oturum doğrulaması bulunamadı. Yeniden deneyin.","Secure sign-in state was not found. Please try again."));return;}
        authPrefs.edit().remove("pkce_verifier").apply();
        new Thread(()->{
            try{
                JSONObject session=SupabaseApi.exchangeCode(code,verifier);
                String access=session.getString("access_token"),refresh=session.getString("refresh_token");
                JSONObject user=session.optJSONObject("user");
                if(user==null)user=SupabaseApi.getUser(access);
                String uid=user.optString("id"),email=user.optString("email","");
                if(uid.isEmpty())throw new Exception("Authenticated user id missing");
                authStore.save(access,refresh,uid,email);
                activateUserScope(uid);
                final String finalEmail=email;
                runOnUiThread(()->{
                    if(recovery)showPasswordResetDialog(finalEmail);
                    else{render();toast(tr("Google hesabı bağlandı. Bulut eşitlemesi başlatılıyor.","Google account connected. Starting cloud sync."));syncCloud(true);}
                });
            }catch(Exception e){
                String msg=e.getMessage()==null?"":e.getMessage();
                runOnUiThread(()->toast(tr("Giriş bağlantısı tamamlanamadı: ","Sign-in callback failed: ")+msg));
            }
        }).start();
    }
    void showPasswordResetDialog(String email){
        LinearLayout box=column();pad(box,dp(4));
        EditText password=new EditText(this);password.setSingleLine(true);password.setHint(tr("Yeni şifre (en az 8 karakter)","New password (at least 8 characters)"));
        password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);add(box,password);
        EditText confirm=new EditText(this);confirm.setSingleLine(true);confirm.setHint(tr("Yeni şifreyi tekrar girin","Confirm new password"));
        confirm.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);add(box,confirm);
        new AlertDialog.Builder(this).setTitle(tr("Yeni şifre belirle","Set a new password")).setView(box)
            .setCancelable(false).setPositiveButton(tr("Şifreyi güncelle","Update password"),(d,w)->{
                String p=password.getText().toString(),c=confirm.getText().toString();
                if(p.length()<8||!p.equals(c)){toast(tr("Şifreler eşleşmeli ve en az 8 karakter olmalı.","Passwords must match and contain at least 8 characters."));return;}
                new Thread(()->{
                    try{
                        JSONObject current=authStore.load();
                        if(current==null)throw new Exception("Recovery session expired");
                        SupabaseApi.updatePassword(current.getString("access"),p);
                        JSONObject login=SupabaseApi.signIn(email,p);
                        String userId=login.getJSONObject("user").getString("id");
                        authStore.save(login.getString("access_token"),login.getString("refresh_token"),userId,email);
                        activateUserScope(userId);
                        runOnUiThread(()->{render();toast(tr("Şifreniz güncellendi.","Your password was updated."));syncCloud(true);});
                    }catch(Exception e){String msg=e.getMessage()==null?"":e.getMessage();runOnUiThread(()->toast(tr("Şifre güncellenemedi: ","Password update failed: ")+msg));}
                }).start();
            }).setNegativeButton(tr("Daha sonra","Later"),(d,w)->{authStore.clear();renderAuthScreen();}).show();
    }
    void recoverPassword(){
        String email=cloudEmail==null?"":cloudEmail.getText().toString().trim();
        if(!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()){
            toast(tr("Önce geçerli e-posta adresinizi girin.","Enter your valid email address first."));return;
        }
        setAuthBusy(true);setAuthMessage(tr("Sıfırlama bağlantısı hazırlanıyor…","Preparing password reset…"),false);
        new Thread(()->{
            try{
                String verifier=createVerifier(),challenge=challengeFor(verifier);
                authPrefs.edit().putString("pkce_verifier",verifier).apply();
                SupabaseApi.recoverPassword(email,challenge);
                runOnUiThread(()->{setAuthBusy(false);setAuthMessage(tr("Şifre sıfırlama bağlantısı e-posta adresinize gönderildiyse gelen kutunuzu kontrol edin.","If a password reset link was sent, check your inbox."),false);});
            }catch(Exception e){
                String msg=e.getMessage()==null?"":e.getMessage();
                runOnUiThread(()->{setAuthBusy(false);setAuthMessage(tr("Şifre sıfırlama isteği başarısız: ","Password reset failed: ")+msg,true);});
            }
        }).start();
    }
    void signOut(){
        JSONObject session=authStore.load();
        String access=session==null?"":session.optString("access","");
        authStore.clear();renderAuthScreen();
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
        StringBuilder b=new StringBuilder("name,currency,cost,price,fee,shipping,advertising,tax,extra,reserve,target\n");
        String[] keys={"name","currency","cost","price","fee","shipping","advertising","tax","extra","reserve","target"};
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
                    for(String k:new String[]{"cost","price","fee","shipping","advertising","tax","extra","reserve","target"}){double v=o.optDouble(k,0);if(!Double.isFinite(v)||v<0)throw new Exception();}
                    if(o.getDouble("price")<=0||o.getDouble("fee")>=100||o.optDouble("tax",0)>=100||o.getDouble("target")>=100)throw new Exception();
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
