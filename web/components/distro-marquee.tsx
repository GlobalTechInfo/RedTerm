const distros = [
  "Alpine",
  "Debian",
  "Ubuntu",
  "Kali",
  "Fedora",
  "Void",
  "Arch",
  "Manjaro",
  "Rocky",
  "AlmaLinux",
  "openSUSE",
  "NixOS",
  "Gentoo",
  "Parrot",
  "Trisquel",
  "Wolfi",
];

export function DistroMarquee() {
  const items = [...distros, ...distros];

  return (
    <div
      aria-hidden="true"
      className="relative overflow-hidden border-b border-line bg-panel/30 py-4 [mask-image:linear-gradient(to_right,transparent,black_8%,black_92%,transparent)]"
    >
      <div className="marquee flex w-max items-center whitespace-nowrap font-mono text-xs text-muted">
        {items.map((name, index) => (
          <span key={`${name}-${index}`} className="flex items-center gap-8 pr-8">
            {name}
            <span className="text-accent-bright/50">·</span>
          </span>
        ))}
      </div>
    </div>
  );
}
