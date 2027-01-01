Everything on the terminal screen itself: the extra keys, gestures, sessions, quick toggles and the phone's own Android shell.

**In this guide**

- The [terminal layout](#4-terminal-screen) and both [extra-keys rows](#42-extra-keys)
- [Sessions](#5-sessions): switch, rename, close and create them
- The [Quick Toggles panel](#6-quick-toggles-panel)
- [Tips & tricks](#15-tips-tricks) for daily use
- The built-in [Android shell](#16-the-android-shell)

## 4. Terminal Screen

### 4.1 Layout

The terminal screen has four main areas:

| Area | Description |
|------|-------------|
| **Toolbar** (top) | Shows distro name, back arrow (←), and three-dot menu (⋮) |
| **Terminal** (middle) | The actual terminal emulator — tap to type |
| **Extra Keys Row 1** | ☰ ESC TAB CTRL ALT ▲ HOME END |
| **Extra Keys Row 2** | INS DEL && \| ◀ ▼ ▶ ⌫ |

### 4.2 Extra Keys

Two rows of shortcut buttons sit below the terminal. Each button fills the row equally.

**Row 1 (8 keys):**
| Key | Action |
|-----|--------|
| ☰ | Open the session drawer |
| ESC | Send Escape key (ASCII 27) |
| TAB | Send Tab key (ASCII 9) |
| CTRL | **Toggle** — tap once to activate (button turns blue); subsequent taps on the terminal are interpreted as Ctrl+key. Tap CTRL again to deactivate |
| ALT | **Toggle** — same as CTRL but for Alt combinations |
| ▲ | Arrow Up |
| HOME | Move cursor to start of line |
| END | Move cursor to end of line |

**Row 2 (8 keys):**
| Key | Action |
|-----|--------|
| INS | Insert toggle |
| DEL | Forward delete |
| && | Type `&&` (for chaining commands) |
| \| | Type `\|` (for piping) |
| ◀ | Arrow Left |
| ▼ | Arrow Down |
| ▶ | Arrow Right |
| ⌫ | Backspace |

Both rows hold eight keys, so the buttons line up. If you customised the rows in Settings, the default
layout only applies after a reset — the app always shows whatever you saved.

**CTRL & ALT toggles:** When active, the button background changes to a highlighted color so you can see they are on. Tap again to turn off.

### 4.3 Three-Dot Menu (⋮)

Tap the three-dot menu in the top-right toolbar to access:

| Menu Item | What it does |
|-----------|-------------|
| **Sessions** | Opens the session drawer (same as tapping ☰) |
| **New Session** | Creates a new terminal session in the same distro |
| **Font +** | Increases terminal font size by 2 (max 36) |
| **Font −** | Decreases terminal font size by 2 (min 8) |
| **Reset** | Resets everything to defaults instantly: font → monospace, size → 20, theme → Red Terminal, and resets the terminal session |
| **Fonts →** | Submenu with 8 fonts: JetBrains Mono, Fira Code, Source Code Pro, Ubuntu Mono, monospace, Droid Sans Mono, Noto Sans Mono, Cascadia Code |
| **Theme →** | Submenu with 9 themes: Catppuccin Dark, Green Terminal, Light, Red Terminal, AMOLED Black, Dracula, Nord, Tokyo Night, Gruvbox Dark, Custom |

Font and theme changes apply immediately — no need to close the terminal.

### 4.4 Touch & Keyboard

- **Tap anywhere** on the terminal to focus it and open the soft keyboard
- **Hardware keyboards** work natively (Ctrl, Alt, arrows, Tab, Esc, etc.)
- **Backspace** is configured via `.bashrc` (`stty erase ^?`) so it works correctly in the shell
- **Swipe down from the very top** of the terminal screen to open the Quick Toggles panel (see section 6)

---

## 5. Sessions

### 5.1 Session Drawer

Tap **☰** (in extra keys row) or select **Sessions** (from the three-dot menu) to open the session drawer from the left.

The drawer shows:
- **Header** — "☰ Sessions" with a count badge showing total sessions, plus the distro name and disk usage (e.g. `alpine (85.2 MB)`)
- **Session cards** — one per session, each showing:
  - **Session name** (default: "session 1", "session 2", etc.)
  - **Active indicator** — ● (filled circle) for the current session, ○ (empty circle) for others
  - **✕ (close button)** — tap to close that session
- **"+ New Session"** button at the bottom

### 5.2 Switching Between Sessions

- **Tap a session card** in the drawer → the terminal switches to that session immediately
- The drawer closes automatically after switching

### 5.3 Closing Sessions

Two ways to close a session:
1. **Tap the ✕ icon** on the right side of the session card in the drawer
2. If only one session remains, closing it will exit the terminal activity

### 5.4 Renaming Sessions

- **Long-press the session name** (the text like "session 1") in the drawer
- A dialog appears with the current name pre-filled
- Type a new name and tap **Rename**
- The name updates immediately in the drawer

### 5.5 Creating New Sessions

Three ways to create a new session:
1. Tap **"+ New Session"** at the bottom of the drawer
2. Select **New Session** from the three-dot menu, or **New Session** on the home screen
3. Each new session runs a fresh proot instance

A picker lists every installed distro, and shows how many sessions each already has open. Choosing the
distro you are already in starts a **second, independent session**, so you can run two shells in the
same distro side by side. Sessions opened from different distros stay separate — launching Debian never
switches you to an Alpine session, it opens a Debian one.

---

## 6. Quick Toggles Panel

From the terminal screen, **swipe down from the very top edge** (within the first ~100 pixels from the top) to open the Quick Toggles panel:

```
┌─────────────────────────────┐
│ Quick Settings           ✕  │
├─────────────────────────────┤
│ [Wake lock] [A+] [A−] [Reset] │
├─────────────────────────────┤
│     Swipe up to close       │
└─────────────────────────────┘
```

| Button | What it does |
|--------|-------------|
| **Wake lock** | Toggle — turns CPU wake lock on/off (highlighted blue when active) |
| **A+** | Increase font size by 2 points |
| **A−** | Decrease font size by 2 points |
| **Reset** | Reset font, size, and theme to defaults + reset terminal session |

The panel slides down as an overlay. **Swipe up** or tap **✕** to dismiss.

---

## 15. Tips & Tricks

- **Ctrl key combinations:** Activate the CTRL toggle button, then tap a letter key on the extra keys row or keyboard. For example: CTRL + C = interrupt, CTRL + D = EOF, CTRL + Z = suspend
- **Multiple sessions for multitasking:** Open one session for editing with nano, another for running compilations or servers, and switch between them instantly via the drawer
- **Save battery:** Use the AMOLED Black theme on OLED screens — pure black pixels are turned off
- **Auto-hide extra keys:** Enable in Settings → Terminal to reclaim screen space when the keyboard is closed
- **Reload .bashrc:** After editing `.bashrc`, run `source ~/.bashrc` or start a new session
- **Font availability:** "monospace" and "Droid Sans Mono" work on almost all devices. Custom fonts (Cascadia Code, JetBrains Mono, Fira Code) depend on the device's built-in fonts
- **Free up space:** Long-press a distro in Settings → Installed Distributions and confirm delete to remove its rootfs entirely
- **Backup before uninstall:** Use the Backup feature before deleting a distro so you can restore it later
- **Scrollback:** If you need to review a lot of output, increase the scrollback lines in Settings → Terminal before creating a new session
- **Faster Arch downloads:** Edit `/etc/pacman.d/mirrorlist` inside the distro and put a mirror close to your region at the top (list at archlinuxarm.org) — the default mirror can be slow or briefly out of sync
- **Quick reset:** Use the three-dot menu → Reset, or the Quick Toggles panel → Reset, to restore all defaults without leaving the terminal

## 16. The Android Shell

The **Android Shell** is a session that runs the phone's own `/system/bin/sh`
— toybox plus the read-only Android tools — instead of a distribution. There is
nothing to install: it is listed on the home screen as a preinstalled entry with
the Android icon, and it is also reached from the Welcome screen, the dashboard,
the home new-session button, and Settings.

Once inside, the read-only tools work:

- `getprop ro.build.version.release` — the Android version
- `getprop ro.build.version.security_patch` — the security patch level
- `ps` — the running processes
- `df` / `cat /proc/meminfo` — storage and memory
- `echo "android" | grep a` — pipes and the text tools work
- `sh script.sh` — run a script through the interpreter

It starts in the app's own writable storage, so files can be created and scripts
run there. A bare `./script.sh` will not exec a script out of `noexec` app
storage; run it through the interpreter (`sh script.sh`) instead.

**The privileged tools are out of reach.** `getprop`, `ps`, `df` and
`/proc`/`/sys` introspection work. The privileged `am`/`pm`/`svc`/`input` tools
need `adb shell` (uid 2000) or root — the app shell runs as an app uid, so they
are not there. That is a platform boundary, not a bug.

**Optional toolkits.** The bare shell is toybox. An optional bundled
`bash`/`busybox` toolkit adds the usual text tools (`sed`, `awk`, `grep`, ...)
on top, downloaded once and reused.

**SSH lives in the shell too.** `ssh` and `ssh-keygen` — the same
self-contained binaries the SSH feature ships — are part of the device shell's
toolkit, so they run as ordinary commands in the shell. No install, nothing to
download.

The **`redterm-api`** bridge is available in the shell too (section 17) — but
only through the proot-loader (bash-toolkit) path, not the plain `sh`
fallback.
