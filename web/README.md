# RedTerm website

[![Netlify Status](https://api.netlify.com/api/v1/badges/cc96842c-0abb-4ac7-889b-102b7f3b62ac/deploy-status)](https://app.netlify.com/projects/redterm/deploys)
[![Vercel](https://img.shields.io/badge/Vercel-success-green?logo=vercel&logoColor=white)](https://redterm.vercel.app)

The marketing site for [RedTerm](https://github.com/GlobalTechInfo/RedTerm), a terminal emulator
for Android that runs Linux distributions through proot. Built with Next.js 16 (App Router) and
Tailwind CSS 4, exported as a fully static site so it runs on any host.

**Download it and read the docs at [redterm.surge.sh](https://redterm.surge.sh).**
**Mirror Links: [Vercel](https://redterm.vercel.app) | [Netlify](https://redterm.netlify.app) | [Firebase](https://redterm.web.app)**

## Quick start

From the repository root, enter the website directory first:

```bash
cd web
npm install
npm run dev        # http://localhost:3000
```

## Build

```bash
cd web
npm run build      # static site in web/out/
npm start          # serve out/ locally
```

`next.config.ts` sets `output: "export"`, so the build produces plain HTML, CSS, JS and assets in
`out/` with no server runtime.

The download buttons point straight at the latest APK: at build time `lib/releases.ts` asks the
GitHub Releases API for the newest `.apk` asset and falls back to the releases page when offline
or rate-limited. In the browser the button refreshes itself from the same API, so a visitor still
gets the newest APK if the site was built before a release.

## Quality checks

- `npm run lint` - ESLint with `eslint-config-next` plus `typescript-eslint` strict type-checked rules
- `npm run typecheck` - `next typegen && tsc --noEmit`
- `npm run format` / `npm run format:check` - Prettier

## SEO

Canonical URL, Open Graph and Twitter cards with a 1200x630 image, JSON-LD
(`MobileApplication`), `sitemap.xml`, `robots.txt` and a web app manifest are generated at build
time. Set `NEXT_PUBLIC_SITE_URL` to the production origin so every absolute URL is correct.

## Deploy anywhere

- Vercel: import the repository, set the root directory to `web` and keep the Next.js preset
  (`vercel.json` is included). The static export is served as-is.
- Netlify: set the base directory to `web`; `netlify.toml` is included (build `npm run build`,
  publish `out`).
- Cloudflare Pages: set the root directory to `web`, build command `npm run build`, output
  directory `out`, or run `npx wrangler pages deploy out` with the included `wrangler.toml`.
- Any static host: upload `out/` to nginx, S3, Firebase Hosting, Render, Railway or a plain file
  server.

Set `NEXT_PUBLIC_SITE_URL` to the production origin (for example
`https://redterm.example.com`) at build time so Open Graph and Twitter image URLs resolve to the
real domain instead of the fallback.

## Third-party licenses

The static build ships only this project's code and the Next.js runtime. `package-lock.json` also
lists `sharp`'s optional `@img/sharp-libvips-*` platform binaries (LGPL-3.0-or-later); they are
build-time optional dependencies for image optimization, are unused here
(`images.unoptimized`), and are not distributed in `out/`. LGPL-3.0 is compatible with this
project's GPL-3.0 licensing.

## Project structure

- `app/layout.tsx` - metadata, viewport and the page shell
- `app/page.tsx` - composes the landing page sections
- `app/not-found.tsx` - terminal-flavored 404 page
- `app/sitemap.ts`, `app/robots.ts`, `app/manifest.ts` - SEO and PWA metadata routes
- `components/` - header, hero, terminal demo, features, distros, screenshots, install, footer
- `lib/` - site constants and latest-APK resolution
- `public/screenshots/` - RedTerm app screenshots
- `next.config.ts` - static export configuration

## Credits

- App icon, screenshots and product copy come from the RedTerm Android app in this same repository (`app/`, `screenshots/`), licensed GPL-3.0.
