# hmce.yzc26623.top

The HMC-E website: two static pages (`public/index.html` English, `public/zh/index.html` 简体中文)
and one stylesheet. Text is taken from the README and release notes and follows README-STYLE.md;
when the README features or a release change, update both pages.

## Preview

```sh
cd site
npx wrangler dev        # http://localhost:8787, same asset handling as production
```

Any static server works too, e.g. `python -m http.server -d public 8000`.

## Deploy

Hosted as an assets-only Cloudflare Worker, like `tools/log-relay` (`log.yzc26623.top`).

```sh
cd site
npx wrangler login      # once, same Cloudflare account that holds yzc26623.top
npx wrangler deploy
```

`custom_domain = true` makes Cloudflare create the `hmce` DNS record and certificate on the
first deploy. There must be no existing `hmce` record in the zone, or the deploy fails.
To take the site down: `npx wrangler delete` (removes the Worker and its custom domain).
