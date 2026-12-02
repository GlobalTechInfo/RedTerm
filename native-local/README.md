# Battle-tested local builders (pre-farm-hardening copies)

Byte-exact copy of the whole `native/` tree as of main `650f59f` — the
set that produced the currently shipped blobs on this machine: the
`build-*.sh` builders, the C/C++ sources they compile
(`ssh_compat.c`, `mosh_compat.*`, `redterm_mosh*`, `redterm-api/`,
`mosh_curses_stub/`), the linker scripts, and the helper tools
(`openssh-fixes.py`, `mark-client.py`).

Division of labour:

- `native/` — what the F-Droid buildfarm recipe runs (farm-shaped: NDK
  via `--ndk`/`ANDROID_NDK`, NDK `llvm-readelf` gates, no host paths).
- `native-local/` — local blob rebuilds on this host, with the old
  battle-tested behaviour (`/opt/ndk/android-ndk-r27c` fallback, host
  `file` gate in device-toolkit).
- `build-xz.sh` has no copy here: it did not exist pre-farm, and the
  `native/` one works locally with `--ndk /opt/ndk/android-ndk-r27c`
  (proved on this machine, 2026-12-01).

Rule: fix a script or source in one tree, port the fix to the other.
If `native/` gets proven on this host too, this folder can be deleted.
