# RedTerm website

The marketing site for [RedTerm](https://github.com/GlobalTechInfo/RedTerm), a terminal emulator
for Android that runs Linux distributions through proot. Built with Next.js 16 (App Router) and
Tailwind CSS 4, exported as a fully static site so it runs on any host.

## Quick start

```bash
npm install
npm run dev        # http://localhost:3000
```

## Build

```bash
npm run build      # static site in out/
npm run preview    # serve out/ locally
```

`next.config.ts` sets `output: "export"`, so the build produces plain HTML, CSS, JS and assets in
`out/` with no server runtime.

The download buttons point straight at the latest APK: at build time `lib/releases.ts` asks the
GitHub Releases API for the newest `.apk` asset and falls back to the releases page when offline
or rate-limited.

## Quality checks

- `npm run lint` - ESLint with `eslint-config-next` plus `typescript-eslint` strict type-checked rules
- `npm run typecheck` - `tsc --noEmit`
- `npm run format` / `npm run format:check` - Prettier

## SEO

Canonical URL, Open Graph and Twitter cards with a 1200x630 image, JSON-LD
(`MobileApplication`), `sitemap.xml`, `robots.txt` and a web app manifest are generated at build
time. Set `NEXT_PUBLIC_SITE_URL` to the production origin so every absolute URL is correct.

## Deploy anywhere

- Vercel: import the repository and keep the Next.js preset (`vercel.json` is included). The
  static export is served as-is.
- Netlify: `netlify.toml` is included (build `npm run build`, publish `out`).
- Cloudflare Pages: build command `npm run build`, output directory `out`, or run
  `npx wrangler pages deploy out` with the included `wrangler.toml`.
- GitHub Pages: publish the contents of `out/` (for example with an Actions workflow).
- Any static host: upload `out/` to nginx, S3, Firebase Hosting, Render, Railway or a plain file
  server.

Set `NEXT_PUBLIC_SITE_URL` to the production origin (for example
`https://redterm.example.com`) at build time so Open Graph and Twitter image URLs resolve to the
real domain instead of the fallback.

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

- RedTerm icon, screenshots and product copy: [GlobalTechInfo/RedTerm](https://github.com/GlobalTechInfo/RedTerm) (GPL-3.0).
