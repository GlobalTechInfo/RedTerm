import { SectionHeading } from "./section-heading";

const distros: [string, string][] = [
  ["Adelie", "apk"],
  ["Alma", "dnf"],
  ["Alpine", "apk"],
  ["Amazon", "dnf"],
  ["Arch", "pacman"],
  ["ARMtix", "pacman"],
  ["Azure", "dnf"],
  ["CentOS", "dnf"],
  ["Chimera", "apk"],
  ["Debian", "apt"],
  ["Fedora", "dnf"],
  ["Gentoo", "emerge"],
  ["Kali", "apt"],
  ["Manjaro", "pacman"],
  ["NixOS", "nix"],
  ["openSUSE", "zypper"],
  ["Oracle", "dnf"],
  ["Pardus", "apt"],
  ["Parrot", "apt"],
  ["Photon", "tdnf"],
  ["Red Hat", "dnf"],
  ["Rocky", "dnf"],
  ["Slackware", "slackpkg"],
  ["Trisquel", "apt"],
  ["Ubuntu", "apt"],
  ["Void", "xbps"],
  ["Wolfi", "apk"],
];

const guarantees = ["Signed index", "SHA-256 verified", "Resumable downloads"];

export function Distros() {
  return (
    <section id="distros" className="border-y border-line bg-panel/20">
      <div className="mx-auto grid w-full max-w-6xl gap-12 px-4 py-20 sm:px-6 lg:grid-cols-[0.9fr_1.1fr] lg:items-center lg:py-28">
        <div>
          <SectionHeading kicker="## distros" title="Every distro, one tap.">
            Images are built from each distribution&apos;s own upstream base by
            GlobalTechInfo/rootfs-images. Every download is checked against a per-architecture
            SHA-256 from a signed index, resumes when interrupted, and falls back to a pinned table
            when offline.
          </SectionHeading>

          <ul className="mt-8 flex flex-wrap gap-2">
            {guarantees.map((item) => (
              <li
                key={item}
                className="rounded-full border border-line bg-panel px-3 py-1.5 font-mono text-[11px] text-muted"
              >
                {item}
              </li>
            ))}
          </ul>
        </div>

        <div className="reveal overflow-hidden rounded-2xl border border-line bg-[#0c0e12] shadow-[0_24px_80px_-32px_rgba(0,0,0,0.8)]">
          <div className="flex items-center gap-2 border-b border-line bg-panel/60 px-4 py-3">
            <span className="size-2.5 rounded-full bg-[#ff5f57]" />
            <span className="size-2.5 rounded-full bg-[#febc2e]" />
            <span className="size-2.5 rounded-full bg-[#28c840]" />
            <span className="ml-3 truncate font-mono text-[11px] text-muted">
              redterm:~$ distros --list
            </span>
          </div>

          <div className="grid grid-cols-2 gap-x-6 gap-y-0 p-4 font-mono text-[12.5px] sm:grid-cols-3 sm:p-5">
            {distros.map(([name, manager]) => (
              <div
                key={name}
                className="flex items-baseline justify-between gap-2 border-b border-line/60 py-1.5"
              >
                <span className="truncate text-foreground">{name}</span>
                <span className="text-[11px] text-muted">{manager}</span>
              </div>
            ))}
          </div>

          <div className="border-t border-line bg-panel/40 px-4 py-2.5 font-mono text-[11px] text-muted sm:px-5">
            <span className="text-term-green">27 images</span> · 4 ABIs · arm64, arm, x86_64, x86
          </div>
        </div>
      </div>
    </section>
  );
}
