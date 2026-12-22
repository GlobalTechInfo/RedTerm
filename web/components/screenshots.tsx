import Image from "next/image";
import { asset } from "@/lib/site";
import { SectionHeading } from "./section-heading";

const shots = [
  {
    src: "/screenshots/terminal.jpg",
    alt: "RedTerm terminal running a Linux shell with the extra keys row",
    caption: "Full terminal",
  },
  {
    src: "/screenshots/home.jpg",
    alt: "RedTerm home screen listing installed Linux distributions",
    caption: "Distro launcher",
  },
  {
    src: "/screenshots/sessions.jpg",
    alt: "RedTerm session drawer with multiple open sessions",
    caption: "Multi-session",
  },
  {
    src: "/screenshots/settings.jpg",
    alt: "RedTerm settings for themes, fonts and terminal keys",
    caption: "Themes & fonts",
  },
  {
    src: "/screenshots/main.jpg",
    alt: "RedTerm main screen with tools for updates, storage and SSH",
    caption: "Tools",
  },
  {
    src: "/screenshots/notification.jpg",
    alt: "RedTerm foreground service notification controls",
    caption: "Foreground service",
  },
];

export function Screenshots() {
  return (
    <section id="screenshots" className="mx-auto w-full max-w-6xl px-4 py-20 sm:px-6 lg:py-28">
      <SectionHeading kicker="## screenshots" title="See it in action.">
        A terminal that feels native on Android, from the first distro install to a drawer full of
        sessions.
      </SectionHeading>

      <div className="mt-12 grid grid-cols-2 gap-5 sm:gap-6 md:grid-cols-3">
        {shots.map((shot) => (
          <figure
            key={shot.src}
            className="reveal rounded-[1.75rem] border border-line bg-panel p-2 transition-colors hover:border-accent/30"
          >
            <Image
              src={asset(shot.src)}
              alt={shot.alt}
              width={540}
              height={1200}
              className="h-auto w-full rounded-[1.4rem]"
              sizes="(max-width: 640px) 45vw, (max-width: 768px) 30vw, 340px"
            />
            <figcaption className="py-2.5 text-center font-mono text-[11px] text-muted">
              {shot.caption}
            </figcaption>
          </figure>
        ))}
      </div>
    </section>
  );
}
