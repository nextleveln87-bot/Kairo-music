# Kairo Music

Kairo Music is an open-source Android music player fork built from the
[Echo Music](https://github.com/EchoMusicApp/Echo-Music) project. It keeps the
upstream project's GPL-3.0 license and required notices while adding Kairo
branding, a version checker, and a cloud APK build. Kairo is not affiliated
with Echo Music, YouTube, Google, or Spotify.

The app is written in Kotlin and Jetpack Compose. Its current feature set
includes online music browsing and playback, local media, downloads, synced
lyrics, playlists, podcasts, music recognition, Spotify import, Android Auto,
widgets, and audio customization. These capabilities are inherited from the
upstream codebase; provider and account flows remain the upstream
implementations.

## Download

- **APK builds:** [GitHub Actions](https://github.com/nextleveln87-bot/Kairo-music/actions/workflows/build-apk.yml). Open the latest successful run and download the `kairo-music-universal-gms-debug` artifact.
- **Releases:** [Kairo Music releases](https://github.com/nextleveln87-bot/Kairo-music/releases).
- **Project website:** [Kairo Music](https://pulsemusic.vercel.app/).

The Actions artifact is a debug-signed APK for testing. It is not a Play Store
release or a production signing key.

## Build from source

Use JDK 21 and an Android SDK installation. See [SETUP.md](SETUP.md) for
environment setup and configuration. The universal GMS debug APK task is:

```bash
./gradlew assembleUniversalGmsDebug
```

The GitHub Actions workflow runs this task in the cloud and stores the APK as
an Actions artifact.

## Upstream attribution

Kairo is a fork, not a clean-room reimplementation. The original source,
copyright notices, and GPL-3.0 license are retained. The app's Android namespace is `echo.music.iad1tya` and application ID is
`com.kairomusic.app`; Kotlin source retains the upstream package structure for
compatibility. This package ID is distinct from earlier test APKs, so remove an
older Kairo test build before installing this one.

| Project | Attribution |
| --- | --- |
| [Echo Music](https://github.com/EchoMusicApp/Echo-Music) | Upstream application source, architecture, playback, screens, and provider integrations; licensed under GPL-3.0. |
| [Metrolist](https://github.com/MetrolistGroup/Metrolist) | Foundational inspiration and architecture reference in the upstream project. |
| [Vivi Music](https://github.com/vivizzz007/vivi-music) | Spotify authentication architecture and token recovery in the upstream project. |
| [ArchiveTune](https://github.com/koiverse/ArchiveTune) | UI inspiration credited by the upstream project. |
| [Better Lyrics](https://better-lyrics.boidu.dev/) | Lyrics enhancement and synchronization in the upstream project. |
| [SimpMusic](https://github.com/maxrave-dev/SimpMusic) | Lyrics implementation reference in the upstream project. |
| [Music Recognizer](https://github.com/aleksey-saenko/MusicRecognizer) | Audio recognition reference in the upstream project. |
| [BravePipe](https://github.com/bravepipeproject/BravePipe) | Decryption handling and backup playback engine reference in the upstream project. |

See [LICENSE](LICENSE) and the source headers for license and copyright
details. Kairo-specific modifications are distributed under the same license.
