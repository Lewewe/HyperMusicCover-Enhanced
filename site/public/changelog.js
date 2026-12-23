// Fills #changelog from /api/releases. Notes have "## English" and "## 简体中文" sections; older
// releases without them are shown whole. On any failure the static GitHub link stays.
const zh = document.documentElement.lang.startsWith("zh");
// Release notes are only written in English and Chinese, so Vietnamese pages show the English part.
const locale = zh ? "zh-CN" : document.documentElement.lang;
const LANGS = ["English", "简体中文"];

function section(html, lang) {
  const t = document.createElement("template");
  t.innerHTML = html || "";
  const nodes = [...t.content.children];
  const start = nodes.findIndex((n) => n.tagName === "H2" && n.textContent.trim() === lang);
  if (start < 0) return nodes;
  const rest = nodes.slice(start + 1);
  const end = rest.findIndex((n) => n.tagName === "H2" && LANGS.includes(n.textContent.trim()));
  return end < 0 ? rest : rest.slice(0, end);
}

fetch("/api/releases")
  .then((r) => (r.ok ? r.json() : Promise.reject(r.status)))
  .then((list) => {
    if (!list.length) return;
    const items = list.slice(0, 5).map((r, i) => {
      const d = document.createElement("details");
      d.className = "card release";
      d.open = i === 0;
      const s = document.createElement("summary");
      s.textContent = `${r.tag} · ${new Date(r.date).toLocaleDateString(locale)}`;
      const body = document.createElement("div");
      body.append(...section(r.html, zh ? "简体中文" : "English"));
      d.append(s, body);
      return d;
    });
    document.getElementById("changelog").replaceChildren(...items);
  })
  .catch(() => {});
