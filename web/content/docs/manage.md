Everything that keeps an install comfortable and safe: appearance, fonts, themes, backups, storage, updates and recordings.

**In this guide**

- [Settings cards](#7-settings) and the [More tools hub](#76-more-tools)
- The [custom theme creator](#8-custom-theme-creator) and the built-in [themes reference](#14-themes-reference)
- [Backup & restore](#9-backup-restore) that survives uninstalling the app
- [Package updates](#package-updates), [storage](#storage-usage), [base image updates](#11-base-image-update) and [config export](#12-config-export)
- [Terminal recordings](#recordings) and the [foreground notification](#13-notification-foreground-service)

For SSH, mosh and SFTP, see [SSH, Mosh & SFTP](/docs/remote-access/).

## 7. Settings

All settings are organized into Material Design cards.

The app's utility screens live under a single **More tools** hub, detailed in
[7.6 More tools](#76-more-tools) below.

### 7.1 Installed Distributions Card

| Feature | How it works |
|---------|-------------|
| **Distro list** | Shows each installed distro with name and disk usage (e.g. `Alpine (85.2 MB)` below the name) |
| **Launch a distro** | Tap the distro card → opens the terminal for that distro |
| **Uninstall a distro** | **Long-press** the distro card → a confirmation dialog appears → tap **Delete** to remove the rootfs and all user data for that distro |
| **Add a distro** | Tap **Add Distro** in the centre of the home screen's bottom bar (section 2) |
| **Diagnose a distro** | Tap **Diagnose** on a distro card → reports on 12 health checks (rootfs layout, root uid, DNS, `bash`, `busybox`, `/bin/sh`, `/usr` permissions, `/tmp`, device nodes, `sudo`, `/root`, size) and can be copied to the clipboard |
| **Update the base image** | Tap **Base Image Update** on a distro card → checks for a newer published image (see section 11) |

### 7.2 Appearance Card

| Setting | Options | Details |
|---------|---------|---------|
| **Theme** | Radio buttons | Catppuccin Dark, AMOLED Black, Green Terminal, Light, Dracula, Nord, Tokyo Night, Gruvbox Dark, Red Terminal, **Custom** |
| **Customize Colors** | Button (visible only when "Custom" theme is selected) | Opens the custom theme editor (see section 8) |

All themes apply immediately (the activity recreates).

### 7.3 Font Card

| Setting | Details |
|---------|---------|
| **Font picker** | Dropdown spinner with 8 options: JetBrains Mono, Fira Code, Source Code Pro, Ubuntu Mono, monospace, Droid Sans Mono, Noto Sans Mono, Cascadia Code |
| **Font Size** | SeekBar from 8 to 40 — set the terminal text size |

Changes apply immediately.

### 7.4 Terminal Card

| Setting | Details |
|---------|---------|
| **Scrollback lines** | SeekBar with 10 levels: 500, 1K, 2K, 3K, 5K, 7.5K, 10K, 15K, 20K, 30K lines. Applied to new sessions |
| **Auto-hide extra keys** | Switch — when ON, the extra key rows hide when the keyboard is closed and reappear automatically when the keyboard opens |
| **Background opacity** | SeekBar 0–10 (0 = fully transparent, 10 = fully opaque). Controls terminal background and extra keys background transparency |
| **Export Config** | Button — saves all settings to a JSON file (see section 12) |

### 7.5 Power Card

| Setting | Details |
|---------|---------|
| **Wake lock** | Switch — when ON, keeps the CPU running when the screen is off (for downloads, compilations, server processes, etc.) |
| **Backup Distro** | Button — pick one or more installed distros and create compressed `.tar.gz` archives in `/sdcard/RedTerm` (see section 9) |
| **Restore Distro** | Button — opens the backup manager, where archives can be restored, shared or deleted (see section 9) |

### 7.6 More tools

The app's utility screens are gathered under one **More tools** hub rather than
as a separate row each. Its tools:

| Tool | What it does |
|------|--------------|
| **Workspaces** | Bundle shells, servers, a theme and snippets into one entry, and start a new session from it; a workspace can be pinned to the home screen and opened in a split view |
| **Startup hook** | Edit `/root/.startup.local`, which runs at the start of every session, after first-time setup and before the shell. The `redterm-startup-local` guest command prints a safe starter body |
| **Snippets** | Save a command with its arguments and run it later |
| **Distro dashboard** | Per-distro version, disk size, available updates and disk usage, in one place |
| **Scheduled jobs** | Run a guest command on a schedule; a failed job retries with backoff and keeps a short run history |
| **Device Shell** | The Android Shell (section 16) |
| **Local Distro Install** | Install a custom distribution (section 3) |

---

## 8. Custom Theme Creator

Want your own color scheme? Here's how:

1. Open **Settings → Appearance**
2. Under Theme, select **"Custom"** (the last radio button)
3. A **"Customize Colors"** button appears — tap it
4. The color picker dialog opens with **three sections**, each with RGB sliders (0–255):

| Section | What it affects |
|---------|----------------|
| **Background** | Terminal background, drawer background, status bar |
| **Text** | Terminal text color, extra keys labels, all text |
| **Primary** | Accent color — buttons, links, active indicators |

5. For each section, drag the **R**, **G**, and **B** sliders to mix your color
6. The **preview blocks** update in real-time so you can see the result
7. Tap **Apply** to save and reload all screens with your custom theme
8. The custom colors are stored in preferences and persist across app restarts

**Tips for picking colors:**
- For a dark theme, keep Background values low (R=10–40, G=10–40, B=10–40)
- For high contrast, make Text bright (200–255) and Background dark (0–50)
- For a retro terminal look, use green text (#00FF00) on black background

---

## 14. Themes Reference

| Theme | Background | Text | Accent | Mood |
|-------|-----------|------|--------|------|
| Catppuccin Dark | #1E1E2E | #CDD6F4 | #89B4FA | Purple-blue dark |
| AMOLED Black | #000000 | #CDD6F4 | #89B4FA | Pure black, battery-friendly |
| Green Terminal | #000000 | #33FF33 | #33FF33 | Retro green-on-black |
| Light | #F5F5F5 | #1E1E2E | #4A90D9 | Light mode |
| Dracula | #282A36 | #F8F8F2 | #BD93F9 | Pink-purple dark |
| Nord | #2E3440 | #D8DEE9 | #88C0D0 | Arctic blue dark |
| Tokyo Night | #1A1B26 | #A9B1D6 | #7AA2F7 | Deep indigo dark |
| Gruvbox Dark | #282828 | #EBDBB2 | #83A598 | Warm retro amber |
| Red Terminal | #0A0000 | #FF3333 | #FF4444 | Classic red-on-black |

---

## 9. Backup & Restore

### Where backups live

Archives are written to **`/sdcard/RedTerm/`** as `{distroname}_backup.tar.gz`.

That location is deliberate: Android deletes an app's own storage when you uninstall it, so a backup
kept in app storage would be destroyed at exactly the moment you reinstall in order to restore it.
Backups in `/sdcard/RedTerm` survive uninstalling and reinstalling the app, and are only removed when
you delete them yourself.

> **All files access:** reading and writing that folder needs Android's "All files access" grant, and
> that grant is reset every time the app is installed. Without it your existing backups are still on
> the device but cannot be listed. RedTerm detects this and offers to grant it.

### Creating a backup

1. Open **Settings → Power → Backup Distro**
2. Tick one or more distros and tap **Backup**
3. If any selected distro already has an archive you are asked what to do: **Overwrite** replaces it,
   **Keep old** leaves it untouched and skips that distro, **Cancel** backs up nothing
4. Progress is shown per distro, and a result dialog reports each one individually — for example
   `OK: debian — 412 MB` or `FAILED: kali — Ran out of storage space (94 MB left)`

An archive is written to a `.part` file first and only swapped into place once it is complete, so an
interrupted backup or a full disk can never destroy the archive you already had. The finished
archive is read back and its contents counted before it is accepted, so a truncated one is
refused rather than kept.

If anything could not be included — a socket in `/run`, an unreadable file — the backup still
completes and says so underneath that distro's line, rather than failing outright. You are told
what is missing instead of finding out later, and hours of installing a distribution are never
thrown away over a handful of entries.

### Restoring, sharing and deleting

Open **Manage Backups** on the home screen (or **Settings → Power → Restore Distro**). Each archive is
listed with its size and date; tap one to:

| Action | What it does |
|--------|--------------|
| **Restore Distro** | Replaces that distro's rootfs. If it is already installed you are asked to confirm, and the existing install is left untouched if the restore fails. The archive is checked before extraction, and free space is confirmed first, because a restore needs room for the expanded distribution *while the old one is still there* |
| **Share** | Sends the archive to another app |
| **Delete** | Removes the archive permanently |

If a backup was interrupted, the leftover `.part` file is listed as reclaimable space — it cannot be
restored, so you can safely delete it.

### What is not backed up

Backups contain the distro's rootfs. Your app settings, custom fonts, bash templates and SSH server
list live in RedTerm's own storage and are not included; use **Export Config** (section 12) for those.

---

## 10. Package Updates, Storage, SSH & Recordings

These four tools are on the home screen under **Tools** (see section 2).

### Package Updates

1. Tap **Package Updates** on the home screen
2. Choose a distro — the detected package manager is shown under the picker
3. Tap **Check and update**

The distro's own non-interactive update command runs (`apt-get update && apt-get upgrade -y`,
`dnf -y upgrade`, `pacman -Syu --noconfirm`, `zypper --non-interactive dup`, `apk update && apk upgrade`,
`xbps-install -Syu`). Output streams into the screen as it happens, and a notification is posted when it
finishes. Never prompts for input, so it cannot get stuck waiting for a keypress.

### Storage Usage

Shows free and total space on shared storage, and — per distro — the largest directories inside the
rootfs with bars proportional to their size. Useful for finding what filled up a distro.

### openSUSE takes longer to finish its first startup

The first time a terminal opens, RedTerm writes a startup script into the rootfs and
runs it. For most distributions that finishes in seconds. **openSUSE is the exception
and this is expected — let it run.**

- **openSUSE** runs `zypper refresh`, which imports repository signing keys and
  downloads the metadata for each repository. The first run also shows a long list of
  "Received 1 new package signing key" messages per repository; that is key import
  happening once, not an error.

**Enabling a disabled repository:** after you turn one back on, refresh its metadata
first — `zypper refresh` in the session, or Package Updates — so the repository's data
is downloaded; a session that never saw it has nothing to index. Then close the session
and open a new one: RedTerm rebuilds zypp's package index at the start of each session,
which is the step that turns that metadata into a usable index. The restart only builds
indexes for repositories whose metadata is already cached, so without the refresh a
brand-newly enabled one still has none.

Progress is printed as it happens — package names, download sizes and transfer rates —
so a working startup is visibly busy rather than silent. If a line beginning
`>>> Warning:` or `>>> System update failed` appears, that is the only thing to pay
attention to; setup will not be marked complete and it retries on the next launch.

A first start that returns to a prompt in about a second means the startup script did
not run, which is a bug rather than a fast system.

### Recordings

1. Open a terminal, tap the quick panel, and turn on **Record**
2. Leave the terminal — the **next** session you start is recorded
3. Exit that session's shell to finish it

Recordings capture the session's real output including colours and cursor control, by running
it under `script` so a pty is allocated. Open **Recordings** on the home screen to play one
(replayed in a terminal view), share it, delete it, or send it to **Diagnostics**. Requires the
`script` utility (`util-linux`); RedTerm tells you if it is missing. Recordings
are listed newest-first and searchable on the Recordings screen. A recording
can be exported to a GIF, and playback runs at 0.5×, 1×, 2× or 4×.

---

## 11. Base Image Update

The rootfs a distro starts from is a published image that keeps being updated upstream. **Base Image
Update** checks whether a newer image exists for a distro you have installed.

1. Tap **Base Image Update** on the home screen
2. Each installed distro shows the image it was built from
3. Tap **Check for update** on a distro
4. If a newer image exists you are shown what it is and asked to confirm

Applying the update replaces the distro's **system files** with the new image. Your **`/root` and
`/home` are kept**, including everything you have installed in them. Installed packages revert to
whatever the new image ships, because the package database is part of the system files.

The old rootfs is only discarded once the new files and your data are both in place; if any step fails,
the previous install is put back.

---

## 12. Config Export

1. Go to **Settings → Terminal**
2. Tap **Export Config**
3. A `RedTerm_config.json` file is saved to the app's external files directory
4. A toast confirms the export

**Exported settings:**
- `theme` — current theme name (e.g. "red", "custom", "dracula")
- `custom_bg`, `custom_text`, `custom_primary` — RGB integer values for custom theme
- `font` — font family name
- `font_size` — current font size (8–40)
- `scrollback` — scrollback level index (0–9)
- `terminal_opacity` — opacity level (0–10)
- `autohide_keys` — boolean
- `wakelock` — boolean

You can open the JSON file in any text editor, view or edit the values, and keep it as a backup of your setup.

---

## 13. Notification & Foreground Service

When the terminal is running, RedTerm shows a **persistent notification** in the status bar with:

- **Icon:** A terminal prompt symbol (❯_) matching the app launcher icon
- **Title:** "RedTerm"
- **Text:** "Running"

The notification ensures the app stays alive in the background. Swiping away the notification will **not** stop the terminal (the service continues).

The notification icon appears in the top status bar near the network and battery indicators.

---
