// node worker.test.mjs - no network: KV and Telegram are stand-ins.
import assert from "node:assert";
import worker from "./worker.js";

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
globalThis.fetch = async () => (telegramOk ? Response.json({ result: { message_id: 1 } }) : Response.json({ description: "down" }, { status: 500 }));
const env = { REPORTS, READ_TOKEN: "t", BOT_TOKEN: "b", CHAT_ID: "c" };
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
console.log("ok");