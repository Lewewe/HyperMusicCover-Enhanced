// The Reports page: sends a report to the log relay and lists the ones the developer published.
// The relay never hands out logs, photos, videos or time zones; this page only renders text.
const RELAY = "https://log.yzc26623.top";
const zh = document.documentElement.lang.startsWith("zh");
const t = zh ? {
  none: "还没有公开的报告。", fail: "暂时读不到报告，请稍后再试。", gone: "这份报告不存在或已被撤下。",
  report: "报告", anon: "匿名", device: "设备", os: "系统", version: "HMC-E 版本", time: "时间", from: "发送者",
  sending: "正在发送…", big: "照片和视频加起来最多 45 MB。", logBig: "日志文件最多 20 MB。",
  sent: (n) => `已发送${n ? `，编号为报告 ${n}` : ""}。开发者看过后，它才会出现在下面的列表里。`,
  media: (names) => `你附上的照片和视频只有开发者能看到：${names}`, error: "发送失败：",
} : {
  none: "No published reports yet.", fail: "Couldn't load the reports. Try again in a bit.", gone: "This report doesn't exist or was taken down.",
  report: "Report", anon: "Anonymous", device: "Device", os: "OS", version: "HMC-E version", time: "Time", from: "From",
  sending: "Sending…", big: "Photos and videos can add up to 45 MB at most.", logBig: "The log file can be 20 MB at most.",
  sent: (n) => `Sent${n ? ` as report ${n}` : ""}. It shows up in the list below once the developer has read it.`,
  media: (names) => `Only the developer can see the photos and videos you attached: ${names}`, error: "Couldn't send it: ",
};
const $ = (id) => document.getElementById(id);
const el = (tag, text, cls) => { const e = document.createElement(tag); if (text != null) e.textContent = text; if (cls) e.className = cls; return e; };

async function list() {
  const box = $("reports");
  try {
    const items = await (await fetch(`${RELAY}/public`)).json();
    box.replaceChildren(...(items.length ? items.map((r) => {
      const a = el("a", null, "card link");
      a.href = `#${r.n}`;
      a.append(el("h3", `${t.report} ${r.n} · ${r.title || "…"}`),
        el("p", [r.device, r.version, r.time, r.from || t.anon].filter(Boolean).join(" · ")));
      return a;
    }) : [el("p", t.none)]));
  } catch {
    box.replaceChildren(el("p", t.fail));
  }
}

async function show() {
  const n = Number(location.hash.slice(1));
  $("detail").hidden = !n;
  $("index").hidden = !!n;
  if (!n) return;
  const box = $("detail-body");
  box.replaceChildren(el("p", "…"));
  const res = await fetch(`${RELAY}/public/${n}`).catch(() => null);
  if (!res?.ok) return box.replaceChildren(el("p", t.gone));
  const r = await res.json();
  const dl = el("dl", null, "facts");
  for (const [k, v] of [[t.from, r.from || t.anon], [t.device, r.device], [t.os, r.os], [t.version, r.version], [t.time, r.time]]) {
    if (v) dl.append(el("dt", k), el("dd", v));
  }
  box.replaceChildren(el("h2", `${t.report} ${r.n}`), dl, el("p", r.reason, "reason"));
  window.scrollTo(0, 0);
}

$("send").addEventListener("submit", async (e) => {
  e.preventDefault();
  const f = e.target, out = $("sent");
  const media = [...f.media.files];
  const log = f.log.files[0];
  if (media.reduce((a, m) => a + m.size, 0) > 45 * 1024 * 1024) return out.replaceChildren(el("p", t.big));
  if (log && log.size > 20 * 1024 * 1024) return out.replaceChildren(el("p", t.logBig));
  const reason = f.reason.value.trim();
  const d = new Date(), p = (x) => String(x).padStart(2, "0");
  const body = new FormData();
  body.append("reason", reason);
  body.append("name", f.name.value.trim());
  body.append("device", f.device.value.trim());
  body.append("os", f.os.value.trim());
  // The visitor's clock, without its time zone.
  body.append("time", `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`);
  // Same layout as the app's log, so the relay finds the reason the same way.
  body.append("log", new File([`== reason\n${reason}\n\n== sent from the website\n`, log || "(no log attached)\n"], "log.txt", { type: "text/plain" }));
  for (const m of media) body.append("media", m);
  f.querySelector("button").disabled = true;
  out.replaceChildren(el("p", t.sending));
  try {
    const res = await fetch(RELAY, { method: "POST", headers: { "X-HMC-Version": `${f.version.value.trim() || "?"} (web)` }, body });
    const text = await res.text();
    if (!res.ok) throw new Error(text || res.status);
    out.replaceChildren(el("p", t.sent(Number(text.match(/^sent (\d+)/)?.[1]))));
    if (media.length) out.append(el("p", t.media(media.map((m) => m.name).join(", "))));
    f.reset();
  } catch (err) {
    out.replaceChildren(el("p", t.error + err.message));
  } finally {
    f.querySelector("button").disabled = false;
  }
});

addEventListener("hashchange", show);
show();
list();
