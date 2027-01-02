# hmce.yzc26623.top

The HMC-E website. `python build.py` writes the pages in `public/`: the home page in English, 简体中文, 繁體中文,
日本語, Русский and Tiếng Việt from `content/*.json`, and the shell around the wiki pages (English, 简体中文, Tiếng Việt),
whose `<main>` and title block are edited in place. Run it after changing either. `public/ui.js` draws the wave of feature cards,
the recordings (`public/video/`, cut from the README poster clips) and the wiki search. Text follows README-STYLE.md.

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
