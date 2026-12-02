#!/usr/bin/env bash
# Cross-builds the aarch64 xz + liblzma pair (xz-utils 5.8.3) that
# DistroInstaller.getNativeXz() deploys as
# app/src/main/assets/xz/{bin/xz,lib/liblzma.so.5}.
#
# aarch64-only: every other ABI already falls back to the pure-Java
# XZ decompressor, so the native pair only ever has to exist for
# arm64 (where a 1.5 GiB .tar.xz takes minutes through Java but
# seconds through this). The Java fallback is the documented
# behaviour, not an error path.
#
# NDK r27c+, minSdk 24. Dynamic link only: a static pair would hit
# bionic's static-TLS alignment gate on start (see AGENTS.md, and
# the mosh client's build for the same reasoning).
#
# The build is deliberately NOT "make install" plus cp: in cross
# mode libtool's in-tree outputs are unversioned placeholders
# (observed: .libs/liblzma.so with SONAME "liblzma.so", and
# src/xz/xz a non-ELF relink shell), so the two shipped artifacts
# are linked straight with the NDK clang and NDK llvm-readelf gates
# the result before anything is copied.
set -euo pipefail

# XZ 5.8.3, verified 2026-12. tukaani.org is the canonical upstream
# host (matches tools/fdroid-sources.lock; the GitHub mirror 404s).
# Pinned, not overridable: a signed build must build exactly what the lock
# pins. Bumping the version is an edit to these constants (lock with them).
XZURL="https://www.tukaani.org/xz/xz-5.8.3.tar.gz"
XZ_SHA256="3d3a1b973af218114f4f889bbaa2f4c037deaae0c8e815eec381c3d546b974a0"

# Same invocation as the sibling builds: ./native/build-xz.sh --all --ndk <path>
# --all selects every ABI this build ships (for xz: aarch64 only —
# every other ABI decompresses through the pure-Java XZ fallback), so
# it is a single build; the flag keeps the interface uniform with
# build-proot.sh / build-openssh.sh / build-mosh.sh. Nothing else is
# accepted on the command line: jobs, work dir and the source seed are
# resolved inside the script.
usage() { echo "Usage: $0 --all --ndk <ndk-path>" >&2; exit 2; }
BUILD_ALL=0 NDK=""
while [ $# -gt 0 ]; do
  case "$1" in
    --all) BUILD_ALL=1; shift ;;
    --ndk) [ $# -ge 2 ] || usage; NDK="$2"; shift 2 ;;
    *) usage ;;
  esac
done
[ "$BUILD_ALL" = 1 ] || usage
# The buildfarm's recipe passes --ndk (the $$NDK$$ substitution); the
# ndk: field also exports ANDROID_NDK/ANDROID_NDK_HOME, accepted in
# their place (same as the sibling scripts).
[ -n "$NDK" ] || NDK="${ANDROID_NDK_ROOT:-${ANDROID_NDK:-}}"
[ -n "$NDK" ] || { echo "pass --ndk or set ANDROID_NDK_ROOT" >&2; exit 2; }
[ -d "$NDK" ] || { echo "NDK root not found: $NDK" >&2; exit 1; }
# Canonicalize: the script cds into its workdir below, where a relative NDK
# (clang, sysroot) would no longer resolve.
NDK="$(cd "$NDK" && pwd)"
# Resolve the repo root NOW, while CWD is still the launch dir: the script
# cds into the workdir and the source tree below, and a late relative
# `dirname` no longer resolves from there (sibling scripts resolve $0 first).
REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"

# The x86_64 prebuilt toolchain is the one the buildfarm (an x86_64
# container) runs natively. On an aarch64 dev host it runs under the
# registered qemu-x86_64 binfmt — the same mechanism the mosh and
# openssh builds already use here (slower, identical output).
TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64"
[ -d "$TOOLCHAIN" ] || TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/$(uname -m)"
CC_BIN="$TOOLCHAIN/bin/clang"
[ -x "$CC_BIN" ] || { echo "clang missing under $TOOLCHAIN" >&2; exit 1; }
SYSROOT="$TOOLCHAIN/sysroot"
TARGET="aarch64-linux-android24"
JOBS="$(nproc)"

WORK="${TMPDIR:-/tmp}/redterm-xz.$$"
rm -rf "$WORK"
mkdir -p "$WORK"
cd "$WORK"

# The buildfarm's prebuild fetches the lock-listed tarball into
# REDTERM_SOURCES_DIR (sha-verified at fetch time, like the
# openssh/mosh builds); reuse it when present, else fetch it.
if [ -n "${REDTERM_SOURCES_DIR:-}" ] && [ -f "$REDTERM_SOURCES_DIR/xz-utils/xz-5.8.3.tar.gz" ]; then
  cp -f "$REDTERM_SOURCES_DIR/xz-utils/xz-5.8.3.tar.gz" xz.tar.gz
  echo "   xz-utils: reusing fetch-verified artifact"
else
  curl -fsSL -o xz.tar.gz "$XZURL"
fi
echo "$XZ_SHA256  xz.tar.gz" | sha256sum -c -
tar -xzf xz.tar.gz
cd xz-5.8.3

CC="$CC_BIN --target=$TARGET --sysroot=$SYSROOT"
CXX="$CC_BIN --target=$TARGET --sysroot=$SYSROOT"
# llvm-ar/llvm-ranlib have no --target option (verified against their
# own usage output: "unknown option -"); archiving/indexing is
# target-agnostic — the .o files are already aarch64 from the clang
# compile. Same plain form as build-openssh.sh / build-mosh.sh /
# build-proot.sh.
AR="$TOOLCHAIN/bin/llvm-ar"
RANLIB="$TOOLCHAIN/bin/llvm-ranlib"

# --host is required: without it configure's "can we run C" test
# execs the cross-built probe on the build machine and aborts
# (observed on a clean tree). The buildfarm is x86 -> aarch64, so
# it is always cross.
# --disable-static: nothing in this pipeline consumes liblzma.a —
# the shipped pair is the shared liblzma.so.5 plus the dynamically
# linked xz binary. Building the static archive in-tree is exactly
# the step that broke the last clean run (the generated libtool
# script archives with the configured AR); skipping it removes that
# failure surface. xz's own configure documents the toggle
# (--enable-static[=PKGS], default yes).
./configure --host=aarch64-linux-android \
  CC="$CC" CXX="$CXX" AR="$AR" RANLIB="$RANLIB" \
  --enable-shared --disable-static --disable-lzma-links \
  > configure.log 2>&1 || { tail -20 configure.log >&2; exit 1; }
# Targeted build of the two shipped components only (the full
# make pulls in lzmainfo/xzdec/lzmadec, which are never shipped
# and just add failure surface on the buildfarm).
# No libtool flag routing at all: -Wl flags fed through LIBTOOL or
# LIBTOOLFLAGS make this libtool's option parser busy-loop
# (observed: 30,000+ re-parsed option lines, on the first file).
make -C src/liblzma -j"$JOBS"
make -C src/xz -j"$JOBS"

# Link the two shipped artifacts directly (objects from the make
# above; libtool's cross in-tree outputs are placeholders).
OUT="$WORK/out"
mkdir -p "$OUT"
CCF="$CC_BIN --target=$TARGET --sysroot=$SYSROOT"

LIBOBJS=$(ls src/liblzma/.libs/*.o | wc -l)
APPOBJS=$(ls src/xz/*.o | wc -l)
[ "$LIBOBJS" -ge 70 ] || { echo "liblzma objects missing ($LIBOBJS)" >&2; exit 1; }
[ "$APPOBJS" -ge 10 ] || { echo "xz app objects missing ($APPOBJS)" >&2; exit 1; }

# dev-time link name only; the shipped name stays liblzma.so.5.
ln -sf liblzma.so.5 "$OUT/liblzma.so"
# NDK r28+ links 16 KB-aligned by default, which the 0x1000 LOAD gate below
# rejects; pinning the page size explicitly is a no-op on r27c (already the
# default) and keeps the gate green on any NDK.
$CCF -shared -fPIC -Wl,-soname,liblzma.so.5 -Wl,-z,max-page-size=4096 src/liblzma/.libs/*.o -lm -o "$OUT/liblzma.so.5"
$CCF src/xz/*.o -L"$OUT" -llzma -Wl,-z,max-page-size=4096 -lm -o "$OUT/xz"

# Gates: the app places both files in one directory (codeCacheDir/xz),
# so bionic's default search finds liblzma.so.5 next to xz — SONAME
# and NEEDED must be exact. NDK llvm-readelf, not the host's: the
# buildfarm image is not guaranteed to ship binutils.
READELF="$TOOLCHAIN/bin/llvm-readelf"
"$TOOLCHAIN/bin/llvm-strip" "$OUT/xz" "$OUT/liblzma.so.5"
# Whitespace-tolerant: binutils readelf and llvm-readelf pad these
# fields differently, and the buildfarm's readelf flavour is not
# known in advance.
"$READELF" -d "$OUT/liblzma.so.5" | grep -Eq "\(SONAME\)[[:space:]]+Library soname: \[liblzma\.so\.5\]" \
  || { echo "liblzma.so.5: SONAME gate failed" >&2; exit 1; }
"$READELF" -d "$OUT/xz" | grep -Eq "\(NEEDED\)[[:space:]]+Shared library: \[liblzma\.so\.5\]" \
  || { echo "xz: NEEDED gate failed" >&2; exit 1; }
# Proot-loaded ELFs must keep 4 KB LOAD alignment (AGENTS.md): a
# 16 KB-align segment breaks 4 KB-page devices. Hex string compare,
# no gawk-only strtonum (the buildfarm's awk may be mawk).
for f in "$OUT/xz" "$OUT/liblzma.so.5"; do
  # awk (not `grep -v`): the success case filters to *nothing*, and a bare
  # `grep -v` there exits 1, which under `set -euo pipefail` kills the build
  # right at the finish line. awk exits 0 whether or not it prints.
  BAD=$("$READELF" -lW "$f" | grep -E "^ *LOAD" | awk '$NF != "0x1000" { print $NF }' | head -1)
  [ -z "$BAD" ] || { echo "$f: LOAD alignment $BAD (need 0x1000)" >&2; exit 1; }
done

DEST="$REPO_ROOT/app/src/main/assets/xz"
mkdir -p "$DEST/bin" "$DEST/lib"
# Publish the pair atomically: stage both, then rename. An interrupt between
# the two copies must leave the previously validated pair in place, never a
# mixed one (the app loads bin/xz against lib/liblzma.so.5 as a unit).
rm -f "$DEST/bin/xz.tmp" "$DEST/lib/liblzma.so.5.tmp"
cp "$OUT/xz" "$DEST/bin/xz.tmp"
cp "$OUT/liblzma.so.5" "$DEST/lib/liblzma.so.5.tmp"
mv -f "$DEST/bin/xz.tmp" "$DEST/bin/xz"
mv -f "$DEST/lib/liblzma.so.5.tmp" "$DEST/lib/liblzma.so.5"
echo "done: aarch64 xz pair -> $DEST (liblzma: $LIBOBJS objs / xz: $APPOBJS objs)"
