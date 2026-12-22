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

export async function getLatestApkUrl(): Promise<string> {
  try {
    const response = await fetch(releaseApi, {
      headers: { Accept: "application/vnd.github+json" },
      signal: AbortSignal.timeout(5000),
    });

    if (!response.ok) {
      return releasesUrl;
    }

    const data: unknown = await response.json();
    if (!isRecord(data) || !Array.isArray(data.assets)) {
      return releasesUrl;
    }

    const assets: unknown[] = data.assets;
    const apk = assets.find(
      (asset): asset is ReleaseAsset => isReleaseAsset(asset) && asset.name.endsWith(".apk"),
    );

    return apk?.browser_download_url ?? releasesUrl;
  } catch {
    return releasesUrl;
  }
}
