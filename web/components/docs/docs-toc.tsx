"use client";

import { useEffect, useState } from "react";
import { Icon } from "@/components/icons";
import type { TocItem } from "@/lib/docs/types";

function useActiveHeading(items: TocItem[]): string {
  const [active, setActive] = useState("");

  useEffect(() => {
    if (items.length === 0) return;
    const headings = items
      .map((item) => document.getElementById(item.slug))
      .filter((element): element is HTMLElement => element !== null);
    if (headings.length === 0) return;

    const observer = new IntersectionObserver(
      (entries) => {
        const visible = entries
          .filter((entry) => entry.isIntersecting)
          .sort((a, b) => a.boundingClientRect.top - b.boundingClientRect.top);
        if (visible[0]) setActive(visible[0].target.id);
      },
      { rootMargin: "-110px 0px -72% 0px", threshold: 0 },
    );

    headings.forEach((heading) => {
      observer.observe(heading);
    });
    return () => {
      observer.disconnect();
    };
  }, [items]);

  return active;
}

function TocList({ items, active }: { items: TocItem[]; active: string }) {
  return (
    <ul className="space-y-0.5">
      {items.map((item) => (
        <li key={item.slug}>
          <a
            href={`#${item.slug}`}
            style={{ paddingLeft: `${12 + (item.depth - 2) * 14}px` }}
            className={`-ml-px block border-l-2 py-1.5 pr-2 text-[13px] leading-snug transition-colors ${
              active === item.slug
                ? "border-accent font-medium text-foreground"
                : "border-transparent text-muted hover:border-line hover:text-foreground"
            }`}
          >
            {item.text}
          </a>
        </li>
      ))}
    </ul>
  );
}

export function DocsTocDesktop({ items }: { items: TocItem[] }) {
  const active = useActiveHeading(items);
  if (items.length === 0) return null;

  return (
    <aside className="hidden lg:block">
      <div className="sticky top-36 max-h-[calc(100vh-10rem)] overflow-y-auto pr-1">
        <p className="mb-3 flex items-center gap-1.5 font-mono text-[11px] uppercase tracking-[0.14em] text-muted">
          <Icon name="layers" className="size-3.5" />
          On this page
        </p>
        <TocList items={items} active={active} />
      </div>
    </aside>
  );
}

export function DocsTocMobile({ items }: { items: TocItem[] }) {
  const active = useActiveHeading(items);
  if (items.length === 0) return null;

  return (
    <details className="group rounded-2xl border border-line bg-panel/50 lg:hidden">
      <summary className="flex cursor-pointer list-none items-center justify-between gap-2 px-4 py-3 text-sm font-medium text-foreground [&::-webkit-details-marker]:hidden">
        <span className="flex items-center gap-2">
          <Icon name="layers" className="size-4 text-accent-bright" />
          On this page
        </span>
        <Icon
          name="chevron-right"
          className="size-4 text-muted transition-transform group-open:rotate-90"
        />
      </summary>
      <div className="max-h-72 overflow-y-auto border-t border-line px-2 py-2">
        <TocList items={items} active={active} />
      </div>
    </details>
  );
}
