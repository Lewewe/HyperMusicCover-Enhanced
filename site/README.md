# hmce.yzc26623.top

The HMC-E website: static pages in English (`public/`), 简体中文 (`public/zh/`) and Tiếng Việt (`public/vi/`),
one stylesheet, and `public/ui.js` for the app-like shell (bars, wiki sidebar and search, the lock screen recording (`public/video/`, cut from the README poster clip)). Text is taken from the README and follows README-STYLE.md; when the README
changes, update all three.

The Changelogs section fills itself: `public/changelog.js` reads `/api/releases`, which
`worker.js` answers from the GitHub Releases API (10 min cache, last good copy kept a week) and
shows the `## English` or `## 简体中文` part of the latest five releases. A new release shows up
on its own, no redeploy. If GitHub rate-limits the Worker, add a read-only token:
`npx wrangler secret put GITHUB_TOKEN`.

## Preview

```sh
cd site
npx wrangler dev        # http://localhost:8787, assets plus /api/releases
```

## Deploy

Hosted as a Cloudflare Worker with static assets, like `tools/log-relay` (`log.yzc26623.top`).

```sh
cd site
npx wrangler login      # once, same Cloudflare account that holds yzc26623.top
npx wrangler deploy
```

`custom_domain = true` makes Cloudflare create the `hmce` DNS record and certificate on the
first deploy. There must be no existing `hmce` record in the zone, or the deploy fails.
To take the site down: `npx wrangler delete` (removes the Worker and its custom domain).
