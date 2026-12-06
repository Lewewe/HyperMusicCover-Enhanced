// Serves /api/releases for the changelog section; everything else is a static asset in public/.
// GitHub's unauthenticated limit (60/h) is per IP and Workers share egress IPs, so the answer is
// cached for 10 minutes, and the last good copy is kept for a week to fall back on.
const API = "https://api.github.com/repos/Lewewe/HyperMusicCover-Enhanced/releases?per_page=10";
const FRESH = "https://hmce-cache/releases";
const STALE = "https://hmce-cache/releases-stale";

// A cached copy carries the cache's own max-age (7 days for the stale one, and Cloudflare may raise
// it to 4 hours), which browsers would keep; visitors always get 10 minutes.
const fresh = (r) => new Response(r.body, {
  headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "public, max-age=600" },
});

export default {
  async fetch(request, env, ctx) {
    if (new URL(request.url).pathname !== "/api/releases") return new Response("Not found", { status: 404 });
    const cache = caches.default;
    const hit = await cache.match(FRESH);
    if (hit) return fresh(hit);

    const headers = { Accept: "application/vnd.github.html+json", "User-Agent": "hmce-site" };
    if (env.GITHUB_TOKEN) headers.Authorization = `Bearer ${env.GITHUB_TOKEN}`; // optional, lifts the limit
    try {
      const res = await fetch(API, { headers });
      if (!res.ok) throw new Error(`GitHub ${res.status}`);
      const body = JSON.stringify((await res.json()).filter((r) => !r.draft).map((r) => ({
        tag: r.tag_name, name: r.name, url: r.html_url, date: r.published_at, html: r.body_html,
      })));
      const type = { "Content-Type": "application/json; charset=utf-8" };
      ctx.waitUntil(Promise.all([
        cache.put(FRESH, new Response(body, { headers: { ...type, "Cache-Control": "max-age=600" } })),
        cache.put(STALE, new Response(body, { headers: { ...type, "Cache-Control": "max-age=604800" } })),
      ]));
      return new Response(body, { headers: { ...type, "Cache-Control": "public, max-age=600" } });
    } catch (e) {
      const stale = await cache.match(STALE);
      return stale ? fresh(stale) : new Response("[]", { status: 502, headers: { "Content-Type": "application/json" } });
    }
  },
};
