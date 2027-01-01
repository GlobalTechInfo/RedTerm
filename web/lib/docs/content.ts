import { readFile } from "node:fs/promises";
import path from "node:path";
import { Marked, type Tokens } from "marked";
import { asset } from "@/lib/site";
import { DOC_CATEGORIES } from "./categories";
import type { SearchEntry, TocItem } from "./types";

const docsDirectory = path.join(process.cwd(), "content", "docs");
const repositoryUrl = "https://github.com/GlobalTechInfo/RedTerm";

const fileCache = new Map<string, string>();

async function readDocument(slug: string): Promise<string> {
  const cached = fileCache.get(slug);
  if (cached !== undefined) return cached;
  const markdown = await readFile(path.join(docsDirectory, `${slug}.md`), "utf8");
  fileCache.set(slug, markdown);
  return markdown;
}

export function slugify(input: string): string {
  return input
    .replace(/\[([^\]]+)\]\([^)]*\)/g, "$1")
    .replace(/[`*_~]/g, "")
    .toLowerCase()
    .replace(/[^\w\s-]/g, "")
    .trim()
    .replace(/\s+/g, "-");
}

function createSlugger(): (text: string) => string {
  const counts = new Map<string, number>();
  return (text: string) => {
    const base = slugify(text) || "section";
    const seen = counts.get(base) ?? 0;
    counts.set(base, seen + 1);
    return seen === 0 ? base : `${base}-${seen}`;
  };
}

function plainInline(input: string): string {
  return input
    .replace(/!\[[^\]]*\]\([^)]*\)/g, "")
    .replace(/\[([^\]]+)\]\([^)]*\)/g, "$1")
    .replace(/[`*_~]/g, "")
    .replace(/\s+/g, " ")
    .trim();
}

function toPlainText(input: string): string {
  return plainInline(
    input
      .replace(/```[\s\S]*?```/g, " ")
      .replace(/^\s*\|?[\s:|-]*-[\s:|-]*\|?\s*$/gm, " ")
      .replace(/^[>\s]*[-*+]\s+/gm, " ")
      .replace(/^\s*\d+\.\s+/gm, " ")
      .replace(/^#{1,6}\s+/gm, " ")
      .replace(/[|#>]/g, " "),
  );
}

export function parseHeadings(markdown: string): TocItem[] {
  const slugger = createSlugger();
  const items: TocItem[] = [];
  let fence = false;
  for (const line of markdown.split("\n")) {
    if (/^\s*(```|~~~)/.test(line)) {
      fence = !fence;
      continue;
    }
    if (fence) continue;
    const match = /^(#{2,4})\s+(.*?)\s*#*\s*$/.exec(line);
    if (match) {
      items.push({
        depth: match[1].length,
        text: plainInline(match[2]),
        slug: slugger(match[2]),
      });
    }
  }
  return items;
}

export async function getToc(slug: string): Promise<TocItem[]> {
  return parseHeadings(await readDocument(slug));
}

interface AnchorTarget {
  category: string;
  slug: string;
}

let anchorMapPromise: Promise<Map<string, AnchorTarget>> | undefined;

async function buildAnchorMap(): Promise<Map<string, AnchorTarget>> {
  const map = new Map<string, AnchorTarget>();
  for (const category of DOC_CATEGORIES) {
    const markdown = await readDocument(category.slug);
    for (const heading of parseHeadings(markdown)) {
      if (!map.has(heading.slug)) {
        map.set(heading.slug, { category: category.slug, slug: heading.slug });
      }
    }
  }
  return map;
}

function getAnchorMap(): Promise<Map<string, AnchorTarget>> {
  return (anchorMapPromise ??= buildAnchorMap());
}

function escapeHtml(value: string): string {
  return value.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
}

function escapeAttribute(value: string): string {
  return escapeHtml(value).replace(/"/g, "&quot;");
}

function resolveHref(href: string, anchors: Map<string, AnchorTarget>): string {
  if (href.startsWith("#")) {
    const key = href.slice(1);
    const target = anchors.get(key) ?? anchors.get(slugify(key));
    if (target) {
      return `${asset(`/docs/${target.category}/`)}#${target.slug}`;
    }
    return href;
  }
  if (/^[a-z][a-z0-9+.-]*:/i.test(href)) return href;
  if (href.startsWith("/")) return asset(href);
  if (href.startsWith("screenshots/")) return asset(`/${href}`);
  return `${repositoryUrl}/blob/main/${href}`;
}

export async function renderMarkdown(slug: string): Promise<string> {
  const [markdown, anchors] = await Promise.all([readDocument(slug), getAnchorMap()]);
  const slugger = createSlugger();
  const marked = new Marked({ gfm: true, breaks: false });

  marked.use({
    renderer: {
      code(token: Tokens.Code) {
        const language = token.lang ?? "text";
        const languageClass = token.lang ? ` class="language-${escapeAttribute(token.lang)}"` : "";
        const encoded = encodeURIComponent(token.text);
        return (
          `<div class="codeblock"><div class="codebar">` +
          `<span class="code-lang">${escapeAttribute(language)}</span>` +
          `<button type="button" class="code-copy" data-code="${encoded}" ` +
          `aria-label="Copy ${escapeAttribute(language)} code">Copy</button>` +
          `</div><pre><code${languageClass}>${escapeHtml(token.text)}</code></pre></div>\n`
        );
      },
      heading(token: Tokens.Heading) {
        const id = slugger(token.text);
        const inner = this.parser.parseInline(token.tokens);
        return `<h${token.depth} id="${id}">${inner}</h${token.depth}>\n`;
      },
      link(token: Tokens.Link) {
        const href = resolveHref(token.href, anchors);
        const inner = this.parser.parseInline(token.tokens);
        const external = /^https?:\/\//.test(href);
        const attributes = external ? ` target="_blank" rel="noopener noreferrer"` : "";
        return `<a href="${escapeAttribute(href)}"${attributes}>${inner}</a>`;
      },
      image(token: Tokens.Image) {
        const src = resolveHref(token.href, anchors);
        const alt = escapeAttribute(token.text);
        return `<img src="${escapeAttribute(src)}" alt="${alt}" loading="lazy" decoding="async">`;
      },
    },
  });

  const html = await marked.parse(markdown);
  return html
    .replace(/<table>/g, '<div class="table-wrap"><table>')
    .replace(/<\/table>/g, "</table></div>");
}

export async function getSearchIndex(): Promise<SearchEntry[]> {
  const entries: SearchEntry[] = [];

  for (const category of DOC_CATEGORIES) {
    const markdown = await readDocument(category.slug);
    const slugger = createSlugger();
    let fence = false;
    let current: { title: string; slug: string; body: string[] } | null = null;

    const flush = () => {
      if (!current) return;
      entries.push({
        category: category.slug,
        categoryTitle: category.title,
        slug: current.slug,
        title: plainInline(current.title),
        snippet: toPlainText(current.body.join("\n")).slice(0, 180),
      });
    };

    for (const line of markdown.split("\n")) {
      if (/^\s*(```|~~~)/.test(line)) {
        fence = !fence;
        if (current) current.body.push(" ");
        continue;
      }
      if (!fence) {
        const heading = /^(#{2,4})\s+(.*?)\s*#*\s*$/.exec(line);
        if (heading) {
          flush();
          current = { title: heading[2], slug: slugger(heading[2]), body: [] };
          continue;
        }
      }
      if (current) current.body.push(line);
    }
    flush();
  }

  return entries;
}
