#!/usr/bin/env node
// Builds a throwaway library fixture with long recordings so audiobook conversion takes long
// enough to watch the queue progress. Usage: node scripts/ux-fixture.mjs <target-dir>
import { execFileSync } from "node:child_process";
import { mkdirSync, statSync, writeFileSync } from "node:fs";
import { join } from "node:path";

const target = process.argv[2];
if (!target) {
  console.error("usage: node scripts/ux-fixture.mjs <target-dir>");
  process.exit(2);
}
mkdirSync(join(target, "library"), { recursive: true });

// One long audiobook recording (~40 min of quiet tone) so the split + encode is visible.
const baseName = "Long Narrator - Das Grosse Buch";
const long = join(target, "library", `${baseName}.m4a`);
execFileSync("ffmpeg", [
  "-hide_banner", "-loglevel", "error", "-n",
  "-f", "lavfi", "-i", "sine=frequency=220:duration=2400",
  "-c:a", "aac", "-b:a", "128k", long,
]);
const tracks = [{
  id: "0000000000000001",
  title: "Das Grosse Buch",
  artist: "Long Narrator",
  album: "Das Grosse Buch",
  genre: "Audiobook",
  audiobookChapter: true,
  durationMs: 2_400_000,
  recordedAtEpochMs: Date.now(),
  baseName,
  files: { m4a: `${baseName}.m4a` },
  sizeBytes: statSync(long).size,
  status: "ready",
}];

writeFileSync(join(target, "library.json"), JSON.stringify(tracks, null, 2), { flag: "wx" });
console.log(`fixture ready in ${target}`);
