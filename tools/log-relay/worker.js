// HMC-E log relay: the app POSTs a log here, this hands it to the maintainer's Telegram bot.
// The bot token never ships in the APK. Secrets: REPORT_BOT_TOKEN, FEATURE_BOT_TOKEN, CHAT_ID.
// Keep BOT_TOKEN for deleting messages sent before the split.
// Updated clients share one 60s cooldown per install across both forms. Legacy clients
// omit X-HMC-Install. This limits accidental repeats, not forged submissions.
//
// Two forms: text/plain is the log alone (up to v1.1.5); multipart/form-data carries "log",
// "reason", "name" (empty: anonymous), "device", "os", "time" (the phone's clock) and any
// number of "media" photos or videos, each sent as a reply to the log.
//
// A multipart form with "type" = "request" is a feature request: no log, "#Request n", never public.
// Both kinds may carry "contact", which only reaches the maintainer.
//
// Reports and requests come with OK, Cancel and Reconsider buttons. A tapped button comes back to
// POST /telegram/report or /telegram/feature. Register each once, not on every upload.
// A send answers with "X-HMC-Id", a random id only the sender holds ("own:<id>"):
//   POST /mine {ids: [...]}              {id: "ok"|"no"|"again"|""}, without the ids deleted since
//   DELETE /mine/<id>                    deletes what was sent, from Telegram and from here
// OK and Cancel take the buttons away; Reconsider leaves those two, to settle it later.
// Buttons doing nothing: GET /webhook/{report,feature} (read token) is Telegram's getWebhookInfo, POST to the same path sets it again.
//
// Each report's caption and log is also kept in KV (REPORTS) for 30 days, so pull.py can fetch
// them: GET /reports lists, GET /reports/<key> reads, both with "Authorization: Bearer <READ_TOKEN>".
// Its photos and videos are kept as long, under "media:<report>:<file>:<part>-<parts>:<name>", in parts
// because a KV value holds 25 MiB: GET /media lists them, GET /reports/<key> reads a part, and
// DELETE /media/<n> removes report n's once it is fixed. Same token; they are never public.
// shortcut: KV's free plan holds 1 GB in all; past that new media only reaches Telegram. Move to R2 then.
//
// Every report sent as a form (reason, name, ...) is public at once, like an issue: a summary goes to
// "public:<n>" (no log, no photos or videos, no time zone). The site's Reports page
// (hmce.yzc26623.top/reports/) posts the same form from a browser and reads them back:
//   GET /public                          the list
//   GET /public/<n>                      one report, with its state and comments
//   POST /public/<n>/comments            {name, text}; with the read token it is marked as the developer's
//   POST /public/<n>/state               {state: open|confirmed|closed}, read token only
//   DELETE /public/<n>/comments/<i>      read token only
//   DELETE /public/<n>                   takes a report down, read token only
//   POST /reports/<key>/publish          read token; publishes an older report that was kept back
// shortcut: comments are one KV array (read-then-write), two comments in the same second can drop one;
// fine for a few reports a day, move to a Durable Object or D1 if the page gets busy.

const MAX_BYTES = 20 * 1024 * 1024; // a module log is a few MB at most
const MAX_MEDIA = 48 * 1024 * 1024; // Telegram's bots upload up to 50 MB a file; the app caps the total at 45 MB
const KEEP_SECONDS = 30 * 24 * 3600;
const PART = 20 * 1024 * 1024;

export default { fetch: async (request, env, ctx) => {
  const work = handle(request, env);
  // A sender that drops mid-send must not cancel the delivery to Telegram (up to 30 s more).
  ctx?.waitUntil(work.catch(() => {}));
  return cors(await work);
} };

// Keep credentials scoped to this request, including attachments and later edits.
function sender(env, bot) {
  if (!bot) return env;
  const token = bot === "feature" ? env.FEATURE_BOT_TOKEN : env.REPORT_BOT_TOKEN;
  if (!token || !env.CHAT_ID) throw new Error("Missing Telegram configuration");
  return { ...env, bot, BOT_TOKEN: token };
}

async function handle(request, env) {
  {
    const path = new URL(request.url).pathname;
    if (request.method === "OPTIONS") return new Response(null, { status: 204 });
    if (request.method === "GET" && path.startsWith("/releases/")) return releases(env, path.slice("/releases/".length));
    if (request.method === "POST" && path === "/telegram") return button(request, env);
    if (path === "/mine" || path.startsWith("/mine/")) return mine(request, env, path);
    const route = /^\/(telegram|webhook)\/(report|feature)$/.exec(path);
    if (route) {
      env = sender(env, route[2]);
      if (route[1] === "telegram") return request.method === "POST" ? button(request, env) : new Response("POST", { status: 405 });
      if (!allowed(request, env)) return new Response("no", { status: 401 });
      const res = request.method === "POST" ? await setHook(request, env) : await api(env, "getWebhookInfo", {});
      return new Response(await res.text(), { status: res.status });
    }
    if (path.startsWith("/public")) return pub(request, env, path);
    if (path === "/media" || path.startsWith("/media/")) return mediaStore(request, env, path);
    if (request.method === "POST" && path.startsWith("/reports/") && path.endsWith("/publish")) return publish(request, env, path);
    if (request.method === "GET" && path.startsWith("/reports")) return read(request, env);
    if (request.method !== "POST") return new Response("POST a log", { status: 405 });
    const version = request.headers.get("X-HMC-Version");
    if (!version) return new Response("not HMC-E", { status: 400 });
    const install = request.headers.get("X-HMC-Install");
    if (!install) return submit(request, env, version);
    if (!/^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/.test(install))
      return new Response("bad installation", { status: 400 });
    const gate = env.FEEDBACK.get(env.FEEDBACK.idFromName(install));
    const ticket = newId();
    const lock = await rpc(gate, { op: "reserve", ticket });
    if (lock.retry) return new Response("wait", { status: 429, headers: { "Retry-After": String(lock.retry) } });
    let result;
    try {
      result = await submit(request, env, version);
      return result;
    } finally {
      await rpc(gate, { op: "finish", ticket, sent: !!result?.ok }).catch(() => {});
    }
  }
}

// The extensions' releases, asked from GitHub once for everyone: a phone alone gets 60 calls an hour.
const REPOS = new Set(["Lewewe/HyperCanvas", "Lewewe/HyperImmersive", "Lewewe/HyperRear",
  "Lewewe/HyperMask", "puhboo/HyperStanza"]);
const FRESH_MS = 10 * 60_000;

async function releases(env, repo) {
  if (!REPOS.has(repo)) return new Response("unknown", { status: 404 });
  const key = `https://log.yzc26623.top/releases/${repo}`;
  const cache = globalThis.caches?.default;
  const held = await cache?.match(key);
  if (held && Date.now() - Number(held.headers.get("X-Fetched")) < FRESH_MS) return held;
  const res = await fetch(`https://api.github.com/repos/${repo}/releases?per_page=20`, { headers: {
    Accept: "application/vnd.github+json", "User-Agent": "hmce-log-relay",
    ...(env.GITHUB_TOKEN && { Authorization: `Bearer ${env.GITHUB_TOKEN}` }) } }).catch(() => null);
  // An old answer beats none.
  if (!res?.ok) return held ?? new Response("unavailable", { status: 502 });
  const slim = (await res.json()).filter((r) => !r.draft).map((r) => ({ tag_name: r.tag_name, body: r.body,
    assets: (r.assets ?? []).map((a) => ({ name: a.name, browser_download_url: a.browser_download_url })) }));
  const out = Response.json(slim, { headers: { "Cache-Control": "max-age=86400", "X-Fetched": String(Date.now()) } });
  await cache?.put(key, out.clone());
  return out;
}

async function submit(request, env, version) {
    let device = (request.headers.get("X-HMC-Device") || "unknown").slice(0, 60);
    const clip = (s) => s.replace(/[^\w.\- ]/g, "_").slice(0, 40);
    const stamp = new Date().toISOString().replace(/[:.]/g, "-");

    let log, reason = null, media = [], from = "", os = "", time = "", contact = "";
    if ((request.headers.get("Content-Type") || "").startsWith("multipart/form-data")) {
      const form = await request.formData().catch(() => null);
      const wanted = form?.get("type") === "request";
      log = form?.get("log");
      if (!wanted && !(log instanceof File)) return new Response("no log", { status: 400 });
      reason = String(form.get("reason") || "").trim();
      const field = (k, n) => String(form.get(k) || "").trim().slice(0, n);
      from = field("name", 60);
      os = field("os", 80);
      time = field("time", 40);
      contact = field("contact", 200).replace(/\s+/g, " "); // one line, so it cannot pose as another field
      device = field("device", 80) || device;
      media = form.getAll("media").filter((m) => m instanceof File && m.size > 0).slice(0, 10);
      if (media.some((m) => m.size > MAX_MEDIA)) return new Response("media too large", { status: 413 });
      if (wanted) {
        if (!reason) return new Response("empty request", { status: 400 });
        const who = `HMC-E ${version}\nDevice: ${device}\nOS: ${os}\nTime: ${time || new Date().toISOString()}` +
          `\nFrom: ${from || "Anonymous"}${contact ? `\nContact: ${contact}` : ""}`;
        return featureRequest(sender(env, "feature"), who, reason, media, stamp);
      }
    } else {
      if (Number(request.headers.get("Content-Length") || 0) > MAX_BYTES) return new Response("too large", { status: 413 });
      log = new Blob([await request.arrayBuffer()], { type: "text/plain" });
    }
    if (log.size === 0 || log.size > MAX_BYTES) return new Response("bad size", { status: 413 });
    const n = await nextNumber(env);
    const name = `hmce_${n ? `${n}_` : ""}${clip(device)}_${stamp}.txt`;

    // The full reason is also at the top of the log; a caption holds 1024 characters.
    // "#n" first, so a report can be named by its number.
    let caption = `${n ? `#${n}\n` : ""}HMC-E ${version}\nDevice: ${device}`;
    if (reason !== null) {
      if (os) caption += `\nOS: ${os}`;
      caption += `\nTime: ${time || new Date().toISOString()}`;
      caption += `\nFrom: ${from || "Anonymous"}`;
      if (contact) caption += `\nContact: ${contact}`;
      caption += `\n\n${reason || "(no reason given)"}`;
    }
    // Kept before Telegram is tried, so a report Telegram refuses can still be pulled. A KV failure
    // (daily write limit, outage) must not stop the report reaching Telegram.
    await env.REPORTS.put(name, await new Blob([caption, "\n\n", log]).arrayBuffer(), { expirationTtl: KEEP_SECONDS })
      .catch(() => {});
    await keepMedia(env, name, media).catch(() => {});
    // Old text/plain reports have no reason section, so their log never goes public.
    if (reason !== null && n) await save(env, summary(`${caption}\n\n${await log.slice(0, 64 * 1024).text()}`)).catch(() => {});
    const id = newId();
    env = sender(env, "report");
    const first = await telegram(env, { caption: caption.slice(0, 1000), reply_markup: JSON.stringify(buttons(id)) }, log, name);
    if (!first.ok) return refused(first);
    return delivered(env, first, media, { id, n, name, report: reason !== null });
}

const newId = () => crypto.randomUUID().replaceAll("-", "");

const setHook = async (request, env) => api(env, "setWebhook", { url: new URL("/telegram/" + env.bot, request.url).href,
  secret_token: await hookSecret(env), allowed_updates: ["callback_query", "message"] });

// Only the relay can call this object. Logs and media remain in KV.
async function rpc(stub, data) {
  const response = await stub.fetch("https://internal/", { method: "POST", body: JSON.stringify(data) });
  if (!response.ok) throw new Error("Feedback storage unavailable");
  return response.json();
}
const feedback = (env, data) => rpc(env.FEEDBACK.get(env.FEEDBACK.idFromName("inbox")), data);
const own = (env, id) => feedback(env, { op: "read", id });
const keep = (env, id, record) => feedback(env, { op: "save", id, record });

export class Feedback {
  constructor(ctx, env) {
    this.storage = ctx.storage;
    this.legacy = env.REPORTS;
    this.listeners = new Set();
  }

  // Per-install objects have only a short lease and remove it automatically.
  async alarm() {
    const lock = await this.storage.get("lock");
    if (lock && lock.until <= Date.now()) await this.storage.delete("lock");
  }

  async fetch(request) {
    const { op, ticket, sent, id, record, ids, known, seen, bot, message, text } = await request.json();
    const db = this.storage;
    if (op === "reserve" || op === "finish") {
      const lock = await db.get("lock");
      const now = Date.now();
      if (op === "reserve" && lock?.until > now)
        return Response.json({ retry: Math.min(60, Math.ceil((lock.until - now) / 1000)) });
      if (op === "reserve" || lock?.ticket === ticket) {
        if (op === "finish" && !sent) await db.delete("lock");
        else {
          const until = now + (op === "reserve" ? 180_000 : 60_000);
          await db.put("lock", { ticket, until });
          await db.setAlarm(until);
        }
      }
      return Response.json({});
    }
    if (op === "read") return Response.json(await db.get(id) ?? await this.legacy.get("own:" + id, "json") ?? null);
    // m:<bot>:<message id> names the record a reply in Telegram is about.
    if (op === "reply") {
      const key = await db.get(`m:${bot}:${message}`) ?? id;
      const entry = key && (await db.get(key) ?? await this.legacy.get("own:" + key, "json"));
      if (!entry || entry.bot !== bot || !entry.messages?.includes(message)) return Response.json({});
      await db.put(key, { ...entry, replies: [...(entry.replies || []), text].slice(-20) });
      for (const wake of this.listeners) wake(key);
      return Response.json({ ok: true });
    }
    if (op === "save" || op === "delete") {
      // A verdict can arrive while the sender is still attaching media.
      const previous = await db.get(id);
      const next = { ...previous, ...record };
      for (const m of next.messages || []) {
        if (op === "delete") await db.delete(`m:${next.bot}:${m}`);
        else await db.put(`m:${next.bot}:${m}`, id);
      }
      if (op === "delete") await db.delete(id);
      else await db.put(id, next);
      for (const wake of this.listeners) wake(id);
      return Response.json({});
    }
    let replies = {};
    const read = async () => {
      const states = {};
      replies = {};
      const records = await db.get(ids);
      for (const key of ids) {
        const entry = records.get(key);
        if (entry) states[key] = entry.verdict || "";
        if (entry?.replies) replies[key] = entry.replies;
      }
      return states;
    };
    let states = await read();
    // Old clients can still see entries created before the migration. Recheck
    // storage after the KV read in case a button arrived in the meantime.
    for (const key of ids) if (!(key in states)) {
      const legacy = await this.legacy.get("own:" + key, "json");
      if (legacy && !await db.get(key)) await db.put(key, legacy);
    }
    if (Object.keys(states).length !== ids.length) states = await read();
    // Clients without "known" always receive an immediate snapshot.
    // A client that sends "seen" (replies it already has, per id) waits for new replies too, on
    // settled reports as well. An id gone from here must not end its wait at once, or it would spin.
    const unchanged = key => seen
      ? !(key in states) || (states[key] === known[key] && (replies[key]?.length || 0) === (seen[key] || 0))
      : key in states && states[key] === known[key];
    if (known && ids.every(unchanged) && (seen || ids.some(key => !states[key] || states[key] === "again"))) {
      await new Promise(resolve => {
        const wake = key => {
          if (key && !ids.includes(key)) return;
          clearTimeout(timer);
          this.listeners.delete(wake);
          resolve();
        };
        const timer = setTimeout(wake, 22_000);
        this.listeners.add(wake);
      });
      states = await read();
    }
    return Response.json(seen ? { ...states, replies } : states);
  }
}

// The text is already delivered, so a refused photo or video still answers 200: a 502 here made
// the app report a failure and the user send the whole report again.
async function delivered(env, first, media, sent) {
  const { id, ...record } = sent;
  const message = (await first.json()).result.message_id;
  record.bot = env.bot;
  record.messages = [message];
  // Before the media, so a button tapped while they upload is not lost.
  await keep(env, id, record).catch(() =>
    env.REPORTS.put("own:" + id, JSON.stringify(record)).catch(() => {}));
  let failed = 0;
  if (media.length) {
    const reply = String(message);
    const also = async (res) => res.ok && record.messages.push((await res.json()).result.message_id);
    for (const m of media) {
      const next = await telegram(env, { reply_to_message_id: reply }, m, (m.name || "media").replace(/[^\w.\- ]/g, "_").slice(0, 40));
      if (!next.ok) failed++;
      await also(next);
    }
    if (failed) {
      const note = new Blob([`${failed} of ${media.length} photos or videos were refused by Telegram.`], { type: "text/plain" });
      await telegram(env, { reply_to_message_id: reply }, note, "media-refused.txt").then(also).catch(() => {});
    }
    await keep(env, id, record).catch(() =>
      env.REPORTS.put("own:" + id, JSON.stringify(record)).catch(() => {}));
  }
  // The number lets the site's page say which report this is.
  return new Response(failed ? `sent ${sent.n}, ${failed} media refused` : `sent ${sent.n}`, { headers: { "X-HMC-Id": id } });
}

async function featureRequest(env, who, reason, media, stamp) {
  const n = await nextNumber(env, "meta:requests");
  const text = `${n ? `#Request ${n}` : "#Request"}\n${who}\n\n${reason}`.slice(0, 4000);
  const name = `request_${n}_${stamp}.txt`;
  await env.REPORTS.put(name, text, { expirationTtl: KEEP_SECONDS }).catch(() => {});
  await keepMedia(env, name, media).catch(() => {});
  const id = newId();
  const first = await api(env, "sendMessage", { chat_id: env.CHAT_ID, text, reply_markup: buttons(id) });
  if (!first.ok) return refused(first);
  return delivered(env, first, media, { id, n, name, text: true });
}

const VERDICTS = { ok: "\u2705 OK", no: "\u274c Cancelled", again: "\ud83d\udd01 Reconsider" };

const buttons = (id, verdict, kind = "v") => ({ inline_keyboard: verdict === "ok" || verdict === "no" ? [] : [[
  ["ok", "\u2705 OK"], ["no", "\u274c Cancel"], ["again", "\ud83d\udd01 Reconsider"],
].filter(([v]) => v !== verdict).map(([v, text]) => ({ text, callback_data: `${kind}:${v}:${id}` }))] });

// The verdict becomes the message's first line. "req:ok:n" is on the requests sent before the three buttons.
async function button(request, env) {
  if (request.headers.get("X-Telegram-Bot-Api-Secret-Token") !== await hookSecret(env)) return new Response("no", { status: 401 });
  const update = await request.json().catch(() => ({}));
  if (update.message?.reply_to_message) return reply(env, update.message);
  const q = update.callback_query;
  const [, kind, verdict, id] = /^(v|req):(ok|no|again):([0-9a-f]+)$/.exec(q?.data || "") || [];
  const chat = q?.message?.chat;
  // CHAT_ID may be a number or an @name.
  if (!verdict || !ours(env, chat)) return new Response("ignored");
  if (kind === "v") {
    const record = await own(env, id);
    if (!record || record.bot !== env.bot || record.messages[0] !== q.message.message_id)
      return new Response("ignored");
    await keep(env, id, { ...record, verdict });
  }
  const { message_id, text, caption } = q.message;
  const body = (text ?? caption ?? "").replace(/^(\u2705 OK|\u274c (Dropped|Cancelled)|\ud83d\udd01 Reconsider)\n/, "");
  const next = `${VERDICTS[verdict]}\n${body}`;
  await api(env, text === undefined ? "editMessageCaption" : "editMessageText",
    { chat_id: env.CHAT_ID, message_id, reply_markup: buttons(id, verdict, kind),
      ...(text === undefined ? { caption: next.slice(0, 1024) } : { text: next.slice(0, 4096) }) });
  await api(env, "answerCallbackQuery", { callback_query_id: q.id, text: VERDICTS[verdict] });
  return new Response("done");
}

// CHAT_ID may be a number or an @name.
const ours = (env, chat) => String(chat?.id) === String(env.CHAT_ID) || `@${chat?.username}` === env.CHAT_ID;

// A reply in Telegram to a report or request reaches the sender's "Sent" page. The thumbs-up says it
// was stored.
async function reply(env, m) {
  const text = (m.text ?? m.caption ?? "").trim().slice(0, 1000);
  if (!env.bot || !ours(env, m.chat) || !text) return new Response("ignored");
  const to = m.reply_to_message;
  // Records from before the index are found by the buttons their message still carries.
  const [kind, , id] = to.reply_markup?.inline_keyboard?.[0]?.[0]?.callback_data?.split(":") || [];
  const { ok } = await feedback(env, { op: "reply", bot: env.bot, message: to.message_id, id: kind === "v" ? id : null, text });
  if (!ok) return new Response("ignored");
  await api(env, "setMessageReaction", { chat_id: env.CHAT_ID, message_id: m.message_id, reaction: [{ type: "emoji", emoji: "\ud83d\udc4d" }] });
  return new Response("done");
}

// Only Telegram is told this, at setWebhook; derived so there is no second secret to store.
async function hookSecret(env) {
  const hash = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(`hook:${env.BOT_TOKEN}`));
  return [...new Uint8Array(hash)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function api(env, method, body) {
  return fetch(`https://api.telegram.org/bot${env.BOT_TOKEN}/${method}`,
    { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body) });
}

const COUNTER = "meta:count";

// shortcut: KV read-then-write, two reports in the same second can share a number; use a Durable Object if that matters.
// Starts after the reports already kept, so the first number follows what pull.py has seen. 0 when KV fails.
async function nextNumber(env, counter = COUNTER) {
  try {
    let last = Number(await env.REPORTS.get(counter));
    if (!last && counter === COUNTER) last = (await reportKeys(env)).length;
    await env.REPORTS.put(counter, String(last + 1));
    return last + 1;
  } catch {
    return 0;
  }
}

const isReport = (key) => !/^(meta|public|comments|media|own):/.test(key);

// Streamed, one part at a time: the whole form is already in memory, and a Worker has 128 MB.
async function keepMedia(env, report, media) {
  for (const [i, m] of media.entries()) {
    const parts = Math.ceil(m.size / PART);
    // The end of the name, so a long one keeps its extension.
    const file = (m.name || "media").replace(/[^\w.\- ]/g, "_").slice(-40);
    for (let p = 0; p < parts; p++) {
      await env.REPORTS.put(`media:${report}:${i}:${p}-${parts}:${file}`,
        m.slice(p * PART, (p + 1) * PART).stream(), { expirationTtl: KEEP_SECONDS });
    }
  }
}

async function mediaStore(request, env, path) {
  if (!allowed(request, env)) return new Response("no", { status: 401 });
  const n = path.slice("/media/".length);
  const remove = request.method === "DELETE";
  if (remove ? !/^\d+$/.test(n) : n || request.method !== "GET") return new Response("no such thing", { status: 405 });
  const keys = [];
  let cursor;
  do {
    const page = await env.REPORTS.list({ prefix: remove ? `media:hmce_${n}_` : "media:", cursor });
    keys.push(...page.keys.map((k) => k.name));
    cursor = page.list_complete ? undefined : page.cursor;
  } while (cursor);
  if (remove) for (const k of keys) await env.REPORTS.delete(k);
  return Response.json(keys);
}

async function reportKeys(env) {
  const keys = [];
  let cursor;
  do {
    const page = await env.REPORTS.list({ cursor });
    keys.push(...page.keys.map((k) => k.name).filter(isReport));
    cursor = page.list_complete ? undefined : page.cursor;
  } while (cursor);
  return keys;
}

function telegram(env, fields, file, name) {
  const form = new FormData();
  form.append("chat_id", env.CHAT_ID);
  for (const [k, v] of Object.entries(fields)) form.append(k, v);
  form.append("document", file, name);
  return fetch(`https://api.telegram.org/bot${env.BOT_TOKEN}/sendDocument`, { method: "POST", body: form });
}

async function read(request, env) {
  if (!allowed(request, env)) return new Response("no", { status: 401 });
  const key = decodeURIComponent(new URL(request.url).pathname.slice("/reports/".length));
  if (/^(meta|own):/.test(key)) return new Response("gone", { status: 404 });
  if (key) {
    const body = await env.REPORTS.get(key, "stream");
    return body ? new Response(body, { headers: { "Content-Type": "text/plain; charset=utf-8" } })
      : new Response("gone", { status: 404 });
  }
  return Response.json(await reportKeys(env));
}

function allowed(request, env) {
  const got = new TextEncoder().encode(request.headers.get("Authorization") || "");
  const want = new TextEncoder().encode(`Bearer ${env.READ_TOKEN}`);
  return !!env.READ_TOKEN && got.length === want.length && crypto.subtle.timingSafeEqual(got, want);
}

// Only the site may read answers from a browser; the app sends no Origin, so CORS never touches it.
function cors(res) {
  const h = new Headers(res.headers);
  h.set("Access-Control-Allow-Origin", "https://hmce.yzc26623.top");
  h.set("Access-Control-Allow-Headers", "X-HMC-Version, X-HMC-Device, Content-Type, Authorization");
  h.set("Access-Control-Allow-Methods", "GET, POST, DELETE");
  return new Response(res.body, { status: res.status, headers: h });
}

async function mine(request, env, path) {
  const valid = (id) => /^[0-9a-f]{32}$/.test(id);
  if (request.method === "POST" && path === "/mine") {
    const data = await request.json().catch(() => null);
    const ids = Array.isArray(data?.ids) ? [...new Set(data.ids.filter(id => typeof id === "string" && valid(id)))].slice(0, 100) : [];
    if (!ids.length) return Response.json({});
    const states = await feedback(env, { op: "watch", ids, known: data.known, seen: data.seen });
    return Response.json(states);
  }
  const id = path.slice("/mine/".length);
  if (request.method !== "DELETE" || !valid(id)) return new Response("no such thing", { status: 405 });
  const record = await own(env, id);
  if (!record) return new Response("deleted");
  env = sender(env, record.bot);
  for (const [i, message_id] of record.messages.entries()) {
    if (!await erase(env, message_id, record.text && i === 0)) return new Response("telegram refused", { status: 502 });
  }
  await env.REPORTS.delete(record.name);
  const media = await env.REPORTS.list({ prefix: `media:${record.name}:` });
  for (const k of media.keys) await env.REPORTS.delete(k.name);
  if (record.report && record.n) {
    await Promise.all([env.REPORTS.delete(`public:${pad(record.n)}`), env.REPORTS.delete(`comments:${pad(record.n)}`)]);
  }
  await env.REPORTS.delete(`own:${id}`);
  await feedback(env, { op: "delete", id });
  return new Response("deleted");
}

// Telegram refuses deleteMessage after 48 hours; a bot can still overwrite its own message then.
async function erase(env, message_id, text) {
  const chat_id = env.CHAT_ID;
  if ((await api(env, "deleteMessage", { chat_id, message_id })).ok) return true;
  const note = "Deleted by the sender";
  let res;
  if (text) res = await api(env, "editMessageText", { chat_id, message_id, text: note });
  else {
    const form = new FormData();
    form.append("chat_id", chat_id);
    form.append("message_id", String(message_id));
    form.append("media", JSON.stringify({ type: "document", media: "attach://f", caption: note }));
    form.append("f", new Blob([note], { type: "text/plain" }), "deleted.txt");
    res = await fetch(`https://api.telegram.org/bot${env.BOT_TOKEN}/editMessageMedia`, { method: "POST", body: form });
  }
  // Already gone, or already overwritten by an earlier try.
  return res.ok || /not found|not modified/.test((await res.json().catch(() => ({}))).description || "");
}

const pad = (n) => String(n).padStart(6, "0");

// What a published report shows: never the log, the photos and videos, or the sender's time zone.
export function summary(text) {
  const [head, ...rest] = text.split("\n\n");
  const line = (k) => (head.match(new RegExp(`^${k}: ?(.*)$`, "m")) || [])[1]?.trim() || "";
  const n = Number((head.match(/^#(\d+)$/m) || [])[1] || 0);
  const body = rest.join("\n\n");
  // The log repeats the full reason under "== reason"; the caption's copy is the fallback.
  const reason = (body.match(/(?:^|\n)== reason\n([\s\S]*?)(?:\n\n== |$)/) || [])[1] ?? rest[0] ?? "";
  const time = line("Time").replace("T", " ").slice(0, 16);
  return {
    n,
    version: ((head.match(/^HMC-E (.*)$/m) || [])[1] || "").trim(),
    device: line("Device"),
    os: line("OS"),
    time: /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}$/.test(time) ? time : "",
    from: line("From") || "Anonymous",
    reason: reason.trim() === "(none)" ? "" : reason.trim(),
  };
}

async function publish(request, env, path) {
  if (!allowed(request, env)) return new Response("no", { status: 401 });
  const key = decodeURIComponent(path.slice("/reports/".length, -"/publish".length));
  const text = await env.REPORTS.get(key);
  if (!text || !isReport(key)) return new Response("gone", { status: 404 });
  const s = summary(text);
  if (!s.n) return new Response("report has no number", { status: 400 });
  const old = await env.REPORTS.get(`public:${pad(s.n)}`, "json");
  return Response.json(await save(env, { ...s, state: old?.state || "open" }));
}

const STATES = ["open", "confirmed", "closed"];

// The list reads only metadata (1 KB at most), so it carries a short title, not the reason.
async function save(env, s) {
  s.state ||= "open";
  const title = (s.reason.split("\n")[0] || "").slice(0, 120);
  await env.REPORTS.put(`public:${pad(s.n)}`, JSON.stringify(s), {
    metadata: { n: s.n, version: s.version.slice(0, 40), device: s.device.slice(0, 80), time: s.time, from: s.from.slice(0, 60), title, state: s.state },
  });
  return s;
}

async function pub(request, env, path) {
  const [, , num = "", what, index] = path.split("/");
  const n = Number(num), m = request.method;
  const json = (body, cache = "no-store") => new Response(typeof body === "string" ? body : JSON.stringify(body),
    { headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": cache } });
  const no = () => new Response("no", { status: 401 });
  if (!num && m === "GET") {
    const list = [];
    let cursor;
    do {
      const page = await env.REPORTS.list({ prefix: "public:", cursor });
      list.push(...page.keys.map((k) => k.metadata));
      cursor = page.list_complete ? undefined : page.cursor;
    } while (cursor);
    return json(list.reverse(), "public, max-age=30");
  }
  if (!n) return new Response("gone", { status: 404 });
  const key = `public:${pad(n)}`, ckey = `comments:${pad(n)}`;
  if (m === "DELETE" && !what) {
    if (!allowed(request, env)) return no();
    await Promise.all([env.REPORTS.delete(key), env.REPORTS.delete(ckey)]);
    return new Response("removed");
  }
  const s = await env.REPORTS.get(key, "json");
  if (!s) return new Response("gone", { status: 404 });
  const comments = (await env.REPORTS.get(ckey, "json")) || [];
  if (m === "GET" && !what) return json({ ...s, state: s.state || "open", comments });
  if (m === "POST" && what === "state") {
    if (!allowed(request, env)) return no();
    const state = (await request.json().catch(() => ({}))).state;
    if (!STATES.includes(state)) return new Response("bad state", { status: 400 });
    return json(await save(env, { ...s, state }));
  }
  if (m === "POST" && what === "comments") {
    const body = await request.json().catch(() => ({}));
    const text = String(body.text || "").trim().slice(0, 2000);
    if (!text) return new Response("empty", { status: 400 });
    if (comments.length >= 300) return new Response("too many comments", { status: 429 });
    const dev = allowed(request, env);
    // Server time in UTC, so a comment never carries the writer's time zone either.
    comments.push({ name: dev ? "" : String(body.name || "").trim().slice(0, 60), text, dev, time: new Date().toISOString().slice(0, 16).replace("T", " ") });
    await env.REPORTS.put(ckey, JSON.stringify(comments));
    return json(comments);
  }
  if (m === "DELETE" && what === "comments") {
    if (!allowed(request, env)) return no();
    const i = Number(index);
    if (!Number.isInteger(i) || !comments[i]) return new Response("gone", { status: 404 });
    comments.splice(i, 1);
    await env.REPORTS.put(ckey, JSON.stringify(comments));
    return json(comments);
  }
  return new Response("no such thing", { status: 405 });
}

// Telegram's description ("chat not found", "Unauthorized") says which secret is wrong; it never echoes the token.
async function refused(tg) {
  const why = await tg.json().then((j) => j.description).catch(() => tg.status);
  return new Response(`telegram refused: ${why}`, { status: 502 });
}
