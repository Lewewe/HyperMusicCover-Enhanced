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

  // Headings to jump to; a section without an id gets one.
  const sections = [...document.querySelectorAll("main > section > h2, main > section.wiki-s > h2")].map((h, i) => {
    const box = h.closest("section");
    box.id ||= `s${i + 1}`;
    return { box, text: h.textContent };
  });
  const isWiki = document.body.classList.contains("wiki-page");

  // The queue: everything you can jump to, opened from the player
  const queue = el("nav", "sheet");
  queue.id = "queue";
  queue.popover = "auto";
  queue.setAttribute("aria-label", T.menu);
  const group = (name, links) => { if (links.length) queue.append(el("h2", "", name), ...links); };
  group(T.here, sections.map((s) => link(s.text, `#${s.box.id}`)));
  group(T.pages, [link(T.home, root), ...wikis.map((w) => { const a = link(`Wiki: ${w.name}`, w.href); a.prepend(icon(w.icon)); return a; })]);
  queue.addEventListener("click", (e) => { if (e.target.closest("a")) queue.hidePopover(); });
  document.body.append(queue);

  // The player names the section being read; its keys skip to the one before or after
  const player = document.querySelector(".player");
  const title = player.querySelector(".now small");
  const here = () => {
    let on = -1;
    sections.forEach((s, i) => { if (!s.box.hidden && s.box.getBoundingClientRect().top < innerHeight * .4) on = i; });
    return on;
  };
  const read = () => {
    title.textContent = sections[here()]?.text ?? T.home;
    player.style.setProperty("--read", scrollY / Math.max(1, document.documentElement.scrollHeight - innerHeight));
  };
  addEventListener("scroll", read, { passive: true });
  read();
  player.querySelectorAll("[data-step]").forEach((b) => {
    b.setAttribute("aria-label", b.dataset.step > 0 ? T.next ?? "Next" : T.prev ?? "Previous");
    b.addEventListener("click", () => {
      const to = sections[here() + +b.dataset.step];
      if (to) to.box.scrollIntoView(); else scrollTo({ top: b.dataset.step > 0 ? document.body.scrollHeight : 0 });
    });
  });

  // Recordings load when they come near. The host serves no byte ranges, so a streamed video could neither
  // seek nor loop: each clip is fetched whole first.
  const load = (v) => {
    if (v.dataset.loading) return;
    v.dataset.loading = "1";
    const src = v.dataset.clip;
    fetch(src).then((r) => (r.ok ? r.blob() : Promise.reject(r.status))).then((b) => { v.src = URL.createObjectURL(b); }).catch(() => { v.src = src; })
      .finally(() => { v.muted = true; if (motion && v.closest(".on")) v.play().catch(() => {}); });
  };

  tracks();
  if (isWiki) wikiSearch();

  // The track being read decides which screen is on the stage and which part of it plays.
  function tracks() {
    const stage = document.querySelector(".stage");
    if (!stage) return;
    const screens = [...stage.children];
    const rows = [...document.querySelectorAll(".tracks li")];
    const phone = stage.querySelector("video");
    let from = 0, to = 99, seen = false;
    const play = () => screens.forEach((s) => {
      const v = s.querySelector("video");
      if (seen && s.classList.contains("on")) { load(v); if (motion) v.play().catch(() => {}); }
      else v.pause();
    });
    const pick = (row) => {
      rows.forEach((r) => r.classList.toggle("on", r === row));
      const name = row.dataset.screen;
      if (!name) return;
      screens.forEach((s) => s.classList.toggle("on", s.dataset.screen === name));
      if (name === "lockscreen") {
        from = +row.dataset.from;
        to = +row.dataset.to;
        if (phone.readyState) phone.currentTime = from;
      }
      play();
    };
    phone.addEventListener("loadedmetadata", () => { phone.currentTime = from; });
    phone.addEventListener("timeupdate", () => { if (phone.currentTime >= to) phone.currentTime = from; });
    screens.forEach((s) => { if (!motion) s.querySelector("video").controls = true; });
    new IntersectionObserver(([e]) => { seen = e.isIntersecting; play(); }, { rootMargin: "200px" }).observe(stage);
    const narrow = matchMedia("(max-width: 860px)").matches;
    const line = new IntersectionObserver((entries) => entries.filter((e) => e.isIntersecting).forEach((e) => pick(e.target)),
      { rootMargin: narrow ? "-68% 0px -31% 0px" : "-48% 0px -51% 0px" });
    rows.forEach((r) => { line.observe(r); r.addEventListener("click", () => pick(r)); });
    pick(rows[0]);
  }

  function wikiSearch() {
    const main = document.querySelector("main");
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
