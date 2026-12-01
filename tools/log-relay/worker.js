// HMC-E log relay: the app POSTs a log here, this hands it to the maintainer's Telegram bot.
// The bot token never ships in the APK. Secrets: BOT_TOKEN, CHAT_ID (wrangler secret put ...).
// shortcut: no rate limit, anyone can post junk to the chat; add a Cloudflare rate-limit rule if it gets spammed.

const MAX_BYTES = 20 * 1024 * 1024; // Telegram takes up to 50 MB; a module log is a few MB at most

export default {
  async fetch(request, env) {
    if (request.method !== "POST") return new Response("POST a log", { status: 405 });
    const version = request.headers.get("X-HMC-Version");
    if (!version) return new Response("not HMC-E", { status: 400 });
    if (Number(request.headers.get("Content-Length") || 0) > MAX_BYTES) {
      return new Response("too large", { status: 413 });
    }
    const body = await request.arrayBuffer();
    if (body.byteLength === 0 || body.byteLength > MAX_BYTES) return new Response("bad size", { status: 413 });

    const device = (request.headers.get("X-HMC-Device") || "unknown").slice(0, 60);
    const clip = (s) => s.replace(/[^\w.\- ]/g, "_").slice(0, 40);
    const stamp = new Date().toISOString().replace(/[:.]/g, "-");
    const form = new FormData();
    form.append("chat_id", env.CHAT_ID);
    form.append("caption", `HMC-E ${version}\n${device}`.slice(0, 1000));
    form.append("document", new Blob([body], { type: "text/plain" }), `hmce_${clip(device)}_${stamp}.txt`);

    const tg = await fetch(`https://api.telegram.org/bot${env.BOT_TOKEN}/sendDocument`, { method: "POST", body: form });
    if (tg.ok) return new Response("sent");
    // Telegram's description ("chat not found", "Unauthorized") says which secret is wrong; it never echoes the token.
    const why = await tg.json().then((j) => j.description).catch(() => tg.status);
    return new Response(`telegram refused: ${why}`, { status: 502 });
  },
};
