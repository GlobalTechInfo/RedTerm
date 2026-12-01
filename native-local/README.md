# Battle-tested local builders (pre-farm-hardening copies)

Byte-exact copies of the `native/*.sh` builders as of main `650f59f` —
the set that produced the currently shipped blobs on this machine
(`/opt/ndk/android-ndk-r27c`, host `file` gate in device-toolkit,
bare-invocation NDK fallback where they had one).

Division of labour:

- `native/` — what the F-Droid buildfarm recipe runs (farm-shaped: NDK
  via `--ndk`/`ANDROID_NDK`, NDK `llvm-readelf` gates, no host paths).
- `native-local/` — local blob rebuilds on this host.
- `build-xz.sh` has no copy here: it did not exist pre-farm, and the
  `native/` one works locally with `--ndk /opt/ndk/android-ndk-r27c`
  (proved on this machine, 2026-12-01).

Rule: fix a script in one tree, port the fix to the other. If `native/`
gets proven on this host too, this folder can be deleted.
