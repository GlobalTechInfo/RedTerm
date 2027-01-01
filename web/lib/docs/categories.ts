import type { IconName } from "@/components/icons";

export interface DocCategoryMeta {
  slug: string;
  tab: string;
  title: string;
  description: string;
  icon: IconName;
}

export const DOC_CATEGORIES: DocCategoryMeta[] = [
  {
    slug: "getting-started",
    tab: "Start",
    title: "Getting Started",
    description:
      "Download RedTerm, allow unknown apps, add the F-Droid repository, and install your first Linux distribution without root.",
    icon: "zap",
  },
  {
    slug: "terminal",
    tab: "Terminal",
    title: "Terminal & Sessions",
    description:
      "The terminal screen, both extra-keys rows, touch and keyboard gestures, sessions, quick toggles, tips and the Android shell.",
    icon: "terminal",
  },
  {
    slug: "remote-access",
    tab: "SSH & Files",
    title: "SSH, Mosh & SFTP",
    description:
      "The bundled OpenSSH client, named keys and trusted hosts, port forwarding, roaming mosh sessions and the SFTP file browser.",
    icon: "network",
  },
  {
    slug: "manage",
    tab: "Manage",
    title: "Settings, Backup & Data",
    description:
      "Every settings card, the theme creator, backup and restore that survives uninstall, storage, updates, recordings and config export.",
    icon: "archive",
  },
  {
    slug: "developers",
    tab: "Develop",
    title: "Build & Internals",
    description:
      "Build the APK and the cross-compiled proot, OpenSSH, mosh and redterm-api components, plus known limitations and licensing.",
    icon: "layers",
  },
];

export function getCategory(slug: string): DocCategoryMeta | undefined {
  return DOC_CATEGORIES.find((category) => category.slug === slug);
}
