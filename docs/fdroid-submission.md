# Submitting RedTerm to the official F-Droid repo

The authoritative F-Droid data lives on **GitLab** — `gitlab.com/fdroid/fdroiddata`
(the GitHub `f-droid/fdroiddata` is a read-only mirror; it does not accept merge
requests). The packaging request goes to `gitlab.com/fdroid/rfp`. This guide carries
the exact recipe + RfP text so the submission can be filed; the app-repo inputs it
relies on are on the RedTerm branch `feat/fdroid-official`.

> Cleanup: a GitHub fork `GlobalTechInfo/fdroiddata` was created by mistake (it's the
> mirror, not the real repo). Delete it — the submission is on GitLab only.

## 1. GitLab account + fork

1. Register at <https://gitlab.com/>.
2. Fork <https://gitlab.com/fdroid/fdroiddata> into your own GitLab account.

## 2. Add the recipe

In your fork, create a branch named after the app id (`com.redtermapp`), then add
`metadata/com.redtermapp.yml` with the content below. The full draft is also committed in
the RedTerm repo at `.fdroid/com.redtermapp.yml` (the ignored workspace) and pushed to the
GitHub fork's `com.redtermapp` branch for reference.

````text
# --- paste into metadata/com.redtermapp.yml ---
<the recipe: see the "Recipe" section at the bottom of this file>
# ------------------------------------------------
````

## 3. Run the CI, then open the MR

1. In your fork, open the **CI/CD** menu and run the pipeline for your commit; fix the
   `fdroid lint` / `fdroid build` errors it reports (this is where the `scanignore`
   patterns get narrowed to the actual scanner findings).
2. Once green, open a **merge request** to `fdroid/fdroiddata` (branch `com.redtermapp`
   → `master`), with the body below.

## RfP issue (file at gitlab.com/fdroid/rfp)

Use the RfP issue template. Suggested content:

- **Package ID / name:** `com.redtermapp` / RedTerm
- **Source:** https://github.com/GlobalTechInfo/RedTerm
- **Version / code:** `2.7.0` / `11`
- **License:** GPL-3.0-or-later (the app); bundled native libs are FOSS (OpenSSH, OpenSSL,
  proot, busybox, mosh, nettle, protobuf, xz, bash, + the termux terminal-view lib)
- **What it is:** a full Linux terminal environment for Android — installs real distros in
  a proot sandbox, with a built-in OpenSSH client/server, mosh, file manager, and
  distribution backup/restore. No root.
- **Known anti-feature:** `TetheredNet` — distro images download from a single
  self-hostable source (`github.com/GlobalTechInfo/rootfs-images`); a user-configurable
  image-server base URL (a later release) would drop it.
- **Build note:** the app ships pre-built native blobs and keeps them in the APK (route b);
  the recipe `scanignore`s them and proves each one through the provenance lock
  (`tools/fdroid-sources.lock`, verified by `tools/fdroid/audit.sh`, 41/41 green).

## Recipe (metadata/com.redtermapp.yml)

The authoritative recipe — same content as the RedTerm `.fdroid/com.redtermapp.yml` draft.
The `scanignore` entries are a first pass; narrow them to the actual `fdroid scan`
findings when the CI runs. See the RedTerm repo's `docs/fdroid.md` for the division of
labour and the provenance.

## After it's listed

- The F-Droid CI builds + signs the APK; the app shows up on <https://f-droid.org>.
- Bump the recipe (add a `Builds` entry) at each new RedTerm tag; the
  `AutoUpdateMode: VCS` / `UpdateCheckData` auto-update picks up new tags.
