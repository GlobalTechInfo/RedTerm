import { mkdir, readFile, writeFile } from "node:fs/promises";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const root = join(dirname(fileURLToPath(import.meta.url)), "..", "..");
const readmePath = join(root, "README.md");
const outDir = join(root, "web", "content", "docs");

function slugify(input) {
  return input
    .replace(/\[([^\]]+)\]\([^)]*\)/g, "$1")
    .replace(/[`*_~]/g, "")
    .toLowerCase()
    .replace(/[^\w\s-]/g, "")
    .trim()
    .replace(/\s+/g, "-");
}

function parseSections(markdown) {
  const lines = markdown.split("\n");
  const headings = [];
  let fence = false;
  for (let i = 0; i < lines.length; i += 1) {
    const line = lines[i];
    if (/^\s*(```|~~~)/.test(line)) {
      fence = !fence;
      continue;
    }
    if (fence) continue;
    const match = /^(#{1,6})\s+(.*?)\s*#*\s*$/.exec(line);
    if (match) {
      headings.push({ index: i, level: match[1].length, title: match[2].trim() });
    }
  }
  const userGuide = headings.find((h) => h.title === "User Guide");
  const knownLimitations = headings.find((h) => h.title === "Known limitations");

  return headings.map((heading, i) => {
    const end = i + 1 < headings.length ? headings[i + 1].index : lines.length;
    const inGuide =
      userGuide &&
      knownLimitations &&
      heading.index > userGuide.index &&
      heading.index < knownLimitations.index;
    const level = inGuide ? heading.level - 1 : heading.level;
    const slice = lines.slice(heading.index, end);
    slice[0] = `${"#".repeat(level)} ${heading.title}`;
    return {
      ...heading,
      level,
      slug: slugify(heading.title),
      content: slice.join("\n").trimEnd(),
    };
  });
}

function normalizeMinimumLevel(markdown) {
  const lines = markdown.split("\n");
  let fence = false;
  let min = 6;
  for (const line of lines) {
    if (/^\s*(```|~~~)/.test(line)) {
      fence = !fence;
      continue;
    }
    if (fence) continue;
    const match = /^(#{1,6})\s+/.exec(line);
    if (match) min = Math.min(min, match[1].length);
  }
  const shift = min > 2 ? 2 - min : 0;
  if (shift === 0) return markdown;
  fence = false;
  return lines
    .map((line) => {
      if (/^\s*(```|~~~)/.test(line)) {
        fence = !fence;
        return line;
      }
      if (fence) return line;
      return line.replace(/^(#{1,6})(\s+)/, (_m, hashes, space) => {
        const next = Math.min(6, Math.max(1, hashes.length + shift));
        return `${"#".repeat(next)}${space}`;
      });
    })
    .join("\n");
}

function selectSection(sections, matcher) {
  const exact = sections.filter((section) => section.title === matcher);
  if (exact.length === 1) return exact[0];
  const fuzzy = sections.filter((section) => section.title.includes(matcher));
  if (fuzzy.length === 1) return fuzzy[0];
  if (fuzzy.length > 1) {
    throw new Error(`Matcher "${matcher}" is ambiguous: ${fuzzy.map((s) => s.title).join(" | ")}`);
  }
  throw new Error(
    `Matcher "${matcher}" not found. Available:\n${sections.map((s) => `  ${s.title}`).join("\n")}`,
  );
}

const intros = {
  "getting-started": `New to RedTerm? This path takes you from the APK to a working Linux shell on your phone — no root and no PC required.

**In this guide**

- A quick tour of [what RedTerm includes](#features)
- [Installation](#1-installation) and the project's own F-Droid repository
- The [Home screen](#2-home-screen), its Tools and [adding a distro](#adding-a-distro)
- [Installing your first Linux distribution](#3-installing-a-linux-distribution)
- [Which distros and CPUs are supported](#distro-support)
- [How proot runs Linux without root](#how-it-works)

> **Requirements:** Android 7.0+ (API 24 or newer), an ARM64, ARM, x86_64 or x86 device, and a few hundred MB of free storage for a distribution. Root access is never needed.`,

  terminal: `Everything on the terminal screen itself: the extra keys, gestures, sessions, quick toggles and the phone's own Android shell.

**In this guide**

- The [terminal layout](#4-terminal-screen) and both [extra-keys rows](#42-extra-keys)
- [Sessions](#5-sessions): switch, rename, close and create them
- The [Quick Toggles panel](#6-quick-toggles-panel)
- [Tips & tricks](#15-tips-tricks) for daily use
- The built-in [Android shell](#16-the-android-shell)`,

  "remote-access": `RedTerm bundles a real OpenSSH client, mosh and an SFTP file browser. None of them need a Linux distribution installed — a saved server connects whether or not you have a distro.

**In this guide**

- [SSH connections](#ssh), [keys, options and trusted hosts](#ssh-options-keys-and-trusted-hosts)
- [Port forwarding](#port-forwarding): local, proxy and standalone tunnels
- [mosh](#mosh): a roaming UDP shell that survives network switches
- The [SFTP file browser](#sftp) and [scheduled transfers](#sftp-transfers-and-scheduled-jobs)

For backup and storage tools, see [Settings, Backup & Data](/docs/manage/).`,

  manage: `Everything that keeps an install comfortable and safe: appearance, fonts, themes, backups, storage, updates and recordings.

**In this guide**

- [Settings cards](#7-settings) and the [More tools hub](#76-more-tools)
- The [custom theme creator](#8-custom-theme-creator) and the built-in [themes reference](#14-themes-reference)
- [Backup & restore](#9-backup-restore) that survives uninstalling the app
- [Package updates](#package-updates), [storage](#storage-usage), [base image updates](#11-base-image-update) and [config export](#12-config-export)
- [Terminal recordings](#recordings) and the [foreground notification](#13-notification-foreground-service)

For SSH, mosh and SFTP, see [SSH, Mosh & SFTP](/docs/remote-access/).`,

  developers: `For people building RedTerm or hacking on its native components. The app is Kotlin plus cross-compiled proot, OpenSSH, mosh and a Termux:API bridge.

**In this guide**

- [Building the APK](#building) and every [native component](#building-proot-from-source) from source
- The [redterm-api](#17-redterm-api-a-termuxapi-bridge-of-redterms-own) command surface
- [Known limitations](#known-limitations) and the [GPL-3.0 license](#license)

Project documents: [Contributing](https://github.com/GlobalTechInfo/RedTerm/blob/main/CONTRIBUTING.md) · [Security](https://github.com/GlobalTechInfo/RedTerm/blob/main/SECURITY.md) · [Third-party notices](https://github.com/GlobalTechInfo/RedTerm/blob/main/NOTICE.md) · [Authors](https://github.com/GlobalTechInfo/RedTerm/blob/main/AUTHORS.md) · [proot-distro reference](https://github.com/GlobalTechInfo/RedTerm/blob/main/docs/proot-distro-reference.md)`,
};

const categories = [
  {
    file: "getting-started",
    matchers: [
      "Features",
      "1. Installation",
      "F-Droid Repository",
      "2. Home Screen",
      "Tools",
      "Adding a distro",
      "3. Installing a Linux Distribution",
      "Distro support",
      "Architecture support",
      "All four architectures",
      "Three architectures",
      "Two architectures",
      "One architecture",
      "How it works",
    ],
  },
  {
    file: "terminal",
    matchers: [
      "4. Terminal Screen",
      "4.1 Layout",
      "4.2 Extra Keys",
      "4.3 Three-Dot Menu",
      "4.4 Touch",
      "5. Sessions",
      "5.1 Session Drawer",
      "5.2 Switching",
      "5.3 Closing Sessions",
      "5.4 Renaming Sessions",
      "5.5 Creating New Sessions",
      "6. Quick Toggles",
      "15. Tips",
      "16. The Android Shell",
    ],
  },
  {
    file: "remote-access",
    matchers: [
      "SSH",
      "SSH options, keys and trusted hosts",
      "Port forwarding",
      "mosh",
      "SFTP",
      "SFTP transfers and scheduled jobs",
    ],
  },
  {
    file: "manage",
    matchers: [
      "7. Settings",
      "7.1 Installed Distributions Card",
      "7.2 Appearance Card",
      "7.3 Font Card",
      "7.4 Terminal Card",
      "7.5 Power Card",
      "7.6 More tools",
      "8. Custom Theme Creator",
      "14. Themes Reference",
      "9. Backup & Restore",
      "Where backups live",
      "Creating a backup",
      "Restoring, sharing and deleting",
      "What is not backed up",
      "10. Package Updates, Storage, SSH & Recordings",
      "Package Updates",
      "Storage Usage",
      "openSUSE takes longer",
      "Recordings",
      "11. Base Image Update",
      "12. Config Export",
      "13. Notification",
    ],
  },
  {
    file: "developers",
    matchers: [
      "Building",
      "Building proot from source",
      "Building the OpenSSH client from source",
      "Building the other bundled native components",
      "17. redterm-api",
      "Known limitations",
      "License",
    ],
  },
];

const readme = await readFile(readmePath, "utf8");
const sections = parseSections(readme);

await mkdir(outDir, { recursive: true });

for (const category of categories) {
  const blocks = category.matchers.map((matcher) => selectSection(sections, matcher).content);
  const markdown = normalizeMinimumLevel(
    `${intros[category.file].trim()}\n\n${blocks.join("\n\n")}\n`,
  );
  const destination = join(outDir, `${category.file}.md`);
  await writeFile(destination, markdown, "utf8");
  console.log(`wrote ${destination} (${blocks.length} sections, ${markdown.length} chars)`);
}
