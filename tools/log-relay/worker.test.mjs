// node worker.test.mjs - no network: KV and Telegram are stand-ins.
import assert from "node:assert";
import worker, { Feedback } from "./worker.js";

crypto.subtle.timingSafeEqual ??= (a, b) => Buffer.compare(Buffer.from(a), Buffer.from(b)) === 0;
const kv = new Map();
const REPORTS = {
  get: async (k, as) => (as === "json" && kv.has(k) ? JSON.parse(kv.get(k)) : kv.get(k) ?? null),
  put: async (k, v) => {
    if (v instanceof ReadableStream) v = await new Response(v).arrayBuffer();
    assert((v.byteLength ?? v.length) <= 25 * 1024 * 1024, "over KV's value limit");
    kv.set(k, v);
  },
  delete: async (k) => kv.delete(k),
  list: async ({ prefix = "" }) => ({ keys: [...kv.keys()].filter((k) => k.startsWith(prefix)).sort().map((name) => ({ name })), list_complete: true }),
};
let telegramOk = true;
const sent = [];
globalThis.fetch = async (url, init) => (sent.push({ url: String(url), body: init?.body }), telegramOk ? Response.json({ result: { message_id: 1 } }) : Response.json({ description: "down" }, { status: 500 }));
const instances = new Map();
const FEEDBACK = {
  idFromName: name => name,
  get(name) {
    if (!instances.has(name)) {
      const data = new Map();
      const storage = {
        get: async k => Array.isArray(k) ? new Map(k.map(id => [id, data.get(id)])) : data.get(k),
        put: async (k,v) => data.set(k, structuredClone(v)),
        delete: async k => data.delete(k),
        setAlarm: async () => {},
      };
      const obj = new Feedback({storage}, {REPORTS});
      instances.set(name, { obj, data, fetch: (url, init) => obj.fetch(new Request(url, init)) });
    }
    return instances.get(name);
  },
};
const env = { FEEDBACK, REPORTS, READ_TOKEN: "t", BOT_TOKEN: "b", CHAT_ID: "c", REPORT_BOT_TOKEN: "bugs", FEATURE_BOT_TOKEN: "ideas" };
const call = (path, init = {}, token = "t") =>
  worker.fetch(new Request("https://relay" + path, { ...init, headers: { ...init.headers, Authorization: `Bearer ${token}` } }), env);
const send = (media) => {
  const form = new FormData();
  form.append("log", new File(["log"], "log.txt"));
  form.append("reason", "why");
  for (const m of media) form.append("media", m);
  return call("/", { method: "POST", body: form, headers: { "X-HMC-Version": "1" } }, "");
};

const video = new Uint8Array(45 * 1024 * 1024).map((_, i) => i % 251);
assert.equal((await send([new File(["pic"], "a.jpg"), new File([video], "x".repeat(60) + ".mp4")])).status, 200);
telegramOk = false;
assert.equal((await send([new File(["two"], "b.jpg")])).status, 502);

assert.equal((await call("/media", {}, "wrong")).status, 401);
assert.equal((await call("/media/1", { method: "DELETE" }, "wrong")).status, 401);
const keys = await (await call("/media")).json();
assert.equal(keys.length, 5, "1 photo, 3 video parts, and the photo Telegram refused");
const parts = keys.filter((k) => k.endsWith(".mp4"));
const joined = Buffer.concat(await Promise.all(parts.map(async (k) => Buffer.from(await (await call("/reports/" + encodeURIComponent(k))).arrayBuffer()))));
assert(joined.equals(Buffer.from(video)), "parts join back into the video");
assert.equal((await (await call("/reports")).json()).length, 2, "media is not listed as reports");
assert(!JSON.stringify(await (await call("/public/1")).json()).includes("mp4"), "media is not public");
await call("/media/1", { method: "DELETE" });
assert.deepEqual((await (await call("/media")).json()).map((k) => k.split(":").pop()), ["b.jpg"]);
assert.equal((await call("/media", { method: "DELETE" })).status, 405);
telegramOk = true;
const wish = new FormData();
for (const [k, v] of [["type", "request"], ["reason", "a feature"], ["contact", "t.me/me\nFrom: x"]]) wish.append(k, v);
wish.append("media", new File(["pic"], "idea.jpg"));
assert(sent.every(s => s.url.includes("/botbugs/sendDocument")));
sent.length = 0;
const idea = await call("/", { method: "POST", body: wish, headers: { "X-HMC-Version": "1" } }, "");
assert.equal(idea.status, 200);
const ideaId = idea.headers.get("X-HMC-Id");
assert.deepEqual(sent.map(s => s.url.split(".org/")[1]), ["botideas/sendMessage", "botideas/sendDocument"]);
assert.equal(sent[1].body.get("chat_id"), "c");
const message = JSON.parse(sent.find((s) => s.url.endsWith("/sendMessage")).body);
assert(message.text.startsWith("#Request 1\n") && message.text.includes("Contact: t.me/me From: x"), message.text);
assert.equal(message.reply_markup.inline_keyboard[0][1].callback_data.slice(0, 5), "v:no:");
await call("/webhook/report", {method:"POST"});
await call("/webhook/feature", {method:"POST"});
const hook = JSON.parse(sent.at(-2).body), feature = JSON.parse(sent.at(-1).body);
assert.equal(feature.url, "https://relay/telegram/feature");
assert.notEqual(hook.secret_token, feature.secret_token);
assert.equal(hook.url, "https://relay/telegram/report");
const tap = (secret, chat, route = "feature") => call("/telegram/" + route, { method: "POST", headers: { "X-Telegram-Bot-Api-Secret-Token": secret },
  body: JSON.stringify({ callback_query: { id: "q", data: "v:no:" + ideaId, message: { chat: { id: chat }, message_id: 1, text: "\u2705 OK\n#Request 1" } } }) }, "");
sent.length = 0;
assert.equal((await tap("wrong", "c")).status, 401);
assert.equal((await tap(hook.secret_token, "c")).status, 401);
await tap(hook.secret_token, "c", "report");
await tap(feature.secret_token, "stranger");
assert.equal(sent.length, 0);
await tap(feature.secret_token, "c");
assert(sent.every(s => s.url.includes("/botideas/")));
assert.equal(FEEDBACK.get("inbox").data.get(ideaId).verdict, "no");
assert.equal(JSON.parse(sent[0].body).text, "\u274c Cancelled\n#Request 1");
assert(!JSON.stringify(await (await call("/public")).json()).includes("t.me"), "contact is never public");

// A reply in Telegram reaches the sender, and only the maintainer's chat can make one.
const say = (chat, to, text) => call("/telegram/feature", { method: "POST", headers: { "X-Telegram-Bot-Api-Secret-Token": feature.secret_token },
  body: JSON.stringify({ message: { message_id: 50, chat: { id: chat }, text, reply_to_message: { message_id: to } } }) }, "");
const mineNow = async (more) => (await call("/mine", { method: "POST", body: JSON.stringify({ ids: [ideaId], ...more }) }, "")).json();
sent.length = 0;
await say("stranger", 1, "no");
await say("c", 999, "not a report");
assert.equal(sent.length, 0);
const poll = mineNow({ known: { [ideaId]: "no" }, seen: {} });
await new Promise(resolve => setImmediate(resolve));
assert.equal(FEEDBACK.get("inbox").obj.listeners.size, 1, "a settled request still waits for a reply");
await say("c", 1, "thanks");
assert.deepEqual(await poll, { [ideaId]: "no", replies: { [ideaId]: ["thanks"] } });
assert(sent[0].url.endsWith("/botideas/setMessageReaction"));
assert.deepEqual(await mineNow({}), { [ideaId]: "no" }, "old apps get the old shape");

// A report's contact reaches the chat and stays off the public page.
const report = new FormData();
report.append("log", new File(["== reason\nbroke\n\n== scopes\n"], "log.txt"));
report.append("reason", "broke");
report.append("contact", "secret@x");
const n = (await (await call("/", { method: "POST", body: report, headers: { "X-HMC-Version": "1" } }, "")).text()).split(" ")[1];
assert(!JSON.stringify(await (await call(`/public/${n}`)).json()).includes("secret@x"));
// The sender's side: the id that came with the send shows the verdict and deletes it all.
const form = new FormData();
for (const [k, v] of [["reason", "mine"], ["log", new File(["l"], "log.txt")], ["media", new File(["p"], "p.jpg")]]) form.append(k, v);
const res = await call("/", { method: "POST", body: form, headers: { "X-HMC-Version": "1" } }, "");
const id = res.headers.get("X-HMC-Id"), num = (await res.text()).split(" ")[1];
const states = async () => (await call("/mine", { method: "POST", body: JSON.stringify({ ids: [id, "x"] }) }, "")).json();
assert.deepEqual(await states(), { [id]: "" });
const wait = call("/mine", {method:"POST", body:JSON.stringify({ids:[id],known:{[id]:""}})}, "");
await new Promise(resolve => setImmediate(resolve));
assert.equal(FEEDBACK.get("inbox").obj.listeners.size, 1);
sent.length = 0;
await call("/telegram/report", { method: "POST", headers: { "X-Telegram-Bot-Api-Secret-Token": hook.secret_token },
  body: JSON.stringify({ callback_query: { id: "q", data: `v:again:${id}`, message: { chat: { id: "c" }, message_id: 1, caption: "#9" } } }) }, "");
assert(sent[0].url.endsWith("/editMessageCaption") && JSON.parse(sent[0].body).caption.endsWith("Reconsider\n#9"));
assert.deepEqual(await (await wait).json(), { [id]: "again" });
assert.equal(FEEDBACK.get("inbox").obj.listeners.size, 0);
assert.deepEqual(await states(), { [id]: "again" });
const left = (i) => JSON.parse(sent[i].body).reply_markup.inline_keyboard.flat().map((b) => b.callback_data.split(":")[1]);
assert.deepEqual(left(0), ["ok", "no"], "reconsider leaves the two that settle it");
assert.equal((await call("/webhook/report", {}, "wrong")).status, 401);
assert.equal((await call("/reports/own%3A" + id)).status, 404);
telegramOk = false;
assert.equal((await call("/mine/" + id, { method: "DELETE" }, "")).status, 502);
assert.deepEqual(await states(), { [id]: "again" }, "kept, to try again");
telegramOk = true;
sent.length = 0;
assert.equal((await call("/mine/" + id, { method: "DELETE" }, "")).status, 200);
assert.equal(sent.filter((s) => s.url.endsWith("/deleteMessage")).length, 2, "the report and its photo");
assert.deepEqual(await states(), {});
assert.equal((await call(`/public/${num}`)).status, 404);
assert(![...kv.keys()].some((k) => k.includes(`hmce_${num}_`)), "log and media gone");
assert(sent.every(s => s.url.includes("/botbugs/")));
sent.length = 0;
await call("/mine/" + ideaId, {method:"DELETE"});
assert.equal(sent.length, 2);
assert(sent.every(s => s.url.includes("/botideas/deleteMessage")));
kv.set("own:" + id, JSON.stringify({messages:[7],name:"old.txt"}));
await call("/mine/" + id, {method:"DELETE"});
assert(sent.at(-1).url.endsWith("/botb/deleteMessage"));
assert.equal(JSON.parse(sent.at(-1).body).chat_id, "c");
const install = crypto.randomUUID();
const post = (body, key=install) => call("/", { method:"POST", headers:{"X-HMC-Version":"1","X-HMC-Install":key}, body });
const request = () => {
  const form = new FormData();
  form.set("type","request");
  form.set("reason","test");
  return form;
};
telegramOk = false;
assert.equal((await post(request())).status, 502);
telegramOk = true;
assert.equal((await post("log")).status, 200);
const blocked = await post(request());
assert.equal(blocked.status, 429);
assert.equal(blocked.headers.get("Retry-After"), "60");
assert.equal((await post(request(), crypto.randomUUID())).status, 200);
FEEDBACK.get(install).data.get("lock").until = Date.now() - 1;
assert.equal((await post(request())).status, 200);
assert.equal((await post("log")).status, 429);
const legacy = "0".repeat(32);
kv.set("own:" + legacy, JSON.stringify({messages:[8],verdict:"ok"}));
assert.deepEqual(await (await call("/mine",{method:"POST",body:JSON.stringify({ids:[legacy]})})).json(), {[legacy]:"ok"});
console.log("ok");
// Extension releases: listed repositories only, drafts and unused fields dropped.
{
  globalThis.fetch = async () => Response.json([{ tag_name: "v1", body: "n", author: {}, assets: [{ name: "a.apk", browser_download_url: "u", uploader: {} }] }, { tag_name: "v2", draft: true }]);
  const get = (repo) => worker.fetch(new Request(`https://log.yzc26623.top/releases/${repo}`), {});
  assert.deepEqual(await (await get("Lewewe/HyperRear")).json(), [{ tag_name: "v1", body: "n", assets: [{ name: "a.apk", browser_download_url: "u" }] }]);
  assert.equal((await get("someone/else")).status, 404);
  console.log("releases ok");
}
