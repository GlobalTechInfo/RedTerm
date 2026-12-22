import { DistroMarquee } from "@/components/distro-marquee";
import { Distros } from "@/components/distros";
import { Features } from "@/components/features";
import { Hero } from "@/components/hero";
import { Install } from "@/components/install";
import { Screenshots } from "@/components/screenshots";
import { SiteFooter } from "@/components/site-footer";
import { SiteHeader } from "@/components/site-header";
import { getLatestApkUrl } from "@/lib/releases";
import { fdroidRepoUrl, githubUrl, siteDescription, siteName, siteUrl } from "@/lib/site";

export default async function Home() {
  const apkUrl = await getLatestApkUrl();

  const jsonLd = {
    "@context": "https://schema.org",
    "@type": "MobileApplication",
    name: siteName,
    applicationCategory: "UtilitiesApplication",
    operatingSystem: "Android 7.0+",
    description: siteDescription,
    url: siteUrl,
    downloadUrl: apkUrl,
    installUrl: fdroidRepoUrl,
    softwareLicense: "https://www.gnu.org/licenses/gpl-3.0.html",
    offers: { "@type": "Offer", price: "0", priceCurrency: "USD" },
    sameAs: [githubUrl],
    author: {
      "@type": "Organization",
      name: "GlobalTechInfo",
      url: "https://github.com/GlobalTechInfo",
    },
    screenshot: [`${siteUrl}/screenshots/terminal.jpg`, `${siteUrl}/screenshots/home.jpg`],
  };

  return (
    <>
      <a
        href="#main"
        className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-[60] focus:rounded-full focus:bg-accent focus:px-4 focus:py-2 focus:text-sm focus:font-medium focus:text-white"
      >
        Skip to content
      </a>
      <SiteHeader apkUrl={apkUrl} />
      <main id="main" className="flex-1">
        <Hero apkUrl={apkUrl} />
        <DistroMarquee />
        <Features />
        <Distros />
        <Screenshots />
        <Install apkUrl={apkUrl} />
      </main>
      <SiteFooter />
      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{
          __html: JSON.stringify(jsonLd).replace(/</g, "\\u003c"),
        }}
      />
    </>
  );
}
