import { supabase } from "./supabase-client.js";
import { initializeProfitLensTheme, setProfitLensTheme } from "./theme.js";
import { calculateProfit, getMarketplacePreset } from "./calculator.js";
import { mergeCalculationRecords } from "./record-sync.js";
 
const $ = (id) => document.getElementById(id);
const setText = (id, value) => { const el = $(id); if (el) el.textContent = value; };
initializeProfitLensTheme();
const authReturnContext=window.__profitlensAuthReturn||{};
const authReturnPath=window.location.pathname.replace(/\/+$/,"")||"/";
const authReturnParams=new URLSearchParams(window.location.hash.replace(/^#/,""));
const authReturnQuery=new URLSearchParams(window.location.search);
const isPasswordReturn=Boolean(authReturnContext.reset)||authReturnQuery.get("flow")==="reset"||authReturnPath==="/auth/reset"||authReturnParams.get("type")==="recovery"||authReturnQuery.get("type")==="recovery";
const isAuthReturnPage=Boolean(authReturnContext.active)||authReturnQuery.get("auth_return")==="1"||authReturnPath==="/auth/callback"||authReturnPath==="/auth/reset"||authReturnParams.has("access_token")||authReturnParams.has("error_description")||authReturnParams.get("type")==="recovery"||authReturnQuery.get("type")==="recovery"||authReturnQuery.has("error")||authReturnQuery.has("error_description")||authReturnQuery.has("code");
const isDedicatedResetPage=authReturnPath==="/auth/reset"||(isPasswordReturn&&authReturnQuery.get("auth_return")==="1");
let authReturnMode="pending",authReturnTimer=null;
const state = { user: null, records: [], editingId: null, busy: false, page: "overview", currency: "TRY", loadingRecords: false, recoveryMode: false };
let workspaceMountPromise = null;
let workspaceMountGeneration = 0;
const fields = ["cost","price","fee","shipping","advertising","tax","withholding","extra","reserve","target"];
const money = (value, currency="TRY") => new Intl.NumberFormat("tr-TR",{style:"currency",currency,maximumFractionDigits:2}).format(Number(value)||0);
const number = (id) => Math.max(0, Number($(id).value)||0);
const escapeHtml = (value) => String(value??"").replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
const profit = record => calculateProfit(record).unitContribution;
const margin = record => calculateProfit(record).marginPercent;
const recordFromForm = () => ({
  name: $("product-name").value.trim(),
  currency: $("currency").value,
  date: Date.now(),
  ...Object.fromEntries(fields.map(key => [key, number(key)])),
  reserveMode: $("reserve-mode").value,
  vatMode: $("vat-mode").value,
  vatRate: number("vat-rate"),
  withholding: number("withholding"),
  quantity: Math.max(1, Math.floor(number("quantity") || 1)),
  marketplace: $("marketplace-template").value
});
const toast = (message) => {const el=$("toast");el.textContent=message;el.classList.add("show");setTimeout(()=>el.classList.remove("show"),2600);};
const setMessage = (id,message,error=false) => {const el=$(id);if(!el)return;el.textContent=message;el.classList.toggle("error",Boolean(error));};
const withTimeout = (promise,ms,message) => new Promise((resolve,reject)=>{const timer=setTimeout(()=>reject(new Error(message)),ms);Promise.resolve(promise).then(value=>{clearTimeout(timer);resolve(value);},error=>{clearTimeout(timer);reject(error);});});
const setSyncLabel = (message,ok=true) => { setText("sync-label", message);document.querySelector(".sync-dot").style.background=ok?"#45d6a4":"#e7b66d"; };
 
function radarSectionLines(report, heading){
  const lines=String(report||"").split(/\r?\n/);
  const start=lines.findIndex(line=>line.trim().toLocaleLowerCase("tr-TR")===("## "+heading).toLocaleLowerCase("tr-TR"));
  if(start<0)return [];
  const output=[];
  for(let i=start+1;i<lines.length&&!/^##\s/.test(lines[i]);i++){
    const value=lines[i].trim();
    if(value.startsWith("- "))output.push(value.slice(2).trim());
  }
  return output;
}
function radarMoney(value){
  return new Intl.NumberFormat("tr-TR",{style:"currency",currency:"TRY",maximumFractionDigits:2}).format(Number(value)||0);
}
function renderRadarListings(data){
 const sources=(Array.isArray(data?.listings)?data.listings:(Array.isArray(data?.sources)?data.sources:[])).filter(x=>{try{return new URL(x.url).protocol==="https:";}catch{return false;}}).sort((x,y)=>(Number(x.price)||Number.MAX_SAFE_INTEGER)-(Number(y.price)||Number.MAX_SAFE_INTEGER));
 const prices=sources.filter(x=>Number(x.price)>0).map(x=>Number(x.price)).sort((x,y)=>x-y),summary=data?.marketSummary||{};
 const median=Number(summary.medianPrice)>0?Number(summary.medianPrice):(prices.length?prices[Math.floor((prices.length-1)/2)]:null),min=Number(summary.minPrice)>0?Number(summary.minPrice):(prices[0]||null),max=Number(summary.maxPrice)>0?Number(summary.maxPrice):(prices[prices.length-1]||null);
 setText("radar-listing-count",sources.length+" ilan · "+(Number(summary.sampleCount)||prices.length)+" fiyat örneği");
 const range=$("radar-price-range");range.replaceChildren();
 if(min!==null&&median!==null&&max!==null){[["En düşük",min],["Piyasa medyanı",median],["En yüksek",max]].forEach(([label,value])=>{const box=document.createElement("div");box.className="radar-price-stat";const l=document.createElement("span");l.textContent=label;const v=document.createElement("strong");v.textContent=radarMoney(value);box.append(l,v);range.append(box);});
 const apply=$("radar-apply-price");if(apply){apply.disabled=false;apply.classList.remove("hidden");apply.dataset.price=String(median);apply.dataset.product=(data?.query||$("radar-query")?.value||"").trim();}}
 else{const apply=$("radar-apply-price");if(apply){apply.disabled=true;apply.classList.add("hidden");}const note=document.createElement("p");note.className="radar-muted";note.textContent="Karşılaştırılabilir TL fiyatı bulunamadı; tahmin üretilmedi.";range.append(note);}
 const container=$("radar-listings");container.replaceChildren();if(!sources.length){const p=document.createElement("p");p.className="radar-muted";p.textContent="Fiyat içeren güvenilir ilan bulunamadı.";container.append(p);return;}
 sources.forEach(source=>{
  const card=document.createElement("article");card.className="radar-listing";
  const head=document.createElement("div");head.className="radar-listing-heading";
  const market=document.createElement("span");market.className="radar-market-badge";market.textContent=source.marketplace||"Web sonucu";
  const title=document.createElement("strong");title.textContent=source.title||"Ürün ilanı";head.append(market,title);
  const details=document.createElement("div");details.className="radar-listing-details";
  const price=document.createElement("strong");price.textContent=Number(source.price)>0?radarMoney(source.price):Number(source.price_hint)>0?"Arama ipucu: "+radarMoney(source.price_hint)+" (doğrulanmadı)":"Fiyat yok";
  const link=document.createElement("a");link.href=new URL(source.url).href;link.target="_blank";link.rel="noopener noreferrer";link.className="radar-listing-link";link.textContent="İlana Git ↗";details.append(price,link);
  card.append(head,details);
  if(source.estimatedNetProfit!==null&&source.estimatedNetProfit!==undefined){
    const net=document.createElement("span");const value=Number(source.estimatedNetProfit)||0;
    net.className="radar-net-profit "+(value>=0?"positive":"negative");
    net.textContent="Bu fiyattan tahmini net "+(value>=0?"kâr: +":"zarar: −")+radarMoney(Math.abs(value));card.append(net);
  }
  const transfer=document.createElement("button");transfer.type="button";transfer.className="outline-button radar-transfer-button";transfer.textContent="Hesaplayıcıya Aktar →";
  transfer.addEventListener("click",()=>transferRadarToCalculator(source));card.append(transfer);
  if(source.price_evidence){const small=document.createElement("small");small.textContent="Fiyat kanıtı: "+source.price_evidence;card.append(small);}
  container.append(card);
});
}
function renderRadarProfitDecision(decision){
 const card=$("radar-profit-decision");if(!card)return;card.replaceChildren();
 const map={profitable:["KÂRLI FIRSAT","profitable"],low_margin:["DÜŞÜK MARJ / DİKKAT","low-margin"],loss_risk:["ZARAR RİSKİ","loss-risk"],insufficient_data:["VERİ YETERSİZ","unknown"]};
 const [label,kind]=map[decision?.verdict]||map.insufficient_data,badge=document.createElement("span");badge.className="radar-verdict "+kind;badge.textContent=label;
 const p=document.createElement("p");p.textContent=decision?.message||"Kârlılık kararı üretilemedi.";const note=document.createElement("small");note.className="radar-details-note";note.textContent=decision?.formulaNote||"Kârlılık modeli planlama amaçlıdır.";const stats=document.createElement("div");stats.className="radar-decision-stats";
 [["Başabaş fiyatı",decision?.breakEvenPrice],["Hedef fiyat",decision?.targetPrice],["Piyasa medyanı",decision?.marketMedian]].forEach(([name,value])=>{const d=document.createElement("div"),s=document.createElement("span"),v=document.createElement("strong");s.textContent=name;v.textContent=Number(value)>0?radarMoney(value):"—";d.append(s,v);stats.append(d);});card.append(badge,p,note,stats);
}
 
function renderRadarIntelligence(data){
  const signals=data?.marketSignals||{},signalWrap=$("radar-market-signals"),segmentsWrap=$("radar-segments"),chips=$("radar-discovery-chips");
  [signalWrap,segmentsWrap,chips].forEach(el=>el?.replaceChildren());
  if(signalWrap){
    [["Talep yoğunluğu",signals.demand||"Veri yetersiz"],["Rekabet düzeyi",signals.competition||"Veri yetersiz"],["Farklı kaynak",Number(signals.sellerSourceCount??signals.sellerCount)||0],["Gözlenen yorum",Number(signals.observedReviewCount)||0]].forEach(([label,value])=>{
      const item=document.createElement("div");item.className="radar-signal-card";const title=document.createElement("span"),strong=document.createElement("strong");title.textContent=label;strong.textContent=String(value);item.append(title,strong);signalWrap.append(item);
    });
    const note=document.createElement("p");note.className="radar-details-note";note.textContent=signals.basis||"Yalnızca gözlenen yorum, puan ve satıcı sinyalleri kullanılır.";signalWrap.append(note);
  }
  if(segmentsWrap&&Array.isArray(data?.segments)&&data.segments.length){
    data.segments.forEach(segment=>{const card=document.createElement("article");card.className="radar-segment-card";const title=document.createElement("strong"),range=document.createElement("span"),count=document.createElement("small");title.textContent=segment.label||segment.key;range.textContent=radarMoney(segment.minPrice)+" – "+radarMoney(segment.maxPrice);count.textContent=Number(segment.sampleCount||0)+" gözlenen ilan";card.append(title,range,count);segmentsWrap.append(card);});
  }
  if(chips){
    [...(Array.isArray(data?.topBrands)?data.topBrands.map(x=>x.name):[]),...(Array.isArray(data?.refinedQueries)?data.refinedQueries:[])].slice(0,14).forEach(label=>{
      const button=document.createElement("button");button.type="button";button.className="radar-discovery-chip";button.textContent=label;
      button.addEventListener("click",()=>{$("radar-query").value=label;$("radar-form").requestSubmit();});chips.append(button);
    });
  }
}
function transferRadarToCalculator(source){
  const price=Number(source?.price);if(!Number.isFinite(price)||price<=0){toast("Bu ilanda doğrulanmış fiyat yok.");return;}
  showPage("calculator");
  $("product-name").value=source.title||$("radar-query")?.value||"Radar ürünü";
  $("price").value=String(price);
  $("target").value=String(number("radar-margin"));
  $("cost").value=String(number("radar-cost"));
  $("fee").value=String(number("radar-commission"));
  $("tax").value=String(number("radar-tax"));
  $("withholding").value=String(number("radar-withholding"));
  $("vat-rate").value=String(number("radar-vat"));
  $("shipping").value=String(number("radar-other-costs"));
  $("advertising").value="0";$("extra").value="0";
  $("marketplace-template").value=$("radar-marketplace").value==="general"?"":$("radar-marketplace").value;
  $("vat-mode").value=$("radar-vat-mode").value||"excluded";
  calculate();setMessage("calc-message","Ürün fiyatı ve tüm radar gider oranları hesaplayıcıya aktarıldı.");
  $("price").focus();
}
function renderRadarExecutive(data, inputs){
  const meta=data?.metadata||{};
  const resultCount=Number(meta.search_results)||0;
  const pricedCount=Number(meta.priced_listings??meta.priced_shopping_listings)||0;
  const keywords=radarSectionLines(data.report,"İlgili aramalar");
  const reportRisks=radarSectionLines(data.report,"Riskler");
  const buy=inputs.unitCost;
  const userSale=inputs.salePrice;
  const extras=inputs.otherCosts;
  const sourcePrices=(Array.isArray(data?.listings)?data.listings:(Array.isArray(data?.sources)?data.sources:[]))
    .filter(source=>Number(source?.price)>0&&String(source?.currency||"TRY").toUpperCase()==="TRY")
    .map(source=>Number(source.price)).sort((a,b)=>a-b);
  const observedSale=Number(data?.marketSummary?.medianPrice)>0?Number(data.marketSummary.medianPrice):sourcePrices.length
    ?sourcePrices.length%2?sourcePrices[(sourcePrices.length-1)/2]:(sourcePrices[sourcePrices.length/2-1]+sourcePrices[sourcePrices.length/2])/2
    :null;
  const sale=Number.isFinite(userSale)&&userSale>0?userSale:observedSale;
  const hasBuy=Number.isFinite(buy)&&buy>0;
  const hasSale=Number.isFinite(sale)&&sale>0;
  const queryIntent=data?.queryIntent||"";
  setText("radar-decision-title",resultCount===0?"Kaynak bulunamadı":queryIntent==="category"?"Kategori pazarı karşılaştırıldı":queryIntent==="url"?"Ürün bağlantısı çözümlendi":"Ürün/model pazarı karşılaştırıldı");
  setText("radar-decision-copy",resultCount===0
    ?"Arama sağlayıcılarında eşleşen kaynak bulunamadı. Ürün adını veya bağlantıyı kontrol edin."
    :"Kaynak sayısı ürün çeşitliliği veya satış hacmi değildir. Fiyat karşılaştırması yalnızca kaynak metninde TL fiyat kanıtı bulunan ilanlardan hesaplanır.");
  setText("radar-confidence",resultCount===0?"Kaynak yok":pricedCount===0?"Kaynak bulundu · fiyat doğrulanmadı":pricedCount+" fiyatlı ilan");
  setText("radar-buy-value",hasBuy?radarMoney(buy):"Girilmedi");
  setText("radar-buy-note",hasBuy?"KDV hariç girilen birim alış maliyeti":"Birim tedarik maliyeti gerekli");
  setText("radar-sale-value",hasSale?radarMoney(sale):"Fiyat yok");
  setText("radar-sale-note",Number.isFinite(userSale)&&userSale>0
    ?"Kullanıcının girdiği satış fiyatı varsayımı"
    :observedSale!==null?pricedCount+" fiyat kanıtlı ilandan medyan"
    :"Karşılaştırılabilir Shopping fiyatı bulunamadı");
  if(hasBuy&&hasSale){
    const result=calculateProfit({price:sale,cost:buy,fee:inputs.commissionRate,shipping:extras,advertising:0,tax:inputs.taxRate,withholding:inputs.withholdingRate,vatMode:inputs.vatMode,vatRate:inputs.vatRate,extra:0,reserve:0,reserveMode:"fixed",quantity:1});
    setText("radar-profit-label","Tahmini net katkı / adet");
    setText("radar-profit-value",radarMoney(result.unitContribution));
    setText("radar-profit-note","Komisyon, KDV modeli, ek vergi payı, % stopaj ve girilen ek giderler hesaba katıldı.");
  }else{
    setText("radar-profit-label","Net kâr / adet");
    setText("radar-profit-value","Hesaplanamıyor");
    setText("radar-profit-note","Alış maliyeti ve satış fiyatı gerekli");
  }
  const risks=[];
  if(resultCount===0)risks.push("Eşleşen kaynak bulunamadı; ürün kimliği veya URL slug bilgisini kontrol edin.");
  if(resultCount>0&&pricedCount===0)risks.push("Arama kaynağı bulundu ancak doğrulanabilir TL fiyatı yok; fiyat kanıtı bulunmayan sonuçlar medyana katılmadı.");
  if(!hasBuy)risks.push("Alış maliyeti girilmediği için net katkı hesaplanamıyor.");
  if(!hasSale)risks.push("Karşılaştırılabilir fiyat bulunamadı; satış fiyatı varsayımı girin.");
  if(resultCount>0)risks.push("Yorum ve kaynak sayısı aylık satış adedi veya doğrulanmış satıcı hesabı değildir.");
  for(const risk of reportRisks){if(risks.length>=4)break;if(!risks.includes(risk))risks.push(risk);}
  setText("radar-risk-level",resultCount===0||!hasBuy||!hasSale?"Yüksek belirsizlik":resultCount<3?"Orta-yüksek belirsizlik":"Ek doğrulama gerekli");
  const riskList=$("radar-risk-list");riskList.replaceChildren();
  risks.slice(0,4).forEach(risk=>{const li=document.createElement("li");li.textContent=risk;riskList.append(li);});
  setText("radar-keyword-count",keywords.length?keywords.length+" öneri":"Öneri bulunamadı");
  const keywordWrap=$("radar-keywords");keywordWrap.replaceChildren();
  keywords.slice(0,5).forEach(keyword=>{const chip=document.createElement("span");chip.className="radar-keyword-chip";chip.textContent=keyword;keywordWrap.append(chip);});
  const marketplaceWrap=$("radar-marketplaces");marketplaceWrap.replaceChildren();
  (Array.isArray(meta.marketplace_coverage)?meta.marketplace_coverage:[]).forEach(item=>{
    const chip=document.createElement("span");chip.className="radar-marketplace-chip";
    chip.textContent=item.label+" · "+(Number(item.resultCount)||0)+" kaynak";marketplaceWrap.append(chip);
  });
  if(!marketplaceWrap.childElementCount){const note=document.createElement("span");note.className="radar-muted";note.textContent="Pazaryeri bazında ayrıştırılmış kaynak bilgisi bulunamadı.";marketplaceWrap.append(note);}
}
async function loadSubscription(){
  if(!state.user)return;
  const status=$("subscription-status"),badge=$("user-plan-badge"),upgrade=$("topbar-upgrade");
  if(status)status.textContent="Abonelik durumu kontrol ediliyor…";
  badge?.classList.add("hidden");upgrade?.classList.add("hidden");
  try{
    const {data,error}=await supabase.from("subscriptions").select("status,source_platform,current_period_end").eq("user_id",state.user.id).maybeSingle();
    if(error)throw error;
    const plan=data?.status||"free";
    if(status)status.textContent=plan==="pro"?"Pro etkin"+(data?.source_platform==="google_play"?" · Google Play":" · Web"):plan==="expired"?"Pro süresi doldu · Free özellikler etkin":"Free plan etkin";
    if(plan==="pro"){if(badge){badge.textContent="PRO ÜYE";badge.classList.remove("hidden");}}
    else if(plan==="free"||plan==="expired")upgrade?.classList.remove("hidden");
  }catch(error){if(status)status.textContent="Abonelik bilgisi şu anda alınamadı.";badge?.classList.add("hidden");upgrade?.classList.add("hidden");console.warn("Subscription status could not be loaded:",error?.message||"unknown error");}
}
function showPage(page){
  if(!page || !$("page-"+page) || page===state.page)return;
  const update=()=>{
    state.page=page;
    document.querySelectorAll(".page").forEach(p=>{p.classList.add("hidden");p.classList.remove("is-entering");});
    const next=$("page-"+page);
    next.classList.remove("hidden");
    // Animate only the newly revealed content blocks; the page itself never slides or wipes.
    void next.offsetWidth;
    next.classList.add("is-entering");
    document.querySelectorAll(".nav-item").forEach(b=>b.classList.toggle("active",b.dataset.page===page));
    const labels={overview:["PROFITLENS / GENEL BAKIŞ","Kârlılık merkezi"],calculator:["PROFITLENS / HESAPLAYICI","Ürün kâr hesaplayıcı"],records:["PROFITLENS / KAYITLAR","Kayıtlı hesaplar"],radar:["PROFITLENS / ÜRÜN RADARI","Pazar ve ürün araştırması"],plans:["PROFITLENS / ABONELİK","Planlar ve hesap güvenliği"]};
    setText("page-kicker", labels[page][0]);setText("page-title", labels[page][1]);
    if(page==="records")renderRecords();
    if(page==="plans")void loadSubscription();
  };
  const reduced=window.matchMedia?.("(prefers-reduced-motion: reduce)").matches;
  if(!reduced && typeof document.startViewTransition==="function"){
    document.startViewTransition(update);
  }else update();
}
async function mountWorkspace(){
  const root=$("app-view-root");
  if(root.querySelector("#app-view"))return;
  if(workspaceMountPromise){await workspaceMountPromise;return;}
  const generation=workspaceMountGeneration;
  workspaceMountPromise=(async()=>{
    const response=await fetch("./workspace.html",{cache:"no-store"});
    if(!response.ok)throw new Error("Çalışma alanı yüklenemedi. Sayfayı yenileyip tekrar deneyin.");
    const parsed=new DOMParser().parseFromString(await response.text(),"text/html");
    const workspace=parsed.querySelector("#app-view");
    if(!workspace)throw new Error("Çalışma alanı bileşeni bulunamadı.");
    if(generation!==workspaceMountGeneration||!state.user)return;
    root.replaceChildren(document.importNode(workspace,true));
    root.classList.remove("hidden");
    setProfitLensTheme(document.documentElement.dataset.tema);
    window.profitLensTheme?.syncMotion?.();
    bindWorkspaceEvents();
  })();
  try{await workspaceMountPromise;}
  finally{workspaceMountPromise=null;}
}
function unmountWorkspace(){
  workspaceMountGeneration++;
  workspaceMountPromise=null;
  const root=$("app-view-root");
  root.classList.add("hidden");
  root.replaceChildren();
}
async function showApp(user){
  if(state.user?.id&&state.user.id!==user.id)unmountWorkspace();
  state.user=user;
  try{await mountWorkspace();}
  catch(error){state.user=null;unmountWorkspace();showAuth();setMessage("auth-message",error?.message||"Çalışma alanı açılamadı.",true);return;}
  if(!state.user||state.user.id!==user.id)return;
  if(!$("app-view"))return;
  $("auth-view").classList.add("hidden");
  $("auth-return-view").classList.add("hidden");
  setText("user-email", user.email||"ProfitLens hesabı");
  setText("user-avatar", (user.email||"P").slice(0,1).toUpperCase());
  showPage(state.page);
  calculate();
  void loadRecords();
  void loadSubscription();
}
function showAuth(){
  state.user=null;
  state.records=[];
  unmountWorkspace();
  $("auth-return-view").classList.add("hidden");
  $("auth-view").classList.remove("hidden");
}
function showRecoveryPanel(){
  document.documentElement.dataset.authReturn="reset";
  state.recoveryMode=true;
  state.user=null;
  state.records=[];
  unmountWorkspace();
  $("auth-return-view").classList.add("hidden");
  $("auth-view").classList.remove("hidden");
  $("auth-form").classList.add("hidden");
  document.querySelector(".auth-tabs")?.classList.add("hidden");
  $("forgot-password").classList.add("hidden");
  $("resend-confirmation").classList.add("hidden");
  const resetPanel=$("reset-panel");
  resetPanel.hidden=false;
  resetPanel.classList.remove("hidden");
  setText("auth-heading","Yeni şifrenizi belirleyin");
  setText("auth-subheading","Güvenliğiniz için yeni bir şifre oluşturun.");
}
 
function showAuthReturn(mode,message=""){
  authReturnMode=mode;
  state.user=null;state.records=[];unmountWorkspace();
  $("auth-view").classList.add("hidden");$("auth-return-view").classList.remove("hidden");
  const icon=$("return-state-icon"),heading=$("return-heading"),description=$("return-description"),form=$("return-reset-form"),home=$("return-home"),msg=$("return-message");
  icon.className="return-state-icon "+(mode==="pending"?"loading":mode==="success"||mode==="updated"?"success":mode==="reset"?"reset":"error");
  const content={
    pending:["Bağlantınız kontrol ediliyor","E-posta bağlantınız güvenli şekilde doğrulanıyor. Bu pencereyi kapatmayın."],
    success:["E-posta adresiniz doğrulandı","ProfitLens hesabınız artık hazır. Aynı hesapla web ve mobil uygulamadan giriş yapabilirsiniz."],
    reset:["Yeni şifrenizi belirleyin","Hesabınızı korumak için yeni ve güçlü bir şifre oluşturun."],
    updated:["Şifreniz güncellendi","Yeni şifreniz güvenle kaydedildi. Artık yeni şifrenizle ProfitLens'e giriş yapabilirsiniz."],
    error:["Bağlantı kullanılamıyor","Bu bağlantının süresi dolmuş veya daha önce kullanılmış olabilir. Giriş ekranından yeni bir bağlantı isteyebilirsiniz."]
  }[mode]||["İşlem tamamlandı","ProfitLens hesabınıza güvenle devam edebilirsiniz."];
  heading.textContent=content[0];description.textContent=content[1];
  form.classList.toggle("hidden",mode!=="reset");home.classList.toggle("hidden",mode==="pending"||mode==="reset");
  msg.textContent=message;msg.classList.toggle("error",Boolean(message));
  if(mode==="reset")setTimeout(()=>$("return-new-password")?.focus(),80);
}
function authReturnErrorFromUrl(){
  const params=new URLSearchParams(window.location.search);
  const hash=new URLSearchParams(window.location.hash.replace(/^#/,""));
  return authReturnContext.error||params.get("error_description")||params.get("error")||hash.get("error_description")||hash.get("error")||"";
}
async function loadRecords(){
  if(!state.user||state.loadingRecords)return;
  state.loadingRecords=true;
  try{
    setSyncLabel("Bulut kayıtları yükleniyor…",true);
    const cacheKey="profitlens_web_records_"+state.user.id;
    let local=[];try{local=JSON.parse(localStorage.getItem(cacheKey)||"[]");}catch{}
    state.records=local;renderDashboard();renderRecords();
    const {data,error}=await withTimeout(supabase.from("calculation_records").select("record_id,payload,updated_at,deleted_at").eq("user_id",state.user.id).order("record_id",{ascending:true}).limit(5000),12000,"Bulut kayıtları zaman aşımına uğradı.");
    if(error){state.records=local;setSyncLabel("Bulut okunamadı · Yerel önbellek",false);renderDashboard();renderRecords();toast("Bulut kayıtları yüklenemedi: "+error.message);return;}
    const remoteRows=data||[];
    state.records=mergeCalculationRecords(local,remoteRows);
    localStorage.setItem(cacheKey,JSON.stringify(state.records));
    setSyncLabel("Eşitlendi · "+new Date().toLocaleTimeString("tr-TR",{hour:"2-digit",minute:"2-digit"}),true);
    renderDashboard();renderRecords();
    const remoteById=new Map(remoteRows.filter(row=>!row.deleted_at&&row.payload?.id).map(row=>[row.record_id,row.payload]));
    const unsynced=state.records.filter(record=>{const server=remoteById.get(record.id);return !server||Number(record.date||0)>Number(server.date||0);});
    if(unsynced.length)await withTimeout(uploadRecords(unsynced,false),12000,"Bulut eşitlemesi zaman aşımına uğradı.");
  }catch(error){setSyncLabel("Bulut yanıt vermiyor · Yerel veriler",false);toast(error?.message||"Bulut kayıtları yüklenemedi. Daha sonra yeniden deneyin.");}
  finally{state.loadingRecords=false;}
}
async function uploadRecords(records,showToast=true){
  if(!state.user||!records.length)return;
  const rows=records.map(r=>({user_id:state.user.id,record_id:r.id,payload:r,updated_at:new Date(Number(r.date)||Date.now()).toISOString(),deleted_at:null}));
  const {error}=await supabase.from("calculation_records").upsert(rows,{onConflict:"user_id,record_id"});
  if(error){setSyncLabel("Eşitleme bekliyor",false);if(showToast)toast("Buluta kaydedilemedi: "+error.message);return false;}
  localStorage.setItem("profitlens_web_records_"+state.user.id,JSON.stringify(state.records));
  setSyncLabel("Eşitlendi · "+new Date().toLocaleTimeString("tr-TR",{hour:"2-digit",minute:"2-digit"}),true);
  if(showToast)toast("Kayıt buluta eşitlendi.");
  return true;
}
function renderDashboard(){
  const list=state.records;
  setText("metric-count", list.length);
  setText("metric-margin", list.length?(list.reduce((sum,r)=>sum+margin(r),0)/list.length).toFixed(1).replace(".",",")+"%":"—");
  setText("metric-profitable", list.filter(r=>profit(r)>0).length);
  const recent=list.slice(0,5);
  $("recent-records").innerHTML=recent.length?recent.map(r=>`<div class="recent-item"><div><strong>${escapeHtml(r.name)}</strong><small>${new Date(Number(r.date)||Date.now()).toLocaleDateString("tr-TR")} · ${escapeHtml(r.currency||"TRY")}</small></div><div class="recent-profit ${profit(r)>=0?"positive":"negative"}">${money(profit(r),r.currency||"TRY")}</div><div class="recent-margin">${margin(r).toFixed(1).replace(".",",")}%</div></div>`).join(""):'<div class="empty-state">Henüz kayıtlı hesap yok. İlk hesabını oluştur.</div>';
}
function renderRecords(){
  const q=$("record-search").value.trim().toLocaleLowerCase("tr-TR"),filter=$("record-filter").value,sort=$("record-sort").value;
  let rows=state.records.filter(r=>(r.name||"").toLocaleLowerCase("tr-TR").includes(q));
  if(filter==="profit")rows=rows.filter(r=>profit(r)>0);if(filter==="loss")rows=rows.filter(r=>profit(r)<=0);if(filter==="margin")rows=rows.filter(r=>margin(r)>=20);
  rows.sort((a,b)=>sort==="profit"?profit(b)-profit(a):sort==="margin"?margin(b)-margin(a):sort==="name"?(a.name||"").localeCompare(b.name||"","tr"):Number(b.date||0)-Number(a.date||0));
  const empty=state.records.length===0?'<div class="records-empty-state"><lottie-player src="./assets/lottie/profitlens-empty.json" background="transparent" speed="0.75" loop autoplay></lottie-player><strong>Henüz kayıtlı hesap yok</strong><span>İlk ürün hesabınızı oluşturduğunuzda burada görünecek.</span></div>':'Bu filtrede kayıt bulunamadı.';
  $("records-body").innerHTML=rows.length?rows.map(r=>'<tr><td><strong>'+escapeHtml(r.name)+'</strong><small>'+new Date(Number(r.date)||Date.now()).toLocaleDateString("tr-TR")+'</small></td><td>'+money(r.cost,r.currency)+'</td><td>'+money(r.price,r.currency)+'</td><td class="'+(profit(r)>=0?"positive":"negative")+'">'+money(profit(r),r.currency)+'</td><td>'+margin(r).toFixed(1).replace(".",",")+'%</td><td><button class="table-action" data-edit="'+escapeHtml(r.id)+'">Düzenle</button><button class="table-action table-action-danger" data-delete="'+escapeHtml(r.id)+'">⌫ Sil</button></td></tr>').join(""):'<tr><td colspan="6" class="empty-state-cell">'+empty+'</td></tr>';
  window.profitLensTheme?.syncMotion?.();
  document.querySelectorAll("[data-edit]").forEach(button=>button.addEventListener("click",()=>editRecord(button.dataset.edit)));
  document.querySelectorAll("[data-delete]").forEach(button=>button.addEventListener("click",()=>deleteRecord(button.dataset.delete,button)));
}
async function deleteRecord(id,button){
  if(!state.user)return;const record=state.records.find(item=>item.id===id);if(!record)return;
  if(!window.confirm("“"+(record.name||"Bu hesap")+"” kaydını silmek istiyor musunuz? Kayıt tüm cihazlarda gizlenecek."))return;
  if(button){button.disabled=true;button.textContent="Siliniyor…";}
  const deletedAt=new Date().toISOString();
  try{
    const {error}=await supabase.from("calculation_records").upsert({user_id:state.user.id,record_id:id,payload:record,updated_at:deletedAt,deleted_at:deletedAt},{onConflict:"user_id,record_id"});
    if(error)throw error;
    state.records=state.records.filter(item=>item.id!==id);
    localStorage.setItem("profitlens_web_records_"+state.user.id,JSON.stringify(state.records));
    renderDashboard();renderRecords();setSyncLabel("Silme eşitlendi",true);toast("Hesap silindi ve tüm cihazlarla eşitlendi.");
  }catch(error){toast("Kayıt silinemedi: "+(error?.message||"Bulut bağlantısını kontrol edin."));if(button){button.disabled=false;button.textContent="⌫ Sil";}}
}
function calculate(){
  const r=recordFromForm();
  const result=calculateProfit(r);
  const profitElement=$("result-profit");profitElement.classList.add("is-updating");profitElement.textContent=money(result.unitContribution,r.currency);requestAnimationFrame(()=>profitElement.classList.remove("is-updating"));
  $("result-profit").classList.toggle("positive",result.unitContribution>=0);
  $("result-profit").classList.toggle("negative",result.unitContribution<0);
  setText("result-margin", "Net marj "+result.marginPercent.toFixed(1).replace(".",",")+"%");
  setText("result-gross", money(result.grossProfit,r.currency));
  setText("result-expenses", money(result.totalExpenses,r.currency));
  setText("result-break-even", result.breakEvenPrice===null?"Hesaplanamıyor":money(result.breakEvenPrice,r.currency));
  setText("result-target", result.targetPrice===null?"Hesaplanamıyor":money(result.targetPrice,r.currency));
  setText("result-total-profit", money(result.totalContribution,r.currency));
  const parts=[r.cost,result.commission+result.taxShare+result.withholding,r.shipping,r.advertising+r.extra+result.returnReserve];
  const total=parts.reduce((sum,value)=>sum+value,0)||1;
  ["bar-cost","bar-fee","bar-shipping","bar-other"].forEach((id,index)=>$(id).style.width=(parts[index]/total*100)+"%");
  setText("breakdown-total", money(result.unitExpenses,r.currency));
  const numericalLegend=$("numerical-legend");
  if(numericalLegend){
    numericalLegend.replaceChildren();
    const labels=["Maliyet","Komisyon + vergi + stopaj","Kargo","Diğer"];
    parts.forEach((amount,index)=>{
      const item=document.createElement("span");
      const share=amount/total*100;
      item.textContent=labels[index]+": "+money(amount,r.currency)+" ("+share.toFixed(1).replace(".",",")+"%)";
      numericalLegend.append(item);
    });
  }
}
function editRecord(id){
  const r=state.records.find(x=>x.id===id);if(!r)return;
  state.editingId=id;showPage("calculator");
  $("product-name").value=r.name||"";$("currency").value=r.currency||"TRY";
  for(const key of fields)$(key).value=Number(r[key]??(key==="withholding"?1:0));
  $("reserve-mode").value=r.reserveMode==="percent"?"percent":"fixed";
  $("vat-mode").value=r.vatMode==="included"?"included":"excluded";
  $("vat-rate").value=Number(r.vatRate??0);
  $("quantity").value=Math.max(1,Math.floor(Number(r.quantity)||1));
  $("marketplace-template").value=r.marketplace||"";
  setText("calc-message", "Kayıt düzenleniyor. Kaydettiğinizde diğer cihazlarla eşitlenir.");
  calculate();
}
const hasNegative=()=>fields.some(id=>Number($(id)?.value)<0);
async function saveCalculation(event){
  if(hasNegative()){event.preventDefault();setMessage("calc-message","Negatif değer girilemez.",true);return;}
  event.preventDefault();if(!state.user)return;
  const r=recordFromForm();
  if(!r.name||r.price<=0||r.fee>=100||r.tax>=100||r.withholding>=100||r.target>=100||r.vatRate>100||r.quantity<1||(r.reserveMode==="percent"&&r.reserve>100)){setMessage("calc-message","Ürün adı, fiyat, adet ve yüzde alanlarını kontrol edin.",true);return;}
  r.id=state.editingId||crypto.randomUUID();
  const old=state.records.findIndex(x=>x.id===r.id);
  if(old>=0)state.records.splice(old,1);
  state.records.unshift(r);state.editingId=null;
  localStorage.setItem("profitlens_web_records_"+state.user.id,JSON.stringify(state.records));
  renderDashboard();renderRecords();calculate();
  const ok=await uploadRecords([r]);
  setMessage("calc-message",ok?"Hesap kaydedildi ve bulutla eşitlendi.":"Hesap yerel olarak saklandı; bulut eşitlemesi bekliyor.",!ok);
  showPage("records");
  const success=$("record-save-success");if(success){success.classList.remove("hidden");setText("record-save-success-copy", ok?"Bulut hesabınızla eşitlendi.":"Cihazda saklandı; bulut eşitlemesi bekliyor.");const player=$("save-success-lottie");if(player){player.loop=false;player.stop?.();player.play?.();}window.profitLensTheme?.syncMotion?.();}
}
function exportCsv(){
  if(!state.records.length){toast("Dışa aktarılacak kayıt yok.");return;}
  const cols=["name","currency","date",...fields,"reserveMode","vatMode","vatRate","quantity","marketplace","net_contribution","net_margin"];
  const lines=[cols.join(";"),...state.records.map(r=>cols.map(k=>{const v=k==="net_contribution"?profit(r):k==="net_margin"?margin(r):r[k]??"";return '"'+String(v).replace(/"/g,'""')+'"';}).join(";"))];
  const blob=new Blob(["\ufeff"+lines.join("\n")],{type:"text/csv;charset=utf-8"});
  const a=document.createElement("a");a.href=URL.createObjectURL(blob);a.download="profitlens-hesaplar.csv";a.click();URL.revokeObjectURL(a.href);
}
function clearCalculator(){
  state.editingId=null;
  $("calc-form").reset();
  $("currency").value="TRY";
  for(const key of fields)$(key).value=({price:1000,cost:500,fee:15,shipping:45,advertising:20,tax:0,withholding:1,extra:0,reserve:0,target:20})[key];
  $("reserve-mode").value="fixed";
  $("vat-mode").value="excluded";
  $("vat-rate").value=20;
  $("quantity").value=1;
  $("marketplace-template").value="";
  setText("calc-message", "");
  calculate();
}
async function handleAuth(mode,email,password){
  email=email.trim().toLowerCase();
  $("resend-confirmation").classList.add("hidden");
  const submit=$("auth-submit");
  submit.disabled=true;
  submit.textContent=mode==="signup"?"Hesap oluşturuluyor…":"Giriş yapılıyor…";
  setMessage("auth-message",mode==="signup"?"Hesabınız güvenli şekilde oluşturuluyor…":"Oturum açılıyor…");
  try{
    const result=mode==="signup"
      ?await withTimeout(supabase.auth.signUp({email,password,options:{emailRedirectTo:`${window.location.origin}/?auth_return=1&flow=verify`}}),15000,"Kayıt isteği zaman aşımına uğradı. İnternet bağlantınızı kontrol edip tekrar deneyin.")
      :await withTimeout(supabase.auth.signInWithPassword({email,password}),15000,"Giriş isteği zaman aşımına uğradı. Bağlantı yanıt vermiyor; tekrar deneyin.");
    if(result.error){
      const message=result.error.message||"Kimlik doğrulama tamamlanamadı.";
      const lower=message.toLowerCase();
      const friendly=(lower.includes("email_not_confirmed")||lower.includes("email not confirmed"))?"E-posta adresiniz henüz doğrulanmamış. Gelen kutunuzu kontrol edin veya doğrulama e-postasını yeniden gönderin.":(lower.includes("invalid login credentials")||lower.includes("invalid_credentials"))?"E-posta veya şifre hatalı. Bilgilerinizi kontrol edin; şifrenizi unuttuysanız sıfırlama bağlantısını kullanın.":lower.includes("already registered")?"Bu e-posta adresiyle zaten bir hesap var. Giriş yapmayı deneyin.":lower.includes("password")?"Şifre en az 8 karakter olmalı.":lower.includes("rate limit")?"Çok fazla deneme yapıldı. Birkaç dakika sonra tekrar deneyin.":message;
      if(lower.includes("email_not_confirmed")||lower.includes("email not confirmed")) $("resend-confirmation").classList.remove("hidden");
      setMessage("auth-message",friendly,true);
      return;
    }
    if(mode==="signup"&&result.data.user?.identities?.length===0){
      setMessage("auth-message","Bu e-posta adresiyle daha önce hesap oluşturulmuş. Giriş yapmayı veya şifre sıfırlamayı deneyin.",true);
      return;
    }
    if(mode==="signup"&&!result.data.session){
      $("resend-confirmation").classList.remove("hidden");
      setMessage("auth-message","Hesabınız oluşturuldu; girişten önce e-posta doğrulaması gerekiyor. Gelen kutusu ve spam klasörünüzü kontrol edin. Bağlantıyı açtıktan sonra bu ekrandan giriş yapın.");
      return;
    }
    if(result.data.session){
      if(!state.user)showApp(result.data.user);
      void loadRecords();
      setMessage("auth-message","Giriş başarılı. ProfitLens paneliniz açılıyor.");
    }
  }catch(error){
    setMessage("auth-message",error?.message||"Bağlantı kurulamadı. İnternet bağlantınızı kontrol edip tekrar deneyin.",true);
  }finally{
    submit.disabled=false;
    const signup=document.querySelector('[data-auth-mode="signup"]').classList.contains("active");
    submit.innerHTML=signup?'Hesap oluştur <span>→</span>':'Giriş yap <span>→</span>';
  }
}
$("auth-form").addEventListener("submit",async e=>{
  e.preventDefault();
  const mode=document.querySelector(".auth-tab.active").dataset.authMode;
  const email=$("email").value.trim();
  const password=$("password").value;
  if(!email||!password){setMessage("auth-message","E-posta ve şifre alanlarını doldurun.",true);return;}
  await handleAuth(mode,email,password);
});
$("forgot-password").addEventListener("click",async()=>{const email=$("email").value.trim().toLowerCase();if(!email){setMessage("auth-message","Önce e-posta adresinizi yazın.",true);$("email").focus();return;}const button=$("forgot-password");button.disabled=true;try{const {error}=await supabase.auth.resetPasswordForEmail(email,{redirectTo:`${window.location.origin}/?auth_return=1&flow=reset`});setMessage("auth-message",error?error.message:"Şifre sıfırlama bağlantısı gönderildi. E-posta kutunuzu ve spam klasörünüzü kontrol edin.",!!error);}catch(error){setMessage("auth-message",error.message||"Şifre sıfırlama isteği gönderilemedi.",true);}finally{button.disabled=false;}});
$("toggle-password").addEventListener("click",()=>{const field=$("password"),visible=field.type==="password";field.type=visible?"text":"password";setText("toggle-password", visible?"Gizle":"Göster");$("toggle-password").setAttribute("aria-pressed",String(visible));$("toggle-password").setAttribute("aria-label",visible?"Şifreyi gizle":"Şifreyi göster");});
$("resend-confirmation").addEventListener("click",async()=>{const email=$("email").value.trim().toLowerCase();if(!email){setMessage("auth-message","Önce kayıt olduğunuz e-posta adresini yazın.",true);return;}const button=$("resend-confirmation");button.disabled=true;try{const {error}=await supabase.auth.resend({type:"signup",email,options:{emailRedirectTo:`${window.location.origin}/?auth_return=1&flow=verify`}});setMessage("auth-message",error?error.message:"Doğrulama e-postası yeniden gönderildi. Gelen kutusu ve spam klasörünüzü kontrol edin.",!!error);}catch(error){setMessage("auth-message",error.message||"Doğrulama e-postası gönderilemedi.",true);}finally{button.disabled=false;}});
 
$("return-reset-form").addEventListener("submit",async event=>{
  event.preventDefault();
  const password=$("return-new-password").value;
  if(password.length<8){showAuthReturn("reset","Şifre en az 8 karakter olmalı.");return;}
  const button=$("return-reset-form").querySelector("button");button.disabled=true;button.textContent="Güncelleniyor…";
  try{
    const {error}=await withTimeout(supabase.auth.updateUser({password}),15000,"İstek zaman aşımına uğradı. Bağlantınızı kontrol edip yeniden deneyin.");
    if(error)throw error;
    $("return-new-password").value="";showAuthReturn("updated");
  }catch(error){showAuthReturn("reset",error?.message||"Şifre güncellenemedi. Yeni bir bağlantı isteyip tekrar deneyin.");}
  finally{button.disabled=false;button.innerHTML='Şifremi güncelle <span>→</span>';}
});
$("reset-form").addEventListener("submit",async event=>{event.preventDefault();const password=$("new-password").value;if(password.length<8){setMessage("auth-message","Yeni şifre en az 8 karakter olmalı.",true);return;}const button=$("reset-form").querySelector("button");button.disabled=true;try{const {error}=await supabase.auth.updateUser({password});if(error)throw error;state.recoveryMode=false;$("reset-panel").classList.add("hidden");$("auth-form").classList.remove("hidden");document.querySelector(".auth-tabs").classList.remove("hidden");$("forgot-password").classList.remove("hidden");setText("auth-heading", "Şifreniz güncellendi");setMessage("auth-message","Yeni şifreniz kaydedildi. Şimdi giriş yapabilirsiniz.");$("password").value="";}catch(error){setMessage("auth-message",error.message||"Şifre güncellenemedi.",true);}finally{button.disabled=false;}});
function configureStoreListing(){
  const links=[$("google-play-cta"),$("google-play-sidebar-cta")].filter(Boolean);
  const statuses=[$("play-store-status"),$("play-store-sidebar-status")].filter(Boolean);
  const listingUrl=import.meta.env.VITE_GOOGLE_PLAY_LISTING_URL||"";
  let valid=false;
  try{
    const parsed=new URL(listingUrl);
    valid=parsed.protocol==="https:"&&parsed.hostname==="play.google.com"&&parsed.pathname==="/store/apps/details"&&parsed.searchParams.get("id")==="com.profitlens.app";
  }catch{}
  if(valid){
    links.forEach(link=>{link.href=listingUrl;link.classList.remove("hidden");link.removeAttribute("aria-disabled");link.removeAttribute("tabindex");});
    statuses.forEach(status=>status.textContent="Resmî Google Play mağaza sayfasını açın.");
  }else{
    links.forEach(link=>{link.classList.remove("hidden");link.removeAttribute("href");link.setAttribute("aria-disabled","true");link.setAttribute("tabindex","-1");});
    statuses.forEach(status=>status.textContent="Resmî Google Play mağaza bağlantısı yayımlandığında etkinleşecek.");
  }
}
function configurePaddleCheckout(){
  const button=$("web-upgrade-button");
  if(!button)return;
  const enabled=import.meta.env.VITE_PADDLE_CHECKOUT_ENABLED==="true";
  if(!enabled){
    button.disabled=true;
    button.textContent="Web ödeme altyapısı yapılandırılacak";
    return;
  }
  button.disabled=false;
  button.textContent="Web'den Pro'ya geç";
  button.addEventListener("click",async()=>{
    button.disabled=true;
    const original=button.textContent;
    button.textContent="Ödeme bağlantısı hazırlanıyor…";
    try{
      const {data,error}=await supabase.functions.invoke("profitlens-create-paddle-checkout",{body:{}});
      if(error)throw error;
      if(typeof data?.url!=="string"||!data.url.startsWith("https://"))throw new Error("Güvenli ödeme bağlantısı oluşturulamadı.");
      window.location.assign(data.url);
    }catch(error){
      setMessage("plan-message",error?.message||"Ödeme bağlantısı açılamadı.",true);
      button.disabled=false;
      button.textContent=original;
    }
  });
}
function setRadarState(mode){
  const card=$("radar-state-card");if(!card)return;const loading=mode==="loading";card.classList.toggle("is-loading",loading);card.classList.toggle("hidden",mode==="complete");
  setText("radar-state-title", loading?"Pazar Verileri Taranıyor…":"Pazar Analizi Bekleniyor");setText("radar-state-description", loading?"Açık web kaynakları ve ürün sayfaları taranıyor.":"Soldan ürün bilgilerini girip taramayı başlatın.");
  const indicator=card.querySelector(".radar-state-indicator");if(indicator)indicator.innerHTML=loading?"<i></i> TARAMA AKTİF":"<i></i> HAZIR";
}
function bindWorkspaceEvents(){
document.querySelectorAll("[data-page]").forEach(b=>b.addEventListener("click",()=>showPage(b.dataset.page)));
document.querySelectorAll("[data-go]").forEach(b=>b.addEventListener("click",()=>showPage(b.dataset.go)));
document.querySelectorAll("[data-radar-marketplace-preset]").forEach(button=>button.addEventListener("click",()=>{
  const preset=getMarketplacePreset(button.dataset.radarMarketplacePreset);if(!preset)return;
  $("radar-marketplace").value=preset.marketplace;$("radar-commission").value=String(preset.commissionPercent);
}));
document.querySelectorAll("[data-radar-vat]").forEach(button=>button.addEventListener("click",()=>{$("radar-vat").value=button.dataset.radarVat;}));
document.querySelectorAll("[data-radar-withholding]").forEach(button=>button.addEventListener("click",()=>{$("radar-withholding").value=button.dataset.radarWithholding;}));
$("radar-form").addEventListener("submit",async event=>{
 event.preventDefault();if(!state.user){setMessage("radar-message","Araştırma yapmak için giriş yapın.",true);return;}
 const raw=$("radar-query").value.trim(),isUrl=/^https?:\/\//i.test(raw),button=$("radar-submit");if(!raw){setMessage("radar-message","Ürün adı veya ürün bağlantısı girin.",true);return;}
 if(isUrl){try{const u=new URL(raw);if(u.protocol!=="https:")throw Error();}catch{setMessage("radar-message","Geçerli bir HTTPS bağlantısı girin.",true);return;}}
 const payload={mode:isUrl?"url":"search",query:isUrl?undefined:raw,url:isUrl?raw:undefined,category:$("radar-category")?.value.trim()||"",marketplace:$("radar-marketplace")?.value||"general",matchMode:$("radar-match-mode")?.value||"broad",unit_cost:Number($("radar-cost")?.value)||0,other_costs:Number($("radar-other-costs")?.value)||0,commission_rate:Number($("radar-commission")?.value)||0,vat_rate:Number($("radar-vat")?.value)||0,vat_mode:$("radar-vat-mode")?.value||"excluded",tax_rate:Number($("radar-tax")?.value)||0,withholding_rate:Number($("radar-withholding")?.value??1),target_margin:Number.isFinite(Number($("radar-margin")?.value))?Number($("radar-margin").value):20};
 button.disabled=true;button.textContent="Piyasa verileri toplanıyor…";$("radar-output-card").classList.add("hidden");setRadarState("loading");setMessage("radar-message",isUrl?"Bağlantıdan ürün adı çıkarılıyor ve diğer satıcılar aranıyor.":"Çoklu arama sağlayıcıları taranıyor.");
 try{const {data,error}=await withTimeout(supabase.functions.invoke("profitlens-product-radar",{body:payload}),100000,"Radar isteği zaman aşımına uğradı.");if(error)throw error;if(!data)throw Error("Radar yanıtı alınamadı.");
 const item=data.analysis||{},view={...data,query:data.query||item.title||raw,sources:Array.isArray(data.sources)?data.sources:(item.sources||[]),listings:Array.isArray(data.listings)?data.listings:(Array.isArray(data.sources)?data.sources:(item.sources||[])),marketSummary:data.marketSummary||item.marketSummary||{},report:typeof data.report==="string"?data.report:(typeof data.message==="string"?data.message:"")};
 const sampleCount=Number(view.marketSummary?.sampleCount??view.metadata?.sample_count??0);
 const successfulResponse=data.status==="ok"||data.status==="fallback"||(sampleCount===0&&data.mode==="search"&&Array.isArray(data.sources));
 if(isUrl&&item.error&&!view.sources.length&&!successfulResponse)throw Error(item.message||data.message||"Bağlantıdan ürün adı çıkarılamadı.");
 if(!successfulResponse&&data.status!=="ok")throw Error(data.message||item.message||"Araştırma yanıtı tamamlanamadı.");
 renderRadarProfitDecision(data.profitDecision);renderRadarIntelligence(data);renderRadarListings(view);renderRadarExecutive(view,{unitCost:payload.unit_cost,salePrice:Number($("radar-sale-price")?.value)||null,otherCosts:payload.other_costs,commissionRate:payload.commission_rate,taxRate:payload.tax_rate,withholdingRate:payload.withholding_rate,vatRate:payload.vat_rate,vatMode:payload.vat_mode});
 const noPriceMessage="Bu arama için doğrulanmış fiyat bulunamadı, daha spesifik bir model adı (Örn: Logitech K380 klavye) veya ürün linki deneyin.";
 setText("radar-report",sampleCount===0?noPriceMessage:(view.report||"Kaynaklardan elde edilen fiyatlar ve pazar sinyalleri aşağıda listelenmiştir."));
 setText("radar-generated",view.metadata?.generated_at?new Date(view.metadata.generated_at).toLocaleString("tr-TR"):"Yeni rapor");
 const list=$("radar-sources");list.replaceChildren();view.sources.forEach(source=>{try{const u=new URL(source.url);if(u.protocol!=="https:")return;const link=document.createElement("a");link.href=u.href;link.target="_blank";link.rel="noopener noreferrer";link.textContent=source.title||u.hostname;list.append(link);}catch{}});
 $("radar-output-card").classList.remove("hidden");
 setMessage("radar-message",sampleCount===0?noPriceMessage:view.sources.length+" ilan bulundu. Fiyat karşılaştırması yalnızca TL fiyat kanıtı bulunan ilanlardan hesaplandı.");
 $("radar-output-card").scrollIntoView({behavior:"smooth",block:"start"});setRadarState("complete");
 }catch(error){setRadarState("idle");setMessage("radar-message",error?.message||"Araştırma tamamlanamadı.",true);}finally{button.disabled=false;button.innerHTML='Pazarı araştır <span>→</span>';}
});
$("radar-apply-price")?.addEventListener("click",()=>{
  const button=$("radar-apply-price"),price=Number(button?.dataset.price);
  if(!Number.isFinite(price)||price<=0)return;
  transferRadarToCalculator({price,title:button.dataset.product||$("radar-query")?.value||"Radar piyasa medyanı"});
});
$("calc-form").addEventListener("input",calculate);$("calc-form").addEventListener("submit",saveCalculation);
$("reset-calc").addEventListener("click",clearCalculator);
$("record-search").addEventListener("input",renderRecords);$("record-filter").addEventListener("change",renderRecords);$("record-sort").addEventListener("change",renderRecords);
$("sync-button").addEventListener("click",()=>loadRecords());$("export-button").addEventListener("click",exportCsv);$("signout-button").addEventListener("click",async()=>{await supabase.auth.signOut();state.records=[];showAuth();toast("Oturum kapatıldı.");});
 
  document.querySelectorAll("[data-marketplace-preset]").forEach(button=>button.addEventListener("click",()=>{const preset=getMarketplacePreset(button.dataset.marketplacePreset);if(!preset)return;$("marketplace-template").value=preset.marketplace;$("fee").value=preset.commissionPercent;calculate();setMessage("calc-message",preset.marketplace.toUpperCase()+" komisyon varsayımı uygulandı; oranı değiştirebilirsiniz.");}));
  $("marketplace-template").addEventListener("change",event=>{
    const preset=getMarketplacePreset(event.target.value);
    if(preset){
      $("fee").value=preset.commissionPercent;
      calculate();
      setMessage("calc-message","Komisyon oranı düzenlenebilir bir varsayılan olarak uygulandı.");
    }
  });
  configureStoreListing();
  configurePaddleCheckout();
  const deleteModal=$("delete-account-modal");
  const deleteForm=$("delete-account-form");
  const deleteInput=$("delete-account-confirmation");
  const deleteSubmit=$("delete-account-submit");
  const closeDeleteModal=()=>{
    deleteModal?.classList.add("hidden");
    if(deleteInput)deleteInput.value="";
    if(deleteSubmit)deleteSubmit.disabled=true;
    setMessage("delete-account-feedback","");
  };
  $("delete-account-button")?.addEventListener("click",()=>{
    deleteModal?.classList.remove("hidden");
    deleteInput?.focus();
  });
  $("delete-account-close")?.addEventListener("click",closeDeleteModal);
  $("delete-account-cancel")?.addEventListener("click",closeDeleteModal);
  deleteModal?.addEventListener("click",event=>{if(event.target===deleteModal)closeDeleteModal();});
  deleteInput?.addEventListener("input",()=>{deleteSubmit.disabled=deleteInput.value!=="SIL";});
  deleteForm?.addEventListener("submit",async event=>{
    event.preventDefault();
    if(deleteInput?.value!=="SIL")return;
    deleteSubmit.disabled=true;
    deleteSubmit.textContent="Silme işlemi yürütülüyor…";
    setMessage("delete-account-feedback","Hesabınız ve ilişkili kayıtlar güvenli şekilde siliniyor.");
    try{
      const {data,error}=await supabase.functions.invoke("profitlens-account-delete",{body:{confirm:true}});
      if(error)throw error;
      if(data?.success!==true)throw new Error(data?.error||"Hesap silme isteği tamamlanamadı.");
      await supabase.auth.signOut({scope:"local"});
      state.user=null;state.records=[];state.loadingRecords=false;
      closeDeleteModal();
      showAuth();
      setMessage("auth-message","Hesabınız ve ilişkili veriler kalıcı olarak silindi.");
    }catch(error){
      setMessage("delete-account-feedback",error?.message||"Hesap silinemedi. Lütfen tekrar deneyin.",true);
    }finally{
      deleteSubmit.disabled=deleteInput?.value!=="SIL";
      deleteSubmit.textContent="Hesabımı kalıcı olarak sil";
    }
  });
}
supabase.auth.onAuthStateChange((event,session)=>{
  if(event==="SIGNED_OUT"){state.records=[];state.loadingRecords=false;if(isAuthReturnPage)showAuthReturn("error","Oturum kapatıldı. Yeniden giriş yapabilirsiniz.");else showAuth();}
  else if(event==="PASSWORD_RECOVERY"){
    if(isDedicatedResetPage){showAuthReturn("reset");}
    else{showRecoveryPanel();}
  }
  else if((event==="SIGNED_IN"||event==="INITIAL_SESSION")&&session?.user&&!state.user){
    if(isDedicatedResetPage){showAuthReturn("reset");}
    else if(isAuthReturnPage){showAuthReturn("success");}
    else{void showApp(session.user);}
  }
});
async function initializeProfitLens(){
  if(isDedicatedResetPage){
    showAuthReturn("pending");
  }else if(isAuthReturnPage){
    showAuthReturn("pending");
    const callbackError=authReturnErrorFromUrl();
    if(callbackError){showAuthReturn("error",decodeURIComponent(callbackError.replace(/\\+/g," ")));return;}
    authReturnTimer=setTimeout(()=>{if(authReturnMode==="pending")showAuthReturn("error","Bağlantı doğrulanamadı. Yeni bir doğrulama e-postası isteyip tekrar deneyin.");},18000);
  }
  try{
    const {data:{session}}=await withTimeout(supabase.auth.getSession(),10000,"Oturum kontrolü zaman aşımına uğradı.");
    if(isDedicatedResetPage){
      if(session?.user){showAuthReturn("reset");}
      else if(!authReturnErrorFromUrl()){showAuthReturn("pending");}
    }else if(isAuthReturnPage){
      if(session?.user){showAuthReturn("success");}
      else if(!authReturnErrorFromUrl()){showAuthReturn("pending");}
    }else if(session?.user&&!state.recoveryMode){await showApp(session.user);}
    else if(!state.recoveryMode){showAuth();setMessage("auth-message","");}
  }catch(error){
    if(isAuthReturnPage)showAuthReturn("error",error?.message||"Oturum doğrulanamadı.");
    else{showAuth();setMessage("auth-message","Oturum kontrol edilemedi. Sayfayı yenileyip tekrar deneyin. "+(error?.message||""),true);}
  }
  if(isAuthReturnPage){$("auth-submit").disabled=false;window.__profitlensReady=true;window.dispatchEvent(new Event("profitlens:ready"));return;}
  $("auth-submit").disabled=false;
  window.__profitlensReady=true;
  window.dispatchEvent(new Event("profitlens:ready"));
}
void initializeProfitLens();
 