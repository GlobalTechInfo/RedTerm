import type { Metadata } from "next";
import Link from "next/link";
import { Icon } from "@/components/icons";
import { DocsSearchTrigger } from "@/components/docs/docs-search";
import { DOC_CATEGORIES } from "@/lib/docs/categories";
import { getToc } from "@/lib/docs/content";
import { fdroidRepoUrl, githubUrl, releasesUrl } from "@/lib/site";

export const metadata: Metadata = {
  title: "Documentation",
  description:
    "Full RedTerm documentation: install Linux distros on Android without root, master the terminal and sessions, SSH, mosh and SFTP, back up and theme your install, and build it from source.",
  alternates: { canonical: "/docs" },
};

const popularTopics: { label: string; href: string }[] = [
  { label: "Install RedTerm", href: "/docs/getting-started#1-installation" },
  { label: "Install a distro", href: "/docs/getting-started#3-installing-a-linux-distribution" },
  { label: "Extra keys", href: "/docs/terminal#42-extra-keys" },
  { label: "Sessions", href: "/docs/terminal#5-sessions" },
  { label: "SSH keys", href: "/docs/remote-access#ssh-options-keys-and-trusted-hosts" },
  { label: "mosh roaming", href: "/docs/remote-access#mosh" },
  { label: "SFTP browser", href: "/docs/remote-access#sftp" },
  { label: "Backup & restore", href: "/docs/manage#9-backup-restore" },
  { label: "Themes", href: "/docs/manage#14-themes-reference" },
  { label: "Build from source", href: "/docs/developers#building" },
];

const resources: { label: string; description: string; href: string }[] = [
  {
    label: "GitHub README",
    description: "The project's full reference document",
    href: `${githubUrl}#readme`,
  },
  { label: "Latest release", description: "Download the signed APK", href: releasesUrl },
  {
    label: "Issue tracker",
    description: "Report a bug or request a feature",
    href: `${githubUrl}/issues`,
  },
  {
    label: "F-Droid repository",
    description: "Add the self-hosted repo and updates in place",
    href: fdroidRepoUrl,
  },
  {
    label: "rootfs-images",
    description: "How the Linux distribution images are built",
    href: "https://github.com/GlobalTechInfo/rootfs-images",
  },
  {
    label: "Contributing",
    description: "Development setup and pull request guide",
    href: `${githubUrl}/blob/main/CONTRIBUTING.md`,
  },
];

export default async function DocsHomePage() {
  const tablesOfContents = await Promise.all(
    DOC_CATEGORIES.map((category) => getToc(category.slug)),
  );
  const sectionCounts = tablesOfContents.map((toc) => toc.length);
  const totalSections = sectionCounts.reduce((sum, count) => sum + count, 0);

  return (
    <main id="main" className="flex-1">
      <section className="relative overflow-hidden border-b border-line">
        <div aria-hidden="true" className="hero-grid pointer-events-none absolute inset-0" />
        <div className="relative mx-auto w-full max-w-6xl px-4 pb-14 pt-14 sm:px-6 sm:pt-20">
          <p className="inline-flex items-center gap-2 rounded-full border border-line bg-panel/70 px-3 py-1 font-mono text-[11px] uppercase tracking-[0.14em] text-muted">
            <Icon name="book" className="size-3.5 text-accent-bright" />
            RedTerm documentation
          </p>
          <h1 className="mt-6 max-w-3xl text-4xl font-semibold leading-[1.05] tracking-tight text-balance sm:text-5xl">
            Everything RedTerm does,{" "}
            <span className="text-accent-bright">explained end to end.</span>
          </h1>
          <p className="mt-5 max-w-2xl text-base leading-relaxed text-muted sm:text-lg">
            The complete user guide from the project README, reorganised into five category guides —
            installation, the terminal, remote access, management and building from source. Search
            it all, or browse by category.
          </p>
          <div className="mt-8">
            <DocsSearchTrigger variant="hero" />
          </div>
          <dl className="mt-10 flex flex-wrap gap-x-10 gap-y-4">
            {[
              { value: "5", label: "category guides" },
              { value: String(totalSections), label: "sections" },
              { value: "27", label: "Linux distros" },
              { value: "0", label: "root required" },
            ].map((stat) => (
              <div key={stat.label} className="flex flex-col-reverse gap-1">
                <dt className="text-xs text-muted">{stat.label}</dt>
                <dd className="font-mono text-2xl font-semibold text-foreground">{stat.value}</dd>
              </div>
            ))}
          </dl>
        </div>
      </section>

      <section className="mx-auto w-full max-w-6xl px-4 py-14 sm:px-6 lg:py-20">
        <div className="flex items-end justify-between gap-4">
          <div>
            <h2 className="text-2xl font-semibold tracking-tight sm:text-3xl">
              Browse by category
            </h2>
            <p className="mt-2 text-sm text-muted sm:text-base">
              Each guide collects every README section on one part of the app, in reading order.
            </p>
          </div>
        </div>

        <div className="mt-10 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {DOC_CATEGORIES.map((category, index) => (
            <Link
              key={category.slug}
              href={`/docs/${category.slug}`}
              className="group relative flex min-w-0 flex-col overflow-hidden rounded-2xl border border-line bg-panel/50 p-6 transition-all duration-200 hover:-translate-y-0.5 hover:border-accent/40 hover:bg-panel"
            >
              <div
                aria-hidden="true"
                className="pointer-events-none absolute -right-16 -top-16 size-44 rounded-full bg-accent/10 opacity-0 blur-3xl transition-opacity duration-300 group-hover:opacity-100"
              />
              <div className="relative flex items-center gap-3">
                <span className="grid size-11 shrink-0 place-items-center rounded-xl bg-accent/10 text-accent-bright">
                  <Icon name={category.icon} className="size-5" />
                </span>
                <span className="font-mono text-[11px] uppercase tracking-[0.16em] text-muted">
                  {String(index + 1).padStart(2, "0")}
                </span>
                <Icon
                  name="arrow-right"
                  className="ml-auto size-4 text-muted transition-all duration-200 group-hover:translate-x-1 group-hover:text-accent-bright"
                />
              </div>
              <h3 className="relative mt-5 text-lg font-semibold tracking-tight">
                {category.title}
              </h3>
              <p className="relative mt-2 flex-1 text-sm leading-relaxed text-muted">
                {category.description}
              </p>
              <p className="relative mt-5 border-t border-line pt-4 font-mono text-[11px] uppercase tracking-[0.12em] text-muted">
                {sectionCounts[index]} sections
              </p>
            </Link>
          ))}

          <div className="flex min-w-0 flex-col justify-between gap-4 rounded-2xl border border-dashed border-line bg-transparent p-6">
            <div>
              <h3 className="text-lg font-semibold tracking-tight">Rather read the source?</h3>
              <p className="mt-2 text-sm leading-relaxed text-muted">
                The documentation is adapted from the project README and the{" "}
                <code className="rounded bg-panel-2 px-1.5 py-0.5 font-mono text-[0.85em] text-term-yellow">
                  docs/
                </code>{" "}
                reference notes in the repository.
              </p>
            </div>
            <a
              href={`${githubUrl}/blob/main/README.md`}
              target="_blank"
              rel="noreferrer"
              className="inline-flex items-center gap-1.5 text-sm font-medium text-accent-bright transition-colors hover:text-accent"
            >
              View README on GitHub
              <Icon name="arrow-up-right" className="size-4" />
            </a>
          </div>
        </div>
      </section>

      <section className="border-t border-line bg-panel/20">
        <div className="mx-auto grid w-full max-w-6xl gap-12 px-4 py-14 sm:px-6 lg:grid-cols-[1.1fr_0.9fr] lg:py-20">
          <div>
            <h2 className="text-2xl font-semibold tracking-tight sm:text-3xl">Popular topics</h2>
            <p className="mt-2 text-sm text-muted">
              The pages people open most, deep-linked to the exact section.
            </p>
            <div className="mt-7 flex flex-wrap gap-2">
              {popularTopics.map((topic) => (
                <Link
                  key={topic.label}
                  href={topic.href}
                  className="inline-flex items-center gap-1.5 rounded-full border border-line bg-panel/70 px-3.5 py-2 text-[13px] text-muted transition-colors hover:border-accent/40 hover:text-foreground"
                >
                  {topic.label}
                  <Icon name="chevron-right" className="size-3.5 text-accent-bright" />
                </Link>
              ))}
            </div>
          </div>

          <div>
            <h2 className="text-2xl font-semibold tracking-tight sm:text-3xl">Resources</h2>
            <ul className="mt-7 space-y-2">
              {resources.map((resource) => (
                <li key={resource.label}>
                  <a
                    href={resource.href}
                    target={resource.href.startsWith("http") ? "_blank" : undefined}
                    rel={resource.href.startsWith("http") ? "noreferrer" : undefined}
                    className="group flex items-center gap-4 rounded-xl border border-transparent px-3 py-3 transition-colors hover:border-line hover:bg-panel/70"
                  >
                    <span className="min-w-0">
                      <span className="block text-sm font-medium text-foreground">
                        {resource.label}
                      </span>
                      <span className="block truncate text-xs text-muted">
                        {resource.description}
                      </span>
                    </span>
                    <Icon
                      name="arrow-up-right"
                      className="ml-auto size-4 shrink-0 text-muted transition-colors group-hover:text-accent-bright"
                    />
                  </a>
                </li>
              ))}
            </ul>
          </div>
        </div>
      </section>
    </main>
  );
}
