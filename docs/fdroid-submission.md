# Submitting RedTerm to the official F-Droid repo

The authoritative F-Droid data lives on **GitLab** — `gitlab.com/fdroid/fdroiddata`
(the GitHub `f-droid/fdroiddata` is a read-only mirror; it does not accept merge
requests). The packaging request goes to `gitlab.com/fdroid/rfp`. The submission
is open:

- **MR:** `gitlab.com/fdroid/fdroiddata/-/merge_requests/59888` (branch `com.redtermapp`
  on the fork `gitlab.com/qasimali9263/fdroiddata`), pipeline green.
- **RfP:** `gitlab.com/fdroid/rfp/-/work_items/4906`.

The app-repo inputs the recipe relies on (provenance lock, audit tool, fastlane
metadata) are on the RedTerm branch `feat/fdroid-official`. A GitHub fork
`GlobalTechInfo/fdroiddata` was created by mistake in early drafts and has been
deleted; the submission lives on GitLab only.

## 1. GitLab account + fork

1. Register at <https://gitlab.com/>.
2. Fork <https://gitlab.com/fdroid/fdroiddata> into your own GitLab account.

## 2. Add the recipe

In your fork, create a branch named after the app id (`com.redtermapp`) with:

- `metadata/com.redtermapp.yml` — the recipe (canonical form; see the CI notes
  below for what the tooling enforces).
- `metadata/com.redtermapp/en-US/summary.txt` — the app summary (the translatable
  form; **not** an inline `Summary:` field in the .yml).

The authoritative recipe lives on the GitLab fork's `com.redtermapp` branch
(`metadata/com.redtermapp.yml` + `metadata/com.redtermapp/en-US/summary.txt`),
and locally in the RedTerm repo at `.fdroid/com.redtermapp.yml` — a gitignored
workspace, so a fresh clone does not contain it; read the MR's branch instead.

Key recipe facts for the current build:

- `Builds[0].commit` = `7bec99e` on `feat/fdroid-official` (v2.7.0 plus the
  host-specific `aapt2FromMavenOverride` removal — see below).
- `subdir: app` — the Android module lives in `app/`; F-Droid's APK discovery
  only looks under the build root, so the module directory becomes the root.
  The source scanner still walks the whole checkout, so `scanignore` paths stay
  repo-relative (`app/src/main/...`).
- `AutoUpdateMode: Version` + `UpdateCheckMode: Tags` — `fdroid checkupdates`
  follows new tags on the source repo; it also maintains the `AutoName:` field.

## 3. Run the CI, then open the MR

Run the pipeline for the branch; fix what it reports. The jobs that gate a new
recipe, and what they enforce:

- `schema validation` — the metadata JSON schema.
- `fdroid lint` — warnings as errors.
- `fdroid build` — a real `fdroid build` in the `buildserver-trixie` container
  (JDK 21, the project's own Gradle wrapper via `gradlew-fdroid`).
- `check apk` — scans + verifies the produced APK.
- `fdroid rewritemeta` — the recipe must be in `fdroid rewritemeta`'s canonical
  form. Field order is fixed (`versionName, versionCode, commit, subdir, ...,
  gradle, scanignore`); long scalars wrap at **80 columns** in CI. Run
  `fdroid rewritemeta` locally, but note the wrap width depends on the local
  ruamel build — when CI disagrees, its diff is the source of truth: apply the
  exact lines it prints.
- `checkupdates` — must be a no-op on the committed file; commit whatever
  `fdroid checkupdates --auto` writes (the `AutoName:` line).
- `tools check scripts` — among others, `make-summary-translatable.py` rewrites
  any inline `Summary:` into `metadata/<id>/en-US/summary.txt` and fails if it
  rewrites anything. Active recipes therefore carry the summary only in the
  `en-US` directory. (Side bug worth reporting upstream: with a wrapped
  2-line Summary its single-line regex orphans the continuation line and
  corrupts the YAML.)

### The aapt2 incident (why `commit` ≠ v2.7.0 tag)

The v2.7.0 tree pinned `android.aapt2FromMavenOverride=/opt/android-sdk/build-tools/37.0.0/aapt2`
in `gradle.properties` — a build-host path that does not exist in F-Droid's
buildserver, so every AAR resource transform failed in CI (locally the path
existed and the build passed). AGP 9 fetches its own matching aapt2 from maven
instead; the pin was removed in `7bec99e`. Do not re-add host-specific SDK
paths to committed gradle files.

## RfP issue (filed at gitlab.com/fdroid/rfp, work item 4906)

- **Package ID / name:** `com.redtermapp` / RedTerm
- **Source:** https://github.com/GlobalTechInfo/RedTerm
- **Version / code:** `2.7.0` / `11`
- **License:** GPL-3.0-or-later (the app); bundled native libs are FOSS
  (OpenSSH, OpenSSL, proot, busybox, mosh, nettle, protobuf, xz, bash, + the
  termux terminal-view lib)
- **What it is:** a full Linux terminal environment for Android — installs real
  distros in a proot sandbox, with a built-in OpenSSH client/server, mosh, file
  manager, and distribution backup/restore. No root.
- **Known anti-feature:** `TetheredNet` — distro images download from a single
  self-hostable source (`github.com/GlobalTechInfo/rootfs-images`); a
  user-configurable image-server base URL (a later release) would drop it.
- **Build note:** the app ships pre-built native blobs and keeps them in the APK
  (route b); the recipe `scanignore`s them and proves each one through the
  provenance lock (`tools/fdroid-sources.lock`, verified by
  `tools/fdroid/audit.sh`, 41/41 green).

## After it's listed

- The F-Droid CI builds + signs the APK; the app shows up on <https://f-droid.org>.
- At each new RedTerm tag, bump the recipe (new `Builds` entry or updated
  `versionName`/`commit`); `AutoUpdateMode: Version` with `UpdateCheckMode: Tags`
  tracks new tags automatically via `fdroid checkupdates`.
