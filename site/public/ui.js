// The app-like shell of every page: top bar with the navigation drawer, floating navigation bar,
// wiki sidebar and search, and the lock screen on the home page. The HTML stays readable without it.
(() => {
  const lang = document.documentElement.lang.slice(0, 2);
  const root = lang === "en" ? "/" : `/${lang}/`;
  const path = location.pathname;
  const T = {
    en: {
      contents: "Contents", here: "On this page", pages: "Pages", home: "Home", wiki: "Wiki", ext: "Extensions", langs: "Language",
      search: "Search features", none: "Nothing matches. Try another word.", prev: "Previous", next: "Next",
      video: "HMC-E recorded on a Xiaomi 17 Pro", cover: "Big cover art", lyrics: "Lyrics", change: "Track change",
    },
    zh: {
      contents: "目录", here: "本页内容", pages: "页面", home: "首页", wiki: "Wiki", ext: "扩展", langs: "语言",
      search: "搜索功能", none: "没有匹配的内容，换个词试试。", prev: "上一页", next: "下一页",
      video: "小米 17 Pro 上的 HMC-E 实机录屏", cover: "大封面", lyrics: "歌词", change: "切歌",
    },
    vi: {
      contents: "Mục lục", here: "Trong trang này", pages: "Các trang", home: "Trang chủ", wiki: "Wiki", ext: "Tiện ích", langs: "Ngôn ngữ",
      search: "Tìm tính năng", none: "Không có gì khớp. Thử từ khác nhé.", prev: "Trang trước", next: "Trang sau",
      video: "HMC-E quay trên Xiaomi 17 Pro", cover: "Ảnh bìa lớn", lyrics: "Lời bài hát", change: "Chuyển bài",
    },
  }[lang];
  const el = (tag, cls, ...kids) => { const e = document.createElement(tag); if (cls) e.className = cls; e.append(...kids); return e; };
  const link = (text, href) => { const a = el("a", "", text); a.href = href; if (href === path) a.setAttribute("aria-current", "page"); return a; };
  const svg = (d) => `<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="${d}"/></svg>`;
  const isHome = path === root;
  const isWiki = path.startsWith(`${root}wiki/`);
  const wikis = ["HMC-E", "HyperCanvas", "HyperImmersive", "HyperRear", "HyperStanza"].map((n) => {
    const id = n === "HMC-E" ? "hmce" : n.toLowerCase();
    return { name: n, href: `${root}wiki/${id}/`, icon: n === "HMC-E" ? "/images/app-icon.png" : `/images/extensions/${id}.png` };
  });
  if (isHome) document.body.classList.add("home");
  if (isWiki) document.body.classList.add("wiki-page");

  // Sections without an id get one, so they can be linked to.
  const sections = [...document.querySelectorAll("main h2")].map((h, i) => {
    const box = h.closest("section") || h;
    box.id ||= `s${i + 1}`;
    return { box, text: h.textContent };
  });

  // Navigation drawer
  const toc = el("nav", "toc");
  toc.id = "toc";
  toc.popover = "auto";
  toc.setAttribute("aria-label", T.contents);
  const logo = el("img");
  logo.src = "/images/app-icon.png";
  logo.alt = "";
  toc.append(el("div", "brand", logo, "HyperMusicCover-Enhanced"));
  const group = (name, links) => { if (links.length) toc.append(el("h2", "", name), ...links); };
  group(T.here, sections.map((s) => link(s.text, `#${s.box.id}`)));
  group(T.pages, [link(T.home, root), ...wikis.map((w) => link(`Wiki: ${w.name}`, w.href))]);
  toc.addEventListener("click", (e) => { if (e.target.closest("a")) toc.hidePopover(); });

  // Top bar: contents button, the page title once the large one has scrolled away, languages
  const button = el("button", "top-btn");
  button.innerHTML = svg("M4 6h16M4 12h16M4 18h16");
  button.title = T.contents;
  button.setAttribute("aria-label", T.contents);
  button.setAttribute("popovertarget", "toc");
  const title = el("span", "top-title", document.querySelector("h1")?.textContent || "");
  title.setAttribute("aria-hidden", "true");
  const seg = document.querySelector(".lang .seg");
  const top = el("div", "top", button, title);
  if (seg) top.append(seg);
  document.querySelector(".lang")?.remove();
  document.querySelector(".wiki-nav")?.remove();

  // Floating navigation bar
  const tabs = [
    [T.home, root, "M3 11.5 12 4l9 7.5M5.5 10v10h13V10"],
    [T.wiki, wikis[0].href, "M12 6c-2-1.5-5-2-8-1.5v14c3-.5 6 0 8 1.5 2-1.5 5-2 8-1.5v-14c-3-.5-6 0-8 1.5Zm0 0v14"],
    [T.ext, `${root}#extensions`, "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM17 14v6M14 17h6"],
  ];
  const bar = el("nav", "bar", el("i"));
  const links = tabs.map(([text, href, d]) => {
    const a = el("a");
    a.href = href;
    a.innerHTML = svg(d);
    a.append(el("span", "", text));
    bar.append(a);
    return a;
  });
  const select = (at) => {
    bar.style.setProperty("--at", at);
    links.forEach((a, i) => i === at ? a.setAttribute("aria-current", "page") : a.removeAttribute("aria-current"));
  };
  select(isWiki ? 1 : 0);
  document.body.prepend(top, toc);
  document.body.append(bar);

  const ext = document.getElementById("extensions");
  const onScroll = () => {
    document.documentElement.classList.toggle("scrolled", scrollY > 90);
    // The lens follows you into the Extensions part of the home page
    if (isHome && ext) { const r = ext.getBoundingClientRect(); select(r.top < innerHeight / 2 && r.bottom > innerHeight / 2 ? 2 : 0); }
  };
  addEventListener("scroll", onScroll, { passive: true });
  onScroll();

  // Groups below the fold arrive as they are reached
  const reveal = new IntersectionObserver((entries) => entries.filter((e) => e.isIntersecting).forEach((e, i) => {
    e.target.style.setProperty("--i", i);
    e.target.classList.add("seen");
    e.target.style.visibility = "";
    reveal.unobserve(e.target);
    e.target.addEventListener("animationend", () => e.target.classList.remove("seen"), { once: true });
  }), { rootMargin: "0px 0px -40px" });
  if (matchMedia("(prefers-reduced-motion: no-preference)").matches) {
    document.querySelectorAll("main .card, main .req, main .grid.feats, .wiki section > *").forEach((e) => {
      if (e.getBoundingClientRect().top < innerHeight) return;
      e.style.visibility = "hidden";
      reveal.observe(e);
    });
    // Jumping by keyboard or search must never land on something still hidden
    document.addEventListener("focusin", (e) => { const h = e.target.closest("[style*=hidden]"); if (h) h.style.visibility = ""; });
  }

  if (isWiki) wikiShell();
  if (isHome) lockScreen();

  function wikiShell() {
    const side = el("nav", "side");
    side.setAttribute("aria-label", T.wiki);
    side.append(el("h2", "", T.wiki), ...wikis.map((w) => {
      const a = link(w.name, w.href);
      const img = el("img");
      img.src = w.icon;
      img.alt = "";
      a.prepend(img);
      return a;
    }), el("h2", "", T.here));
    const spy = sections.map((s) => link(s.text, `#${s.box.id}`));
    side.append(...spy);
    side.querySelectorAll("a").forEach((a, i) => a.style.setProperty("--i", i));
    top.after(side);
    // On narrow screens the sidebar is a row of tabs: keep the open wiki in view
    const current = side.querySelector("[aria-current=page]");
    if (current) side.scrollLeft = current.offsetLeft - side.offsetLeft - 60;
    // The section being read lights up in the sidebar
    const read = () => {
      let on = 0;
      sections.forEach((s, i) => { if (!s.box.hidden && s.box.getBoundingClientRect().top < innerHeight * .35) on = i; });
      spy.forEach((a, i) => i === on ? a.setAttribute("aria-current", "true") : a.removeAttribute("aria-current"));
    };
    addEventListener("scroll", read, { passive: true });
    read();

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
          row.style.visibility = "";
          row.parentElement.style.visibility = "";
          if (!row.hidden) hits++;
        });
        s.querySelectorAll("ul, ol").forEach((list) => { list.hidden = ![...list.children].some((c) => !c.hidden); });
        s.hidden = !hits;
        found += hits;
      });
      empty.hidden = !!found;
    });
    main.prepend(search, empty);

    const at = wikis.findIndex((w) => w.href === path);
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

  // A recording of HMC-E on a Xiaomi 17 Pro, with tabs that jump to its moments
  function lockScreen() {
    const still = !matchMedia("(prefers-reduced-motion: no-preference)").matches;
    const video = el("video");
    Object.assign(video, { poster: "/video/lockscreen.jpg", muted: true, loop: true, playsInline: true, autoplay: !still, controls: still });
    video.setAttribute("muted", "");
    video.setAttribute("aria-label", T.video);
    // The host serves no byte ranges, so a streamed video can't seek: load the whole clip first
    const clip = "/video/lockscreen.mp4";
    fetch(clip).then((r) => (r.ok ? r.blob() : Promise.reject(r.status))).then((b) => { video.src = URL.createObjectURL(b); }).catch(() => { video.src = clip; });
    // Seconds in the recording: where each tab jumps to, and which tab is lit at a given moment
    const moments = [[T.cover, 17], [T.lyrics, 2], [T.change, 20.5]];
    const lit = [[0, 1], [10, 0], [14, 1], [16, 0], [20.5, 2]];
    const tabs = el("div", "seg");
    const buttons = moments.map(([label, at]) => {
      const b = el("button", "", label);
      b.type = "button";
      b.addEventListener("click", () => { video.currentTime = at; video.play(); });
      tabs.append(b);
      return b;
    });
    video.addEventListener("timeupdate", () => {
      const on = lit.filter(([from]) => video.currentTime >= from).pop()[1];
      buttons.forEach((b, i) => b.setAttribute("aria-pressed", i === on));
    });
    document.querySelector(".hero").append(el("div", "demo", el("div", "phone", video), tabs));
    // Off screen it rests
    if (!still) new IntersectionObserver(([e]) => { e.isIntersecting ? video.play().catch(() => {}) : video.pause(); }).observe(video);
  }
})();
