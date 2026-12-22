export const siteUrl = (
  process.env.NEXT_PUBLIC_SITE_URL ?? "https://globaltechinfo.github.io"
).replace(/\/$/, "");

export const siteName = "RedTerm";

export const siteDescription =
  "RedTerm is a terminal emulator for Android that runs full Linux distributions - Alpine, Debian, Ubuntu, Kali, Fedora, Arch and more - through proot. No root required.";

export const githubUrl = "https://github.com/GlobalTechInfo/RedTerm";

export const releasesUrl = `${githubUrl}/releases/latest`;

export const fdroidRepoUrl = "https://globaltechinfo.github.io/RedTerm/fdroid/repo";
