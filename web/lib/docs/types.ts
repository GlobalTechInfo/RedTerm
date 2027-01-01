export interface TocItem {
  depth: number;
  text: string;
  slug: string;
}

export interface SearchEntry {
  category: string;
  categoryTitle: string;
  slug: string;
  title: string;
  snippet: string;
}
