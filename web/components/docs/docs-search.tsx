"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type KeyboardEvent as ReactKeyboardEvent,
  type ReactNode,
} from "react";
import { usePathname, useRouter } from "next/navigation";
import { Icon } from "@/components/icons";
import type { SearchEntry } from "@/lib/docs/types";

interface SearchContextValue {
  openSearch: () => void;
}

const SearchContext = createContext<SearchContextValue | null>(null);

export function useDocsSearch(): SearchContextValue {
  const context = useContext(SearchContext);
  if (!context) throw new Error("useDocsSearch must be used within DocsSearchProvider");
  return context;
}

export function DocsSearchProvider({
  index,
  children,
}: {
  index: SearchEntry[];
  children: ReactNode;
}) {
  const [open, setOpen] = useState(false);
  const openSearch = useCallback(() => {
    setOpen(true);
  }, []);

  useEffect(() => {
    function onKeyDown(event: KeyboardEvent) {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") {
        event.preventDefault();
        setOpen((value) => !value);
        return;
      }
      if (event.key === "/" && !isEditableTarget(event.target)) {
        event.preventDefault();
        setOpen(true);
      }
    }
    window.addEventListener("keydown", onKeyDown);
    return () => {
      window.removeEventListener("keydown", onKeyDown);
    };
  }, []);

  return (
    <SearchContext.Provider value={{ openSearch }}>
      {children}
      {open ? (
        <DocsSearchDialog
          index={index}
          onClose={() => {
            setOpen(false);
          }}
        />
      ) : null}
    </SearchContext.Provider>
  );
}

function isEditableTarget(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) return false;
  return (
    target.tagName === "INPUT" ||
    target.tagName === "TEXTAREA" ||
    target.tagName === "SELECT" ||
    target.isContentEditable
  );
}

export function DocsSearchTrigger({ variant = "bar" }: { variant?: "bar" | "hero" }) {
  const { openSearch } = useDocsSearch();

  if (variant === "hero") {
    return (
      <button
        type="button"
        onClick={openSearch}
        className="group flex w-full max-w-xl items-center gap-3 rounded-2xl border border-line bg-panel/70 px-5 py-4 text-left shadow-lg shadow-black/20 transition-colors hover:border-accent/40 hover:bg-panel"
        aria-label="Search the documentation"
      >
        <Icon
          name="search"
          className="size-5 shrink-0 text-muted transition-colors group-hover:text-accent-bright"
        />
        <span className="flex-1 text-sm text-muted sm:text-base">Search the documentation…</span>
        <kbd className="hidden shrink-0 rounded-md border border-line bg-background px-2 py-1 font-mono text-[11px] text-muted sm:block">
          ⌘K
        </kbd>
      </button>
    );
  }

  return (
    <button
      type="button"
      onClick={openSearch}
      className="inline-flex h-9 items-center gap-2 rounded-full border border-line bg-panel/70 px-3 text-sm text-muted transition-colors hover:border-white/20 hover:text-foreground"
      aria-label="Search documentation"
    >
      <Icon name="search" className="size-4" />
      <span className="hidden lg:inline">Search docs</span>
      <kbd className="hidden rounded border border-line bg-background px-1.5 py-0.5 font-mono text-[10px] lg:inline">
        ⌘K
      </kbd>
    </button>
  );
}

function DocsSearchDialog({ index, onClose }: { index: SearchEntry[]; onClose: () => void }) {
  const pathname = usePathname();
  const router = useRouter();
  const [query, setQuery] = useState("");
  const [activeIndex, setActiveIndex] = useState(0);
  const inputRef = useRef<HTMLInputElement>(null);
  const listRef = useRef<HTMLDivElement>(null);

  const results = useMemo<SearchEntry[]>(() => {
    const normalized = query.trim().toLowerCase();
    if (!normalized) return [];
    const terms = normalized.split(/\s+/);
    return index
      .map((entry) => {
        const haystack = `${entry.title} ${entry.snippet} ${entry.categoryTitle}`.toLowerCase();
        const matches = terms.reduce((count, term) => count + (haystack.includes(term) ? 1 : 0), 0);
        const titleBoost = entry.title.toLowerCase().includes(normalized) ? 3 : 0;
        return { entry, score: matches + titleBoost };
      })
      .filter((result) => result.score >= terms.length)
      .sort((a, b) => b.score - a.score)
      .slice(0, 24)
      .map((result) => result.entry);
  }, [query, index]);

  useEffect(() => {
    const previouslyFocused =
      document.activeElement instanceof HTMLElement ? document.activeElement : null;
    const timer = window.setTimeout(() => {
      inputRef.current?.focus();
    }, 30);
    document.body.style.overflow = "hidden";
    return () => {
      window.clearTimeout(timer);
      document.body.style.overflow = "";
      previouslyFocused?.focus();
    };
  }, []);

  useEffect(() => {
    const active = listRef.current?.querySelector<HTMLElement>("[data-active='true']");
    active?.scrollIntoView({ block: "nearest" });
  }, [activeIndex]);

  function navigate(entry: SearchEntry) {
    onClose();
    const sameCategory = pathname.replace(/\/$/, "").endsWith(`/docs/${entry.category}`);
    if (sameCategory) {
      document.getElementById(entry.slug)?.scrollIntoView({ behavior: "smooth", block: "start" });
      window.history.replaceState(null, "", `#${entry.slug}`);
      return;
    }
    router.push(`/docs/${entry.category}/#${entry.slug}`);
  }

  function onKeyDown(event: ReactKeyboardEvent<HTMLInputElement>) {
    if (event.key === "Escape") {
      event.preventDefault();
      onClose();
    } else if (event.key === "ArrowDown") {
      event.preventDefault();
      setActiveIndex((value) => Math.min(value + 1, results.length - 1));
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      setActiveIndex((value) => Math.max(value - 1, 0));
    } else if (event.key === "Enter") {
      event.preventDefault();
      if (results.length > 0) {
        navigate(results[Math.min(activeIndex, results.length - 1)]);
      }
    }
  }

  return (
    <div
      className="fixed inset-0 z-[100] flex items-start justify-center px-4"
      role="dialog"
      aria-modal="true"
      aria-label="Search documentation"
    >
      <button
        type="button"
        aria-label="Close search"
        className="absolute inset-0 cursor-default bg-black/65 backdrop-blur-sm"
        onClick={onClose}
      />
      <div className="relative mt-[9vh] flex max-h-[72vh] w-full max-w-2xl flex-col overflow-hidden rounded-2xl border border-line bg-panel shadow-2xl shadow-black/50">
        <div className="flex items-center gap-3 border-b border-line px-4">
          <Icon name="search" className="size-5 shrink-0 text-muted" />
          <input
            ref={inputRef}
            value={query}
            onChange={(event) => {
              setQuery(event.target.value);
              setActiveIndex(0);
            }}
            onKeyDown={onKeyDown}
            placeholder="Search guides, keys, SSH, backup, themes…"
            className="h-14 min-w-0 flex-1 bg-transparent text-base text-foreground outline-none placeholder:text-muted/70"
            aria-label="Search documentation"
            aria-controls="docs-search-results"
          />
          <button
            type="button"
            onClick={onClose}
            className="rounded-md border border-line px-2 py-1 font-mono text-[11px] text-muted transition-colors hover:text-foreground"
          >
            ESC
          </button>
        </div>

        <div ref={listRef} id="docs-search-results" className="min-h-0 flex-1 overflow-y-auto p-2">
          {query.trim() === "" ? (
            <p className="px-3 py-8 text-center text-sm text-muted">
              Type to search every guide, section and command in the documentation.
            </p>
          ) : results.length === 0 ? (
            <p className="px-3 py-8 text-center text-sm text-muted">
              No results for <span className="text-foreground">“{query.trim()}”</span>. Try “ssh”,
              “backup”, “theme” or “session”.
            </p>
          ) : (
            <ul className="space-y-0.5">
              {results.map((entry, index) => (
                <li key={`${entry.category}-${entry.slug}`}>
                  <button
                    type="button"
                    data-active={index === activeIndex}
                    onMouseEnter={() => {
                      setActiveIndex(index);
                    }}
                    onClick={() => {
                      navigate(entry);
                    }}
                    className={`flex w-full flex-col gap-1 rounded-xl px-3 py-2.5 text-left transition-colors ${
                      index === activeIndex ? "bg-white/[0.07]" : "bg-transparent"
                    }`}
                  >
                    <span className="flex items-center gap-2">
                      <span className="truncate text-sm font-medium text-foreground">
                        {entry.title}
                      </span>
                      <span className="ml-auto shrink-0 rounded-full border border-line bg-background/60 px-2 py-0.5 font-mono text-[10px] uppercase tracking-wide text-muted">
                        {entry.categoryTitle}
                      </span>
                    </span>
                    {entry.snippet ? (
                      <span className="line-clamp-2 text-xs leading-relaxed text-muted">
                        {entry.snippet}
                      </span>
                    ) : null}
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>

        <div className="flex items-center gap-4 border-t border-line px-4 py-2.5 font-mono text-[10px] uppercase tracking-wide text-muted">
          <span>↑↓ navigate</span>
          <span>↵ open</span>
          <span className="ml-auto">RedTerm docs</span>
        </div>
      </div>
    </div>
  );
}
