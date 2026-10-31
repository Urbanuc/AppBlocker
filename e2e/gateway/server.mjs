// Test-only gateway emulating the subset of Supabase (GoTrue, PostgREST,
// Storage, Realtime) used by NNN CONTROL, backed by a real local PostgreSQL so
// RLS, triggers and RPCs run for real. NOT for production.
import crypto from "node:crypto";
import fs from "node:fs";
import http from "node:http";
import path from "node:path";
import pg from "pg";
import { WebSocketServer } from "ws";

const PORT = Number(process.env.PORT ?? 54321);
const SECRET = "test-secret-for-local-e2e-only";
const FILES = path.join(path.dirname(new URL(import.meta.url).pathname), "files");
pg.types.setTypeParser(1082, (v) => v); // dates as YYYY-MM-DD like PostgREST
const pool = new pg.Pool({ database: process.env.PGDATABASE ?? "nnn_e2e", max: 10 });

/* ------------------------------------------------------------ jwt */
const b64 = (o) => Buffer.from(JSON.stringify(o)).toString("base64url");
function sign(claims) {
  const head = b64({ alg: "HS256", typ: "JWT" });
  const body = b64(claims);
  const sig = crypto.createHmac("sha256", SECRET).update(`${head}.${body}`).digest("base64url");
  return `${head}.${body}.${sig}`;
}
function verify(token) {
  if (!token) return null;
  const [h, b, s] = token.split(".");
  if (!s) return null;
  const sig = crypto.createHmac("sha256", SECRET).update(`${h}.${b}`).digest("base64url");
  if (sig !== s) return null;
  const claims = JSON.parse(Buffer.from(b, "base64url").toString());
  if (claims.exp && claims.exp * 1000 < Date.now()) return null;
  return claims;
}
const bearer = (req) => verify((req.headers.authorization ?? "").replace(/^Bearer /i, ""));

/* ------------------------------------------------------------ helpers */
const send = (res, status, body, headers = {}) => {
  res.writeHead(status, { "content-type": "application/json", "access-control-allow-origin": "*", ...headers });
  res.end(body === undefined ? "" : typeof body === "string" ? body : JSON.stringify(body));
};
const readBody = (req) =>
  new Promise((resolve) => {
    const chunks = [];
    req.on("data", (c) => chunks.push(c));
    req.on("end", () => resolve(Buffer.concat(chunks)));
  });
const ident = (s) => {
  if (!/^[a-z_][a-z0-9_]*$/.test(s)) throw Object.assign(new Error(`bad identifier ${s}`), { status: 400 });
  return `"${s}"`;
};
function pgError(e) {
  const status = e.status ?? (e.code === "42501" ? 403 : e.code === "23505" ? 409 : e.code === "PGRST116" ? 406 : 400);
  return [status, { code: e.code ?? "", message: e.message, details: e.detail ?? null, hint: e.hint ?? null }];
}

/** Runs fn inside a transaction with the request's role + JWT claims (like PostgREST). */
async function asUser(claims, fn) {
  const c = await pool.connect();
  try {
    await c.query("begin");
    await c.query(`set local role ${claims ? "authenticated" : "anon"}`);
    await c.query("select set_config('request.jwt.claim.sub', $1, true), set_config('request.jwt.claims', $2, true)", [
      claims?.sub ?? "",
      JSON.stringify(claims ?? { role: "anon" }),
    ]);
    const out = await fn(c);
    await c.query("commit");
    return out;
  } catch (e) {
    await c.query("rollback").catch(() => {});
    throw e;
  } finally {
    c.release();
  }
}

/* ------------------------------------------------------------ auth */
async function userJson(id) {
  const { rows } = await pool.query("select id, email, raw_user_meta_data, created_at from auth.users where id = $1", [id]);
  const u = rows[0];
  if (!u) return null;
  return { id: u.id, aud: "authenticated", role: "authenticated", email: u.email, app_metadata: { provider: "email" }, user_metadata: u.raw_user_meta_data, created_at: u.created_at };
}
async function session(id) {
  const user = await userJson(id);
  const now = Math.floor(Date.now() / 1000);
  const access_token = sign({ sub: id, role: "authenticated", aud: "authenticated", email: user.email, iat: now, exp: now + 3600, session_id: crypto.randomUUID() });
  return { access_token, token_type: "bearer", expires_in: 3600, expires_at: now + 3600, refresh_token: `${id}.${crypto.randomUUID()}`, user };
}

async function handleAuth(req, res, url) {
  const p = url.pathname.replace("/auth/v1", "");
  if (p === "/signup" && req.method === "POST") {
    const body = JSON.parse((await readBody(req)).toString() || "{}");
    try {
      const { rows } = await pool.query(
        "insert into auth.users (email, encrypted_password, raw_user_meta_data) values ($1, extensions.crypt($2, extensions.gen_salt('bf')), $3) returning id",
        [body.email, body.password, body.data ?? {}],
      );
      return send(res, 200, await session(rows[0].id));
    } catch (e) {
      console.error("signup failed:", e.message);
      return send(res, 500, { code: 500, error_code: "unexpected_failure", msg: "Database error saving new user" });
    }
  }
  if (p === "/token" && req.method === "POST") {
    const body = JSON.parse((await readBody(req)).toString() || "{}");
    const grant = url.searchParams.get("grant_type");
    if (grant === "password") {
      const { rows } = await pool.query("select id from auth.users where email = $1 and encrypted_password = extensions.crypt($2, encrypted_password)", [body.email, body.password]);
      if (!rows[0]) return send(res, 400, { code: 400, error_code: "invalid_credentials", msg: "Invalid login credentials" });
      return send(res, 200, await session(rows[0].id));
    }
    if (grant === "refresh_token") {
      const id = String(body.refresh_token ?? "").split(".")[0];
      if (!(await userJson(id).catch(() => null))) return send(res, 400, { msg: "Invalid Refresh Token" });
      return send(res, 200, await session(id));
    }
  }
  if (p === "/user" && req.method === "GET") {
    const claims = bearer(req);
    const user = claims && (await userJson(claims.sub));
    return user ? send(res, 200, user) : send(res, 401, { code: 401, error_code: "bad_jwt", msg: "invalid JWT" });
  }
  if (p === "/logout") return send(res, 204);
  return send(res, 404, { msg: "not found" });
}

/* ------------------------------------------------------------ rest */
const OPS = { eq: "=", neq: "<>", lt: "<", lte: "<=", gt: ">", gte: ">=" };
function whereClause(params, values) {
  const parts = [];
  for (const [k, v] of params) {
    if (["select", "order", "limit", "offset", "columns", "on_conflict"].includes(k)) continue;
    const m = v.match(/^(eq|neq|lt|lte|gt|gte|is|in)\.(.*)$/s);
    if (!m) continue;
    if (m[1] === "is") parts.push(`${ident(k)} is ${m[2] === "null" ? "null" : m[2] === "true" ? "true" : "false"}`);
    else if (m[1] === "in") {
      const items = m[2].replace(/^\(|\)$/g, "").split(",").map((x) => x.replace(/^"|"$/g, ""));
      values.push(items);
      parts.push(`${ident(k)}::text = any($${values.length})`);
    } else {
      values.push(m[2]);
      parts.push(`${ident(k)} ${OPS[m[1]]} $${values.length}`);
    }
  }
  return parts.length ? ` where ${parts.join(" and ")}` : "";
}

async function handleRest(req, res, url) {
  const claims = bearer(req);
  const rest = url.pathname.replace("/rest/v1/", "");
  const prefer = req.headers.prefer ?? "";
  const wantsObject = (req.headers.accept ?? "").includes("vnd.pgrst.object");
  try {
    if (rest.startsWith("rpc/")) {
      const fn = rest.slice(4);
      const args = JSON.parse((await readBody(req)).toString() || "{}");
      const out = await asUser(claims, async (c) => {
        const { rows: meta } = await c.query("select proretset from pg_proc where proname = $1 and pronamespace = 'public'::regnamespace", [fn]);
        if (!meta[0]) throw Object.assign(new Error(`function ${fn} not found`), { code: "PGRST202", status: 404 });
        const keys = Object.keys(args);
        const call = `public.${ident(fn)}(${keys.map((k, i) => `${ident(k)} := $${i + 1}`).join(", ")})`;
        const vals = keys.map((k) => args[k]);
        if (meta[0].proretset) return (await c.query(`select * from ${call}`, vals)).rows;
        return (await c.query(`select ${call} as r`, vals)).rows[0].r;
      });
      return send(res, 200, JSON.stringify(out ?? null));
    }

    const table = ident(rest);
    const values = [];
    const where = whereClause(url.searchParams, values);
    const returning = prefer.includes("return=representation");

    if (req.method === "GET" || req.method === "HEAD") {
      const sel = url.searchParams.get("select") ?? "*";
      const cols = sel === "*" ? "*" : sel.split(",").map((s) => ident(s.trim())).join(", ");
      let sql = `select ${cols} from public.${table}${where}`;
      const order = url.searchParams.get("order");
      if (order) {
        sql += " order by " + order.split(",").map((o) => {
          const [col, dir] = o.split(".");
          return `${ident(col)} ${dir === "desc" ? "desc" : "asc"}`;
        }).join(", ");
      }
      const limit = url.searchParams.get("limit");
      if (limit) sql += ` limit ${Number(limit)}`;
      const rows = await asUser(claims, async (c) => (await c.query(sql, values)).rows);
      const headers = {};
      if (prefer.includes("count=exact")) {
        const n = await asUser(claims, async (c) => (await c.query(`select count(*)::int as n from public.${table}${where}`, values)).rows[0].n);
        headers["content-range"] = `0-${Math.max(0, rows.length - 1)}/${n}`;
      }
      if (req.method === "HEAD") return send(res, 200, undefined, headers);
      if (wantsObject) {
        if (rows.length !== 1) return send(res, 406, { code: "PGRST116", message: "JSON object requested, multiple (or no) rows returned", details: `The result contains ${rows.length} rows`, hint: null });
        return send(res, 200, rows[0], headers);
      }
      return send(res, 200, rows, headers);
    }

    if (req.method === "POST") {
      let body = JSON.parse((await readBody(req)).toString() || "[]");
      if (!Array.isArray(body)) body = [body];
      const out = await asUser(claims, async (c) => {
        const rows = [];
        for (const row of body) {
          const keys = Object.keys(row);
          const r = await c.query(
            `insert into public.${table} (${keys.map(ident).join(", ")}) values (${keys.map((_, i) => `$${i + 1}`).join(", ")}) returning *`,
            keys.map((k) => (row[k] !== null && typeof row[k] === "object" ? JSON.stringify(row[k]) : row[k])),
          );
          rows.push(...r.rows);
        }
        return rows;
      });
      return returning ? send(res, 201, wantsObject ? out[0] : out) : send(res, 201);
    }

    if (req.method === "PATCH") {
      const body = JSON.parse((await readBody(req)).toString() || "{}");
      const keys = Object.keys(body);
      const setVals = keys.map((k) => body[k]);
      const shifted = where.replace(/\$(\d+)/g, (_, n) => `$${Number(n) + keys.length}`);
      const out = await asUser(claims, async (c) =>
        (await c.query(`update public.${table} set ${keys.map((k, i) => `${ident(k)} = $${i + 1}`).join(", ")}${shifted} returning *`, [...setVals, ...values])).rows,
      );
      return returning ? send(res, 200, out) : send(res, 204);
    }

    if (req.method === "DELETE") {
      const out = await asUser(claims, async (c) => (await c.query(`delete from public.${table}${where} returning *`, values)).rows);
      return returning ? send(res, 200, out) : send(res, 204);
    }
    return send(res, 405, { message: "method not allowed" });
  } catch (e) {
    const [status, body] = pgError(e);
    if (status >= 500 || !e.code) console.error("rest error", rest, e.message);
    return send(res, status, body);
  }
}

/* ------------------------------------------------------------ storage */
const signTokens = new Map();
async function handleStorage(req, res, url) {
  const claims = bearer(req);
  const p = decodeURIComponent(url.pathname.replace("/storage/v1", ""));
  try {
    let m;
    if ((m = p.match(/^\/object\/sign\/([^/]+)$/)) && req.method === "POST") {
      const bucket = m[1];
      const { paths, expiresIn } = JSON.parse((await readBody(req)).toString());
      const visible = await asUser(claims, async (c) => (await c.query("select name from storage.objects where bucket_id = $1 and name = any($2)", [bucket, paths])).rows.map((r) => r.name));
      return send(
        res,
        200,
        paths.map((name) => {
          if (!visible.includes(name)) return { path: name, signedURL: null, error: "Either the object does not exist or you do not have access to it" };
          const token = crypto.randomUUID();
          signTokens.set(token, { bucket, name, exp: Date.now() + expiresIn * 1000 });
          return { path: name, signedURL: `/object/sign/${bucket}/${name}?token=${token}`, error: null };
        }),
      );
    }
    if ((m = p.match(/^\/object\/sign\/([^/]+)\/(.+)$/)) && req.method === "GET") {
      const t = signTokens.get(url.searchParams.get("token"));
      if (!t || t.exp < Date.now() || t.name !== m[2]) return send(res, 400, { message: "invalid signature" });
      const file = path.join(FILES, Buffer.from(t.name).toString("hex"));
      const meta = JSON.parse(fs.readFileSync(file + ".json", "utf8"));
      res.writeHead(200, { "content-type": meta.type, "access-control-allow-origin": "*" });
      return res.end(fs.readFileSync(file));
    }
    if ((m = p.match(/^\/object\/([^/]+)\/(.+)$/)) && req.method === "POST") {
      const [, bucket, name] = m;
      const body = await readBody(req);
      await asUser(claims, (c) => c.query("insert into storage.objects (bucket_id, name) values ($1, $2)", [bucket, name]));
      const file = path.join(FILES, Buffer.from(name).toString("hex"));
      fs.writeFileSync(file, body);
      fs.writeFileSync(file + ".json", JSON.stringify({ type: req.headers["content-type"] ?? "application/octet-stream" }));
      return send(res, 200, { Key: `${bucket}/${name}`, Id: crypto.randomUUID() });
    }
    if ((m = p.match(/^\/object\/([^/]+)$/)) && req.method === "DELETE") {
      const { prefixes } = JSON.parse((await readBody(req)).toString());
      const rows = await asUser(claims, async (c) => (await c.query("delete from storage.objects where bucket_id = $1 and name = any($2) returning name", [m[1], prefixes])).rows);
      return send(res, 200, rows.map((r) => ({ name: r.name })));
    }
    return send(res, 404, { message: "not found" });
  } catch (e) {
    const [status, body] = pgError(e);
    return send(res, status === 403 || /row-level/.test(e.message) ? 403 : status, { statusCode: String(status), error: "Unauthorized", message: body.message });
  }
}

/* ------------------------------------------------------------ http */
const server = http.createServer(async (req, res) => {
  if (req.method === "OPTIONS") {
    res.writeHead(204, {
      "access-control-allow-origin": "*",
      "access-control-allow-headers": "*",
      "access-control-allow-methods": "GET,POST,PATCH,DELETE,HEAD,OPTIONS",
    });
    return res.end();
  }
  const url = new URL(req.url, `http://localhost:${PORT}`);
  if (url.pathname.startsWith("/auth/v1")) return handleAuth(req, res, url);
  if (url.pathname.startsWith("/rest/v1/")) return handleRest(req, res, url);
  if (url.pathname.startsWith("/storage/v1")) return handleStorage(req, res, url);
  send(res, 404, { message: "unknown route" });
});

/* ------------------------------------------------------------ realtime (phoenix v2 json) */
const wss = new WebSocketServer({ noServer: true });
const sockets = new Set();
const presence = new Map(); // topic -> Map(key -> meta)
let bindingSeq = 1;

server.on("upgrade", (req, socket, head) => {
  if (!req.url.startsWith("/realtime/v1/websocket")) return socket.destroy();
  wss.handleUpgrade(req, socket, head, (ws) => wss.emit("connection", ws));
});

wss.on("connection", (ws) => {
  const state = { ws, topics: new Map() }; // topic -> {joinRef, bindings, presenceKey}
  sockets.add(state);
  const push = (msg) => ws.readyState === 1 && ws.send(JSON.stringify(msg));
  ws.on("message", (raw) => {
    let msg;
    try {
      msg = JSON.parse(raw.toString());
    } catch {
      return;
    }
    const [joinRef, ref, topic, event, payload] = msg;
    if (event === "heartbeat") return push([null, ref, "phoenix", "phx_reply", { status: "ok", response: {} }]);
    if (event === "phx_join") {
      const cfg = payload?.config ?? {};
      const bindings = (cfg.postgres_changes ?? []).map((b) => ({ ...b, id: bindingSeq++ }));
      state.topics.set(topic, { joinRef, bindings, presenceKey: cfg.presence?.key || null });
      push([joinRef, ref, topic, "phx_reply", { status: "ok", response: { postgres_changes: bindings } }]);
      if (cfg.presence?.enabled || cfg.presence?.key) {
        const map = presence.get(topic) ?? new Map();
        push([joinRef, null, topic, "presence_state", Object.fromEntries([...map].map(([k, v]) => [k, { metas: [v] }]))]);
      }
      return;
    }
    if (event === "phx_leave") {
      leaveTopic(state, topic);
      return push([joinRef, ref, topic, "phx_reply", { status: "ok", response: {} }]);
    }
    if (event === "presence" && payload?.event === "track") {
      const t = state.topics.get(topic);
      const key = t?.presenceKey ?? crypto.randomUUID();
      const meta = { ...payload.payload, phx_ref: crypto.randomUUID().slice(0, 8) };
      const map = presence.get(topic) ?? new Map();
      map.set(key, meta);
      presence.set(topic, map);
      broadcast(topic, "presence_diff", { joins: { [key]: { metas: [meta] } }, leaves: {} });
      return push([joinRef, ref, topic, "phx_reply", { status: "ok", response: {} }]);
    }
    if (ref) push([joinRef, ref, topic, "phx_reply", { status: "ok", response: {} }]);
  });
  ws.on("close", () => {
    for (const topic of state.topics.keys()) leaveTopic(state, topic);
    sockets.delete(state);
  });
});

function leaveTopic(state, topic) {
  const t = state.topics.get(topic);
  if (!t) return;
  state.topics.delete(topic);
  const map = presence.get(topic);
  if (t.presenceKey && map?.has(t.presenceKey)) {
    const meta = map.get(t.presenceKey);
    map.delete(t.presenceKey);
    broadcast(topic, "presence_diff", { joins: {}, leaves: { [t.presenceKey]: { metas: [meta] } } });
  }
}

function broadcast(topic, event, payload) {
  for (const s of sockets) {
    const t = s.topics.get(topic);
    if (t && s.ws.readyState === 1) s.ws.send(JSON.stringify([t.joinRef, null, topic, event, payload]));
  }
}

// database changes → postgres_changes (row filter only; RLS not emulated)
const listener = new pg.Client({ database: process.env.PGDATABASE ?? "nnn_e2e" });
await listener.connect();
await listener.query("listen nnn_changes");
listener.on("notification", (n) => {
  const change = JSON.parse(n.payload);
  for (const s of sockets) {
    for (const [topic, t] of s.topics) {
      const ids = t.bindings
        .filter((b) => (b.table === change.table || b.table === "*" || !b.table) && (b.event === "*" || b.event === change.type))
        .filter((b) => {
          if (!b.filter) return true;
          const [col, rhs] = b.filter.split("=");
          const val = rhs.replace(/^eq\./, "");
          return String((change.record ?? change.old_record ?? {})[col]) === val;
        })
        .map((b) => b.id);
      if (ids.length && s.ws.readyState === 1) {
        s.ws.send(
          JSON.stringify([
            t.joinRef,
            null,
            topic,
            "postgres_changes",
            { ids, data: { schema: "public", table: change.table, commit_timestamp: new Date().toISOString(), type: change.type, columns: [], record: change.record, old_record: change.old_record, errors: null } },
          ]),
        );
      }
    }
  }
});

server.listen(PORT, () => console.log(`mock supabase on :${PORT}`));
