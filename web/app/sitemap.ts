import type { MetadataRoute } from "next";
import { DOC_CATEGORIES } from "@/lib/docs/categories";
import { siteUrl } from "@/lib/site";

export const dynamic = "force-static";

export default function sitemap(): MetadataRoute.Sitemap {
  const lastModified = new Date();
  const docsEntries: MetadataRoute.Sitemap = [
    {
      url: `${siteUrl}/docs`,
      lastModified,
      changeFrequency: "weekly",
      priority: 0.9,
    },
    ...DOC_CATEGORIES.map((category) => ({
      url: `${siteUrl}/docs/${category.slug}`,
      lastModified,
      changeFrequency: "weekly" as const,
      priority: 0.8,
    })),
  ];

  return [
    {
      url: siteUrl,
      lastModified,
      changeFrequency: "monthly",
      priority: 1,
    },
    ...docsEntries,
  ];
}
