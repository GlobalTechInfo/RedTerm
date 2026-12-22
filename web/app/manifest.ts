import type { MetadataRoute } from "next";
import { asset, basePath, siteDescription, siteName } from "@/lib/site";

export const dynamic = "force-static";

export default function manifest(): MetadataRoute.Manifest {
  return {
    name: `${siteName} - Linux terminal for Android`,
    short_name: siteName,
    description: siteDescription,
    start_url: asset("/"),
    scope: basePath || "/",
    display: "standalone",
    background_color: "#131519",
    theme_color: "#131519",
    icons: [{ src: "icon.png", sizes: "512x512", type: "image/png" }],
  };
}
