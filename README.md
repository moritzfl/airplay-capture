<div align="center">
  <img src="docs/images/logo.png" alt="AirPlay Capture logo" width="128" />

  # AirPlay Capture

  **Record AirPlay audio as individual files with cover art and metadata.**

  Runs as a **Synology package (.spk)**, in **Docker**, or as a single **jar** on macOS, Linux and Windows.

  [Synology SPK](#synology-nas-spk) · [Docker](#docker) · [macOS, Linux, Windows](#macos-linux-and-windows) · [Using it](#using-it) · [License](#license)

  [![CI](https://github.com/moritzfl/airplay-capture/actions/workflows/ci.yml/badge.svg)](https://github.com/moritzfl/airplay-capture/actions/workflows/ci.yml)
</div>

![The library while a track is being recorded](docs/images/library.png)

## What it does

Start playback on your iPhone, iPad or Mac and pick **AirPlay Capture** in the AirPlay menu.
Every song lands in your library as `Artist - Title.m4a` (and optionally `.mp3` or lossless
`.alac`), with cover art, title, artist, album, genre and track number — ready for MP3 players,
Toniebox, Audiobookshelf and friends.

- **One file per track**, split automatically from AirPlay metadata, with a silence/timeout fallback.
- **Lossless capture**: the original ALAC frames are kept; ffmpeg exports AAC, MP3 or ALAC.
- **Audiobooks**: detected chapters can be turned into a single chaptered **`.m4b`**, with a preview
  of every cut before you create it.
- **A library that stays usable**: albums and books are one expandable row, groups download as ZIP,
  and re-recorded songs stay visible as separate takes with the best one marked.
- **Cover art and tags completed** from Apple's catalog (Deezer/MusicBrainz as fallback) when the
  sender leaves them out — sender values always win, and this can be turned off.
- **Resilient**: lost packets are requested again, and unrecoverable gaps are marked on the track
  instead of silently shortening it.
- **Works on your phone**: the same web UI adapts to small screens; on Synology it can be added to
  your Home Screen like an app.

## Installation

### Synology NAS (SPK)

Synology packages target **DSM 7.2.1+ with Container Manager** on **x86_64** and **armv8**.
The armv8 package has not yet been tested on a real ARM Synology NAS; Container Manager availability
depends on the model and DSM version. The package contains its Docker images, so the NAS needs no registry access and no
extra port or firewall rule — the UI is served through DSM's own HTTPS port.

1. Download the `x86_64` or `armv8` SPK for your NAS from the
   [Releases page](https://github.com/moritzfl/airplay-capture/releases).
2. In **Package Center → Manual Install**, choose the SPK and install it.
3. Open the **AirPlay Capture** desktop icon and sign in with your DSM account.

Recordings go to **`/volume1/music/airplay-capture`** by default (the default music share); settings
and covers stay in the **`airplay-capture`** shared folder. In the window, **Manage** lets you move
the recordings folder and enable **Open on phones…** (DSM Login Portal), which gives the app its own
address such as `https://<nas>:5001/airplay-capture/`.

Other users need access in **Control Panel → Application Privileges**. Uninstalling keeps the shared
folder and your recordings.

### Docker

For a source build, use Docker with Compose. Both Compose variants store recordings and settings
in `./data`. On Linux, create this directory before first start and make sure the container user
(UID 10001) can write to it. The web UI is published on **port 8080**:

```bash
docker compose up -d --build
# open http://localhost:8080/app/
```

To actually **receive AirPlay**, the container needs **host networking** (mDNS discovery and the
RTP/UDP audio path). Use the host variant on Linux:

```bash
docker compose -f docker-compose.host.yml up -d --build
```

On Docker Desktop for macOS, host networking is an opt-in beta and mDNS is unreliable — run the
[jar](#macos-linux-and-windows) there instead and use Docker for browsing the library.

**Prebuilt images** (linux/amd64 and linux/arm64) are published to `ghcr.io` on every release, so you
don't have to build from source:

```bash
docker run -d --name airplay-capture --network host -v airplay-capture-data:/data \
  ghcr.io/moritzfl/airplay-capture:latest
```

Open `http://localhost:8080/app/` on the Docker host. This command uses a persistent Docker
volume named `airplay-capture-data`. To reuse a Compose library, use `-v "$PWD/data:/data"` instead.
Use `--network host` on Linux to receive AirPlay; replace it with
`-e SERVER_ADDRESS=0.0.0.0 -p 127.0.0.1:8080:8080` if you only want the web UI.

### macOS, Linux and Windows

Every release comes with a ready-to-run **`airplay-capture-<version>.jar`** — nothing has to be
built. It needs **Java 21 or newer** and **ffmpeg** on the computer.

1. **Install Java and ffmpeg**, if they are not there yet:

   | System | Command |
   | --- | --- |
   | macOS ([Homebrew](https://brew.sh)) | `brew install --cask temurin@21` and `brew install ffmpeg` |
   | Debian 13+ / Ubuntu 24.04+ | `sudo apt install openjdk-21-jre ffmpeg` |
   | Windows | `winget install EclipseAdoptium.Temurin.21.JRE` and `winget install Gyan.FFmpeg` |

   Any other Java 21+ works as well, for example the installers from
   [adoptium.net](https://adoptium.net/). `java -version` and `ffmpeg -version` in a new terminal
   show whether both are found.

2. **Download the jar** from the
   [latest release](https://github.com/moritzfl/airplay-capture/releases/latest): the file
   `airplay-capture-<version>.jar` under *Assets*. `release-checksums.txt` next to it holds its
   SHA-256.

3. **Start it** in a terminal, from the folder the jar was saved to:

   ```bash
   java -jar airplay-capture-<version>.jar
   ```

4. **Open <http://localhost:8080/app/>** and pick **AirPlay Capture** in the AirPlay menu of your
   iPhone, iPad or Mac.

The app runs for as long as that terminal stays open; `Ctrl+C` stops it. Good to know:

- **Permissions.** On macOS 15+, allow the terminal under **System Settings → Privacy & Security →
  Local Network**, otherwise the receiver never appears in the AirPlay menu. On Windows, allow Java
  on private networks when the firewall asks.
- **Port.** If port 8080 is taken, the app waits 20 seconds for it and then uses the next free one.
  The terminal prints the address (`ready - open http://localhost:<port>/app/`), and `web-port.txt`
  in the data folder holds it too. `--web-port 9000` picks a port yourself.
- **Other devices.** The UI listens on loopback by default; AirPlay discovery is unaffected.
  For remote access, [set a password](#settings) and put an HTTPS reverse proxy in front of the UI.
  Set `SERVER_SERVLET_SESSION_COOKIE_SECURE=true` when serving HTTPS. If the proxy terminates TLS,
  use `SERVER_FORWARD_HEADERS_STRATEGY=framework` only when the backend accepts requests exclusively
  from that trusted proxy and it replaces incoming forwarded headers. Rate-limit `/login` there.
  `SERVER_ADDRESS` overrides the bind address for a jar or host-networked container.
- **Files.** Recordings go to the `library` subfolder of the data folder:
  `~/Library/Application Support/AirPlayCapture` on macOS, `~/.airplay-capture` on Linux and
  `%APPDATA%\AirPlayCapture` on Windows. `--data <folder>` moves it, for example
  `java -jar airplay-capture-<version>.jar --data ~/airplay-data`.
- **Updating.** Download the newer jar and start that one instead. Recordings and settings live in
  the data folder and stay as they are.
- **Java security.** The jar uses your installed Java runtime. For the
  [Java4Shell fix (CVE-2026-114938)](https://adoptium.net/news/2026/11/temurin-november-2026-cspu-java4shell/),
  update to Eclipse Temurin 21.0.13.1+2 or a newer patched release, or follow your Java vendor's
  advisory. Check your installed build with `java -version`.

Docker Desktop on macOS and Windows cannot receive AirPlay reliably (see [Docker](#docker)), so the
jar is the way to record on those systems. **Windows is untested on a real Windows machine** — the
receiver is plain Java without native libraries, but please report anything that misbehaves.

To build the jar yourself, see [Development](#development).

## Using it

### Record

Play anything in an app that supports AirPlay (Music, Spotify, Audible, Apple Books, …) and choose
**AirPlay Capture** as the output. The card above the library shows the track being recorded with
its cover and progress, and the header says who is playing. Tracks shorter than 3 seconds are
discarded.

### Play and download

The library groups recordings by album (or book). Expand a group to play a track or download exactly
the format you want. ZIPs contain the best takes available in that format. For example,
`ZIP · MP3 · 1 of 2` means only one of the two recordings is available as MP3. Play or download
the current `M4B` directly from the group. The player at the bottom of the window keeps
playing while you move between Library, Settings and Logs. Recording the same song again never
merges files: the **best take** is marked and used for ZIPs and audiobooks, the others stay
available. The search narrows the library by title, artist or album.

### Turn chapters into an audiobook

Open a book group and choose **Create M4B…**:

1. Pick the source recordings (best takes are preselected).
2. Check title and author, or look up an edition in Apple Books / Deezer / MusicBrainz.
3. Choose chapters **from the catalog**, **at pauses**, or **one per recording**.
4. **Preview chapter cuts** to see and hear every boundary before committing.
5. Create the `.m4b` — it keeps chapters and cover, and the source recordings are never deleted.

![Audiobook dialog with a chapter preview](docs/images/audiobook-dialog.png)

Conversions run in the background with live progress in the **Audiobook conversions** card, so you
can keep recording. Finished jobs offer **Download M4B** and **Show in library**; failed jobs keep
their reason visible. Once the newest entry is more than a day old the card folds to a one-line
summary that opens again with a click.

### Use it on your phone

The web UI works on small screens, so you can browse, play and download from your phone.

![The library on a phone](docs/images/mobile.png)

On Synology, open **Manage → Open on phones…** once, then open the address on your phone and use
**Share → Add to Home Screen** for an app-like icon. To leave out DSM's header with your account
name, tap **Open in new tab** (the arrow left of the account name) first and add that tab to the
Home Screen instead.

### Settings

Receiver name, network interface, file formats and bitrates, silence timeout, ffmpeg, lost-packet
recovery, metadata completion and audiobook behaviour are editable in **Settings**, one card per
topic. A bar appears as soon as something is changed; nothing applies until you save it there. The
values are stored in `settings.json` in the data directory. Options for the jar, as arguments or
environment variables (the Docker image reads the environment variables):

| Option | Environment | Default |
| --- | --- | --- |
| `--data <dir>` | `AIRPLAY_CAPTURE_DATA` | macOS: `~/Library/Application Support/AirPlayCapture`, Windows: `%APPDATA%\AirPlayCapture`, Linux: `~/.airplay-capture` |
| `--web-port <port>` | `AIRPLAY_CAPTURE_WEB_PORT` | `8080` |
| – | `AIRPLAY_CAPTURE_WEB_USER` | `recorder` (only used with a password) |
| – | `AIRPLAY_CAPTURE_WEB_PASSWORD` | unset – web UI has no authentication |
| – | `AIRPLAY_CAPTURE_LIBRARY_DIR` | `library` inside the data directory |

**Set a password** if the web port is reachable by others, and keep it on a trusted network — for
example `AIRPLAY_CAPTURE_WEB_PASSWORD=secret java -jar airplay-capture-<version>.jar` on macOS and
Linux; the user name is `recorder`. On Synology, DSM handles sign-in and per-user privileges for
you.

The ffmpeg executable and library location are installation settings, not writable through the
web UI. To change them, stop the app, edit `ffmpegPath` or `libraryDir` in `settings.json`,
and restart. `AIRPLAY_CAPTURE_LIBRARY_DIR` takes precedence when set; for Synology use the package
manager to change the recording folder.

### Updates

Once a day the app asks GitHub whether a newer release exists. When there is one, the header shows
an **Update** notice that leads to **Settings → Updates** with the version and a link to the release
notes and downloads. Updating itself stays manual: install the new SPK, pull the new image or
replace the jar. Turn off **Check for new versions** there if the machine should not contact
GitHub.

### Where files go

| Installation | Recordings | Settings / covers |
| --- | --- | --- |
| Synology SPK | `/volume1/music/airplay-capture` (adjustable) | `airplay-capture` shared folder |
| Docker | `./data/library` | `./data` |
| Jar on macOS | `~/Library/Application Support/AirPlayCapture/library` | `~/Library/Application Support/AirPlayCapture` |
| Jar on Linux | `~/.airplay-capture/library` | `~/.airplay-capture` |
| Jar on Windows | `%APPDATA%\AirPlayCapture\library` | `%APPDATA%\AirPlayCapture` |

## Troubleshooting

**The receiver does not appear in the AirPlay menu.**
Keep the sender and the receiver on the same subnet (mDNS does not cross VLANs without a repeater).
On macOS, grant **Local Network** permission. On a NAS, the log's `listening on <ip> via <interface>`
line must show the LAN address, not a Docker/VPN one; choose it under **Settings → Network interface**
if needed.
With a firewall enabled, allow **IGMP and UDP 5353** for discovery, plus the RTSP port (5002 by
default) and the UDP audio ports.

**A track has gaps or is marked incomplete.**
AirPlay is a real-time stream: the sender decides how long it keeps packets for retransmission. The
receiver reorders packets and requests missing ones for up to 2.5 s by default; unrecoverable holes
are shown as `audio gaps` with the packet count, and a track stopped early is marked `incomplete`.

**No M4A/MP3 was produced.**
Install ffmpeg, or check **Settings → Files → ffmpeg**, which says whether it was found. Without it
the lossless `.caf` capture is kept and the track is marked, so nothing is lost.

**Limits.**
Classic **AirPlay 1 (RAOP)** only — AirPlay 2 features (multi-room, HomePod grouping) are not
implemented, and **one sender at a time** can stream. Record only content you are allowed to record.

---

## Technical details

### Stack

| Layer | Technology |
| --- | --- |
| Runtime | Java 21+, Spring Boot 4.2 |
| UI | Vaadin 25 (server-side, dark Lumo theme), server push |
| Receiver | plain Java: RTSP/RTP, RSA-OAEP + AES-128-CBC, mDNS via JmDNS |
| Capture | lossless ALAC frames muxed into CAF, no native code |
| Export | ffmpeg (AAC, MP3, ALAC) with tags and cover art |

The receiver/recording core has no Spring or Vaadin dependency; the web layer is a thin shell.
`ArchitectureTest` (ArchUnit) enforces this and keeps the packages free of cycles: `raop` feeds
`recording`, which uses `media` and `library`; `ui`, `web` and `config` sit on top.

### How recording works

1. The receiver advertises `_raop._tcp` and accepts the RTSP handshake (ANNOUNCE/SETUP/RECORD).
2. Audio arrives as AES-128-CBC encrypted RTP packets, one ALAC frame per packet. Packets are
   reordered and missing ones are requested again from the sender.
3. DMAP metadata (`minm`, `asar`, `asal`, `asgn`, …), artwork and progress arrive over RTSP and are
   attached to the running track. A metadata change, FLUSH, disconnect or configurable silence
   (default 6 s) closes the track.
4. The ALAC frames are stored in a CAF container (lossless, no native code) and ffmpeg exports the
   configured formats with tags and cover art.

### Formats

| Setting | Output | Notes |
| --- | --- | --- |
| `m4a` | AAC in MP4 | default 192 kbps, plays everywhere Apple does |
| `mp3` | MP3 (LAME VBR or CBR) | VBR quality V0–V9 or a fixed bitrate |
| `alac` | ALAC in MP4 | lossless copy of the received stream |
| `m4b` | AAC audiobook | generated per book, contains chapters and cover |

ZIPs are streamed on demand and contain the best take per duplicate title (`?all=1` includes every
take). Downloads use `Content-Disposition: attachment` with the real filename, so Safari keeps
`.m4b`/`.mp3` instead of deriving an extension from the MIME type.

### Duplicate takes

Re-recording the same track (same title and artist inside one group) never merges files. The best
take is ranked complete before incomplete, then fewer lost packets, then longer, then newer. ZIP
downloads and audiobook assembly use it by default; other takes remain playable and downloadable.

### Dropouts and retransmits

Packets are reordered in a 4096-packet buffer, missing sequence numbers are requested on the control
channel every 150 ms covering every outstanding 64-packet range, and a gap is only accepted after
**Lost-packet recovery** (default 2.5 s) without a retransmit. A longer window recovers more packets
but delays when the damaged region is written; once accepted, late retransmits are ignored and the
hole is filled with silence to keep the timeline intact.

### Metadata completion

AirPlay metadata is not guaranteed: Apple Music usually sends title, artist and album, but genre,
year, track number and artwork are often missing. With **Fill missing tags from Apple's catalog**
enabled, the exporter fills only empty fields, with a strict title/artist match, using Apple first
and Deezer as fallback. Entries touched this way are marked `via apple` / `via deezer`. This runs on
the export thread, so recording is never delayed; disable it if metadata should not leave the
machine.

### Audiobooks

A book starts when a finalized track matches a genre keyword, reports DMAP media kind 8, is confirmed
by a catalog lookup, comes from a known audiobook app, or exceeds the long-track threshold (default
900 s). Further tracks with the same album continue the book even when the sender changes the artist
per chapter. Track numbers order the chapters, otherwise recording order is used.

AirPlay does not transmit chapter marks. Catalog chapter lists are matched by title, artist and total
duration, scaled to the recording and moved into nearby pauses (within 8 s), so a chapter does not
start mid-word. If the catalog differs by more than 15%, the plan falls back to pauses. A clear match
trims an Audible announcement before/after the book. Sender-marked chapters are moved into the
nearest pause (within 3 s); a single long recording can be split at pauses of at least 2.5 s with at
least 5 minutes per chapter.

Lookups are asynchronous and cached (7 days for hits, 12 hours for misses). Apple's catalog is
country-specific and has no chapter data; Deezer albums often contain one track per chapter, and
MusicBrainz releases expose their track list. MusicBrainz asks for a contact in the User-Agent.
Disable the lookup entirely if album/artist should not leave the machine.

By default nothing is assembled automatically: the library offers **Create M4B…** and you review
sources, metadata and the preview. Enable **Create the audiobook automatically when a book ends** to build
the `.m4b` as soon as a book ends; that path keeps the lossless CAF until the book is finished.

### Using recordings with other apps

Point your media app at the recording folder or download files from the Library. AirPlay Capture
does not offer an integration API; its `/api/` routes serve media to the web UI.

### Development

Building from source needs **JDK 21 or newer**; on Windows use `gradlew.bat` instead of `./gradlew`.
Gradle targets Java 21 even when building with a newer JDK.

```bash
./gradlew bootRun             # build and run from source, http://localhost:8080/app/
./gradlew bootJar             # runnable jar in build/libs/airplay-capture-<version>.jar
```

```bash
./gradlew spotlessApply       # format Java sources with prettier-java (needs Node.js)
./gradlew spotlessCheck       # fail on formatting differences, as CI does
./gradlew test                # protocol parsing, CAF writer, end-to-end AirPlay session, package rules
./gradlew vaadinBuildFrontend # rebuild the client bundle after UI changes
```

The end-to-end test acts as an AirPlay sender — RTSP handshake, RSA-OAEP key exchange, encrypted RTP
audio, DMAP metadata and artwork — and verifies the exported file with ffprobe.

`renovate.json` configures dependency update PRs for Gradle, the Gradle wrapper, Docker images,
GitHub Actions and the Prettier tools. Renovate's GitHub App must be installed for this repository;
the config alone does not run it. Renovate updates the pinned Temurin image digests within the
current Java major. When a new LTS is available, update the Temurin images in `Dockerfile` and
`packaging/Dockerfile.runtime` together. Renovate also watches Synology Docker Bridge releases and
proposes the matching commit SHA and version comment in `.github/workflows/release.yml`. Keep
`ref: <commit SHA> # <version>` directly below `repository:` so Renovate can find the pin.

Shared IntelliJ run configurations live in `.run/`: **AirPlay Capture (Spring Boot)**, **(Java)** and
**(bootRun)**. All three need the Gradle build, which copies the Vaadin client bundle into the
runtime classpath.

`scripts/ux-fixture.mjs <dir>` builds a throwaway library with a long recording for exercising the
conversion queue by hand.

### Releases (GitHub Actions)

**CI** tests Java 21 and the Temurin version pinned in the Dockerfiles on every push to `main`
and on pull requests. It also builds the Docker and Synology runtime images without publishing
them (`.github/workflows/ci.yml`).

**Pushing a tag `X.Y.Z`** (for example `1.0.0`, without a `v` prefix) starts the release workflow
(`.github/workflows/release.yml`):

1. Checks that `CHANGELOG.md` has a section for the version, and stops otherwise.
2. Checks that the container images use the latest Java LTS listed by Adoptium, then runs the
   tests on both JDKs again.
3. Builds and pushes Docker images for **linux/amd64 and linux/arm64** to
   `ghcr.io/moritzfl/airplay-capture` with tags `X.Y.Z` and `X.Y`. The `latest` tag only moves when
   the new tag is the highest version tag, so releasing an older patch does not move it backwards.
4. Builds the Synology SPK and the runnable jar and creates a **GitHub Release** with both plus
   SHA-256 checksums. Verify signed build provenance with
   `gh attestation verify <downloaded-file> --repo moritzfl/airplay-capture`. Published Docker
   images include provenance and an SBOM. The release notes are that version's `CHANGELOG.md` section.

The release and the `ghcr.io` package use the workflow's `GITHUB_TOKEN`, so **no secret setup is
required**. Images are published to ghcr.io only.

**Changelog:** `CHANGELOG.md` follows [Keep a Changelog](https://keepachangelog.com/). Add
user-facing changes under `## [Unreleased]` as they land. `node scripts/changelog-section.mjs
<version>` prints the notes a release will get.

**Making a release** (between releases `build.gradle.kts` holds the next version with `-SNAPSHOT`):

1. In `CHANGELOG.md`, rename `## [Unreleased]` to `## [X.Y.Z] - <date>`, add a new empty
   `## [Unreleased]` above it and update the compare links at the bottom.
2. Set `version = "X.Y.Z"` in `build.gradle.kts` and commit both as `chore(release): X.Y.Z`.
3. Tag that commit `X.Y.Z` and push `main` and the tag.
4. Set the next `X.Y.(Z+1)-SNAPSHOT` and commit it as `chore: start X.Y.(Z+1)-SNAPSHOT`.

### Building the Synology SPK

`packaging/` builds the package through the generic
[synology-docker-bridge](https://github.com/moritzfl/synology-docker-bridge) framework, checked out
next to this repository:

```sh
git clone https://github.com/moritzfl/synology-docker-bridge.git ../synology-docker-bridge
./packaging/pack-framework.sh
ARCH=armv8 ./packaging/pack-framework.sh
# or: FRAMEWORK_DIR=/path/to/synology-docker-bridge ./packaging/pack-framework.sh
```

The result is `packaging/dist/airplay-capture-<version>-<arch>.spk`, including both Docker images.
Images, ports, folders, icons and the build command are declared in `packaging/app.json`; the
version comes from `build.gradle.kts` (a `-SNAPSHOT` suffix is dropped, since DSM accepts numeric
versions only). DSM scripts and the bridge configuration come from the framework. See
[packaging/README.md](packaging/README.md) for install, upgrade, troubleshooting and the Virtual DSM
test round.

### Security notes

With `AIRPLAY_CAPTURE_WEB_PASSWORD` set, the web UI and its media routes require Spring Security
form login. Keep the port on a trusted network and do not expose it to the internet. The AirPlay
receiver itself has no authentication, as expected by AirPlay 1 senders.

## License

Apache License 2.0, see [LICENSE](LICENSE).
