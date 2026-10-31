// Two-player end-to-end run. Usage: node e2e/two-player.cjs <admin-invite-code>
const { chromium } = require("playwright");
const path = require("path");
const OUT = path.join(__dirname, "shots");
// Requires: gateway running (e2e/gateway) and the app on :3000 built against it. See README → Testing.
const BASE = "http://localhost:3000";
const code = process.argv[2];
require("fs").mkdirSync(OUT, { recursive: true });

const errors = [];
let A, B;
function watch(page, who) {
  page.on("pageerror", (e) => errors.push(`[${who}] pageerror: ${e.message}`));
  page.on("console", (m) => {
    if (m.type() === "error" && !/websocket|caret-color|Failed to load resource.*(404|406)/i.test(m.text())) errors.push(`[${who}] console: ${m.text()}`);
  });
}
const shot = (page, name) => page.screenshot({ path: path.join(OUT, `${name}.png`), fullPage: true });
const step = (s) => console.log("▶", s);

(async () => {
  const browser = await chromium.launch();
  const ctxA = await browser.newContext({ viewport: { width: 1360, height: 900 } });
  const ctxB = await browser.newContext({ viewport: { width: 390, height: 844 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true });
  A = await ctxA.newPage();
  B = await ctxB.newPage();
  watch(A, "A");
  watch(B, "B");

  // meme image for the drop
  const art = await browser.newPage({ viewport: { width: 800, height: 600 } });
  await art.setContent(`<body style="margin:0;background:#111;display:grid;place-items:center;height:100vh;font:bold 64px sans-serif;color:#3dff8b;text-align:center">DAY 1<br><span style="font-size:36px;color:#fff">me pretending this will be easy</span></body>`);
  const memePath = path.join(OUT, "meme.png");
  await art.screenshot({ path: memePath });
  await art.close();

  step("A registers with bootstrap invite");
  await A.goto(`${BASE}/register`);
  await shot(A, "01-register");
  await A.fill("#invite", code);
  await A.fill("#username", "Commander");
  await A.fill("#email", "a@test.io");
  await A.fill("#password", "supersecret1");
  await A.click("button[type=submit]");
  await A.waitForURL(`${BASE}/`, { timeout: 20000 });
  await A.waitForSelector("text=OPERATION: NOVEMBER");
  await shot(A, "02-dashboard-admin-alone");

  step("bad invite is rejected");
  await B.goto(`${BASE}/register`);
  await B.fill("#invite", "NNN-NOTREAL");
  await B.fill("#username", "Sarge");
  await B.fill("#email", "b@test.io");
  await B.fill("#password", "supersecret2");
  await B.click("button[type=submit]");
  await B.waitForSelector("text=Invalid, used or expired invite code.");

  step("A generates an invite");
  await A.goto(`${BASE}/admin`);
  await A.click("text=Generate invite code");
  const inviteEl = await A.waitForSelector("code");
  const invite = (await inviteEl.textContent()).trim();
  console.log("  invite:", invite);
  await shot(A, "03-admin-overview");

  step("B registers on mobile");
  await B.fill("#invite", invite);
  await B.click("button[type=submit]");
  await B.waitForURL(`${BASE}/`, { timeout: 20000 });
  await B.waitForSelector("h3:has-text(\"Sarge\")");
  await shot(B, "04-dashboard-player-mobile");

  step("A uploads today's drop");
  await A.goto(`${BASE}/admin?tab=drops`);
  await A.fill("#drop-title", "Day one briefing");
  await A.fill("#drop-caption", "Thirty days. Two operatives. Zero excuses.");
  await A.setInputFiles('input[name="image"]', memePath);
  await A.click("text=Arm drop");
  await A.waitForSelector("li >> text=Day one briefing", { timeout: 20000 });
  await shot(A, "05-admin-drops");

  step("B must open the drop before checking in");
  await B.goto(`${BASE}/drop`);
  await B.waitForSelector("text=Tap to open today's drop");
  await shot(B, "06-drop-sealed-mobile");
  await B.click("text=Tap to open today's drop");
  await B.waitForSelector("img[alt='Day one briefing']", { timeout: 15000 });

  step("B checks in: STILL STANDING");
  await B.waitForFunction(() => [...document.images].every((i) => i.complete));
  await B.waitForLoadState("networkidle");
  await B.click("button[aria-pressed]:has-text('STILL STANDING')");
  await B.waitForSelector("button[aria-pressed=true]:has-text('STILL STANDING')");
  await B.click("button:has-text('Confirm: STANDING')");
  await B.waitForSelector("text=Achievement unlocked", { timeout: 15000 });
  await shot(B, "07-achievement-popup-mobile");
  await B.mouse.click(20, 20);
  // dismiss any queued popups
  for (let i = 0; i < 4; i++) {
    if (await B.isVisible("text=Tap to continue")) {
      await B.click("text=Tap to continue");
      await B.waitForTimeout(400);
    }
  }
  await B.waitForSelector("text=Field report filed");
  await shot(B, "08-drop-reported-mobile");

  step("A's dashboard updates live (no reload)");
  await A.goto(`${BASE}/`);
  const beforeB = await A.textContent("body");
  console.log("  A sees Sarge points before:", /Sarge/.test(beforeB));
  // B amends to trigger a realtime change while A watches
  await B.click("text=Amend report");
  await B.selectOption("#amend-response", "completed");
  await B.fill("#amend-reason", "it was actually a full completion");
  await B.click("text=File amendment");
  await B.waitForSelector("text=Audit trail");
  await A.waitForFunction(() => document.body.innerText.includes("Sarge") && /REPORTED|Reported|COMPLETED/i.test(document.body.innerText), null, { timeout: 15000 });

  step("A checks in too (admin is exempt from the drop gate)");
  await A.goto(`${BASE}/drop`);
  await A.waitForLoadState("networkidle");
  await A.click("button[aria-pressed]:has-text('CHALLENGE COMPLETED')");
  await A.click("button:has-text('Confirm: COMPLETED')");
  await A.waitForSelector("text=Achievement unlocked", { timeout: 15000 });
  await shot(A, "09-admin-popup");
  for (let i = 0; i < 5; i++) {
    if (await A.isVisible("text=Tap to continue")) {
      await A.click("text=Tap to continue");
      await A.waitForTimeout(400);
    }
  }

  step("A awards a bonus and creates a challenge");
  await A.goto(`${BASE}/admin?tab=points`);
  await A.selectOption("#bonus-user", { label: "Sarge" });
  await A.fill("#bonus-amount", "25");
  await A.fill("#bonus-reason", "Best meme of day one");
  await A.click("text=Authorize");
  await A.waitForSelector("text=+25 points recorded.");
  await shot(A, "10-admin-points");
  await A.goto(`${BASE}/admin?tab=challenges`);
  await A.click("text=Predict tomorrow's leader");
  await A.click("text=Issue challenge");
  await A.waitForSelector("li >> text=Predict tomorrow's leader");

  step("B gets notifications + completes the challenge");
  await B.goto(`${BASE}/notifications`);
  await B.waitForSelector("text=BONUS AUTHORIZED");
  await shot(B, "11-notifications-mobile");
  await B.click("button[aria-label='Mark all read']");
  await B.waitForSelector("text=0 unread");
  await B.goto(`${BASE}/challenges`);
  await B.fill("textarea[name=response]", "Me. Obviously. By 40.");
  await B.click("text=Mark complete");
  await B.waitForSelector("text=Completed");
  await shot(B, "12-challenges-mobile");

  step("tour every page on both devices");
  for (const [p, name] of [
    ["/", "dashboard"],
    ["/leaderboard", "leaderboard"],
    ["/achievements", "achievements"],
    ["/stats", "stats"],
    ["/archive", "archive"],
    ["/profile", "profile"],
  ]) {
    await A.goto(BASE + p);
    await A.waitForLoadState("networkidle");
    await A.waitForTimeout(1200);
    await shot(A, `20-${name}-desktop`);
    await B.goto(BASE + p);
    await B.waitForLoadState("networkidle");
    await B.waitForTimeout(1200);
    await shot(B, `21-${name}-mobile`);
  }
  for (const tab of ["achievements", "settings", "history"]) {
    await A.goto(`${BASE}/admin?tab=${tab}`);
    await shot(A, `30-admin-${tab}`);
  }

  step("player cannot open command");
  await B.goto(`${BASE}/admin`);
  await B.waitForURL(`${BASE}/`);

  step("B edits profile");
  await B.goto(`${BASE}/profile`);
  await B.selectOption("#player_title", "IRON WILL");
  await B.click("text=Save dossier");
  await B.waitForSelector("text=Dossier updated.");

  // horizontal overflow check on mobile
  for (const p of ["/", "/drop", "/leaderboard", "/achievements", "/stats", "/archive", "/profile", "/challenges", "/notifications"]) {
    await B.goto(BASE + p);
    const overflow = await B.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
    if (overflow > 1) errors.push(`[B] horizontal overflow ${overflow}px on ${p}`);
  }

  console.log("\nERRORS:", errors.length ? "\n" + errors.join("\n") : "none");
  await browser.close();
})().catch(async (e) => {
  console.error("FAILED:", e.message);
  if (A) await A.screenshot({ path: path.join(OUT, "fail-A.png"), fullPage: true }).catch(() => {});
  if (B) await B.screenshot({ path: path.join(OUT, "fail-B.png"), fullPage: true }).catch(() => {});
  console.log("ERRORS so far:", errors);
  process.exit(1);
});
