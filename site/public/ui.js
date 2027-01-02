// What the HTML cannot do alone: the drawer's links, the recordings, the tour, and the wiki's sidebar and search.
(() => {
  const lang = document.documentElement.lang;
  const root = { en: "/", "zh-CN": "/zh/", "zh-TW": "/zh-tw/", ja: "/ja/", ru: "/ru/", vi: "/vi/" }[lang];
  // The wiki is written in three languages; the others read the English one.
  const wikiRoot = ["en", "zh-CN", "vi"].includes(lang) ? `${root}wiki/` : "/wiki/";
  const T = {
    en: { here: "On this page", pages: "Pages", home: "Home", menu: "Menu", search: "Search features", none: "Nothing matches. Try another word.", prev: "Previous", next: "Next" },
    "zh-CN": { here: "本页内容", pages: "页面", home: "首页", menu: "菜单", search: "搜索功能", none: "没有匹配的内容，换个词试试。", prev: "上一页", next: "下一页" },
    "zh-TW": { here: "本頁內容", pages: "頁面", home: "首頁", menu: "選單" },
    ja: { here: "このページ", pages: "ページ", home: "ホーム", menu: "メニュー" },
    ru: { here: "На этой странице", pages: "Страницы", home: "Главная", menu: "Меню" },
    vi: { here: "Trong trang này", pages: "Các trang", home: "Trang chủ", menu: "Menu", search: "Tìm tính năng", none: "Không có gì khớp. Thử từ khác nhé.", prev: "Trang trước", next: "Trang sau" },
  }[lang];
  const motion = matchMedia("(prefers-reduced-motion: no-preference)").matches;
  const el = (tag, cls, ...kids) => { const e = document.createElement(tag); if (cls) e.className = cls; e.append(...kids); return e; };
  const link = (text, href) => { const a = el("a", "", text); a.href = href; if (href === location.pathname) a.setAttribute("aria-current", "page"); return a; };
  const icon = (src) => { const i = el("img"); i.src = src; i.alt = ""; return i; };
  const wikis = ["HMC-E", "HyperCanvas", "HyperImmersive", "HyperRear", "HyperStanza"].map((name) => {
    const id = name === "HMC-E" ? "hmce" : name.toLowerCase();
    return { name, href: `${wikiRoot}${id}/`, icon: id === "hmce" ? "/images/app-icon.png" : `/images/extensions/${id}.png` };
  });

  addEventListener("scroll", () => document.documentElement.classList.toggle("scrolled", scrollY > 20), { passive: true });

  // Recordings load when they come near. The host serves no byte ranges, so a streamed video could neither
  // seek nor loop: each clip is fetched whole first.
  const load = (v) => {
    if (v.dataset.loading) return;
    v.dataset.loading = "1";
    const src = v.dataset.clip;
    fetch(src).then((r) => (r.ok ? r.blob() : Promise.reject(r.status))).then((b) => { v.src = URL.createObjectURL(b); }).catch(() => { v.src = src; })
      .finally(() => { v.muted = true; if (motion && v.dataset.seen) v.play().catch(() => {}); });
  };
  const show = (v, seen) => {
    v.dataset.seen = seen ? "1" : "";
    if (seen) load(v);
    if (seen && motion) v.play().catch(() => {});
    else v.pause();
  };
  const watch = new IntersectionObserver((entries) => entries.forEach((e) => show(e.target.matches("video") ? e.target : e.target.querySelector("video"), e.isIntersecting)), { rootMargin: "200px" });
  document.querySelectorAll(".devices video").forEach((v) => { if (!motion) v.controls = true; watch.observe(v); });

  const stage = document.querySelector(".stage");
  if (stage) tour();
  if (document.body.classList.contains("wiki-page")) wikiShell();

  // The phone: one recording painted onto the sheets. The text passing by picks the sheet that steps out
  // and the part of the recording that plays.
  function tour() {
    const video = stage.querySelector("video");
    const sheets = [...stage.querySelectorAll("canvas")].map((c) => [c.getContext("2d"), c.dataset.cut.split(" ").map(Number), c]);
    const stops = [...document.querySelectorAll(".tour .step")];
    let from = 0, to = 99;
    const paint = (source) => sheets.forEach(([ctx, [x, y, w, h], c]) => ctx.drawImage(source, x, y, w, h, 0, 0, c.width, c.height));
    const still = new Image();
    still.onload = () => { if (video.readyState < 2) paint(still); };
    still.src = video.poster;
    const frame = () => {
      if (video.readyState >= 2) paint(video);
      if (video.currentTime >= to) video.currentTime = from;
      requestAnimationFrame(frame);
    };
    frame();
    video.addEventListener("loadeddata", () => { video.currentTime = from; });
    watch.observe(stage);
    const go = (stop) => {
      stops.forEach((s) => s.classList.toggle("on", s === stop));
      stage.dataset.layer = stop.dataset.layer;
      from = +stop.dataset.from;
      to = +stop.dataset.to;
      if (video.readyState) video.currentTime = from;
    };
    // A stop takes over when it crosses the reading line: mid-screen, or lower when the phone sits on top
    const narrow = matchMedia("(max-width: 780px)").matches;
    const line = new IntersectionObserver((entries) => entries.filter((e) => e.isIntersecting).forEach((e) => go(e.target)),
      { rootMargin: narrow ? "-70% 0px -29% 0px" : "-50% 0px -49% 0px" });
    stops.forEach((s) => line.observe(s));
    go(stops[0]);
  }

  function wikiShell() {
    const main = document.querySelector("main");
    const sections = [...main.querySelectorAll(":scope > section > h2")].map((h, i) => {
      const box = h.closest("section");
      box.id ||= `s${i + 1}`;
      return { box, text: h.textContent };
    });
    const side = el("nav", "side");
    side.setAttribute("aria-label", "Wiki");
    side.append(...wikis.map((w) => { const a = link(w.name, w.href); a.prepend(icon(w.icon)); return a; }), el("h2", "", T.here), ...sections.map((s) => link(s.text, `#${s.box.id}`)));
    document.querySelector(".top").after(side);

    const search = el("input", "search");
    search.type = "search";
    search.placeholder = T.search;
    search.setAttribute("aria-label", T.search);
    const empty = el("p", "empty", T.none);
    empty.hidden = true;
    empty.setAttribute("role", "status");
    search.addEventListener("input", () => {
      const q = search.value.trim().toLocaleLowerCase();
      let found = 0;
      main.querySelectorAll("section").forEach((s) => {
        const whole = s.querySelector("h2")?.textContent.toLocaleLowerCase().includes(q);
        let hits = 0;
        s.querySelectorAll("li, section > p").forEach((row) => {
          row.hidden = !whole && !row.textContent.toLocaleLowerCase().includes(q);
          if (!row.hidden) hits++;
        });
        s.querySelectorAll("ul, ol").forEach((list) => { list.hidden = ![...list.children].some((c) => !c.hidden); });
        s.hidden = !hits;
        found += hits;
      });
      empty.hidden = !!found;
    });
    main.prepend(search, empty);

    const at = wikis.findIndex((w) => w.href === location.pathname);
    const pager = el("nav", "pager");
    for (const [step, label, cls] of [[-1, T.prev, "prev"], [1, T.next, "next"]]) {
      const w = wikis[at + step];
      if (!w) continue;
      const a = link(w.name, w.href);
      a.className = cls;
      a.prepend(el("small", "", label));
      pager.append(a);
    }
    main.append(pager);
  }
})();
