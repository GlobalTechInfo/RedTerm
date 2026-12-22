function Prompt() {
  return (
    <>
      <span className="text-term-green">redterm</span>
      <span className="text-muted"> ~ $</span>
    </>
  );
}

function Cmd({ children }: { children: string }) {
  return <span className="text-foreground">{children}</span>;
}

const keys = ["ESC", "CTRL", "ALT", "TAB", "/", "|", "~", "-", "←", "↑", "↓", "→"];

export function TerminalDemo() {
  return (
    <div className="relative">
      <div
        aria-hidden="true"
        className="absolute -inset-8 rounded-[2.5rem] bg-accent/10 blur-3xl"
      />
      <div className="relative overflow-hidden rounded-2xl border border-line bg-[#0c0e12] shadow-[0_24px_80px_-24px_rgba(0,0,0,0.8)]">
        <div className="flex items-center gap-2 border-b border-line bg-panel/60 px-4 py-3">
          <span className="size-2.5 rounded-full bg-[#ff5f57]" />
          <span className="size-2.5 rounded-full bg-[#febc2e]" />
          <span className="size-2.5 rounded-full bg-[#28c840]" />
          <span className="ml-3 truncate font-mono text-[11px] text-muted">redterm@android: ~</span>
          <span className="ml-auto rounded-full border border-line px-2 py-0.5 font-mono text-[10px] uppercase tracking-[0.14em] text-muted">
            proot
          </span>
        </div>

        <div className="overflow-x-auto p-4 font-mono text-[12.5px] leading-[1.85] sm:p-5 sm:text-[13px]">
          <p>
            <Prompt /> <Cmd>uname -a</Cmd>
          </p>
          <p className="text-muted">Linux localhost 6.6.30-android15 aarch64 Android</p>

          <p className="mt-2">
            <Prompt /> <Cmd>sudo apt update</Cmd>
          </p>
          <p className="text-muted">Hit:1 http://deb.debian.org/debian bookworm InRelease</p>
          <p className="text-muted">Reading package lists... Done</p>

          <p className="mt-2">
            <Prompt /> <Cmd>sudo apt install -y neovim</Cmd>
          </p>
          <p className="text-term-green">✓ neovim installed (v0.10.2)</p>

          <p className="mt-2">
            <Prompt /> <Cmd>ssh dev@home-lab</Cmd>
          </p>
          <p className="text-muted">Connected · mosh available for this server</p>

          <p className="mt-2">
            <Prompt />{" "}
            <span className="cursor-blink inline-block h-4 w-2 translate-y-0.5 bg-foreground/80" />
          </p>
        </div>

        <div className="flex flex-wrap gap-1.5 border-t border-line bg-panel/40 px-3 py-2 font-mono text-[10px] text-muted">
          {keys.map((key) => (
            <span
              key={key}
              className="min-w-6 rounded border border-line bg-panel px-1.5 py-0.5 text-center"
            >
              {key}
            </span>
          ))}
        </div>
      </div>
    </div>
  );
}
