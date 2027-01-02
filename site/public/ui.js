// The app-like shell of every page: top bar with the contents sheet, floating navigation bar,
// wiki sidebar and search, and the lock screen on the home page. The HTML stays readable without it.
(() => {
  const lang = document.documentElement.lang.slice(0, 2);
  const root = lang === "en" ? "/" : `/${lang}/`;
  const path = location.pathname;
  const T = {
    en: {
      contents: "Contents", here: "On this page", pages: "Pages", home: "Home", wiki: "Wiki", ext: "Extensions", reports: "Reports", langs: "Language",
      search: "Search features", none: "Nothing matches. Try another word.", prev: "Previous", next: "Next", skip: "Next song",
      cover: "Big cover art", clock: "Clock beside the date", lyrics: "Lyrics", visualizer: "Visualizer", date: "Saturday, 2 January", try: "Try it on a lock screen",
      songs: [["Paper Lanterns", ["Streetlights fold into the river", "I keep your echo in my sleeve", "Every window hums in colour", "Stay until the night can leave"]],
        ["Salt and Summer", ["The tide comes in to learn our names", "Your laughter skips across the bay", "We draw the sun on the back of our hands", "And none of it will wash away"]],
        ["Slow Orbit", ["You turn, I turn, the room goes round", "A quiet moon inside a cup", "I only fall the way you found", "So keep on pulling, keep me up"]]],
    },
    zh: {
      contents: "目录", here: "本页内容", pages: "页面", home: "首页", wiki: "Wiki", ext: "扩展", reports: "报告", langs: "语言",
      search: "搜索功能", none: "没有匹配的内容，换个词试试。", prev: "上一页", next: "下一页", skip: "下一首",
      cover: "大封面", clock: "时钟在日期旁", lyrics: "歌词", visualizer: "音频频谱", date: "1月2日 星期六", try: "在锁屏上试一试",
      songs: [["纸灯笼", ["路灯折进了河面", "我把你的回声藏在袖口", "每扇窗都哼着颜色", "留到夜晚舍得离开"]],
        ["盐与夏天", ["潮水来学我们的名字", "你的笑声跳过海湾", "我们把太阳画在手背", "哪一样都冲不走"]],
        ["慢慢绕行", ["你转我也转，房间跟着转", "杯子里有一枚安静的月亮", "我只朝你发现的方向坠落", "所以别松手，让我浮着"]]],
    },
    vi: {
      contents: "Mục lục", here: "Trong trang này", pages: "Các trang", home: "Trang chủ", wiki: "Wiki", ext: "Tiện ích", reports: "Báo cáo", langs: "Ngôn ngữ",
      search: "Tìm tính năng", none: "Không có gì khớp. Thử từ khác nhé.", prev: "Trang trước", next: "Trang sau", skip: "Bài tiếp",
      cover: "Ảnh bìa lớn", clock: "Đồng hồ cạnh ngày", lyrics: "Lời bài hát", visualizer: "Sóng nhạc", date: "Thứ Bảy, 2 tháng 1", try: "Thử trên màn hình khóa",
      songs: [["Đèn giấy", ["Đèn đường gấp mình xuống dòng sông", "Em giữ tiếng anh trong tay áo", "Ô cửa nào cũng ngân sắc màu", "Ở lại đến khi đêm chịu đi"]],
        ["Muối và mùa hạ", ["Sóng vào bờ học tên đôi ta", "Tiếng cười nhảy qua vịnh nhỏ", "Ta vẽ mặt trời lên mu bàn tay", "Chẳng điều gì trôi mất đâu"]],
        ["Quỹ đạo chậm", ["Anh xoay, em xoay, căn phòng xoay", "Một vầng trăng yên trong tách", "Em chỉ rơi theo lối anh tìm", "Nên cứ giữ em ở trên cao"]]],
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

  // Sections without an id get one, so they can be linked to; hidden ones (the report view) are skipped.
  const sections = [...document.querySelectorAll("main h2")].filter((h) => !h.closest("[hidden]")).map((h, i) => {
    const box = h.closest("section") || h;
    box.id ||= `s${i + 1}`;
    return { box, text: h.textContent };
  });

  // Contents sheet
  const toc = el("nav", "toc");
  toc.id = "toc";
  toc.popover = "auto";
  toc.setAttribute("aria-label", T.contents);
  const group = (name, links) => { if (links.length) toc.append(el("h2", "", name), ...links); };
  group(T.here, sections.map((s) => link(s.text, `#${s.box.id}`)));
  group(T.pages, [link(T.home, root), ...wikis.map((w) => link(`Wiki: ${w.name}`, w.href)), link(T.reports, `${root}reports/`)]);
  toc.addEventListener("click", (e) => { if (e.target.closest("a")) toc.hidePopover(); });

  // Top bar: contents button, the page title once the large one has scrolled away, languages
  const button = el("button", "top-btn");
  button.innerHTML = svg("M10 6h10M10 12h10M10 18h7M4.5 6h.01M4.5 12h.01M4.5 18h.01");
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
    [T.reports, `${root}reports/`, "M5 21V4h12l-2 4 2 4H5"],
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
  select(isWiki ? 1 : path.startsWith(`${root}reports/`) ? 3 : 0);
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

  // A small lock screen to try the features on. Songs, lines and cover art are made up for this site.
  function lockScreen() {
    const COLOURS = [["#ff6f9f", "#4f8dff", "#b56cff", "#ffa25c"], ["#12c2a9", "#2f7cf6", "#0b6e8a", "#ffd166"], ["#8a7dff", "#1f2a7a", "#e25fb8", "#5ad1ff"]];
    const phone = el("div", "phone big-cover visualizer clock-beside");
    phone.innerHTML = `<div class="island"><span class="art"></span><span class="wave"><i></i><i></i><i></i><i></i></span></div>
      <div class="when" aria-hidden="true"><b>9:41</b><span></span></div>
      <div class="cover art" aria-hidden="true"></div>
      <div class="lyrics" aria-hidden="true"><div></div></div>
      <div class="player"><span class="art"></span><span><b></b>HMC-E</span><button type="button">${svg("M6 5l9 7-9 7zM18 5v14")}</button><progress max="12" value="0"></progress></div>`;
    phone.querySelector(".when span").textContent = T.date;
    const skip = phone.querySelector("button");
    skip.setAttribute("aria-label", T.skip);
    const reel = phone.querySelector(".lyrics div");
    const progress = phone.querySelector("progress");
    const cover = phone.querySelector(".cover");
    let song = 0, line = 0;
    const sing = () => {
      [...reel.children].forEach((p, i) => p.classList.toggle("on", i === line));
      reel.style.translate = `0 ${-Math.max(0, reel.children[line].offsetTop - reel.children[0].offsetTop - 40)}px`;
      progress.value = line * 3 + 1;
    };
    const play = (next) => {
      song = next % T.songs.length;
      line = 0;
      const [name, lines] = T.songs[song];
      phone.querySelector(".player b").textContent = name;
      reel.replaceChildren(...lines.map((l) => el("p", "", l)));
      COLOURS[song].forEach((c, i) => document.body.style.setProperty(`--c${i + 1}`, c));
      sing();
    };
    skip.addEventListener("click", () => {
      cover.classList.remove("flip");
      void cover.offsetWidth; // restart the flip on a second quick tap
      cover.classList.add("flip");
      play(song + 1);
    });
    const switches = el("div", "demo-switches");
    for (const [cls, label] of [["big-cover", T.cover], ["clock-beside", T.clock], ["with-lyrics", T.lyrics], ["visualizer", T.visualizer]]) {
      const input = el("input");
      input.type = "checkbox";
      input.setAttribute("role", "switch");
      input.checked = phone.classList.contains(cls);
      input.addEventListener("change", () => {
        // Lyrics take the big cover's place, so they need it on
        if (cls === "with-lyrics" && input.checked && !phone.classList.contains("big-cover")) switches.querySelector("input").click();
        phone.classList.toggle(cls, input.checked);
        if (cls === "big-cover" && !input.checked) { const l = switches.querySelectorAll("input")[2]; if (l.checked) l.click(); }
      });
      switches.append(el("label", "", label, input));
    }
    const demo = el("div", "demo", phone, switches);
    demo.setAttribute("role", "group");
    demo.setAttribute("aria-label", T.try);
    document.querySelector(".hero").append(demo);
    play(0);
    // Lines advance only while the phone is on screen and motion is welcome
    let seen = true;
    new IntersectionObserver(([e]) => { seen = e.isIntersecting; }).observe(phone);
    if (matchMedia("(prefers-reduced-motion: no-preference)").matches) setInterval(() => {
      if (!seen || document.hidden) return;
      line = (line + 1) % reel.children.length;
      sing();
    }, 3000);
  }
})();
