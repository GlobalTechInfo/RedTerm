import { releasesUrl } from "./site";

const releaseApi = "https://api.github.com/repos/GlobalTechInfo/RedTerm/releases/latest";

interface ReleaseAsset {
  name: string;
  browser_download_url: string;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null;
}

function isReleaseAsset(value: unknown): value is ReleaseAsset {
  return (
    isRecord(value) &&
    typeof value.name === "string" &&
    typeof value.browser_download_url === "string"
  );
}

function isSafeDownloadUrl(value: string): boolean {
  try {
    const url = new URL(value);
    return (
      url.protocol === "https:" &&
      (url.hostname === "github.com" || url.hostname.endsWith(".githubusercontent.com"))
    );
  } catch {
    return false;
  }
}

export function pickApkUrl(data: unknown): string | null {
  if (!isRecord(data) || !Array.isArray(data.assets)) {
    return null;
  }

  const assets: unknown[] = data.assets;
  const apk = assets.find(
    (asset): asset is ReleaseAsset =>
      isReleaseAsset(asset) &&
      asset.name.endsWith(".apk") &&
      isSafeDownloadUrl(asset.browser_download_url),
  );

  return apk?.browser_download_url ?? null;
}

export async function getLatestApkUrl(): Promise<string> {
  try {
    const response = await fetch(releaseApi, {
      headers: { Accept: "application/vnd.github+json" },
      signal: AbortSignal.timeout(5000),
    });

    if (!response.ok) {
      return releasesUrl;
    }

    return pickApkUrl(await response.json()) ?? releasesUrl;
  } catch {
    return releasesUrl;
  }
}

export async function fetchLatestApkUrl(): Promise<string | null> {
  try {
    const response = await fetch(releaseApi, {
      headers: { Accept: "application/vnd.github+json" },
    });

    if (!response.ok) {
      return null;
    }

    return pickApkUrl(await response.json());
  } catch {
    return null;
  }
}
