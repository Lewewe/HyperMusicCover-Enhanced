// What the HTML cannot do alone: which line is being read, the recording and colour that go with it, and the wiki's sidebar and search.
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

  const aura = document.querySelector(".aura").getContext("2d");
  const tint = (source) => aura.drawImage(source, 0, 0, 12, 16);
  const still = new Image();
  still.onload = () => tint(still);
  still.src = "/video/lockscreen.jpg";

  if (document.querySelector(".song")) song();
  if (document.body.classList.contains("wiki-page")) wikiShell();

  // Text that arrives the way word-by-word lyrics do. Screen readers still get the plain sentence.
  function sing(e) {
    if (!motion || !Intl.Segmenter) return;
    const text = e.textContent;
    const words = [];
    for (const { segment, isWordLike } of new Intl.Segmenter(lang, { granularity: "word" }).segment(text)) {
      // punctuation and spaces stay with the word before, so no line starts with a comma
      if (isWordLike || !words.length) words.push(segment); else words[words.length - 1] += segment;
    }
    e.setAttribute("aria-label", text);
    e.classList.add("sing");
    e.replaceChildren(...words.map((w, i) => { const s = el("span", "", w); s.style.setProperty("--i", i); s.ariaHidden = "true"; return s; }));
  }

  function song() {
    const stage = document.querySelector(".stage");
    const lines = [...document.querySelectorAll(".lyrics .line")];
    const videos = [...stage.querySelectorAll("video")];
    let screen = videos[0], from = 17, to = 20.5, on = -2;

    // The host serves no byte ranges, so a streamed video could neither seek nor loop: fetch each clip whole.
    const load = (v) => {
      if (v.dataset.loading) return;
      v.dataset.loading = "1";
      const src = v.dataset.clip;
      fetch(src).then((r) => (r.ok ? r.blob() : Promise.reject(r.status))).then((b) => { v.src = URL.createObjectURL(b); }).catch(() => { v.src = src; })
        .finally(() => { v.muted = true; play(); });
    };
    const play = () => videos.forEach((v) => {
      v.classList.toggle("on", v === screen);
      if (v === screen && motion) v.play().catch(() => {});
      else v.pause();
    });
    videos.forEach((v) => {
      if (!motion) v.controls = true;
      v.addEventListener("loadedmetadata", () => { v.currentTime = v === screen ? from : 0; });
      v.addEventListener("timeupdate", () => { if (v === screen && (v.currentTime >= to || v.currentTime < from - .5)) v.currentTime = from; });
    });
    lines.forEach((l) => l.querySelectorAll("h2").forEach(sing));

    const narrow = matchMedia("(max-width: 820px)");
    const reading = () => innerHeight * (narrow.matches ? .72 : .46);
    const read = () => {
      const y = reading();
      let next = -1, best = Infinity;
      lines.forEach((l, i) => {
        const r = l.getBoundingClientRect();
        const d = Math.max(r.top - y, y - r.bottom, 0);
        if (d < best) { best = d; next = i; }
      });
      if (best > innerHeight * .25) next = -1;  // still on the title, or past the last line
      if (next === on) return;
      on = next;
      lines.forEach((l, i) => {
        l.classList.toggle("on", i === on);
        l.style.setProperty("--d", Math.min(3, Math.abs(i - on)));
      });
      const line = lines[on];
      if (line?.dataset.screen) {
        screen = videos.find((v) => v.dataset.screen === line.dataset.screen);
        from = +line.dataset.from;
        to = +line.dataset.to;
        if (screen.readyState) screen.currentTime = from;
      }
      load(screen);
      play();
    };
    addEventListener("scroll", read, { passive: true });
    addEventListener("resize", read, { passive: true });
    read();

    // Tap a line to jump to it, as in the lyrics view
    const jump = (l) => { const r = l.getBoundingClientRect(); scrollBy(0, (r.top + r.bottom) / 2 - reading()); };
    lines.forEach((l) => {
      l.addEventListener("click", () => jump(l));
      l.addEventListener("keydown", (e) => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); jump(l); } });
    });

    const glow = () => {
      if (!screen.paused && screen.readyState >= 2) tint(screen);
      setTimeout(glow, 80);
    };
    if (motion) glow();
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
