// What the HTML cannot do alone: the wave of feature cards, the recording on the front one, and the wiki's sidebar and search.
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

  document.querySelectorAll(".wave").forEach(wave);
  if (document.body.classList.contains("wiki-page")) wikiShell();

  // A row of cases scrubbed by scrolling: the features as a diagonal wave, the extensions as a shelf of spines.
  function wave(box) {
    const shelf = box.dataset.layout === "shelf";
    const cards = [...box.querySelectorAll(".card")];
    const caps = [...box.querySelectorAll(".captions .cap")];
    const intro = box.querySelector(".intro");
    const lead = intro ? 1 : 0;  // the title has its own stop before the first card
    const bar = box.querySelector("input");
    const video = box.querySelector("video");
    const prev = box.querySelector(".prev"), next = box.querySelector(".next");
    prev.setAttribute("aria-label", T.prev);
    next.setAttribute("aria-label", T.next);
    box.classList.add("live");
    const narrow = matchMedia("(max-width: 1100px)");

    // The host serves no byte ranges, so a streamed video could neither seek nor loop: fetch each clip whole.
    const clips = {};
    const clip = (name) => (clips[name] ||= fetch(`/video/${name}.mp4`).then((r) => (r.ok ? r.blob() : Promise.reject(r.status)))
      .then(URL.createObjectURL).catch(() => `/video/${name}.mp4`));
    let from = 0, to = 99;
    if (video) {
      video.muted = true;
      video.controls = !motion;
      video.addEventListener("loadedmetadata", () => { video.currentTime = from; });
      video.addEventListener("timeupdate", () => { if (video.currentTime >= to || video.currentTime < from - .5) video.currentTime = from; });
    }

    // One video, moved onto whichever card is in front
    const show = async (card) => {
      if (!video) return;
      video.pause();
      video.remove();
      const name = card?.dataset.screen;
      if (!name) return;
      from = +card.dataset.from;
      to = +card.dataset.to;
      const src = await clip(name);
      if (cards[on] !== card) return;
      if (video.getAttribute("src") !== src) video.src = src;
      else video.currentTime = from;
      card.append(video);
      if (motion) video.play().catch(() => {});
    };

    const last = cards.length - 1;
    const top = () => box.getBoundingClientRect().top + scrollY;
    const stepSize = () => (box.offsetHeight - innerHeight) / (last + lead);
    const target = () => Math.max(-lead, Math.min(last, (scrollY - top()) / stepSize() - lead));
    const place = (i) => top() + (Math.max(-lead, Math.min(last, i)) + lead) * stepSize();
    const go = (i) => scrollTo({ top: place(i), behavior: motion ? "smooth" : "instant" });

    let at = target(), on = -2, open = 0, front = false, raf = 0;
    const draw = () => {
      const goal = target(), wanted = front ? 1 : 0;
      at += (goal - at) * (motion ? .14 : 1);
      open += (wanted - open) * (motion ? .16 : 1);
      if (Math.abs(goal - at) < .002) at = goal;
      if (Math.abs(wanted - open) < .002) open = wanted;
      const w = parseFloat(getComputedStyle(cards[0]).width);
      // on narrow screens the first card waits in the middle, under the title, not off to the side
      const seen = narrow.matches ? Math.max(at, -.25) : at;
      cards.forEach((c, i) => {
        const o = i - seen, near = Math.max(0, 1 - Math.abs(o)), side = Math.max(-1, Math.min(1, o));
        const shown = o > -(shelf ? 8 : 4.5) && o < 9;
        c.style.visibility = shown ? "visible" : "hidden";
        if (!shown) return;
        c.tabIndex = Math.abs(o) < 3 ? 0 : -1;
        if (shelf) {
          c.style.transform = `translate3d(${(o * .17 + side * .68) * w}px, 0, ${(near - 1) * w * .5}px) rotateY(${(1 - near) * 82}deg)`;
          c.style.opacity = Math.max(0, Math.min(1, (8 - Math.abs(o)) / 3));
          c.style.setProperty("--spine", 1 - near);  // edge-on at the front, where it would only be a sliver
          return;
        }
        const out = open * near;
        const x = (o * .5 + side * .42) * w - out * (c.offsetLeft - innerWidth / 2);
        const z = (-o * .55 + near * .7) * w + out * .1 * w;
        c.style.transform = `translate3d(${x}px, ${o * .2 * w}px, ${z}px) rotateY(${38 - near * 30 - out * 8}deg) rotateZ(${(1 - near) * -3}deg)`;
        c.style.opacity = Math.max(0, Math.min(1, (9 - o) / 3, (o + 4.5) / 2)) * (1 - open * (1 - near) * .85);
      });
      const now = Math.round(at);
      if (now !== on) {
        on = now;
        front = false;
        caps.forEach((c, i) => c.classList.toggle("on", i === on));
        intro?.classList.toggle("off", on >= 0);
        bar.setAttribute("aria-valuetext", on < 0 ? "HyperMusicCover-Enhanced" : cards[on].getAttribute("aria-label"));
        show(cards[on]);
      }
      if (document.activeElement !== bar) bar.value = at;
      bar.style.setProperty("--p", `${((bar.value - bar.min) / (bar.max - bar.min)) * 100}%`);
      raf = at === goal && open === (front ? 1 : 0) ? 0 : requestAnimationFrame(draw);
    };
    const wake = () => { raf ||= requestAnimationFrame(draw); };
    addEventListener("scroll", wake, { passive: true });
    addEventListener("resize", wake, { passive: true });

    cards.forEach((c, i) => c.addEventListener("click", () => {
      if (i !== on) go(i);
      else if (c.dataset.href) location.href = c.dataset.href;
      else if (!shelf) front = !front;
      wake();
    }));
    bar.addEventListener("input", () => { scrollTo({ top: place(+bar.value), behavior: "instant" }); wake(); });
    bar.addEventListener("change", () => { const i = Math.round(+bar.value); bar.blur(); go(i); });
    prev.addEventListener("click", () => go(on - 1));
    next.addEventListener("click", () => go(on + 1));
    addEventListener("keydown", (e) => {
      const r = box.getBoundingClientRect();
      if (r.top > innerHeight / 2 || r.bottom < innerHeight / 2 || e.target.matches("input")) return;
      if (e.key === "ArrowRight") go(on + 1);
      else if (e.key === "ArrowLeft") go(on - 1);
      else if (e.key === "Escape") { front = false; wake(); }
    });
    wake();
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
