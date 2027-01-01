New to RedTerm? This path takes you from the APK to a working Linux shell on your phone — no root and no PC required.

**In this guide**

- A quick tour of [what RedTerm includes](#features)
- [Installation](#1-installation) and the project's own F-Droid repository
- The [Home screen](#2-home-screen), its Tools and [adding a distro](#adding-a-distro)
- [Installing your first Linux distribution](#3-installing-a-linux-distribution)
- [Which distros and CPUs are supported](#distro-support)
- [How proot runs Linux without root](#how-it-works)

> **Requirements:** Android 7.0+ (API 24 or newer), an ARM64, ARM, x86_64 or x86 device, and a few hundred MB of free storage for a distribution. Root access is never needed.

## Features

- Multiple Linux distros installable from the app
- Proot-based execution — no root required, no system modification
- Full terminal with extra keys row
- Multi-session support with drawer switcher
- Nine color themes, applied to the terminal as well as the app around it
- Foreground service with notification controls
- 8 monospace fonts (JetBrains Mono, Fira Code, Source Code Pro, Ubuntu Mono, monospace, Droid Sans Mono, Noto Sans Mono, Cascadia Code)
- Font size adjustment
- Haptic feedback on key press
- **Auto-init**: first-time distro setup installs `bash` and `sudo` and writes a full `.bashrc` with aliases, colored prompt, and completion
- Built-in file manager with rename, copy, move, delete, recursive search, image/video preview and a text editor
- Multiple sessions per distro, and a separate session for every distro
- One-tap package updates, storage usage, SSH servers, ANSI recordings and base image updates from the home screen
- Bundled OpenSSH client: saved servers connect straight away, with no distro required
- **mosh** as a per-server option — survives WiFi/mobile switches that drop SSH, falling back to SSH automatically when the server or your network cannot carry UDP
- **SFTP file browser** for saved servers — upload, download, search, permissions and symlinks
- Keyring for SSH: named keys, ed25519/ECDSA/RSA-4096, passphrases, import, and per-server binding
- Distro backup and restore that survives uninstalling the app

## 1. Installation

1. Go to the [Releases page](https://github.com/GlobalTechInfo/RedTerm/releases/latest) and download the latest `RedTerm-vX.Y.Z.apk` asset (e.g. `RedTerm-v2.6.0.apk`)
2. On your Android device, go to **Settings → Security → Install unknown apps** and allow installation from your file manager or browser
3. Open the downloaded APK file and tap **Install**
4. Once installed, open **RedTerm** from your app drawer

> **Requirements:** Android 7.0+ (API 24+), ARM64, ARM, x86_64, or x86 device. No root access needed.

---

## F-Droid Repository

RedTerm is built from source by the F-Droid client and is served from this
project's own repository. To install it:

1. Open F-Droid, or any client that supports custom repositories.
2. Go to **Settings → Repositories** and add:

   ```
   https://globaltechinfo.github.io/RedTerm/fdroid/repo
   ```

3. Refresh and install **RedTerm** from the added repository.

The repository carries the same signed APK as the GitHub release, so you can
install from either and update in place without reinstalling.

## 2. Home Screen

When you open RedTerm for the first time you will see:

- **"Select a distribution to launch" prompt** at the top — tap any distro card to open the terminal
- **Distro cards** — one per installed Linux distribution, showing its name and size on disk
- **Tools** section — utility cards below your distros (see the table below)
- **Bottom bar** — **Settings** on the left, **Add Distro** in the centre, **New Session** on the right

### Tools

| Card | What it does |
|------|--------------|
| 📦 **Package Updates** | Pick a distro and run its own package manager update (`apt`, `dnf`, `pacman`, `zypper`, `apk` or `xbps`). The real output streams into the screen, and a notification tells you when it finishes — so you can leave the app and come back |
| 💾 **Storage Usage** | Free and total space on shared storage, plus, per distro, the largest directories with proportional bars |
| 🔑 **SSH** | Saved servers, SSH key generation, and one-tap connect. From a saved server, **Browse files** opens the full SFTP file manager on that host — see section 10 |
| ⏺ **Recordings** | ANSI recordings — a command's output captured with colours and cursor control intact, replayable in the app (see section 10) |
| 🔄 **Base Image Update** | Check whether a newer RedTerm image exists for a distro and swap it in, keeping `/root` and `/home` (see section 12) |
| 🗄️ **Manage Backups** | List backup archives and restore, share or delete them (see section 9) |

Also in **Settings → App log**: a persistent log of the whole app, which can be copied to the
clipboard, shared, or downloaded to `Downloads/`. **Capture system log** pulls in everything the
process wrote to logcat — including the AndroidX and proot libraries — which is the quickest way to
diagnose something that fails and closes immediately.

Every one of these screens has the same back button in the top-left as the rest of the app.

### Adding a distro

Tap **Add Distro** in the centre of the bottom bar to open the distro selection screen.

Before downloading, RedTerm checks that you actually have enough free space for the distro, and tells
you how much is needed if not — rather than failing part-way through extraction.

---

## 3. Installing a Linux Distribution

1. On the home screen, tap **"+"** to open the distro selection screen
2. You will see the **Welcome/Distro selection screen** with available distributions:
   - Alpine Linux (small, fast)
   - Debian (stable, widely compatible)
   - Ubuntu (user-friendly)
   - Kali Linux (penetration testing and security research)
   - Fedora (modern, latest packages)
   - Void Linux (minimal, runit init)
   - Arch Linux (rolling release, latest packages)
   - Manjaro (user-friendly Arch-based)
   - Rocky Linux (RHEL-compatible enterprise)
   - AlmaLinux (stable RHEL-compatible)
   - openSUSE Leap (zypper)
3. **Tap a distro** to select it
4. Tap **"Download & Install"**
5. The app will:
   - Download the rootfs tarball (~100–600 MB depending on distro)
   - Extract it to the app's private data directory
   - Verify the SHA-256 checksum, then extract
6. Wait for the progress bar to complete (may take 1–5 minutes depending on your internet speed)
7. Once installed, you will return to the home screen and the distro will appear as a card with its name and disk size (e.g. `Alpine (85.2 MB)`)
8. **Tap the distro card** to launch the terminal

**First-time auto-setup:** When you launch a freshly installed distro for the first time, it automatically:
   - Updates the package manager cache (`apk update` / `apt-get update` / etc.)
   - Installs `sudo`
   - Writes a `.bashrc` with colored prompt, history settings, and useful aliases
   - Sets up `TERM=xterm-256color` and `stty erase ^?` for proper backspace behavior
    - This takes 1–3 minutes and only happens once

**Installing a distribution the catalogue does not carry.** The **Local
Distro Install** tool (reached from the Welcome screen, the Distro dashboard,
or **Settings → More tools**) installs a custom distribution from:

- a rootfs tarball, as a local file or a URL; or
- a Docker/OCI image, as a registry URL and tag, a local directory, or a file.

The image is extracted the same way a catalogue image is. Unlike a catalogue
image, it is not checked against a published SHA-256 digest (a custom source
has none), so trust in the file or URL comes from its source.

---

## Distro support

Every image is built from the distribution's own upstream base by
[GlobalTechInfo/rootfs-images](https://github.com/GlobalTechInfo/rootfs-images), published as
tagged releases. Each download is verified against a per-architecture SHA-256 taken from a signed
index before extraction. Interrupted downloads resume automatically, and a failed SHA-256 discards
the partial file so the next attempt starts clean. If the index cannot be fetched the app falls
back to a pinned built-in table, so an offline device still installs what it always did.

Every image ships a working `bash`. First-time setup therefore only does what that distro
actually needs — most of them nothing at all — and never runs a full package upgrade on your
behalf. Package updates are yours to start, from **Package Updates** or from the terminal.

| Distro | Package manager | First-time setup |
|--------|-----------------|------------------|
| Adelie | apk | Nothing — the image already ships `bash` |
| Alma | dnf | Installs `bash` if absent; points the repositories at AlmaLinux's own servers |
| Alpine | apk | Installs `bash` if absent |
| Amazon | dnf | Nothing — the image already ships `bash` and its own al2027 repositories; RedTerm adds none |
| Arch | pacman | Clears the old `gcc-libs`/`libgcc`/`libstdc++` file conflict; leaves the image's own mirrorlist alone |
| ARMtix | pacman | Disables the pacman sandbox — Android has no Landlock, so pacman refuses to sync without it |
| Azure | dnf | Installs `bash` if absent; points the repositories at Microsoft's own Azure Linux servers |
| CentOS | dnf | Installs `bash` if absent; points the repositories at CentOS's own mirror |
| Chimera | apk | Nothing — the image already ships `bash` |
| Debian | apt | Installs `bash` if absent and seeds a machine id (systemd's postinst otherwise fails under proot) |
| Fedora | dnf | Installs `bash` if absent; replaces the hand-back stale-metalink with one verified mirror |
| Gentoo | emerge | Nothing — the stage3 image ships a resolved `@world`, and `emerge --sync` would tie the package set to your first launch date |
| Kali | apt | Same as Debian |
| Manjaro | pacman | Clears the same `gcc-libs` conflict as Arch; keeps its own mirrorlist |
| NixOS | nix | Nothing — tools ship in the immutable Nix store; there is nothing for first start to install |
| openSUSE | zypper | Installs `bash` if absent and makes zypp's cache writable. The repositories are **not** modified — the stock Leap configuration, colon aliases and all, works |
| Oracle | dnf | Installs `bash` if absent; uses Oracle's own repository layout, which differs from the RHEL one Rocky and Alma use |
| Pardus | apt | Same as Debian |
| Parrot | apt | Same as Debian |
| Photon | tdnf | Installs `bash` if absent; uses the image's own SUSE repositories as-is |
| Red Hat | dnf | Installs `bash` if absent; points the repositories at Red Hat UBI's own servers |
| Rocky | dnf | Installs `bash` if absent; points the repositories at Rocky Linux's own servers |
| Slackware | slackpkg | Slackware is driven from its own terminal, not by this app |
| Trisquel | apt | Same as Debian |
| Ubuntu | apt | Same as Debian (Ubuntu 26.04 "resolute" image) |
| Void | xbps | Creates the `xbps` cache and database directories; without them the fetch fails and a truncated file is read as a valid archive |
| Wolfi | apk | Installs `bash` if absent |

If `bash` cannot be installed the `.startup` script falls back to the distro's own `/bin/sh`, so
the terminal is always usable. Distros do **not** ship with extra packages preinstalled —
everything else is installed on demand.

A FreeBSD image is also built and published, and is deliberately **not** offered here. proot is a
ptrace-based Linux syscall translator, so a FreeBSD userland makes different syscalls and a
session exits immediately with nothing to show for it. The image is sound; it is the question of
whether it can run that is being declined.

If a package manager ever reports a name-resolution error (`temporary error` from apk, `Unable to
locate package` from apt), close and reopen the distro: RedTerm rewrites the distro's resolver
configuration from your device's current network on every launch. Android hands out DNS servers over
DHCP, so they change when you join a different network or switch between Wi-Fi and mobile data.

### Architecture support

A ✗ means no image is published for that architecture, so the distro is hidden on a device using
it. Availability is decided by what each distribution actually ships and by what can be built
without mounting an installer ISO.

Grouped by how many architectures are available, most first. Within a group, alphabetical.

#### All four architectures — aarch64, x86_64, arm, i686

| Distro | aarch64 | x86_64 | arm | i686 |
|---|---|---|---|---|
| Alpine | ✓ | ✓ | ✓ | ✓ |
| Debian | ✓ | ✓ | ✓ | ✓ |
| Gentoo | ✓ | ✓ | ✓ | ✓ |
| Kali | ✓ | ✓ | ✓ | ✓ |
| Trisquel | ✓ | ✓ | ✓ | ✓ |
| Void | ✓ | ✓ | ✓ | ✓ |

#### Three architectures

| Distro | aarch64 | x86_64 | arm | i686 |
|---|---|---|---|---|
| Adelie | ✓ | ✓ | ✓ | ✗ |
| Arch | ✓ | ✓ | ✓ | ✗ |
| Parrot | ✓ | ✓ | ✓ | ✗ |
| Slackware | ✓ | ✓ | ✗ | ✓ |
| Ubuntu | ✓ | ✓ | ✓ | ✗ |

Arch dropped 32-bit upstream and the registry image publishes no i386 manifest, so i686 is
dropped rather than faked. Slackware is the mirror image of that: 32-bit, but no 32-bit ARM.

#### Two architectures

| Distro | aarch64 | x86_64 | arm | i686 |
|---|---|---|---|---|
| Alma | ✓ | ✓ | ✗ | ✗ |
| Amazon | ✓ | ✓ | ✗ | ✗ |
| Azure | ✓ | ✓ | ✗ | ✗ |
| CentOS | ✓ | ✓ | ✗ | ✗ |
| Chimera | ✓ | ✓ | ✗ | ✗ |
| Fedora | ✓ | ✓ | ✗ | ✗ |
| Manjaro | ✓ | ✓ | ✗ | ✗ |
| NixOS | ✓ | ✓ | ✗ | ✗ |
| openSUSE | ✓ | ✓ | ✗ | ✗ |
| Oracle | ✓ | ✓ | ✗ | ✗ |
| Pardus | ✓ | ✓ | ✗ | ✗ |
| Photon | ✓ | ✓ | ✗ | ✗ |
| Red Hat | ✓ | ✓ | ✗ | ✗ |
| Rocky | ✓ | ✓ | ✗ | ✗ |
| Wolfi | ✓ | ✓ | ✗ | ✗ |

#### One architecture

| Distro | aarch64 | x86_64 | arm | i686 |
|---|---|---|---|---|
| ARMtix | ✓ | ✗ | ✗ | ✗ |

ARMtix is an Artix fork for aarch64 and is the only member of that family that publishes rootfs
tarballs rather than installer ISOs, so it is the only one of the three that can be built without
mounting an ISO. Mainline Artix is x86-64-only and ISO-only; that is a real gap, not an oversight.

RedTerm's own proot binaries are shipped for all four ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`).

## How it works

1. The app extracts a rootfs tarball to its private data directory
2. `launch.sh` sets up environment variables (`PROOT_LOADER`, `PROOT_TMP_DIR`, `ENV`, `PATH`)
3. proot starts with Android's `/system/bin/sh` in the chroot
4. The Android shell sources `/root/.startup` (via `ENV`) — runs first-time setup if needed
5. `.startup` drops the user into bash with the full `.bashrc`
