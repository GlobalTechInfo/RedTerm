import type { ReactNode } from "react";
import { DocsSearchProvider } from "@/components/docs/docs-search";
import { DocsSubNav } from "@/components/docs/docs-subnav";
import { getSearchIndex } from "@/lib/docs/content";

export default async function DocsLayout({ children }: { children: ReactNode }) {
  const index = await getSearchIndex();

  return (
    <DocsSearchProvider index={index}>
      <DocsSubNav />
      {children}
    </DocsSearchProvider>
  );
}
