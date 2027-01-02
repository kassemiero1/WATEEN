// The real worker and a real (local) D1 database, no network.
import { test, before, after } from "node:test";
import assert from "node:assert/strict";
import { createHash, randomBytes } from "node:crypto";
import { fileURLToPath } from "node:url";
import { Miniflare } from "miniflare";

let mf;
before(async () => {
  mf = new Miniflare({ modules: true, scriptPath: fileURLToPath(new URL("../worker.js", import.meta.url)), compatibilityDate: "2025-10-01", d1Databases: ["DB"] });
  await mf.ready;
});
after(() => mf.dispose());

const someone = (ip) => { const secret = randomBytes(32).toString("base64url"); return { secret, ip: ip ?? randomBytes(6).toString("hex"), id: createHash("sha256").update(secret).digest("hex") }; };
const lookup = () => randomBytes(16).toString("hex");
const box = (t) => Buffer.from(t).toString("base64");
async function ask(who, method, path, body) {
  const r = await mf.dispatchFetch("http://x" + path, { method, headers: { ...(who && { Authorization: "Bearer " + who.secret, "CF-Connecting-IP": who.ip }) }, body: body && JSON.stringify(body) });
  const text = await r.text();
  return { status: r.status, ...(text.startsWith("{") ? JSON.parse(text) : { text }) };
}
async function friends(a = someone(), b = someone()) {
  const l = lookup();
  assert.equal((await ask(a, "PUT", "/v1/invite", { lookup: l, box: box("hi") })).status, 200);
  assert.equal((await ask(b, "POST", "/v1/request", { lookup: l, box: box("me") })).to, a.id);
  assert.equal((await ask(a, "POST", "/v1/accept", { from: b.id })).status, 200);
  return [a, b];
}

test("a stranger gets nothing", async () => {
  assert.equal((await ask(null, "GET", "/")).text, "Wateen Friends is running.");
  assert.equal((await ask(null, "GET", "/v1/inbox")).status, 401);
  assert.equal((await ask({ secret: "short", ip: "1" }, "GET", "/v1/inbox")).status, 401);
  const a = someone();
  assert.deepEqual({ ...(await ask(a, "GET", "/v1/inbox")) }, { status: 200, requests: [], sent: [], friends: [], boxes: [], more: false });
  assert.equal((await ask(a, "PUT", "/v1/box/" + someone().id, { box: box("x") })).status, 403);
  assert.equal((await ask(a, "GET", "/v1/nothing")).status, 404);
});

test("an invitation works once, and never for yourself", async () => {
  const a = someone(), b = someone(), c = someone(), l = lookup();
  await ask(a, "PUT", "/v1/invite", { lookup: l, box: box("locked") });
  assert.equal((await ask(c, "PUT", "/v1/invite", { lookup: l, box: box("other") })).status, 409);
  assert.equal((await ask(a, "GET", "/v1/invite/" + l)).error, "yourself");
  assert.equal((await ask(a, "POST", "/v1/request", { lookup: l, box: box("x") })).error, "yourself");
  assert.equal((await ask(b, "GET", "/v1/invite/" + l)).box, box("locked"));
  assert.equal((await ask(b, "POST", "/v1/request", { lookup: l, box: box("from b") })).to, a.id);
  assert.equal((await ask(c, "GET", "/v1/invite/" + l)).error, "no-invite");
  assert.equal((await ask(c, "POST", "/v1/request", { lookup: l, box: box("x") })).status, 404);
  assert.deepEqual((await ask(a, "GET", "/v1/inbox")).requests, [{ from: b.id, lookup: l, box: box("from b") }]);
  assert.deepEqual((await ask(b, "GET", "/v1/inbox")).sent, [a.id]);
});

test("two people answering at once: one gets it", async () => {
  const a = someone(), l = lookup();
  await ask(a, "PUT", "/v1/invite", { lookup: l, box: box("one") });
  const all = await Promise.all(Array.from({ length: 6 }, () => ask(someone(), "POST", "/v1/request", { lookup: l, box: box("me") })));
  assert.equal(all.filter((r) => r.status === 200).length, 1);
});

test("nothing is shared before the yes, and a no leaves no trace", async () => {
  const a = someone(), b = someone(), l = lookup();
  await ask(a, "PUT", "/v1/invite", { lookup: l, box: box("hi") });
  await ask(b, "POST", "/v1/request", { lookup: l, box: box("me") });
  assert.equal((await ask(b, "PUT", "/v1/box/" + a.id, { box: box("early") })).status, 403);
  assert.equal((await ask(b, "POST", "/v1/accept", { from: a.id })).status, 404);      // only the owner can say yes
  await ask(a, "POST", "/v1/decline", { from: b.id });
  const inbox = await ask(b, "GET", "/v1/inbox");
  assert.deepEqual([inbox.sent, inbox.friends], [[], []]);
});

test("boxes go only to the friend, replace the last, and come by time", async () => {
  const [a, b] = await friends(), [, c] = await friends(a);
  await ask(a, "PUT", "/v1/box/" + b.id, { box: box("for b") });
  await ask(a, "PUT", "/v1/box/" + c.id, { box: box("for c") });
  let got = await ask(b, "GET", "/v1/inbox");
  assert.deepEqual(got.boxes.map((x) => [x.from, x.box]), [[a.id, box("for b")]]);
  const t = got.boxes[0].updated;
  assert.deepEqual((await ask(b, "GET", "/v1/inbox?since=" + t)).boxes, []);
  await ask(a, "PUT", "/v1/box/" + b.id, { box: box("newer") });
  got = await ask(b, "GET", "/v1/inbox?since=" + t);
  assert.deepEqual(got.boxes.map((x) => x.box), [box("newer")]);
  assert.deepEqual((await ask(a, "GET", "/v1/inbox")).friends.sort(), [b.id, c.id].sort());
});

test("removing a friend empties both sides", async () => {
  const [a, b] = await friends();
  await ask(a, "PUT", "/v1/box/" + b.id, { box: box("1") });
  await ask(b, "PUT", "/v1/box/" + a.id, { box: box("2") });
  await ask(b, "DELETE", "/v1/friend/" + a.id);
  for (const p of [a, b]) { const i = await ask(p, "GET", "/v1/inbox"); assert.deepEqual([i.friends, i.boxes], [[], []]); }
  assert.equal((await ask(a, "PUT", "/v1/box/" + b.id, { box: box("3") })).status, 403);
});

test("leaving removes everything about a person and nothing else", async () => {
  const [a, b] = await friends(), [, c] = await friends(a);
  await ask(b, "PUT", "/v1/box/" + a.id, { box: box("b") });
  await ask(c, "PUT", "/v1/box/" + a.id, { box: box("c") });
  await ask(b, "DELETE", "/v1/me");
  const i = await ask(a, "GET", "/v1/inbox");
  assert.deepEqual([i.friends, i.boxes.map((x) => x.from)], [[c.id], [c.id]]);
});

test("wrong or huge input is refused", async () => {
  const [a, b] = await friends();
  assert.equal((await ask(a, "PUT", "/v1/box/" + b.id, { box: "<script>" })).status, 400);
  assert.equal((await ask(a, "PUT", "/v1/box/" + b.id, { box: "A".repeat(1_600_000) })).status, 413);
  assert.equal((await ask(a, "PUT", "/v1/box/" + b.id, { box: "A".repeat(1_400_000) })).status, 200);
  assert.equal((await ask(a, "PUT", "/v1/invite", { lookup: "x", box: box("x") })).status, 400);
  assert.equal((await ask(a, "PUT", "/v1/invite", { lookup: lookup(), box: "A".repeat(4_500) })).status, 413);
});

test("guessing codes is stopped", async () => {
  const g = someone();
  const all = [];
  for (let k = 0; k < 32; k++) all.push((await ask(someone(g.ip), "GET", "/v1/invite/" + lookup())).status);
  assert.deepEqual([all.filter((s) => s === 404).length, all.filter((s) => s === 429).length], [30, 2]);
});

test("old invitations and boxes go", async () => {
  const [a, b] = await friends(), l = lookup(), db = await mf.getD1Database("DB");
  await ask(a, "PUT", "/v1/box/" + b.id, { box: box("old") });
  await ask(a, "PUT", "/v1/invite", { lookup: l, box: box("old") });
  await db.prepare("UPDATE invites SET expires = 1 WHERE lookup = ?").bind(l).run();
  await db.prepare("UPDATE boxes SET updated = 1 WHERE owner = ?").bind(b.id).run();
  assert.equal((await ask(b, "GET", "/v1/invite/" + l)).status, 404);
  await ask(b, "PUT", "/v1/invite", { lookup: lookup(), box: box("new") });
  assert.equal((await db.prepare("SELECT COUNT(*) AS n FROM invites WHERE lookup = ?").bind(l).first()).n, 0);
  assert.deepEqual((await ask(b, "GET", "/v1/inbox")).boxes, []);
  assert.deepEqual((await ask(b, "GET", "/v1/inbox")).friends, [a.id]);
});

test("its page says so when the database isn't connected yet", async () => {
  const bare = new Miniflare({ modules: true, scriptPath: fileURLToPath(new URL("../worker.js", import.meta.url)), compatibilityDate: "2025-10-01" });
  try { assert.match(await (await bare.dispatchFetch("http://x/")).text(), /^Almost ready/); } finally { await bare.dispose(); }
});
