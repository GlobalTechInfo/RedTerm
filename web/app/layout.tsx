import type { Metadata, Viewport } from "next";
import { asset, siteDescription, siteName, siteUrl } from "@/lib/site";
import "./globals.css";

export const metadata: Metadata = {
  metadataBase: new URL(siteUrl),
  title: {
    default: "RedTerm - Linux terminal for Android, no root required",
    template: `%s · ${siteName}`,
  },
  description: siteDescription,
  applicationName: siteName,
  keywords: [
    "RedTerm",
    "Android terminal",
    "Linux on Android",
    "proot",
    "terminal emulator",
    "Linux distro",
    "SSH",
    "SFTP",
    "mosh",
    "open source",
  ],
  authors: [{ name: "GlobalTechInfo", url: "https://github.com/GlobalTechInfo" }],
  creator: "GlobalTechInfo",
  category: "technology",
  alternates: { canonical: "/" },
  manifest: "/manifest.webmanifest",
  appleWebApp: { capable: true, title: "RedTerm", statusBarStyle: "black-translucent" },
  formatDetection: { telephone: false },
  robots: { index: true, follow: true },
  icons: { icon: asset("/icon.png"), apple: asset("/icon.png") },
  openGraph: {
    title: "RedTerm - Linux in your pocket",
    description: siteDescription,
    type: "website",
    siteName,
    url: "/",
    locale: "en_US",
    images: [
      {
        url: "/og.png",
        width: 1200,
        height: 630,
        alt: "RedTerm - Linux in your pocket. No root required.",
      },
    ],
  },
  twitter: {
    card: "summary_large_image",
    title: "RedTerm - Linux in your pocket",
    description: siteDescription,
    images: ["/og.png"],
  },
};

export const viewport: Viewport = {
  themeColor: "#131519",
  colorScheme: "dark",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="en" className="h-full">
      <body className="flex min-h-full flex-col bg-background text-foreground antialiased">
        {children}
      </body>
    </html>
  );
}
