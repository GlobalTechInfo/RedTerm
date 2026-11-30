#!/usr/bin/env bash
#
# tools/fdroid/audit.sh — assert every native blob shipped in the APK matches
# tools/fdroid-sources.lock. Run from the repo root.
#
# This is the route-(b) guarantee: the F-Droid recipe's `scanignore` says "these ELF
# blobs are expected and proven." This script is the proof — it recomputes the SHA256
# of each in-tree source file and fails if any has drifted from the lock. A reviewer
# or a CI gate runs this before the F-Droid build ships a blob that its lock does not
# describe.
#
# The lock is parsed without PyYAML (a line scan of the `blobs:` section), so the
# audit has no non-stdlib dependency.
#
# Usage: tools/fdroid/audit.sh [lock] [path-prefix]
#   lock         defaults to <repo>/tools/fdroid-sources.lock
#   path-prefix  defaults to <repo>/app/src/main (the lock's `path` values are relative to it)

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
LOCK="${1:-$REPO_ROOT/tools/fdroid-sources.lock}"
PREFIX="${2:-$REPO_ROOT/app/src/main}"

if [ ! -f "$LOCK" ]; then
  echo "audit: lock not found: $LOCK" >&2
  exit 1
fi

python3 - "$LOCK" "$PREFIX" <<'PY'
import sys, os, re, hashlib

lock_path, prefix = sys.argv[1], sys.argv[2]

# Parse the `blobs:` section: a sequence of `- path:` / `sha256:` pairs.
blobs = []
in_blobs = False
cur = None
for line in open(lock_path, encoding="utf-8"):
    s = line.strip()
    if s == "blobs:":
        in_blobs = True
        continue
    if not in_blobs:
        continue
    if s.startswith("#") or s == "":
        # a comment or blank line inside the section; keep going until the next top-level key
        if re.match(r"[A-Za-z_]+:", s) and not s.startswith("-"):
            in_blobs = False
        continue
    m = re.match(r"-\s+path:\s*(\S+)", s)
    if m:
        cur = {"path": m.group(1), "sha256": None}
        blobs.append(cur)
        continue
    m = re.match(r"sha256:\s*([0-9a-fA-F]{64})", s)
    if m and cur is not None:
        cur["sha256"] = m.group(1).lower()
        cur = None

problems = 0

# A lock with no parsed blob entries would pass trivially; that is a parse
# failure (or an emptied lock), not a clean audit.
if not blobs:
    print("audit: lock contains no blob entries — refusing to pass")
    sys.exit(1)

# Inventory guarantee: every file under an audited directory must be listed in
# the lock. Without this, a new blob dropped alongside the locked ones is never
# examined — every listed hash matches and the audit exits clean.
audit_dirs = sorted({os.path.dirname(b["path"]) or "." for b in blobs})
listed = {b["path"] for b in blobs}
unlisted = []
for d in audit_dirs:
    full = os.path.join(prefix, d)
    if not os.path.isdir(full):
        continue
    for root, _dirs, files in os.walk(full):
        for f in files:
            rel = os.path.relpath(os.path.join(root, f), prefix).replace(os.sep, "/")
            if rel not in listed:
                unlisted.append(rel)
if unlisted:
    problems += len(unlisted)
    for u in unlisted:
        print(f"  UNLISTED  {u}")

for b in blobs:
    p = os.path.join(prefix, b["path"])
    if not os.path.isfile(p):
        print(f"  MISSING   {b['path']}")
        problems += 1
        continue
    with open(p, "rb") as f:
        actual = hashlib.sha256(f.read()).hexdigest()
    if actual != b["sha256"]:
        print(f"  MISMATCH  {b['path']}\n              lock   {b['sha256']}\n              actual {actual}")
        problems += 1
    else:
        print(f"  ok        {b['path']}")

print(f"\n{len(blobs)} blobs checked, {problems} problem(s).")
sys.exit(1 if problems else 0)
PY
