import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Icon } from "@/components/icons";
import { DocsArticle } from "@/components/docs/docs-article";
import { DocsTocDesktop, DocsTocMobile } from "@/components/docs/docs-toc";
import { DOC_CATEGORIES, getCategory } from "@/lib/docs/categories";
import { getToc, renderMarkdown } from "@/lib/docs/content";
import { githubUrl } from "@/lib/site";

interface CategoryPageProps {
  params: Promise<{ category: string }>;
}

export function generateStaticParams() {
  return DOC_CATEGORIES.map((category) => ({ category: category.slug }));
}

export async function generateMetadata({ params }: CategoryPageProps): Promise<Metadata> {
  const { category } = await params;
  const meta = getCategory(category);
  if (!meta) return { title: "Documentation" };
  return {
    title: meta.title,
    description: meta.description,
    alternates: { canonical: `/docs/${meta.slug}` },
  };
}

export default async function CategoryDocsPage({ params }: CategoryPageProps) {
  const { category } = await params;
  const meta = getCategory(category);
  if (!meta) notFound();

  const [html, toc] = await Promise.all([renderMarkdown(meta.slug), getToc(meta.slug)]);
  const index = DOC_CATEGORIES.findIndex((item) => item.slug === meta.slug);
  const previous = index > 0 ? DOC_CATEGORIES[index - 1] : null;
  const next = index < DOC_CATEGORIES.length - 1 ? DOC_CATEGORIES[index + 1] : null;

  return (
    <main id="main" className="flex-1">
      <section className="border-b border-line bg-panel/20">
        <div className="mx-auto w-full max-w-6xl px-4 py-12 sm:px-6 lg:py-14">
          <nav
            aria-label="Breadcrumb"
            className="flex flex-wrap items-center gap-1.5 text-xs text-muted"
          >
            <Link href="/docs" className="transition-colors hover:text-foreground">
              Docs
            </Link>
            <Icon name="chevron-right" className="size-3.5" />
            <span className="text-foreground/80">{meta.title}</span>
          </nav>

          <div className="mt-5 flex items-start gap-4">
            <span className="grid size-12 shrink-0 place-items-center rounded-2xl bg-accent/10 text-accent-bright">
              <Icon name={meta.icon} className="size-6" />
            </span>
            <div className="min-w-0">
              <h1 className="text-3xl font-semibold tracking-tight text-balance sm:text-4xl">
                {meta.title}
              </h1>
              <p className="mt-3 max-w-3xl text-sm leading-relaxed text-muted sm:text-base">
                {meta.description}
              </p>
            </div>
          </div>

          <div className="mt-6 flex flex-wrap items-center gap-x-5 gap-y-2 font-mono text-[11px] uppercase tracking-[0.12em] text-muted">
            <span className="inline-flex items-center gap-1.5">
              <Icon name="book" className="size-3.5 text-accent-bright" />
              {toc.length} sections
            </span>
            <a
              href={`${githubUrl}/tree/main/web/content/docs`}
              target="_blank"
              rel="noreferrer"
              className="inline-flex items-center gap-1.5 transition-colors hover:text-foreground"
            >
              <Icon name="github" className="size-3.5" />
              Guide source
            </a>
          </div>
        </div>
      </section>

      <div className="mx-auto grid w-full max-w-6xl gap-8 px-4 py-10 sm:px-6 lg:grid-cols-[minmax(0,1fr)_230px] lg:gap-12 lg:py-14">
        <DocsTocMobile items={toc} />

        <div className="min-w-0">
          <DocsArticle html={html} />

          <nav
            className="mt-14 grid gap-3 border-t border-line pt-8 sm:grid-cols-2"
            aria-label="Documentation categories"
          >
            {previous ? (
              <Link
                href={`/docs/${previous.slug}`}
                className="group rounded-2xl border border-line bg-panel/40 p-4 transition-colors hover:border-accent/40 hover:bg-panel"
              >
                <span className="flex items-center gap-1.5 font-mono text-[10px] uppercase tracking-[0.16em] text-muted">
                  <Icon name="chevron-right" className="size-3.5 rotate-180" />
                  Previous
                </span>
                <span className="mt-1.5 block text-sm font-medium text-foreground">
                  {previous.title}
                </span>
              </Link>
            ) : (
              <span className="hidden sm:block" />
            )}
            {next ? (
              <Link
                href={`/docs/${next.slug}`}
                className="group rounded-2xl border border-line bg-panel/40 p-4 text-right transition-colors hover:border-accent/40 hover:bg-panel sm:col-start-2"
              >
                <span className="flex items-center justify-end gap-1.5 font-mono text-[10px] uppercase tracking-[0.16em] text-muted">
                  Next
                  <Icon name="chevron-right" className="size-3.5" />
                </span>
                <span className="mt-1.5 block text-sm font-medium text-foreground">
                  {next.title}
                </span>
              </Link>
            ) : null}
          </nav>
        </div>

        <DocsTocDesktop items={toc} />
      </div>
    </main>
  );
}
