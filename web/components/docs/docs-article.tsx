"use client";

import { useEffect, useRef } from "react";

export function DocsArticle({ html }: { html: string }) {
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const root = ref.current;
    if (!root) return;

    function onClick(event: MouseEvent) {
      const button = (event.target as HTMLElement | null)?.closest<HTMLButtonElement>(".code-copy");
      if (!button || !root?.contains(button)) return;
      const code = decodeURIComponent(button.dataset.code ?? "");
      navigator.clipboard
        .writeText(code)
        .then(() => {
          button.textContent = "Copied";
          window.setTimeout(() => {
            button.textContent = "Copy";
          }, 1800);
        })
        .catch(() => {
          button.textContent = "Select manually";
          window.setTimeout(() => {
            button.textContent = "Copy";
          }, 1800);
        });
    }

    root.addEventListener("click", onClick);
    return () => {
      root.removeEventListener("click", onClick);
    };
  }, [html]);

  useEffect(() => {
    const hash = window.location.hash.slice(1);
    if (!hash) return;
    const frame = window.requestAnimationFrame(() => {
      document.getElementById(decodeURIComponent(hash))?.scrollIntoView();
    });
    return () => {
      window.cancelAnimationFrame(frame);
    };
  }, [html]);

  return (
    <div ref={ref} className="docs-prose min-w-0" dangerouslySetInnerHTML={{ __html: html }} />
  );
}
