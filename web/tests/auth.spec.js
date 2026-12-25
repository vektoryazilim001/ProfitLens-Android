// Browser-level acceptance coverage for every primary auth and workspace action.
import { test, expect } from "@playwright/test";

const mockModule = String.raw`
let listener=null, loginError=null; const rows=[]; const calls=[];
const client={auth:{
 onAuthStateChange(cb){listener=cb;return {data:{subscription:{unsubscribe(){}}}}},
 async getSession(){return {data:{session:null},error:null}},
 async signUp(args){calls.push(["signUp",args]);return {data:{user:{id:"user-1",email:args.email,identities:[{}]},session:null},error:null}},
 async signInWithPassword(args){calls.push(["signInWithPassword",args]);if(loginError)return {data:{user:null,session:null},error:{message:loginError}};const user={id:"user-1",email:args.email};const session={user};listener?.("SIGNED_IN",session);return {data:{user,session},error:null}},
 async resend(args){calls.push(["resend",args]);return {data:{},error:null}},
 async resetPasswordForEmail(email,opts){calls.push(["resetPasswordForEmail",{email,opts}]);return {data:{},error:null}},
 async updateUser(args){calls.push(["updateUser",args]);return {data:{user:{id:"user-1"}},error:null}},
 async signOut(){calls.push(["signOut"]);listener?.("SIGNED_OUT",null);return {error:null}}
},from(){return {select(){return {eq(){return {order(){return {limit:async()=>({data:rows.map(x=>({payload:x})),error:null})}}}}}},async upsert(items){for(const item of items){const i=rows.findIndex(x=>x.id===item.record_id);if(i>=0)rows[i]=item.payload;else rows.push(item.payload)}calls.push(["upsert",items]);return {error:null}}}}};
window.__plMock={calls,setLoginError(value){loginError=value},emit(event,session){listener?.(event,session)}};
export function createClient(){return client}
`;

test.beforeEach(async ({page})=>{
  await page.route("https://esm.sh/@supabase/supabase-js@2.57.4",route=>route.fulfill({status:200,contentType:"application/javascript",headers:{"access-control-allow-origin":"*"},body:mockModule}));
  await page.goto("/");
  await page.waitForFunction(()=>Boolean(window.__plMock));
  await page.waitForFunction(()=>window.__profitlensReady===true);
});

test("signup, password visibility, confirmation resend and actionable login errors",async({page})=>{
  await page.getByRole("button",{name:"Hesap oluştur"}).first().click();
  await expect(page.locator("#auth-heading")).toContainText("ProfitLens’e katılın");
  await expect(page.locator("#auth-submit")).toContainText("Hesap oluştur");
  await page.locator("#email").fill("buyer@example.com");
  await page.locator("#password").fill("StrongPass123");
  await page.locator("#toggle-password").click();
  await expect(page.locator("#password")).toHaveAttribute("type","text");
  await page.locator("#toggle-password").click();
  await expect(page.locator("#password")).toHaveAttribute("type","password");
  await page.locator("#auth-submit").click();
  await expect(page.locator("#auth-message")).toContainText("e-posta doğrulaması gerekiyor");
  await expect(page.locator("#resend-confirmation")).toBeVisible();
  await page.locator("#resend-confirmation").click();
  await expect(page.locator("#auth-message")).toContainText("yeniden gönderildi");
  await page.getByRole("button",{name:"Giriş yap"}).first().click();
  await page.evaluate(()=>window.__plMock.setLoginError("Invalid login credentials"));
  await page.locator("#auth-submit").click();
  await expect(page.locator("#auth-message")).toContainText("E-posta veya şifre hatalı");
  await page.evaluate(()=>window.__plMock.setLoginError("Email not confirmed"));
  await page.locator("#auth-submit").click();
  await expect(page.locator("#auth-message")).toContainText("henüz doğrulanmamış");
  await expect(page.locator("#resend-confirmation")).toBeVisible();
});

test("login, navigation, calculation save/edit, sync, CSV export and logout",async({page})=>{
  await page.locator("#email").fill("buyer@example.com");
  await page.locator("#password").fill("StrongPass123");
  await page.locator("#auth-submit").click();
  await expect(page.locator("#app-view")).not.toHaveClass(/hidden/);
  await expect(page.locator("#user-email")).toHaveText("buyer@example.com");
  await page.locator('[data-page="calculator"]').click();
  await expect(page.locator("#page-calculator")).not.toHaveClass(/hidden/);
  await page.locator("#product-name").fill("Test kulaklık");
  await page.locator("#price").fill("1500");
  await page.locator("#cost").fill("600");
  await page.locator("#calc-form button[type=submit]").click();
  await expect(page.locator("#page-records")).not.toHaveClass(/hidden/);
  await expect(page.locator("#records-body")).toContainText("Test kulaklık");
  await page.locator('[data-edit]').first().click();
  await expect(page.locator("#product-name")).toHaveValue("Test kulaklık");
  await page.locator("#reset-calc").click();
  await page.locator('[data-page="overview"]').click();
  await page.locator('[data-go="calculator"]').click();
  await page.locator("#product-name").fill("Yeni ürün");
  await page.locator("#calc-form button[type=submit]").click();
  await page.locator("#record-search").fill("Yeni");
  await expect(page.locator("#records-body")).toContainText("Yeni ürün");
  await page.locator("#record-filter").selectOption("all");
  await page.locator("#record-sort").selectOption("name");
  await page.locator("#sync-button").click();
  const downloadPromise=page.waitForEvent("download",{timeout:10000});
  await page.locator("#export-button").click();
  const download=await downloadPromise;
  expect(download.suggestedFilename()).toBe("profitlens-hesaplar.csv");
  await page.locator("#signout-button").click();
  await expect(page.locator("#auth-view")).not.toHaveClass(/hidden/);
  expect(await page.evaluate(()=>window.__plMock.calls.some(x=>x[0]==="signOut"))).toBeTruthy();
});

test("forgot password and password recovery update",async({page})=>{
  await page.locator("#email").fill("buyer@example.com");
  await page.locator("#forgot-password").click();
  await expect(page.locator("#auth-message")).toContainText("Şifre sıfırlama bağlantısı gönderildi");
  await page.evaluate(()=>window.__plMock.emit("PASSWORD_RECOVERY",{user:{id:"user-1",email:"buyer@example.com"}}));
  await expect(page.locator("#reset-panel")).toBeVisible();
  await page.locator("#new-password").fill("NewStrongPass123");
  await page.locator("#reset-form button[type=submit]").click();
  await expect(page.locator("#auth-message")).toContainText("Yeni şifreniz kaydedildi");
  expect(await page.evaluate(()=>window.__plMock.calls.some(x=>x[0]==="updateUser"))).toBeTruthy();
});

// Covers email confirmation, recovery, and workspace controls.

// Auth form and all workspace navigation actions are exercised in Chromium.
