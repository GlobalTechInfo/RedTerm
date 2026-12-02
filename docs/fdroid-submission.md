# Submitting RedTerm to the official F-Droid repo (refreshed 2026-12-01)

The authoritative F-Droid data lives on **GitLab** — `gitlab.com/fdroid/fdroiddata`
(the GitHub `f-droid/fdroiddata` is a read-only mirror; it does not accept merge
requests). The packaging request lives at `gitlab.com/fdroid/rfp` (work item
4906, open).

## Where the submission stands

- **MR 59888 (route b: checked-in blobs + scanignore + provenance lock) is
  CLOSED** — the reviewer's position: pre-built native blobs "must be built".
  F-Droid's inclusion policy: binary dependencies must originate from source
  compilation (or Debian); prebuilt blobs only from trusted sources. The
  supported model is the **MangoSSH/Termux one**: delete the committed blobs,
  build every native component from source in the recipe's `build:` section,
  let the scanner skip the rebuilt trees via `scandelete:`.
- **GitHub is submission-ready** (branch `fdroid-scanfixes`): `f9a475d` adds
  `native/build-xz.sh` (the sixth build script), the rebuilt aarch64
  `xz`+`liblzma.so.5` pair, and drops the dead `libfakeuid` shim. All six
  `./native/*.sh` scripts are farm-shaped: `--all --ndk <dir>` CLI (or
  `--ndk` where they build a single component), NDK from flag or
  `ANDROID_NDK`/`ANDROID_NDK_ROOT`, on-the-spot `curl` downloads with pinned
  shas (an optional `REDTERM_SOURCES_DIR` seed skips the download),
  `$(nproc)` parallelism, NDK `llvm-readelf` gates (never host binutils),
  4 KB LOAD alignment.
- **Next is the GitLab step**: re-file the MR with the route-a recipe below,
  update RfP work item 4906 (its description still lists `libfakeuid` and the
  old route-b build note), and let the farm build.

## 1. The current process (researched from GitLab today)

Fork `gitlab.com/fdroid/fdroiddata` → branch named after the app id
(`com.redtermapp`) → `metadata/com.redtermapp.yml` +
`metadata/com.redtermapp/en-US/summary.txt` → run the fork's pipeline → open
the MR against `fdroid/fdroiddata` with the project's MR template filled in →
packager review → merge → F-Droid builds, signs and indexes it (24–48 h after
merge; keystore access is the human step). The rfp queue is the slow path;
the rfp README itself says to "consider packaging it yourself" instead.

### The fdroiddata MR template (`.gitlab/merge_request_templates/Default.md`)

Fetched live from the project. It is the "New App Inclusion" form:

- Title: `New app: RedTerm`.
- Abstract: what the app does, why it exists, uniqueness vs. other F-Droid
  apps, screenshots.
- Checklist, Policy: complies with the inclusion policy; author notified and
  does not object; the upstream repo carries fastlane/Triple-T metadata
  structure (ours: `app/src/main/assets/fastlane/metadata` +
  `metadata/sofia`-style files — the RedTerm repo has the fastlane tree; the
  `en-US` locale is present).
- Checklist, Docs: read CONTRIBUTING.md; metadata follows the fdroiddata
  templates; **external repos as git submodules, not srclibs**;
  **reproducible builds enabled** (if off, the APK is signed with the
  F-Droid key and it can never be turned on later); abi split if the APK is
  big (ours is ~43 MB single-ABI-stripped — check whether `abi: split` is
  warranted); `commit:` is the **full hash** (no tag/branch); only the
  latest version; valid YAML; LF endings.
- Pipeline: all pipelines pass; all warnings/errors in the Reports tab fixed
  or explained; CI runners are free under GitLab's FOSS program.
- Footer: `Closes rfp#4906` and `/label ~"New App"`.

### The rfp issue template (`.gitlab/issue_templates/Default.md`)

The RfP form: inclusion criteria, "not already listed/requested", fastlane
structure in the upstream repo, author notified, then `APPLICATION ID` + a
full metadata YAML stub (Categories, License, AuthorName/Email/WebSite,
SourceCode, IssueTracker, Donate, AutoName, RepoType, Repo) + "Why do you
want this app" + Summary (≤80 chars, no "Android/FLOSS/open-source" — every
app is that) + Description (objective, blank line = paragraph break).

### The fdroiddata issue template

A generic bug-report form for metadata issues on already-listed apps — not
our path (we go through the RfP + MR).

## 2. The route-a recipe (what the farm will run)

The buildserver-trixie image ships **NDK r27c (27.2.12479018)** — the same
NDK our local builds use — plus OpenJDK 21 and `curl`/`unzip`/`patch`/
`python3`/`rsync`. It **purges** `bzip2`, `file`, `wget` and the host
`xz-utils`, and does not install `gawk` (its default `awk` is mawk). Our
scripts' farm dependencies:

- `build-proot.sh` — talloc's `loader-info.awk` needs gawk's `strtonum` →
  the recipe's `sudo:` block installs `gawk` (Debian main package).
- `build-device-toolkit.sh` — busybox 1.36.1 ships only as `.tar.bz2` → the
  `sudo:` block installs `bzip2`. (Its ELF-arch gate already uses the NDK
  `llvm-readelf`, not the purged host `file`.)
- `build-mosh.sh` — builds the protobuf-lite runtime with `cmake` and finds
  nettle through `pkg-config` (it hard-checks for it) → the `sudo:` block
  installs `cmake` and `pkg-config`. Its host `protoc` is fetched by the
  script itself (pinned + digest-checked); no host protoc is needed.

Every builder enforces the lock's source digests on **every** archive it uses,
seeded or downloaded: OpenSSL, OpenSSH, talloc, bash and xz are pinned in the
scripts (values from `tools/fdroid-sources.lock`); busybox is pinned in
addition to the server's published `.sha256`; mosh verifies its mosh/
protobuf/nettle archives against its pinned manifest shas. A seed directory
left behind by a failed `fetch-sources.sh` run therefore cannot slip a
mismatched source into a build. The farm's on-the-spot `curl` fetches are
provenance-safe on that basis; seeding (`REDTERM_SOURCES_DIR`) remains the
faster optional pre-fetch.

Everything else is farm-native: x86_64 clang (no qemu), `$(nproc)`, `curl`,
`python3` (the OpenSSH fix scripts).

```yaml
Builds:
  - versionName: 2.7.0
    versionCode: 11
    commit: <full sha of the submitted HEAD>
    subdir: app
    ndk: r27c
    scandelete:
      - app/src/main/jniLibs/
      - app/src/main/assets/ssh/
      - app/src/main/assets/mosh/
      - app/src/main/assets/redterm-api/
      - app/src/main/assets/device-shell/
      - app/src/main/assets/xz/
    sudo:
      - apt-get update
      - apt-get install -y gawk bzip2 cmake pkg-config
    build:
      - cd ..
      - ./native/build-proot.sh --all --ndk "$$NDK$$"
      - ./native/build-openssh.sh --all --ndk "$$NDK$$"
      - ./native/build-mosh.sh --all --ndk "$$NDK$$"
      - ./native/build-redterm-api.sh --ndk "$$NDK$$"
      - ./native/build-device-toolkit.sh --ndk "$$NDK$$"
      - ./native/build-xz.sh --all --ndk "$$NDK$$"
    gradle:
      - yes
    timeout: 14400
```

Notes:

- `scandelete:` removes the committed blob trees from the *scanner's* view
  (the build overwrites them from source; the scanner then sees only
  source-built artifacts — the provenance the reviewer asked for).
- `ndk: r27c` sets `ANDROID_NDK`/`ANDROID_NDK_HOME`; the `$$NDK$$`
  substitution is applied to `build:`/`prebuild:` lines, so `--ndk` is
  explicit even where the script would fall back to the env var.
- `sudo:` blocks run as root in the production buildserver (Termux's
  apt-based `sudo:` entries and current 2026 rustup-based ones both run
  there).
- The 16 KB-page NDK quirk (AGP stripping rewrites `shstrtab`) cannot bite:
  every `.so` is rebuilt by our scripts, whose gates keep LOAD segments at
  4 KB, and the committed jniLibs are scanned out.
- `timeout: 14400` covers six sequential native builds + the gradle release
  build (device-toolkit is the long pole: bash + busybox × 4 ABIs).

The anti-feature (`TetheredNet`), `AutoUpdateMode: Version` +
`UpdateCheckMode: Tags`, the fastlane metadata directory, `License:
GPL-3.0-or-later`, `Repo`/`IssueTracker`/`Changelog` URLs and the `en-US`
summary file all stay as in the closed MR.

## 3. Run the CI, then open the MR

Fork pipeline jobs (unchanged since the closed MR): `schema validation`,
`fdroid lint` (warnings as errors), `fdroid build` in the
buildserver-trixie container, `check apk`, `fdroid rewritemeta` (canonical
form; long scalars wrap at 80 columns — CI's diff is the source of truth),
`checkupdates` (must be a no-op on the committed file), `tools check
scripts` (incl. `make-summary-translatable.py` — the summary lives in
`metadata/com.redtermapp/en-US/summary.txt`, not inline).

### The aapt2 incident (why `commit` ≠ v2.7.0 tag)

The v2.7.0 tree pinned `android.aapt2FromMavenOverride=/opt/android-sdk/
build-tools/37.0.0/aapt2` in `gradle.properties` — a build-host path that
does not exist in F-Droid's buildserver, so every AAR resource transform
failed in CI. AGP 9 fetches its own matching aapt2 from maven instead; the
pin was removed in `7bec99e` and the wrapper jar is secured in `d07fc07`. Do
not re-add host-specific SDK paths to committed gradle files.

## 4. The RfP work item (4906) needs a refresh before the MR

Its description still lists `libfakeuid` among the bundled native libs and
describes the route-b build note ("pre-built blobs, proven by the lock,
41/41 green" — the lock now carries 40 blobs and no libfakeuid entry).
Update it to: bundled native libs are OpenSSH + OpenSSL, mosh + protobuf +
nettle, proot + talloc, busybox + bash, redterm-api, xz-utils (all built
from source by the recipe); build note = "route a: the recipe's build
section runs native/*.sh, scandelete covers the rebuilt trees"; link the
new MR instead of 59888.

## 5. Local workflow (unchanged)

```
# verify the blobs still match the lock
tools/fdroid/audit.sh

# fetch + verify the pinned sources (and rebuild from source; the builders
# need an NDK, passed as --ndk or via ANDROID_NDK_ROOT)
tools/fdroid/fetch-sources.sh --build --ndk /path/to/android-ndk

# test the recipe the way F-Droid will: in an fdroiddata checkout that
# carries the recipe (the authoritative recipe lives on the MR's branch)
fdroid build -v com.redtermapp
```

The gitignored `.fdroid/com.redtermapp.yml` is a local draft only; keep it
in step with the MR branch's `metadata/com.redtermapp.yml` when editing.

## After it's listed

- The F-Droid CI builds + signs the APK; the app shows up on f-droid.org.
- At each new RedTerm tag, bump the recipe (new `Builds` entry or updated
  `versionName`/`commit`); `AutoUpdateMode: Version` with
  `UpdateCheckMode: Tags` tracks new tags automatically via
  `fdroid checkupdates`.
