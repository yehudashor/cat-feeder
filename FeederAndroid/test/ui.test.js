// node FeederAndroid/test/ui.test.js — drives the real page in a browser against a fake feeder.
const { chromium } = require("playwright"), path = require("path"), assert = require("assert");
(async () => {
  const b = await chromium.launch(), pg = await b.newPage({ viewport: { width: 412, height: 915 }, deviceScaleFactor: 1 });
  const errs = []; pg.on("pageerror", e => errs.push(e.message));
  await pg.addInitScript(() => {
    const dev = { schedule: "7f11370100000007f1237010000000", sent: [] };
    window.__dev = dev;
    const reply = (id, o) => setTimeout(() => window.__reply(id, JSON.stringify(o)), 0);
    window.Native = {
      deviceId: () => "dev1", configError: () => "", overlayRunning: () => false, toggleOverlay() {}, toast() {},
      configSummary: () => JSON.stringify({ configured: true, accessIdMasked: "abcd••••wxyz", hasSecret: true, endpoint: "https://openapi.tuyaeu.com", deviceId: "dev1", deviceName: "מאכיל" }),
      history: (id) => reply(id, { records: [{ t: Date.now() - 3600e3, n: 1, src: "manual" }], synced_at: Date.now() }),
      call(id, method, p, q, body) {
        if (method === "POST") { const o = JSON.parse(JSON.parse(body).properties); dev.sent.push(o); if (o.schedule !== undefined) dev.schedule = o.schedule; return reply(id, { success: true }); }
        if (p.endsWith("/shadow/properties")) return reply(id, { success: true, result: { properties: [{ code: "schedule", value: dev.schedule }, { code: "food_storage_status", value: "full" }] } });
        reply(id, { success: true, result: { is_online: true, name: "מאכיל" } });
      },
    };
  });
  await pg.goto("file://" + path.join(__dirname, "../assets/index.html"));
  await pg.waitForFunction(() => document.querySelector("#state").innerText.includes("מחובר"));
  const shot = n => process.env.SHOTS && pg.screenshot({ path: path.join(process.env.SHOTS, n + ".png"), fullPage: true });
  const noLatin = async where => { const t = (await pg.innerText("body")).replace(/abcd••••wxyz/, ""); const m = t.match(/[A-Za-z\u3000-\u9fff]+/g); assert.strictEqual(m, null, `${where}: not Hebrew: ${m}`); };
  await noLatin("feed"); await shot("1-feed");
  await pg.click("#feedBtn");
  await pg.waitForFunction(() => window.__dev.sent.length === 1);
  assert.deepStrictEqual(await pg.evaluate(() => window.__dev.sent[0]), { feed_publish: 1 });

  await pg.click("#nav-plan");
  assert.strictEqual(await pg.locator(".meal").count(), 2);
  assert.strictEqual(await pg.locator(".meal.off").count(), 2);          // both came switched off
  await pg.fill("#qTimes", "19:00, 07:30"); await pg.click("#qAdd");     // several at once, sorted by time
  assert.deepStrictEqual(await pg.locator(".mtime").allInnerTexts(), ["07:30", "11:37", "12:37", "19:00"]);
  await pg.click("#selMode"); await pg.click('[data-a="all"]'); await pg.click('[data-a="on"]'); await pg.click('[data-a="more"]');
  await pg.click('#bulk .day[data-j="5"]');                              // Saturday off for all
  await noLatin("plan"); await shot("2-plan-bulk");
  assert.strictEqual(await pg.locator(".meal.off").count(), 0);
  await pg.click("#selMode");
  await pg.fill("#pName", "שגרה"); await pg.click("#pSave");
  await pg.click("#save");
  await pg.waitForFunction(() => window.__dev.sent.length === 2, null, { timeout: 15000 });
  const sched = await pg.evaluate(() => window.__dev.schedule);
  assert.strictEqual(sched, "7d0730021000000" + "7d1137021000000" + "7d1237021000000" + "7d1900021000000");
  await pg.waitForFunction(() => document.querySelector("#savebar").hidden);
  await shot("3-plan");
  await pg.click("#nav-hist"); await noLatin("history"); await shot("4-history");
  await pg.click("#nav-feed"); await pg.click("#openSettings"); await noLatin("settings"); await shot("5-settings");
  await pg.click("#changeCfg"); await noLatin("setup form"); await shot("6-setup");
  // a plan that could not be read is never overwritten
  await pg.evaluate(() => { window.__dev.schedule = "garbage"; window.__dev.sent.length = 0; });
  await pg.click("#setupClose"); await pg.click("#refresh"); await pg.click("#nav-plan"); await pg.click("#add"); await pg.click("#save");
  await pg.waitForTimeout(500);
  assert.strictEqual(await pg.evaluate(() => window.__dev.schedule), "garbage");
  assert.strictEqual(await pg.evaluate(() => window.__dev.sent.length), 0);
  assert.deepStrictEqual(errs, []);
  await b.close(); console.log("ok");
})().catch(e => { console.error(e); process.exit(1); });
