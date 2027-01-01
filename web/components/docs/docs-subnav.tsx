"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { Icon, type IconName } from "@/components/icons";
import { DOC_CATEGORIES } from "@/lib/docs/categories";
import { DocsSearchTrigger } from "./docs-search";

function DocsTab({
  href,
  label,
  icon,
  active,
}: {
  href: string;
  label: string;
  icon: IconName;
  active: boolean;
}) {
  return (
    <Link
      href={href}
      aria-current={active ? "page" : undefined}
      className={`inline-flex shrink-0 items-center gap-1.5 rounded-full border px-3.5 py-1.5 text-[13px] font-medium transition-colors ${
        active
          ? "border-accent/40 bg-accent/15 text-accent-bright"
          : "border-transparent text-muted hover:bg-white/5 hover:text-foreground"
      }`}
    >
      <Icon name={icon} className="size-4" />
      {label}
    </Link>
  );
}

export function DocsSubNav() {
  const pathname = usePathname();
  const normalized = pathname.replace(/\/$/, "");
  const activeSlug = DOC_CATEGORIES.find((category) =>
    normalized.startsWith(`/docs/${category.slug}`),
  )?.slug;
  const overviewActive = normalized === "/docs";

  return (
    <div className="sticky top-16 z-40 border-b border-line bg-background/85 backdrop-blur-md">
      <div className="mx-auto flex w-full max-w-6xl items-center gap-2 px-4 sm:px-6">
        <nav
          aria-label="Documentation categories"
          className="docs-tabs-scroll flex min-w-0 flex-1 items-center gap-1 overflow-x-auto py-2.5"
        >
          <DocsTab href="/docs" label="Overview" icon="book" active={overviewActive} />
          {DOC_CATEGORIES.map((category) => (
            <DocsTab
              key={category.slug}
              href={`/docs/${category.slug}`}
              label={category.tab}
              icon={category.icon}
              active={activeSlug === category.slug}
            />
          ))}
        </nav>
        <div className="shrink-0 py-2">
          <DocsSearchTrigger variant="bar" />
        </div>
      </div>
    </div>
  );
}
