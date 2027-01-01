For people building RedTerm or hacking on its native components. The app is Kotlin plus cross-compiled proot, OpenSSH, mosh and a Termux:API bridge.

**In this guide**

- [Building the APK](#building) and every [native component](#building-proot-from-source) from source
- The [redterm-api](#17-redterm-api-a-termuxapi-bridge-of-redterms-own) command surface
- [Known limitations](#known-limitations) and the [GPL-3.0 license](#license)

Project documents: [Contributing](https://github.com/GlobalTechInfo/RedTerm/blob/main/CONTRIBUTING.md) · [Security](https://github.com/GlobalTechInfo/RedTerm/blob/main/SECURITY.md) · [Third-party notices](https://github.com/GlobalTechInfo/RedTerm/blob/main/NOTICE.md) · [Authors](https://github.com/GlobalTechInfo/RedTerm/blob/main/AUTHORS.md) · [proot-distro reference](https://github.com/GlobalTechInfo/RedTerm/blob/main/docs/proot-distro-reference.md)

## Building

Requirements:

- JDK 17
- Android SDK with `build-tools` and platform `android-37`
- Gradle 9.9.2 (via the included wrapper)
- Android Gradle Plugin 9.2.1, Kotlin 2.4.21 (managed by the project)

```bash
# Set ANDROID_HOME to your SDK location
export ANDROID_HOME=/path/to/android-sdk
./gradlew assembleDebug
```

The debug APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

### Building proot from source

Proot is cross-compiled for Android using the NDK. See `native/build-proot.sh` for the build script. It:

1. Generates talloc's cross-compilation headers, then builds a static `libtalloc.a` (from Samba) **per ABI**
2. Checks out a pinned `termux/proot` commit and patches `loader/loader-fix.h` for `PATH_MAX` on newer NDKs
3. Compiles proot statically with 16 KB page alignment (`-z max-page-size=16384`)
4. Strips, verifies 16 KB alignment, and installs as `libproot.so` / `libproot-loader.so` / `libproot-loader32.so` into `app/src/main/jniLibs/<abi>/`

```bash
./native/build-proot.sh --all --ndk "$ANDROID_HOME/ndk/<version>"
# or a single ABI:
./native/build-proot.sh --arch aarch64 --ndk "$ANDROID_HOME/ndk/<version>"
```

Pre-built binaries for all four ABIs — `arm64-v8a`, `armeabi-v7a`, `x86_64` and `x86` — are included in the repo. The script needs `gawk` (proot's `loader-info.awk` uses `strtonum`).

### Building the OpenSSH client from source

The bundled `ssh` and `ssh-keygen` are cross-compiled for all four ABIs:

```bash
./native/build-openssh.sh --all --ndk "$ANDROID_HOME/ndk/<version>"
# one architecture at a time, and fewer parallel jobs on a phone:
./native/build-openssh.sh --arch aarch64 --jobs 2 --ndk "$ANDROID_HOME/ndk/<version>"
```

It builds OpenSSL 3.5.0 and OpenSSH 9.9p2 and installs the client into
`app/src/main/assets/ssh/<arch>/`. OpenSSL is built once per architecture and cached
(stamped with its version), so a relink reuses it; `--clean` discards the cache.

The client is a **dynamically** linked bionic PIE. This is not a preference. OpenSSH calls
`getpwuid()` unconditionally at the top of `main`, and bionic resolves that through NSS, which
reaches its service modules through the dynamic loader. A fully static client has no loader, so
NSS dereferenced a NULL function pointer and the client died with `SIGSEGV` at fault address
`0x0` before printing anything. Linking dynamically supplies `/system/bin/linker64` and fixes it.
`native/ssh_compat.c` also defines `getpwuid`/`getpwuid_r`/`getpwnam`/`getpwnam_r` so that *no*
passwd lookup in the process reaches bionic's NSS: the client is the executable, so its
definitions take precedence over the shared libc, and it only ever runs as the single root user
proot maps the session to.

Cross-compiling OpenSSH against bionic needs a handful of fixes, applied
automatically by `native/openssh-fixes.py` after `./configure`. The notable ones:
`autoconf`'s probes cannot detect attribute or libc support through a
cross-compiler, so `__sentinel__` and friends have to be declared by hand;
`reallocarray` and `nl_langinfo` are absent from bionic at RedTerm's minimum of
API 24 (not declared, let alone defined), so `HAVE_REALLOCARRAY`, `HAVE_NL_LANGINFO`
and `HAVE_LANGINFO_H` are forced **undefined** — claiming they exist is what broke
the dynamic link with undefined references. `reallocarray` then comes from OpenSSH's
own `openbsd-compat/reallocarray.c` and `dangerous_locale()` skips its codeset check; `getrrsetbyname`
depends on glibc's resolver internals that bionic does not have, so it is stubbed
   to report a lookup failure; and `pick_salt()` is stubbed because bionic has no
   `<shadow.h>`.

### Building the other bundled native components

The remaining bundled native code is cross-compiled the same way (NDK, per ABI,
into assets or jniLibs) — all of it optional in the APK (extracted on first
use), so the debug build above needs none of it; only a rebuild of one needs
the NDK:

- `./native/build-mosh.sh --all --ndk "$ANDROID_HOME/ndk/<version>"` — mosh's
  protocol libraries into `libredtermmosh.so` (nettle for AES, only
  protobuf's LITE runtime), plus the `redterm-mosh` client under
  `assets/mosh/<arch>/`.
- `./native/build-device-toolkit.sh --ndk "$ANDROID_HOME/ndk/<version>"` — the
  optional device-shell toolkit: a dynamic `busybox` and a dynamic `bash`, under
  `assets/device-shell/<arch>/`.
- `./native/build-redterm-api.sh --ndk "$ANDROID_HOME/ndk/<version>"` — the
  `redterm-api` Termux:API bridge helper, under `assets/redterm-api/<arch>/`.

## 17. redterm-api (a Termux:API bridge of RedTerm's own)

A command run inside a proot session can reach an Android feature of the app
directly, over the same wire protocol Termux:API speaks. No second package: the
shell, the helper and the features are all in RedTerm.

**Where it runs: a distro session, or the Android Shell.**
- **Inside a proot distro** — when a distro starts, RedTerm installs the
  `redterm-*` commands into its `usr/local/bin` (the helper itself is bound at
  `/usr/local/redterm/`).
- **In the Android Shell** — the bridge is wired in here too, so `redterm-api`
  and the `redterm-*`/`termux-*` commands work with no distro installed: the
  scripts run the helper straight out of app storage. That path needs the
  shell's proot loader — i.e. the bundled **bash** toolkit. With it active
  (the `bash` prompt, not the plain `sh` fallback) `redterm-api` is on the
  PATH; in the bare `/system/bin/sh` fallback it is not, because app storage
  is `noexec` and a native shell cannot exec a binary out of it.

**How it is reached.** The guest half is a small C helper, built for all four
architectures and extracted per-ABI in app storage the same way the bundled
`ssh` binary already is. The app half is a listener that starts with the app
and lives for its whole process, and answers over an abstract Unix socket.
Because a plain Android `am` can only
reach components of its own package, the protocol instead carries the *text* of
a fake `am` command line and a uint16 length-prefixed answer on the same
connection. The command names and grammar are Termux:API's on purpose, so a
script written for `termux-api` runs in a RedTerm distro — or the Android Shell
— unchanged.

**Two names for every command.** Each command is installed under both a
`redterm-` name (RedTerm's own, e.g. `redterm-battery-status`) and a `termux-`
name (so an existing Termux:API script keeps working).

The commands, by category (every one is also available under a `termux-` name
where a Termux:API counterpart exists; the guest tools below are `redterm-`
only):

- **Bridge control** — `redterm-api <args…>` (the generic pass-through to the
  app's action handler, `-a <action> --es/--ei/--ef/--esa …`),
  `redterm-api-start` / `redterm-api-stop`, `redterm-download`,
  `redterm-callback`
- **Device state** — `battery-status`, `audio-info`, `telephony-deviceinfo`,
  `telephony-cellinfo`, `wifi-connectioninfo`, `wifi-enable`, `network-cidrs`,
  `network-interface`, `storage-get`, `sensor`, `usb`, `camera-info`,
  `keystore`
- **Controls** — `volume`, `vibrate`, `brightness`, `notification` (plus
  `notification-list` / `notification-remove` / `notification-channel`),
  `toast`, `clipboard-set` / `clipboard-get`, `media-scan`, `dialog`,
  `job-scheduler`, `contact-list`, `share`, `tts-speak` / `tts-engines`,
  `media-player`, `microphone-record`, `speech-to-text`
- **Files (SAF)** — `saf-grant`, `saf-create`, `saf-dirs`, `saf-ls`,
  `saf-read`, `saf-rm`, `saf-write`
- **Guest tool** — `redterm-startup-local`

A bare `redterm-api` with no action reports `No action given`; use
`redterm-api <args…>` to reach a feature directly.

**This build is permission-trimmed.** The manifest is reduced to a defensible
core so the app installs cleanly. That means only the commands whose features
are in scope are installed at all — a trimmed command is not a broken one, it
is simply absent: you get the shell's `command not found`, not an error from
the bridge.

## Known limitations

- The app's data directory is typically mounted `noexec` on Android 12+
- proot's `-L` (kompat) flag handles noexec by loading binaries through `libproot-loader.so`
- Linker warnings about `/linkerconfig/ld.config.txt` are cosmetic and suppressed by bind-mounting the file
- For the same reason the bundled `ssh` client is **not** executed directly: it is unpacked into a
  minimal rootfs and run through proot, so it works on exactly the same terms as the distro binaries.
  Only the client binary is needed there, because it is statically linked.

## License

GPL-3.0
