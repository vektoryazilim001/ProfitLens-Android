import { test, expect } from "@playwright/test";
const user={id:"u1",email:"a@b.com",aud:"authenticated",role:"authenticated"};
const rec=(id)=>({id,name:"Ürün "+id,currency:"TRY",date:1798000000000,cost:500,price:1000,fee:15,shipping:45,advertising:20,tax:0,extra:0,reserve:0,target:20});
async function login(page,posts){
  await page.addInitScript(r=>localStorage.setItem("profitlens_web_records_u1",r),JSON.stringify([rec("silinmis")]));
  await page.route("**/*.supabase.co/**",route=>{const q=route.request();let body={};
    if(q.url().includes("/auth/v1/token"))body={access_token:"x.y.z",token_type:"bearer",expires_in:3600,expires_at:Math.floor(Date.now()/1000)+3600,refresh_token:"r",user};
    else if(q.url().includes("/auth/v1/user"))body=user;
    else if(q.url().includes("calculation_records")){if(q.method()==="POST"){posts.push(q.postDataJSON());body=[];}else body=[{record_id:"silinmis",payload:{},deleted_at:"2026-12-25T00:00:00Z"},{record_id:"kalan",payload:rec("kalan")}];}
    route.fulfill({json:body,headers:{"access-control-allow-origin":"*","access-control-allow-headers":"*"}});});
  await page.goto("/");await page.fill("#email",user.email);await page.fill("#password","12345678");await page.click("#auth-submit");
  await expect(page.locator("#sync-label")).toContainText("Eşitlendi");
}
test("silinen kayıt gizlenir, silme buluta yazılır, negatif reddedilir",async({page})=>{
  const posts=[];await login(page,posts);
  await expect(page.locator("#metric-count")).toHaveText("1");
  await page.locator('[data-page="records"]').first().click();
  await page.click("[data-delete]");await page.click("[data-delete]");
  await expect(page.locator("#records-body")).toContainText("kayıt bulunamadı");
  expect(posts.at(-1)[0].deleted_at).toBeTruthy();
  await page.locator('[data-page="calculator"]').first().click();
  await page.fill("#cost","-50");
  await expect(page.locator("#calc-message")).toContainText("Negatif");
});
test("telefonda çıkış, CSV ve kayıt değerleri görünür",async({page})=>{
  await page.setViewportSize({width:390,height:844});await login(page,[]);
  await expect(page.locator("#signout-button")).toBeVisible();
  await expect(page.locator("#export-button")).toBeVisible();
  await page.locator('[data-page="records"]').first().click();
  await expect(page.locator("[data-delete]")).toBeInViewport();
});
