// Wateen Friends: a Cloudflare Worker (free plan) that passes locked boxes between friends' phones.
// Each box is locked on one phone and opens only on the other, so this server never sees a name, a
// number or a key. It does know which random ids are friends, and when a box was last changed.
// One file, no build step: paste it into the Cloudflare editor. Setup: friends-server/README.md.
//
// Needs one thing set on the worker: a D1 database binding named DB. The tables make themselves.
//
// Every request carries "Authorization: Bearer <secret>", a random secret made on the phone. The
// person's id is the SHA-256 of it, so there are no accounts, emails or passwords to keep.

const MAX_BOX = 1_500_000;          // a friend's box (D1 allows 2 MB in one row)
const MAX_NOTE = 4_000;             // an invitation or a request
const DAY = 86_400_000;
const INVITE_LIFE = DAY, REQUEST_LIFE = 30 * DAY, BOX_LIFE = 90 * DAY;
const MAX_FRIENDS = 50, MAX_INVITES = 5, MAX_REQUESTS = 50;
const PER_HOUR = { guess: 30, write: 600 };

const TABLES = [
  "CREATE TABLE IF NOT EXISTS invites (lookup TEXT PRIMARY KEY, owner TEXT NOT NULL, box TEXT NOT NULL, expires INTEGER NOT NULL)",
  "CREATE INDEX IF NOT EXISTS invites_owner ON invites (owner)",
  "CREATE TABLE IF NOT EXISTS requests (owner TEXT NOT NULL, sender TEXT NOT NULL, lookup TEXT NOT NULL, box TEXT NOT NULL, expires INTEGER NOT NULL, PRIMARY KEY (owner, sender))",
  "CREATE INDEX IF NOT EXISTS requests_sender ON requests (sender)",
  "CREATE TABLE IF NOT EXISTS links (a TEXT NOT NULL, b TEXT NOT NULL, PRIMARY KEY (a, b))",
  "CREATE TABLE IF NOT EXISTS boxes (sender TEXT NOT NULL, owner TEXT NOT NULL, box TEXT NOT NULL, updated INTEGER NOT NULL, PRIMARY KEY (owner, sender))",
  "CREATE TABLE IF NOT EXISTS tries (who TEXT NOT NULL, hour INTEGER NOT NULL, n INTEGER NOT NULL, PRIMARY KEY (who, hour))",
];

class Refused extends Error {
  constructor(status, code) { super(code); this.status = status; this.code = code; }
}
const refuse = (status, code) => { throw new Refused(status, code); };

const ready = new WeakMap();
function prepare(db) {
  if (!ready.has(db)) {
    const made = db.batch(TABLES.map((t) => db.prepare(t))).catch((e) => { ready.delete(db); throw e; });
    ready.set(db, made);
  }
  return ready.get(db);
}

export default {
  async fetch(request, env) {
    try {
      const path = new URL(request.url).pathname.replace(/\/+$/, "") || "/";
      if (path === "/") return new Response(await health(env), { headers: { "Cache-Control": "no-store" } });
      if (!env.DB) refuse(500, "no-database");
      const me = await person(request);
      await prepare(env.DB);
      return reply(200, await route(request, env.DB, me, path));
    } catch (e) {
      if (e instanceof Refused) return reply(e.status, { error: e.code });
      return reply(500, { error: "server" });
    }
  },
};

/** What its address says in a browser, so whoever set it up can see what is still missing. */
async function health(env) {
  if (!env.DB) return "Almost ready: the database isn't connected. Add a D1 binding named DB.";
  try { await prepare(env.DB); return "Wateen Friends is running."; } catch { return "Almost ready: the database didn't answer. Check the D1 binding named DB."; }
}

const reply = (status, body) => new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json", "Cache-Control": "no-store" } });

const SECRET = /^[A-Za-z0-9_-]{43}$/, ID = /^[0-9a-f]{64}$/, LOOKUP = /^[0-9a-f]{32}$/, BOX = /^[A-Za-z0-9+/]+={0,2}$/;

async function sha(text) {
  const d = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(d)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

async function person(request) {
  const secret = (request.headers.get("Authorization") || "").replace(/^Bearer /, "");
  if (!SECRET.test(secret)) refuse(401, "who");
  return sha(secret);
}

async function body(request, max) {
  if (Number(request.headers.get("Content-Length") || 0) > max + 1_000) refuse(413, "too-big");
  const raw = await request.text();
  if (raw.length > max + 1_000) refuse(413, "too-big");
  let d;
  try { d = JSON.parse(raw); } catch { refuse(400, "not-json"); }
  if (!d || typeof d !== "object") refuse(400, "not-json");
  return d;
}

function checkedBox(d, max) {
  if (typeof d.box !== "string" || !BOX.test(d.box)) refuse(400, "box");
  if (d.box.length > max) refuse(413, "too-big");
  return d.box;
}
const checked = (v, form, name) => (typeof v === "string" && form.test(v) ? v : refuse(400, name));

/** Counts per address and hour. The address itself is never stored, only a hash that changes each hour. */
async function limit(request, db, kind) {
  const hour = Math.floor(Date.now() / 3_600_000);
  const who = await sha(`${kind}|${hour}|${request.headers.get("CF-Connecting-IP") || "-"}`);
  const r = await db.prepare("INSERT INTO tries (who, hour, n) VALUES (?, ?, 1) ON CONFLICT (who, hour) DO UPDATE SET n = n + 1 RETURNING n").bind(who, hour).first();
  if (r.n > PER_HOUR[kind]) refuse(429, "slow-down");
}

/** Old things go whenever someone makes an invitation. */
const sweep = (db, now) => [
  db.prepare("DELETE FROM invites WHERE expires <= ?").bind(now),
  db.prepare("DELETE FROM requests WHERE expires <= ?").bind(now),
  db.prepare("DELETE FROM boxes WHERE updated <= ?").bind(now - BOX_LIFE),
  db.prepare("DELETE FROM tries WHERE hour < ?").bind(Math.floor(now / 3_600_000)),
];

const count = async (db, sql, ...v) => (await db.prepare(sql).bind(...v).first()).n;
const areFriends = async (db, a, b) => !!(await db.prepare("SELECT 1 AS x FROM links WHERE a = ? AND b = ?").bind(a, b).first());

async function route(request, db, me, path) {
  const now = Date.now(), at = `${request.method} ${path}`;
  const last = path.split("/").pop();

  // An invitation: found by something only the code gives, locked with the code.
  if (at === "PUT /v1/invite") {
    await limit(request, db, "write");
    const d = await body(request, MAX_NOTE);
    const lookup = checked(d.lookup, LOOKUP, "lookup"), box = checkedBox(d, MAX_NOTE);
    await db.batch(sweep(db, now));
    if (await count(db, "SELECT COUNT(*) AS n FROM invites WHERE owner = ?", me) >= MAX_INVITES) {
      await db.prepare("DELETE FROM invites WHERE lookup = (SELECT lookup FROM invites WHERE owner = ? ORDER BY expires LIMIT 1)").bind(me).run();
    }
    const made = await db.prepare("INSERT INTO invites (lookup, owner, box, expires) VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING").bind(lookup, me, box, now + INVITE_LIFE).run();
    if (!made.meta.changes) refuse(409, "taken");
    return { expires: now + INVITE_LIFE };
  }
  if (request.method === "GET" && path.startsWith("/v1/invite/")) {
    const lookup = checked(last, LOOKUP, "lookup");
    await limit(request, db, "guess");
    const r = await db.prepare("SELECT box, owner FROM invites WHERE lookup = ? AND expires > ?").bind(lookup, now).first();
    if (!r) refuse(404, "no-invite");
    if (r.owner === me) refuse(409, "yourself");
    return { box: r.box };
  }

  // Answering an invitation uses it up and leaves a request for its owner.
  if (at === "POST /v1/request") {
    await limit(request, db, "write");
    const d = await body(request, MAX_NOTE);
    const lookup = checked(d.lookup, LOOKUP, "lookup"), box = checkedBox(d, MAX_NOTE);
    const open = await db.prepare("SELECT owner FROM invites WHERE lookup = ? AND expires > ?").bind(lookup, now).first();
    if (!open) refuse(404, "no-invite");
    if (open.owner === me) refuse(409, "yourself");
    if (await areFriends(db, me, open.owner)) refuse(409, "already");
    if (await count(db, "SELECT COUNT(*) AS n FROM requests WHERE owner = ?", open.owner) >= MAX_REQUESTS) refuse(409, "full");
    const used = await db.prepare("DELETE FROM invites WHERE lookup = ? AND expires > ? RETURNING owner").bind(lookup, now).first();
    if (!used) refuse(404, "no-invite");
    await db.prepare("INSERT INTO requests (owner, sender, lookup, box, expires) VALUES (?, ?, ?, ?, ?) ON CONFLICT (owner, sender) DO UPDATE SET lookup = excluded.lookup, box = excluded.box, expires = excluded.expires")
      .bind(used.owner, me, lookup, box, now + REQUEST_LIFE).run();
    return { to: used.owner };
  }
  if (at === "POST /v1/accept") {
    const from = checked((await body(request, 200)).from, ID, "from");
    if (!(await db.prepare("SELECT 1 AS x FROM requests WHERE owner = ? AND sender = ? AND expires > ?").bind(me, from, now).first())) refuse(404, "no-request");
    for (const p of [me, from]) if (await count(db, "SELECT COUNT(*) AS n FROM links WHERE a = ?", p) >= MAX_FRIENDS) refuse(409, "full");
    await db.batch([
      db.prepare("INSERT INTO links (a, b) VALUES (?, ?), (?, ?) ON CONFLICT DO NOTHING").bind(me, from, from, me),
      db.prepare("DELETE FROM requests WHERE (owner = ? AND sender = ?) OR (owner = ? AND sender = ?)").bind(me, from, from, me),
    ]);
    return { ok: true };
  }
  if (at === "POST /v1/decline") {
    const from = checked((await body(request, 200)).from, ID, "from");
    await db.prepare("DELETE FROM requests WHERE owner = ? AND sender = ?").bind(me, from).run();
    return { ok: true };
  }

  // What waits for this person. "since" asks only for boxes changed after that time.
  if (at === "GET /v1/inbox") {
    const since = Number(new URL(request.url).searchParams.get("since") || 0) || 0;
    const [requests, sent, friends, boxes] = await db.batch([
      db.prepare("SELECT sender AS 'from', lookup, box FROM requests WHERE owner = ? AND expires > ?").bind(me, now),
      db.prepare("SELECT owner FROM requests WHERE sender = ? AND expires > ?").bind(me, now),
      db.prepare("SELECT b FROM links WHERE a = ?").bind(me),
      db.prepare("SELECT sender AS 'from', box, updated FROM boxes WHERE owner = ? AND updated > ? ORDER BY updated").bind(me, since),
    ]);
    // A reply stays within the Worker's memory; the rest comes with the next "since".
    let size = 0;
    const some = boxes.results.filter((b) => (size += b.box.length) === b.box.length || size < 12_000_000);
    return { requests: requests.results, sent: sent.results.map((r) => r.owner), friends: friends.results.map((r) => r.b), boxes: some, more: some.length < boxes.results.length };
  }

  // A friend's box: each send replaces the last one.
  if (request.method === "PUT" && path.startsWith("/v1/box/")) {
    const to = checked(last, ID, "to");
    await limit(request, db, "write");
    const box = checkedBox(await body(request, MAX_BOX), MAX_BOX);
    // Checked in the same step as the write, so a friend removed meanwhile gets nothing.
    const r = await db.prepare("INSERT INTO boxes (sender, owner, box, updated) SELECT ?1, ?2, ?3, MAX(?4, COALESCE((SELECT MAX(updated) + 1 FROM boxes WHERE owner = ?2), 0)) WHERE EXISTS (SELECT 1 FROM links WHERE a = ?1 AND b = ?2) ON CONFLICT (owner, sender) DO UPDATE SET box = excluded.box, updated = excluded.updated")
      .bind(me, to, box, now).run();
    if (!r.meta.changes) refuse(403, "not-friends");
    return { ok: true };
  }
  if (request.method === "DELETE" && path.startsWith("/v1/friend/")) {
    const other = checked(last, ID, "id");
    await db.batch([
      db.prepare("DELETE FROM links WHERE (a = ?1 AND b = ?2) OR (a = ?2 AND b = ?1)").bind(me, other),
      db.prepare("DELETE FROM boxes WHERE (sender = ?1 AND owner = ?2) OR (sender = ?2 AND owner = ?1)").bind(me, other),
      db.prepare("DELETE FROM requests WHERE (sender = ?1 AND owner = ?2) OR (sender = ?2 AND owner = ?1)").bind(me, other),
    ]);
    return { ok: true };
  }
  // Everything about this person, at once.
  if (at === "DELETE /v1/me") {
    await db.batch([
      db.prepare("DELETE FROM invites WHERE owner = ?").bind(me),
      db.prepare("DELETE FROM requests WHERE owner = ?1 OR sender = ?1").bind(me),
      db.prepare("DELETE FROM links WHERE a = ?1 OR b = ?1").bind(me),
      db.prepare("DELETE FROM boxes WHERE owner = ?1 OR sender = ?1").bind(me),
    ]);
    return { ok: true };
  }
  refuse(404, "no-route");
}
