// The Reports pages: /reports/ lists every report and opens one like an issue (state, comments);
// /reports/new/ sends one. The relay never hands out logs, photos, videos or time zones; this only renders text.
const RELAY = "https://log.yzc26623.top";
const zh = document.documentElement.lang.startsWith("zh");
const lang = document.documentElement.lang.slice(0, 2);
const home = lang === "en" ? "/reports/" : `/${lang}/reports/`;
const t = lang === "vi" ? {
  none: "Chưa có báo cáo nào.", fail: "Không tải được báo cáo. Thử lại sau nhé.", gone: "Báo cáo này không tồn tại hoặc đã bị gỡ.",
  report: "Báo cáo", anon: "Ẩn danh", device: "Thiết bị", os: "Hệ điều hành", version: "Phiên bản HMC-E", time: "Thời gian", from: "Người gửi",
  sending: "Đang gửi…", big: "Ảnh và video cộng lại tối đa 45 MB.", logBig: "Tệp nhật ký tối đa 20 MB.",
  sent: (n) => n ? `Đã gửi thành báo cáo ${n}. Báo cáo đã công khai.` : "Đã gửi.", open: "Mở báo cáo",
  media: (names) => `Chỉ nhà phát triển xem được ảnh và video bạn đính kèm: ${names}`, error: "Không gửi được: ",
  states: { open: "Đang mở", confirmed: "Đã xác nhận", closed: "Đã đóng" },
  comments: "Bình luận", noComments: "Chưa có bình luận.", dev: "Nhà phát triển", name: "Tên của bạn (không bắt buộc)", say: "Viết bình luận", post: "Bình luận",
  confirm: "Xác nhận lỗi", close: "Đóng", reopen: "Mở lại", del: "Xóa", signIn: "Đăng nhập nhà phát triển", signOut: "Đăng xuất",
  token: "Nhập token nhà phát triển", denied: "Token sai, đã đăng xuất.",
} : zh ? {
  none: "还没有报告。", fail: "暂时读不到报告，请稍后再试。", gone: "这份报告不存在或已被撤下。",
  report: "报告", anon: "匿名", device: "设备", os: "系统", version: "HMC-E 版本", time: "时间", from: "发送者",
  sending: "正在发送…", big: "照片和视频加起来最多 45 MB。", logBig: "日志文件最多 20 MB。",
  sent: (n) => n ? `已发送，编号为报告 ${n}，现在已经公开。` : "已发送。", open: "打开这份报告",
  media: (names) => `你附上的照片和视频只有开发者能看到：${names}`, error: "发送失败：",
  states: { open: "待处理", confirmed: "已确认", closed: "已关闭" },
  comments: "评论", noComments: "还没有评论。", dev: "开发者", name: "你的名字（可选）", say: "写下你的评论", post: "评论",
  confirm: "确认问题", close: "关闭", reopen: "重新打开", del: "删除", signIn: "开发者登录", signOut: "退出开发者",
  token: "输入开发者令牌", denied: "令牌不对，已退出。",
} : {
  none: "No reports yet.", fail: "Couldn't load the reports. Try again in a bit.", gone: "This report doesn't exist or was taken down.",
  report: "Report", anon: "Anonymous", device: "Device", os: "OS", version: "HMC-E version", time: "Time", from: "From",
  sending: "Sending…", big: "Photos and videos can add up to 45 MB at most.", logBig: "The log file can be 20 MB at most.",
  sent: (n) => n ? `Sent as report ${n}. It's public now.` : "Sent.", open: "Open the report",
  media: (names) => `Only the developer can see the photos and videos you attached: ${names}`, error: "Couldn't send it: ",
  states: { open: "Open", confirmed: "Confirmed", closed: "Closed" },
  comments: "Comments", noComments: "No comments yet.", dev: "Developer", name: "Your name (optional)", say: "Leave a comment", post: "Comment",
  confirm: "Confirm", close: "Close", reopen: "Reopen", del: "Delete", signIn: "Developer sign-in", signOut: "Sign out",
  token: "Developer token", denied: "Wrong token, signed out.",
};
const $ = (id) => document.getElementById(id);
const el = (tag, text, cls) => { const e = document.createElement(tag); if (text != null) e.textContent = text; if (cls) e.className = cls; return e; };
const badge = (state = "open") => el("span", t.states[state] || state, `state ${state}`);
// The developer's read token, kept only in this browser; the relay checks it on every action.
const token = () => localStorage.getItem("hmce-dev");
const auth = () => token() ? { Authorization: `Bearer ${token()}` } : {};

async function list() {
  const box = $("reports");
  try {
    const items = await (await fetch(`${RELAY}/public`)).json();
    box.replaceChildren(...(items.length ? items.map((r) => {
      const a = el("a", null, "card link");
      a.href = `#${r.n}`;
      const h = el("h3", `${t.report} ${r.n} · ${r.title || "…"} `);
      h.append(badge(r.state));
      a.append(h, el("p", [r.device, r.version, r.time, r.from || t.anon].filter(Boolean).join(" · ")));
      return a;
    }) : [el("p", t.none)]));
  } catch {
    box.replaceChildren(el("p", t.fail));
  }
}

async function call(path, method, body) {
  const res = await fetch(`${RELAY}/public/${path}`, { method, headers: { "Content-Type": "application/json", ...auth() }, body: body && JSON.stringify(body) });
  if (res.status === 401) { localStorage.removeItem("hmce-dev"); alert(t.denied); }
  if (!res.ok) throw new Error(await res.text());
  return res.json();
}

async function show() {
  const n = Number(location.hash.slice(1));
  $("detail").hidden = !n;
  $("index").hidden = !!n;
  if (!n) return list();
  const box = $("detail-body");
  box.replaceChildren(el("p", "…"));
  const res = await fetch(`${RELAY}/public/${n}`).catch(() => null);
  if (!res?.ok) return box.replaceChildren(el("p", t.gone));
  render(await res.json());
  window.scrollTo(0, 0);
}

function render(r) {
  r.comments ||= [];
  const box = $("detail-body");
  const title = el("h2", `${t.report} ${r.n} `);
  title.append(badge(r.state));
  const dl = el("dl", null, "facts");
  for (const [k, v] of [[t.from, r.from || t.anon], [t.device, r.device], [t.os, r.os], [t.version, r.version], [t.time, r.time]]) {
    if (v) dl.append(el("dt", k), el("dd", v));
  }
  const issue = el("div", null, "card");
  issue.append(title, dl, el("p", r.reason, "reason"));

  const thread = el("section");
  thread.append(el("h3", `${t.comments} (${r.comments.length})`));
  if (!r.comments.length) thread.append(el("p", t.noComments, "tag"));
  r.comments.forEach((c, i) => {
    const card = el("div", null, `card comment${c.dev ? " dev" : ""}`);
    const head = el("p", null, "who");
    head.append(c.dev ? el("span", t.dev, "state confirmed") : el("strong", c.name || t.anon), ` · ${c.time} UTC`);
    if (token()) {
      const del = el("button", t.del, "linkish");
      del.onclick = async () => render({ ...r, comments: await call(`${r.n}/comments/${i}`, "DELETE") });
      head.append(" · ", del);
    }
    card.append(head, el("p", c.text, "reason"));
    thread.append(card);
  });

  const form = el("form", null, "card form");
  const name = el("input"); name.maxLength = 60; name.placeholder = t.name; name.ariaLabel = t.name; name.hidden = !!token();
  const text = el("textarea"); text.rows = 4; text.maxLength = 2000; text.required = true; text.placeholder = t.say; text.ariaLabel = t.say;
  const send = el("button", t.post, "btn primary"); send.type = "submit";
  form.append(name, text, send);
  form.onsubmit = async (e) => {
    e.preventDefault();
    send.disabled = true;
    try {
      render({ ...r, comments: await call(`${r.n}/comments`, "POST", { name: name.value, text: text.value }) });
    } catch (err) {
      alert(t.error + err.message);
      send.disabled = false;
    }
  };

  const tools = el("p", null, "devbar");
  if (token()) {
    for (const [state, label] of [["confirmed", t.confirm], ["closed", t.close], ["open", t.reopen]]) {
      if (state === (r.state || "open")) continue;
      const b = el("button", label, "btn");
      b.onclick = async () => render({ ...await call(`${r.n}/state`, "POST", { state }), comments: r.comments });
      tools.append(b);
    }
  }
  const sign = el("button", token() ? t.signOut : t.signIn, "linkish");
  sign.onclick = () => {
    if (token()) localStorage.removeItem("hmce-dev");
    else { const v = prompt(t.token); if (v) localStorage.setItem("hmce-dev", v.trim()); }
    render(r);
  };
  tools.append(sign);
  box.replaceChildren(issue, tools, thread, form);
}

$("send")?.addEventListener("submit", async (e) => {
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
    const n = Number(text.match(/^sent (\d+)/)?.[1]);
    out.replaceChildren(el("p", t.sent(n)));
    if (n) { const a = el("a", t.open); a.href = `${home}#${n}`; out.append(el("p")); out.lastChild.append(a); }
    if (media.length) out.append(el("p", t.media(media.map((m) => m.name).join(", "))));
    f.reset();
  } catch (err) {
    out.replaceChildren(el("p", t.error + err.message));
  } finally {
    f.querySelector("button").disabled = false;
  }
});

if ($("detail")) { addEventListener("hashchange", show); show(); }
