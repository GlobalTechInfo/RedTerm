import Link from "next/link";
import { Icon } from "./icons";

const columns = [
  {
    title: "Product",
    links: [
      { label: "Features", href: "/#features" },
      { label: "Distros", href: "/#distros" },
      { label: "Screenshots", href: "/#screenshots" },
      { label: "Install", href: "/#install" },
    ],
  },
  {
    title: "Documentation",
    links: [
      { label: "Overview", href: "/docs" },
      { label: "Getting Started", href: "/docs/getting-started" },
      { label: "Terminal & Sessions", href: "/docs/terminal" },
      { label: "SSH, Mosh & SFTP", href: "/docs/remote-access" },
      { label: "Backup & Settings", href: "/docs/manage" },
      { label: "Build from Source", href: "/docs/developers" },
    ],
  },
  {
    title: "Project",
    links: [
      { label: "GitHub", href: "https://github.com/GlobalTechInfo/RedTerm" },
      { label: "Releases", href: "https://github.com/GlobalTechInfo/RedTerm/releases/latest" },
      { label: "F-Droid repo", href: "https://globaltechinfo.github.io/RedTerm/fdroid/repo" },
      { label: "rootfs-images", href: "https://github.com/GlobalTechInfo/rootfs-images" },
      {
        label: "Contributing",
        href: "https://github.com/GlobalTechInfo/RedTerm/blob/main/CONTRIBUTING.md",
      },
      {
        label: "Security",
        href: "https://github.com/GlobalTechInfo/RedTerm/blob/main/SECURITY.md",
      },
      {
        label: "Third-party notices",
        href: "https://github.com/GlobalTechInfo/RedTerm/blob/main/NOTICE.md",
      },
      { label: "Authors", href: "https://github.com/GlobalTechInfo/RedTerm/blob/main/AUTHORS.md" },
    ],
  },
];

function external(href: string) {
  return href.startsWith("http");
}

export function SiteFooter() {
  return (
    <footer className="border-t border-line bg-panel/30">
      <div className="mx-auto w-full max-w-6xl px-4 py-12 sm:px-6 lg:py-16">
        <div className="grid gap-10 md:grid-cols-[1.6fr_1fr_1fr_1fr]">
          <div>
            <Link href="/" className="flex items-center gap-2.5" aria-label="RedTerm home">
              <span className="grid size-8 place-items-center rounded-lg bg-accent font-mono text-sm font-bold text-white">
                &gt;_
              </span>
              <span className="text-[17px] font-semibold tracking-tight">RedTerm</span>
            </Link>
            <p className="mt-4 max-w-xs text-sm leading-relaxed text-muted">
              A terminal emulator for Android that runs full Linux distributions through proot. No
              root required.
            </p>
            <p className="mt-4 font-mono text-xs text-muted">GPL-3.0 · Android 7.0+</p>
          </div>

          {columns.map((column) => (
            <nav key={column.title} aria-label={column.title}>
              <h3 className="font-mono text-xs uppercase tracking-[0.14em] text-muted">
                {column.title}
              </h3>
              <ul className="mt-4 space-y-2.5">
                {column.links.map((link) => (
                  <li key={link.label}>
                    {external(link.href) ? (
                      <a
                        href={link.href}
                        target="_blank"
                        rel="noreferrer"
                        className="inline-flex items-center gap-1 text-sm text-foreground/80 transition-colors hover:text-accent-bright"
                      >
                        {link.label}
                      </a>
                    ) : (
                      <Link
                        href={link.href}
                        className="inline-flex items-center gap-1 text-sm text-foreground/80 transition-colors hover:text-accent-bright"
                      >
                        {link.label}
                      </Link>
                    )}
                  </li>
                ))}
              </ul>
            </nav>
          ))}
        </div>

        <div className="mt-12 flex flex-col gap-4 border-t border-line pt-6 text-xs text-muted sm:flex-row sm:items-center sm:justify-between">
          <p>
            © {new Date().getFullYear()} GlobalTechInfo · RedTerm is free software under the GPL-3.0
            license.
          </p>
          <p className="flex items-center gap-1.5 font-mono">
            <Icon name="terminal" className="size-3.5" />
            Built with Next.js
          </p>
        </div>
      </div>
    </footer>
  );
}
