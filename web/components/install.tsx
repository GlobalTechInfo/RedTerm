import { CopyButton } from "./copy-button";
import { ApkDownloadLink } from "./apk-download-link";
import { Icon } from "./icons";
import { SectionHeading } from "./section-heading";
import { fdroidRepoUrl } from "@/lib/site";

const requirements = [
  "Android 7.0+",
  "arm64-v8a",
  "armeabi-v7a",
  "x86_64",
  "x86",
  "No root access needed",
];

export function Install({ apkUrl }: { apkUrl: string }) {
  return (
    <section id="install" className="border-t border-line bg-panel/20">
      <div className="mx-auto w-full max-w-6xl px-4 py-20 sm:px-6 lg:py-28">
        <SectionHeading kicker="## install" title="Get RedTerm.">
          Install from GitHub Releases or from RedTerm&apos;s own F-Droid repository. Both carry the
          same signed APK, so you can switch between them and update in place.
        </SectionHeading>

        <div className="mt-12 grid gap-4 md:grid-cols-2">
          <article className="reveal relative min-w-0 overflow-hidden rounded-2xl border border-accent/30 bg-panel p-6 sm:p-8">
            <div
              aria-hidden="true"
              className="pointer-events-none absolute -right-20 -top-20 size-56 rounded-full bg-accent/10 blur-3xl"
            />
            <div className="relative">
              <div className="flex items-center gap-3">
                <span className="grid size-10 place-items-center rounded-lg bg-accent/10 text-accent-bright">
                  <Icon name="github" className="size-5" />
                </span>
                <h3 className="text-lg font-semibold tracking-tight">GitHub Releases</h3>
                <span className="ml-auto rounded-full border border-accent/30 bg-accent/10 px-2.5 py-1 font-mono text-[10px] uppercase tracking-[0.12em] text-accent-bright">
                  Primary
                </span>
              </div>

              <p className="mt-4 text-sm leading-relaxed text-muted">
                The latest signed APK, always up to date.
              </p>

              <div className="mt-6 flex flex-wrap items-center gap-3">
                <ApkDownloadLink
                  fallbackUrl={apkUrl}
                  className="inline-flex h-10 items-center gap-2 rounded-full bg-accent px-4 text-sm font-medium text-white transition-colors hover:bg-[#f0555a]"
                >
                  <Icon name="download" className="size-4" />
                  Download APK
                </ApkDownloadLink>
                <a
                  href="https://github.com/GlobalTechInfo/RedTerm/releases"
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1 text-sm text-muted transition-colors hover:text-foreground"
                >
                  All releases
                  <Icon name="arrow-up-right" className="size-3.5" />
                </a>
              </div>

              <ol className="mt-6 space-y-2 border-t border-line pt-5 text-sm text-muted">
                <li className="flex gap-3">
                  <span className="font-mono text-accent-bright">01</span>
                  Download the latest APK.
                </li>
                <li className="flex gap-3">
                  <span className="font-mono text-accent-bright">02</span>
                  Allow installs from your browser or file manager.
                </li>
                <li className="flex gap-3">
                  <span className="font-mono text-accent-bright">03</span>
                  Install, open RedTerm and pick a distro.
                </li>
              </ol>
            </div>
          </article>

          <article className="reveal min-w-0 rounded-2xl border border-line bg-panel p-6 sm:p-8">
            <div className="flex items-center gap-3">
              <span className="grid size-10 place-items-center rounded-lg bg-accent/10 text-accent-bright">
                <Icon name="refresh" className="size-5" />
              </span>
              <h3 className="text-lg font-semibold tracking-tight">F-Droid repository</h3>
            </div>

            <p className="mt-4 text-sm leading-relaxed text-muted">
              Add RedTerm&apos;s own repository to F-Droid or any compatible client. It is not in
              the main f-droid.org repo.
            </p>

            <div className="mt-6 flex items-center gap-2 rounded-lg border border-line bg-[#0c0e12] p-2 pl-3">
              <code className="min-w-0 flex-1 overflow-x-auto whitespace-nowrap font-mono text-[12px] text-foreground">
                {fdroidRepoUrl}
              </code>
              <CopyButton value={fdroidRepoUrl} />
            </div>

            <ol className="mt-6 space-y-2 border-t border-line pt-5 text-sm text-muted">
              <li className="flex gap-3">
                <span className="font-mono text-accent-bright">01</span>
                Open F-Droid, then Settings → Repositories.
              </li>
              <li className="flex gap-3">
                <span className="font-mono text-accent-bright">02</span>
                Add the URL above and refresh.
              </li>
              <li className="flex gap-3">
                <span className="font-mono text-accent-bright">03</span>
                Install RedTerm from the added repository.
              </li>
            </ol>
          </article>

          <article className="reveal min-w-0 rounded-2xl border border-line bg-panel p-6 sm:p-8 md:col-span-2">
            <div className="flex flex-wrap items-center gap-3">
              <span className="grid size-10 place-items-center rounded-lg bg-accent/10 text-accent-bright">
                <Icon name="terminal" className="size-5" />
              </span>
              <h3 className="text-lg font-semibold tracking-tight">Build from source</h3>
              <span className="rounded-full border border-line px-2.5 py-1 font-mono text-[10px] uppercase tracking-[0.12em] text-muted">
                GPL-3.0
              </span>
            </div>

            <p className="mt-4 max-w-2xl text-sm leading-relaxed text-muted">
              Requires JDK 17, an Android SDK with build-tools and platform android-37, and the
              included Gradle wrapper.
            </p>

            <pre className="mt-6 overflow-x-auto rounded-lg border border-line bg-[#0c0e12] p-4 font-mono text-[12.5px] leading-[1.9]">
              <code>
                <span className="text-muted">$ </span>
                <span className="text-foreground">
                  git clone https://github.com/GlobalTechInfo/RedTerm.git
                </span>
                {"\n"}
                <span className="text-muted">$ </span>
                <span className="text-foreground">cd RedTerm</span>
                {"\n"}
                <span className="text-muted">$ </span>
                <span className="text-foreground">
                  sed -i &apos;/aapt2FromMavenOverride/d&apos; gradle.properties
                </span>
                {"\n"}
                <span className="text-muted">$ </span>
                <span className="text-foreground">./gradlew assembleDebug</span>
              </code>
            </pre>

            <p className="mt-4 font-mono text-xs text-muted">
              Debug APK → app/build/outputs/apk/debug/app-debug.apk
            </p>

            <p className="mt-2 text-xs leading-relaxed text-muted">
              The sed line drops the machine-specific AAPT2 path from gradle.properties, as CI does.
              Skip it if your Android SDK lives at /opt/android-sdk.
            </p>

            <a
              href="https://github.com/GlobalTechInfo/RedTerm/blob/main/CONTRIBUTING.md"
              target="_blank"
              rel="noreferrer"
              className="mt-5 inline-flex items-center gap-1 text-sm text-muted transition-colors hover:text-foreground"
            >
              Read the contributing guide
              <Icon name="arrow-up-right" className="size-3.5" />
            </a>
          </article>
        </div>

        <ul className="mt-6 flex flex-wrap items-center gap-x-3 gap-y-2 rounded-xl border border-line bg-panel/60 px-4 py-3 font-mono text-[11px] text-muted">
          <li className="flex items-center gap-1.5 text-foreground">
            <Icon name="smartphone" className="size-3.5 text-accent-bright" />
            Requirements
          </li>
          {requirements.map((item) => (
            <li key={item} className="flex items-center gap-3">
              <span aria-hidden="true" className="text-line">
                /
              </span>
              {item}
            </li>
          ))}
        </ul>
      </div>
    </section>
  );
}
