// The contents button at the top left of every page: this page's headings, the site's pages and the languages.
(() => {
  const lang = document.documentElement.lang.slice(0, 2);
  const root = lang === "en" ? "/" : `/${lang}/`;
  const [title, here, pages, home, reports, langs, develop] = {
    en: ["Contents", "On this page", "Pages", "Home", "Reports", "Language", "Make an extension"],
    zh: ["目录", "本页内容", "页面", "首页", "报告", "语言", "制作扩展"],
    vi: ["Mục lục", "Trong trang này", "Các trang", "Trang chủ", "Báo cáo", "Ngôn ngữ", "Làm tiện ích"],
  }[lang];
  const nav = document.createElement("nav");
  nav.id = "toc";
  nav.className = "toc";
  nav.popover = "auto";
  nav.setAttribute("aria-label", title);
  const group = (name, links) => {
    if (!links.length) return;
    const h = document.createElement("h2");
    h.textContent = name;
    nav.append(h, ...links.map(([text, href]) => {
      const a = document.createElement("a");
      a.textContent = text;
      a.href = href;
      if (href === location.pathname) a.setAttribute("aria-current", "page");
      return a;
    }));
  };
  // Sections without an id get one, so they can be linked to; hidden ones (the report view) are skipped.
  group(here, [...document.querySelectorAll("main h2")].filter((h) => !h.closest("[hidden]")).map((h, i) => {
    const box = h.closest("section") || h;
    box.id ||= `s${i + 1}`;
    return [h.textContent, `#${box.id}`];
  }));
  group(pages, [[home, root], ...["HMC-E", "HyperCanvas", "HyperImmersive", "HyperRear", "HyperStanza"].map((n) =>
    [`Wiki: ${n}`, `${root}wiki/${n === "HMC-E" ? "hmce" : n.toLowerCase()}/`]), [develop, `${root}develop/`], [reports, `${root}reports/`]]);
  group(langs, [...document.querySelectorAll(".lang a[lang], .lang strong")].map((e) =>
    [e.textContent, e.getAttribute("href") || location.pathname]));
  nav.addEventListener("click", (e) => { if (e.target.closest("a")) nav.hidePopover(); });
  const button = document.createElement("button");
  button.className = "toc-btn";
  button.innerHTML = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" aria-hidden="true"><path d="M10 6h10M10 12h10M10 18h7M4.5 6h.01M4.5 12h.01M4.5 18h.01"/></svg>';
  button.title = title;
  button.setAttribute("aria-label", title);
  button.setAttribute("popovertarget", "toc");
  document.body.prepend(button, nav);
})();
