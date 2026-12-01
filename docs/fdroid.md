# F-Droid publishing for RedTerm

RedTerm is published to the official F-Droid repository. The authoritative build
recipe (`metadata/com.redtermapp.yml`) and any source-library definitions are
maintained in **f-droid/fdroiddata**, not duplicated in this application repository.
This repository owns the *inputs* that recipe consumes; the recipe is a thin,
reviewable wrapper over them.

## What this repository owns

- `tools/fdroid-sources.lock` — the pinned provenance for every native blob shipped in
  the APK: the upstream source, version, source-tarball SHA256, built-blob SHA256 and
  build command. This is what the recipe's `scanignore` justifies. Regenerated at each
  release; the hashes are computed from the source at the release commit.
- `tools/fdroid/fetch-sources.sh` — fetches + verifies the upstream source tarballs
  (and git checkouts) named in the lock; `--build` additionally runs each `native/build-*.sh`
  so the blobs can be reproduced from source.
- `tools/fdroid/audit.sh` — asserts every in-tree native blob's SHA256 matches the lock.
  This is the gate that catches a blob drifting from what the lock (and therefore the
  recipe's provenance) claims. Run it before publishing.
- `fastlane/metadata/android/<lang>/` — the localized listing strings and release notes
  (`title`, `short_description`, `full_description`, `what_is_new`) plus `images/`.
  The F-Droid recipe's `Description:` is derived from `full_description.txt`.
- `native/build-*.sh` — the native build scripts the lock references.

## The ignored `.fdroid/` directory

The `.fdroid/` directory (leading dot) is a local workspace, git-ignored. It holds
source downloads, an fdroiddata checkout used to validate a recipe, and release
artifacts. It is separate from `docs/` and is **not** a second authoritative recipe.
Check for uncommitted or unpushed work in any nested checkout before cleaning it;
removing cached sources means they must be fetched again for a local source build.

## Route

RedTerm ships pre-built native blobs (the `jniLibs/*.so` + `assets/{ssh,mosh,redterm-api,
device-shell}` trees) and keeps them in the APK rather than rebuilding them inside the
F-Droid build. The xz + liblzma pair is the exception: it is built from source
(xz-utils 5.8.3) by `native/build-xz.sh` on the F-Droid buildfarm, with the checked-in
pair as the local-build stand-in. The recipe therefore `scanignore`s those blobs and
proves each one through `tools/fdroid-sources.lock`. Every blob is FOSS; `libtermux.so`
is the jitpack `terminal-view` dependency, a trusted external. The lock lists all of it.

## The Tethered Network Services tag

RedTerm downloads distro images from `github.com/GlobalTechInfo/rootfs-images` (a single,
self-hostable source). The recipe declares the `TetheredNet` anti-feature for this. A
user-configurable alternative image-server base URL (a separate, later release) would
remove the tag.

## Local workflow

```
# verify the blobs still match the lock
tools/fdroid/audit.sh

# fetch + verify the pinned sources (and rebuild from source)
tools/fdroid/fetch-sources.sh --build

# build the recipe the way F-Droid does: in an fdroiddata checkout that carries the
# recipe — the toolchain builds from `metadata/<appid>.yml` there, and it does not
# pick up a recipe from this repo's root (the ignored `.fdroid/` workspace is only for
# local drafts; the authoritative recipe lives on the MR's branch / in fdroiddata)
git clone --depth 1 -b com.redtermapp https://gitlab.com/qasimali9263/fdroiddata fdroiddata-work
cd fdroiddata-work        # metadata/com.redtermapp.yml + metadata/com.redtermapp/ are already on that branch
fdroid build -v com.redtermapp
# after the MR merges: `git clone --depth 1 https://gitlab.com/fdroid/fdroiddata` works instead
```
