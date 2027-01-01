RedTerm bundles a real OpenSSH client, mosh and an SFTP file browser. None of them need a Linux distribution installed — a saved server connects whether or not you have a distro.

**In this guide**

- [SSH connections](#ssh), [keys, options and trusted hosts](#ssh-options-keys-and-trusted-hosts)
- [Port forwarding](#port-forwarding): local, proxy and standalone tunnels
- [mosh](#mosh): a roaming UDP shell that survives network switches
- The [SFTP file browser](#sftp) and [scheduled transfers](#sftp-transfers-and-scheduled-jobs)

For backup and storage tools, see [Settings, Backup & Data](/docs/manage/).

## SSH

Connections run a real **OpenSSH client bundled with the app** — the same terminal, driving the same
`ssh` binary, just without proot in between. Nothing needs to be installed first, and no distribution
is involved, so a saved server connects whether or not you have a distro installed.

1. Tap **SSH** on the home screen
2. **Add server** — give it a label, host, port (default 22) and user
3. **Connect** — opens a terminal session running `ssh` against that host
4. **Test** — runs one non-interactive probe (`BatchMode`, a 10 second connect timeout, remote
   command `true`) and shows the verbose trace. A session that dies silently is otherwise
   unactionable: by the time the error scrolls past, the terminal is gone. This names which side
   gave up — `Connection refused` (no sshd listening), `Permission denied (publickey)` (the key is
   not in the server's `authorized_keys`), an algorithm mismatch, or a timeout.

Host key checking stays on. The first connection to an unknown host asks you to confirm its
fingerprint, and it is remembered in the app's own `known_hosts` afterwards. If your key is the app's
default one it is passed with `-i`; otherwise `ssh` falls back to the usual agent and defaults.

**SSH keys** (same screen → **SSH keys**) lists the keys the app knows about and can generate a new
ed25519 pair. The public key is shown for copying — paste it into the server's `~/.ssh/authorized_keys`.

The client is a binary for your device's ABI, unpacked from the APK on first use into a small
rootfs of its own (`files/ssh-rootfs`). It runs through proot rather than being executed directly,
because Android 12+ mounts app storage `noexec` — the same reason distro binaries are launched the way
they are. Its home directory is `/root` inside that rootfs, so keys and `known_hosts` live at
`files/ssh-rootfs/root/.ssh` on the device.

Because they live in app storage, keys and `known_hosts` are removed when you uninstall RedTerm. Keep a
copy of anything you cannot regenerate. Host key checking stays on, and the first connection to an
unknown host asks you to confirm the fingerprint.

## SSH options, keys and trusted hosts

Tap **Options** on a saved server to set keepalive interval and count, compression, agent
forwarding, a jump host, and local or remote port forwards. **Keys** (the **⋮** menu on the
server card, or **SSH keys** in the app menu) manages the keyring: several named keys,
generated as ed25519, ECDSA or RSA-4096, optionally passphrase-protected, imported from an
existing private key, and bindable to a server so it is offered automatically.

A passphrase-protected key is unlocked once per session and then remembered, so a file
listing is not preceded by the same dialog every time. A key that cannot reach one server is
no longer allowed to stop the others from being offered — every key is kept whatever its
passphrase.

**Trusted hosts** lists the host fingerprints this app has accepted, and can forget one —
which is what you do when a server is rebuilt or moved and its key legitimately changes.
**Import config** reads an OpenSSH `config` including its `Host` blocks.

## Port forwarding

Port forwards are a dedicated screen reached from the **SSH** screen, not a
free-text option, so the two directions are easy to keep apart:

- **Local forward** opens a port on the *device* and tunnels it to a target. The
  target is either on loopback (`127.0.0.1`) inside a proot distro — reached
  through that distro's own network — or a saved SSH server, in which case the
  forward rides `ssh -N -L` and the remote host:port is reached through that
  connection.
- **Proxy forward** opens a port on the device that reaches a *remote* host:port
  through the connection to a saved server — the shape you use when the target is
  only reachable from the server side.

A forward is started with its session and stops when the session ends.

A standalone `ssh -N` tunnel (no session, no transfer) can be opened and closed
from the SSH screen's **tunnel manager** — the always-on version of a forward
that does not ride a session.

## mosh

**mosh** is a different way to reach the same shell. SSH is one long TCP connection, and a
phone changes networks constantly — switching between WiFi and mobile data, or a lift, or a
cell handover — which drops it. mosh keeps no connection at all: it runs your shell over UDP
and the phone's address is allowed to change underneath it. That is the entire point, and it
is why it survives a network switch where SSH would need reconnecting.

The protocol is mosh's own, implemented here from mosh 1.4.0's libraries and shipped as a
per-ABI native client — the same way the bundled `ssh` binary ships. Nothing to install on
the device.

**Turning it on** is one checkbox on a saved server: **Options → Use mosh instead of SSH,
when it is available**. It is a preference and never a requirement — see *When it cannot be
used* below.

**What the server needs.** Two things, and both are outside the app:

1. `mosh-server` installed on the host (`apt install mosh-server` and it is done).
2. **UDP 60000–61005 open to your device — all the way through.** That means the cloud
   provider's security list *and* the host's own firewall. Cloud images commonly ship a
   ruleset that allows TCP 22 and rejects everything else, and opening the port in the
   provider's console alone is not enough.

**When it cannot be used, you get SSH, and you are told why.** If `mosh-server` is missing,
the port is blocked, or your own network will not carry UDP, the session opens over SSH
instead and says so. It never leaves you with an empty terminal.

**Knowing which one you have.** The session title and the notification both say the transport
in use — `Test · mosh` or `Test · ssh`. That is the transport that actually connected, not
the one that was asked for, which is what makes the interesting case visible: a server card
that says *mosh* next to a session that says *· ssh* has told you the fallback happened,
without any extra state.

**Switching from a running session.** **⋮ → Connection → Reconnect using mosh** (or *using
SSH*), available on SSH sessions. It opens a new session over the other protocol and closes
the old one — the two are separate processes, so one cannot be converted into the other. The
server's saved preference moves with it, so the next tap reverses it.

**Over Tailscale and other overlays, mosh usually just works.** The traffic travels inside a
connection the phone already opened, so a server's own firewall never sees it. Over a public
IP it has to be open, and on a phone behind carrier NAT it may not be — see below.

**If a session hangs and then reports that nothing arrived,** the client never received a
single UDP packet back from the server. Which direction dropped is not something the client
can see — the outbound packet may have arrived and the reply been lost on the way back — so
check both:

- UDP 60000–61005 is not open **to** the server, so the outbound packet never arrived, or
- the path back **from** the server is blocked — the cloud provider's firewalls are
  separate inbound and outbound, and a reply to a UDP flow the phone opened can be dropped
  by carrier NAT on mobile data.

SSH works in either case; only mosh needs the UDP. To check the host side:

```sh
sudo iptables -L INPUT -n --line-numbers | grep -E '60000|REJECT'
```

A catch-all `REJECT` with no UDP rule above it is the usual finding. Oracle and other cloud
images ship one.

## SFTP

**SFTP** is a home-screen tool: **Tools → 🔑 SSH → Browse files**. It is not a terminal command, and
it does not need a distribution installed.

RedTerm speaks SFTP directly over the bundled OpenSSH client, so browsing a remote server
needs nothing installed and no separate `sftp` binary.

1. Tap **SSH** on the home screen
2. Tap **Browse files** on a saved server
3. The full file manager opens, pointed at that server's home directory

From there it works like the file manager inside a distribution — navigate, download,
upload, rename, delete, create folders, search — and adds what only a remote filesystem has:
**Permissions** (chmod), **Create symlink**, and free space in the folder details. Search
descends into subdirectories, which the local browser does only one level at a time.

Transfer progress is reported in **bytes**, not a percentage, because the chunking happens
on this side of the connection and a percentage would be a guess.

The connection is kept open for as long as the browser is, which is both the latency you want
and the reason a key is not asked about again for every folder listing. If it does drop, it is
retried once on a fresh connection — an idle timeout is otherwise indistinguishable from a
broken path.

**Keys.** A passphrase-protected key is asked about once per key, and the answer is remembered
for the session, so you are not nagged on every listing. A server with no key bound is offered
every key on the device, newest first, tried one at a time — because `SSH_ASKPASS` cannot say
which key it is asking about, offering several at once would answer one key's question with
another key's phrase. A device with no key at all says so up front rather than failing on the
first folder, because the SFTP stream has no terminal to prompt on.

## SFTP transfers and scheduled jobs

Beyond one-off browsing, a saved SSH connection can be put to work:

- **Transfer queue** — a server's file transfers can be enqueued as a parallel,
  resumable list, reached from the SFTP browser's menu; a failed transfer
  resumes where it left off rather than starting over.
- **Scheduled transfers** — the connection can run a file-transfer command on a
  schedule, set under **Settings → More tools → Scheduled jobs**; a failed job
  retries with backoff and keeps a short run history.
