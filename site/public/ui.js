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
  // Text that arrives the way word-by-word lyrics do. Screen readers still get the plain sentence.
  function sing(p) {
    if (!motion || !p || !Intl.Segmenter) return;
    const text = p.textContent;
    const words = [];
    for (const { segment, isWordLike } of new Intl.Segmenter(lang, { granularity: "word" }).segment(text)) {
      // punctuation and spaces stay with the word before, so no line starts with a comma
      if (isWordLike || !words.length) words.push(segment); else words[words.length - 1] += segment;
    }
    p.setAttribute("aria-label", text);
    p.classList.add("sing");
    p.replaceChildren(...words.map((w, i) => { const e = el("span", "", w); e.style.setProperty("--i", i); e.ariaHidden = "true"; return e; }));
  }
  sing(document.querySelector("main > .hero .lead"));

  if (document.querySelector(".stack")) stack();
  if (document.body.classList.contains("wiki-page")) wikiShell();

  // The card on top plays its stretch of the recording; the ones under it step back and stop.
  function stack() {
    const cards = [...document.querySelectorAll(".card")];
    const videos = cards.map((c) => c.querySelector("video"));
    // Behind each card, its own screen blown up into moving colour
    const auras = cards.map((c, i) => {
      const a = el("canvas", "aura");
      a.width = 12; a.height = 16; a.ariaHidden = "true";
      c.prepend(a);
      const ctx = a.getContext("2d");
      const still = new Image();
      still.onload = () => ctx.drawImage(still, 0, 0, 12, 16);
      still.src = videos[i].poster;
      sing(c.querySelector("p"));
      return ctx;
    });
    let top = 0;
    const glow = () => {
      const v = videos[top];
      if (!v.paused && v.readyState >= 2) auras[top].drawImage(v, 0, 0, 12, 16);
      setTimeout(glow, 80);
    };
    if (motion) glow();
    videos.forEach((v) => {
      const from = +v.dataset.from, to = +v.dataset.to;
      v.addEventListener("loadedmetadata", () => { v.currentTime = from; });
      v.addEventListener("timeupdate", () => { if (v.currentTime >= to || v.currentTime < from - .5) v.currentTime = from; });
      if (!motion) v.controls = true;
    });
    const read = () => {
      const tops = cards.map((c) => c.getBoundingClientRect().top);
      const on = tops.reduce((last, top, i) => (top < innerHeight * .55 ? i : last), -1);
      const shown = tops[0] < innerHeight && cards.at(-1).getBoundingClientRect().bottom > 0;
      top = Math.max(0, on);
      cards.forEach((c, i) => {
        c.style.setProperty("--under", Math.max(0, on - i));
        c.classList.toggle("on", i <= on);
      });
      videos.forEach((v, i) => {
        const live = shown && i === Math.max(0, on);
        v.dataset.seen = live ? "1" : "";
        if (shown && Math.abs(i - Math.max(0, on)) <= 1) load(v);
        if (live && motion) v.play().catch(() => {});
        else v.pause();
      });
    };
    addEventListener("scroll", read, { passive: true });
    addEventListener("resize", read, { passive: true });
    read();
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
