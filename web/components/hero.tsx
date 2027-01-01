import Link from "next/link";
import { ApkDownloadLink } from "./apk-download-link";
import { Icon } from "./icons";
import { TerminalDemo } from "./terminal-demo";

const stats = [
  { value: "27", label: "Linux distros" },
  { value: "4", label: "CPU ABIs" },
  { value: "0", label: "Root required" },
];

export function Hero({ apkUrl }: { apkUrl: string }) {
  return (
    <section className="relative overflow-hidden border-b border-line">
      <div aria-hidden="true" className="hero-grid pointer-events-none absolute inset-0" />
      <div className="relative mx-auto grid w-full max-w-6xl items-center gap-14 px-4 pb-16 pt-14 sm:px-6 sm:pt-20 lg:grid-cols-[1.02fr_0.98fr] lg:gap-10 lg:pb-24 lg:pt-24">
        <div className="enter">
          <p className="inline-flex items-center gap-2 rounded-full border border-line bg-panel/70 px-3 py-1 font-mono text-[11px] uppercase tracking-[0.14em] text-muted">
            <span className="size-1.5 rounded-full bg-accent-bright shadow-[0_0_8px_var(--accent-bright)]" />
            Android · proot · no root
          </p>

          <h1 className="mt-6 text-4xl font-semibold leading-[1.05] tracking-tight text-balance sm:text-5xl lg:text-6xl">
            Linux in your pocket. <span className="text-accent-bright">No root</span> required.
          </h1>

          <p className="mt-5 max-w-xl text-base leading-relaxed text-muted sm:text-lg">
            RedTerm is a terminal emulator for Android that installs and runs full Linux
            distributions — Alpine, Debian, Ubuntu, Kali, Fedora, Arch and more — inside a proot
            sandbox, with no bootloader unlock and no root access.
          </p>

          <div className="mt-8 flex flex-wrap items-center gap-3">
            <ApkDownloadLink
              fallbackUrl={apkUrl}
              className="inline-flex h-11 items-center gap-2 rounded-full bg-accent px-5 text-sm font-medium text-white shadow-[0_0_24px_-6px_var(--accent)] transition-colors hover:bg-[#f0555a]"
            >
              <Icon name="download" className="size-4" />
              Download APK
            </ApkDownloadLink>
            <Link
              href="/docs"
              className="inline-flex h-11 items-center gap-2 rounded-full border border-line bg-panel/60 px-5 text-sm font-medium text-foreground transition-colors hover:border-white/20 hover:bg-panel"
            >
              <Icon name="book" className="size-4" />
              Read the docs
            </Link>
            <a
              href="https://github.com/GlobalTechInfo/RedTerm"
              target="_blank"
              rel="noreferrer"
              className="inline-flex h-11 items-center gap-2 rounded-full border border-line bg-panel/60 px-5 text-sm font-medium text-foreground transition-colors hover:border-white/20 hover:bg-panel"
            >
              <Icon name="github" className="size-4" />
              View on GitHub
            </a>
          </div>

          <dl className="mt-10 grid max-w-md grid-cols-3 gap-4 border-t border-line pt-6">
            {stats.map((stat) => (
              <div key={stat.label} className="flex flex-col-reverse gap-1">
                <dt className="text-xs text-muted">{stat.label}</dt>
                <dd className="font-mono text-2xl font-semibold text-foreground">{stat.value}</dd>
              </div>
            ))}
          </dl>
        </div>

        <div className="enter enter-delay min-w-0">
          <TerminalDemo />
        </div>
      </div>
    </section>
  );
}
