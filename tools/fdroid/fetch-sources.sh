#!/usr/bin/env bash
#
# tools/fdroid/fetch-sources.sh — fetch + verify the upstream source tarballs named in
# tools/fdroid-sources.lock, then (optionally) build the native blobs from them.
#
# This is the F-Droid build's source step. In route (b) the pre-built blobs are kept and
# proven by audit.sh, so this script is for the "verify the pinned sources still match"
# path and for a future route-(a) rebuild: it downloads each `sources[].url`, checks the
# pinned `tarball_sha256`, and (with --build) invokes the `native/build-*.sh` that turns
# the source into the blobs. With --build it also exports REDTERM_SOURCES_DIR, so a build
# script that supports it compiles the verified artifacts instead of re-downloading them.
#
# Usage: tools/fdroid/fetch-sources.sh [--build] [--ndk DIR] [--lock PATH] [--out DIR]
#   --build   after verifying, run each source's `build:` script
#   --ndk     NDK root to pass to the builders (default: ANDROID_NDK_ROOT / ANDROID_NDK)
#   --lock    the lock file (default <repo>/tools/fdroid-sources.lock)
#   --out     download dir (default <repo>/.fdroid/sources, the ignored local workspace)

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
LOCK="$REPO_ROOT/tools/fdroid-sources.lock"
OUT="$REPO_ROOT/.fdroid/sources"
DO_BUILD=0
NDK=""
while [ $# -gt 0 ]; do
  case "$1" in
    --build) DO_BUILD=1; shift ;;
    --ndk) NDK="$2"; shift 2 ;;
    --lock) LOCK="$2"; shift 2 ;;
    --out) OUT="$2"; shift 2 ;;
    *) echo "unknown arg: $1" >&2; exit 2 ;;
  esac
done
mkdir -p "$OUT"

# Emit one line per fetchable source: "<name>|<url>|<sha256-or->|<git_commit-or->|<build-or->"
# Pipe-separated (not tab): bash `read` collapses runs of tab delimiters, so an
# empty column would shift the later fields right. A source with a `url` +
# `tarball_sha256` is fetched with curl + verified; a source with a `git_commit`
# is cloned + checked out; a source with a `build:` but no url is in-repo (its
# build script still belongs in the plan so --build can run it).
python3 - "$LOCK" > "$OUT/.fetch-plan" <<'PY'
import sys, re
lock = sys.argv[1]
out = []          # [name, url, sha, git_commit, build]
cur = None
in_src = False
for line in open(lock, encoding="utf-8"):
    raw = line.rstrip("\n")
    s = raw.strip()
    ind = len(raw) - len(raw.lstrip(" "))
    if s == "sources:":
        in_src = True
        continue
    if not in_src:
        continue
    if ind == 0 and s.endswith(":"):        # next top-level key (blobs:, external_dependencies:, ...)
        in_src = False
        continue
    m = re.match(r"-\s+name:\s*(\S+)", s)
    if m:
        cur = [m.group(1), "", "", "", ""]
        out.append(cur)
        continue
    if cur is not None:
        for key, idx in (("url:", 1), ("tarball_sha256:", 2), ("git_commit:", 3), ("build:", 4)):
            if s.startswith(key):
                val = s.split(":", 1)[1].strip()
                if key == "url:":
                    cur[1] = val
                elif key == "git_commit:":
                    cur[3] = val
                elif key == "build:":
                    cur[4] = val
                else:
                    cur[2] = val.lower()
for name, url, sha, gitc, build in out:
    if url or gitc or build:
        print("|".join([name, url, sha, gitc, build]))
PY

echo "fetch-plan (name / url / sha256-or-blank):"
cat "$OUT/.fetch-plan"

fail=0
while IFS='|' read -r name url sha gitc build; do
  [ -n "$name" ] || continue
  if [ -n "$url" ] && [ -n "$gitc" ]; then
    echo "==> $name: git clone $url @ $gitc"
    rm -rf "$OUT/$name"
    git clone --quiet "$url" "$OUT/$name"
    git -C "$OUT/$name" checkout --quiet "$gitc"
  elif [ -n "$url" ] && [ -n "$sha" ]; then
    base="$(basename "$url")"; dest="$OUT/$name/$base"
    mkdir -p "$(dirname "$dest")"
    echo "==> $name: $url"
    curl -fsSL "$url" -o "$dest"
    actual="$(sha256sum "$dest" | cut -d' ' -f1)"
    if [ "$actual" = "$sha" ]; then
      echo "    sha256 ok: $actual"
    else
      echo "    sha256 MISMATCH: lock $sha, actual $actual" >&2
      fail=1
    fi
  elif [ -n "$url" ]; then
    base="$(basename "$url")"; dest="$OUT/$name/$base"
    mkdir -p "$(dirname "$dest")"
    echo "==> $name: $url (no pinned sha256, not verified)"
    curl -fsSL "$url" -o "$dest"
  else
    echo "==> $name: in-repo / checked-in static (no url) — skipping"
  fi
done < "$OUT/.fetch-plan"

[ "$fail" -eq 0 ] || { echo "source verification failed" >&2; exit 1; }

if [ "$DO_BUILD" -eq 1 ]; then
  echo "==> running each source's build script (route a)"
  # The build scripts may seed their sources from the verified artifacts: when
  # REDTERM_SOURCES_DIR is set, a tarball they would otherwise re-download is
  # taken from the copy this script just checked against the lock digest, so
  # the compiled bytes are the verified bytes.
  export REDTERM_SOURCES_DIR="$OUT"
  NDK="${NDK:-${ANDROID_NDK_ROOT:-${ANDROID_NDK:-}}}"
  [ -d "${NDK:-}" ] || { echo "!! --build needs an NDK: pass --ndk <path> or set ANDROID_NDK_ROOT" >&2; exit 1; }
  NDK="$(cd "$NDK" && pwd)"
  # The builders' CLIs are not uniform: the tree builders take --all, the
  # toolkit/api builders do not.
  awk -F'|' 'NF>=5 && $5!="" {print $5}' "$OUT/.fetch-plan" | sort -u | while read -r script; do
    case "$(basename "$script")" in
      build-openssh.sh|build-proot.sh|build-mosh.sh|build-xz.sh)
        args=(--all --ndk "$NDK") ;;
      build-device-toolkit.sh|build-redterm-api.sh)
        args=(--ndk "$NDK") ;;
      *) echo "!! no known invocation for $script" >&2; exit 1 ;;
    esac
    echo "    $script ${args[*]}"
    bash "$REPO_ROOT/$script" "${args[@]}"
  done
fi

echo "done."
