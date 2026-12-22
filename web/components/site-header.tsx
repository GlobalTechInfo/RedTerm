import Link from "next/link";
import { Icon } from "./icons";

const links = [
  { href: "#features", label: "Features" },
  { href: "#distros", label: "Distros" },
  { href: "#screenshots", label: "Screenshots" },
  { href: "#install", label: "Install" },
];

export function SiteHeader({ apkUrl }: { apkUrl: string }) {
  return (
    <header className="sticky top-0 z-50 border-b border-line bg-background/80 backdrop-blur-md">
      <div className="mx-auto flex h-16 w-full max-w-6xl items-center justify-between gap-4 px-4 sm:px-6">
        <Link href="/" className="flex items-center gap-2.5" aria-label="RedTerm home">
          <span className="grid size-8 place-items-center rounded-lg bg-accent font-mono text-sm font-bold text-white shadow-[0_0_20px_-4px_var(--accent)]">
            &gt;_
          </span>
          <span className="text-[17px] font-semibold tracking-tight">RedTerm</span>
        </Link>

        <nav className="hidden items-center gap-1 md:flex" aria-label="Main">
          {links.map((link) => (
            <a
              key={link.href}
              href={link.href}
              className="rounded-full px-3 py-2 text-sm text-muted transition-colors hover:bg-white/5 hover:text-foreground"
            >
              {link.label}
            </a>
          ))}
        </nav>

        <div className="flex items-center gap-2">
          <a
            href="https://github.com/GlobalTechInfo/RedTerm"
            target="_blank"
            rel="noreferrer"
            className="hidden size-9 place-items-center rounded-full border border-line text-muted transition-colors hover:border-white/20 hover:text-foreground sm:grid"
            aria-label="RedTerm on GitHub"
          >
            <Icon name="github" className="size-4" />
          </a>
          <a
            href={apkUrl}
            className="inline-flex h-9 w-9 items-center justify-center gap-1.5 rounded-full bg-accent px-0 text-sm font-medium text-white transition-colors hover:bg-[#f0555a] sm:w-auto sm:px-4"
            aria-label="Download APK"
          >
            <Icon name="download" className="size-4" />
            <span className="hidden sm:inline">Download</span>
          </a>

          <details className="relative md:hidden">
            <summary
              className="grid size-9 cursor-pointer list-none place-items-center rounded-full border border-line text-muted [&::-webkit-details-marker]:hidden"
              aria-label="Open menu"
            >
              <Icon name="menu" className="size-4" />
            </summary>
            <nav
              className="absolute right-0 mt-2 w-48 overflow-hidden rounded-xl border border-line bg-panel p-1.5 shadow-2xl"
              aria-label="Mobile"
            >
              {links.map((link) => (
                <a
                  key={link.href}
                  href={link.href}
                  className="block rounded-lg px-3 py-2 text-sm text-muted transition-colors hover:bg-white/5 hover:text-foreground"
                >
                  {link.label}
                </a>
              ))}
              <a
                href="https://github.com/GlobalTechInfo/RedTerm"
                target="_blank"
                rel="noreferrer"
                className="block rounded-lg px-3 py-2 text-sm text-muted transition-colors hover:bg-white/5 hover:text-foreground"
              >
                GitHub
              </a>
            </nav>
          </details>
        </div>
      </div>
    </header>
  );
}
