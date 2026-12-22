"use client";

import { useEffect, useState, type ReactNode } from "react";
import { fetchLatestApkUrl } from "@/lib/releases";

export function ApkDownloadLink({
  fallbackUrl,
  className,
  children,
  ariaLabel,
}: {
  fallbackUrl: string;
  className?: string;
  children: ReactNode;
  ariaLabel?: string;
}) {
  const [href, setHref] = useState(fallbackUrl);

  useEffect(() => {
    let cancelled = false;

    async function refresh() {
      const latest = await fetchLatestApkUrl();
      if (!cancelled && latest) {
        setHref(latest);
      }
    }

    void refresh();

    return () => {
      cancelled = true;
    };
  }, []);

  return (
    <a href={href} className={className} aria-label={ariaLabel}>
      {children}
    </a>
  );
}
