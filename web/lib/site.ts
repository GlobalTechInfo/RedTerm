export const basePath = process.env.NEXT_PUBLIC_BASE_PATH ?? "";

export function asset(path: string): string {
  return `${basePath}${path}`;
}

function resolveSiteUrl(): string {
  const fallback = `https://globaltechinfo.github.io${basePath}`;
  const raw = process.env.NEXT_PUBLIC_SITE_URL?.trim();
  if (!raw) return fallback.replace(/\/$/, "");
  const withProtocol = /^https?:\/\//i.test(raw) ? raw : `https://${raw}`;
  try {
    return new URL(withProtocol).toString().replace(/\/$/, "");
  } catch {
    return fallback.replace(/\/$/, "");
  }
}

export const siteUrl = resolveSiteUrl();

export const siteName = "RedTerm";

export const siteDescription =
  "RedTerm is a terminal emulator for Android that runs full Linux distributions - Alpine, Debian, Ubuntu, Kali, Fedora, Arch and more - through proot. No root required.";

export const githubUrl = "https://github.com/GlobalTechInfo/RedTerm";

export const releasesUrl = `${githubUrl}/releases/latest`;

export const fdroidRepoUrl = "https://globaltechinfo.github.io/RedTerm/fdroid/repo";
