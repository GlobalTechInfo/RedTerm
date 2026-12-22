import { Icon, type IconName } from "./icons";
import { SectionHeading } from "./section-heading";

interface Feature {
  icon: IconName;
  title: string;
  body: string;
}

const features: Feature[] = [
  {
    icon: "layers",
    title: "27 distros, one app",
    body: "Alpine, Debian, Ubuntu, Kali, Fedora, Arch, Void, openSUSE and more, installed from inside RedTerm.",
  },
  {
    icon: "shield",
    title: "No root required",
    body: "Distros run in a proot sandbox with no bootloader unlock or root install. Storage you grant them stays reachable, so treat them like any app with file access.",
  },
  {
    icon: "sessions",
    title: "Multi-session by design",
    body: "Run several distros and sessions at once, then switch between them from the drawer.",
  },
  {
    icon: "palette",
    title: "Nine themes, AMOLED black",
    body: "Recolor the terminal and the app around it. Pure black saves battery on OLED screens.",
  },
  {
    icon: "network",
    title: "SSH, SFTP and mosh",
    body: "Bundled OpenSSH, saved servers, SFTP browsing and a keyring. mosh survives network switches.",
  },
  {
    icon: "folder",
    title: "A file manager built in",
    body: "Rename, copy, search, preview images and edit text files without leaving the app.",
  },
  {
    icon: "type",
    title: "Eight monospace fonts",
    body: "Pick your font and size, with haptic key feedback and an extra keys row above the keyboard.",
  },
  {
    icon: "zap",
    title: "Auto-init on first boot",
    body: "bash, sudo and a complete .bashrc with aliases, a colored prompt and tab completion.",
  },
  {
    icon: "archive",
    title: "Backups that outlive installs",
    body: "Back up any distro and restore it later, even after uninstalling RedTerm.",
  },
];

export function Features() {
  return (
    <section id="features" className="mx-auto w-full max-w-6xl px-4 py-20 sm:px-6 lg:py-28">
      <SectionHeading
        kicker="## features"
        title="A whole Linux workstation, minus the workstation."
      >
        Everything you expect from a desktop terminal, rebuilt for a phone: real package managers,
        real sessions and real files.
      </SectionHeading>

      <div className="mt-12 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {features.map((feature) => (
          <article
            key={feature.title}
            className="reveal group rounded-2xl border border-line bg-panel p-6 transition-colors hover:border-accent/40 hover:bg-panel-2"
          >
            <div className="grid size-10 place-items-center rounded-lg bg-accent/10 text-accent-bright">
              <Icon name={feature.icon} className="size-5" />
            </div>
            <h3 className="mt-4 text-base font-semibold tracking-tight">{feature.title}</h3>
            <p className="mt-1.5 text-sm leading-relaxed text-muted">{feature.body}</p>
          </article>
        ))}
      </div>
    </section>
  );
}
