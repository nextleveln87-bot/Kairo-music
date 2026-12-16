# Kairo Music

**Kairo Music** is an Android music player developed by **Niraj Patil**.
Explore the source, report issues, and get current builds from the project
links below.

- **Website:** https://nextleveln87-bot.github.io/Kairo-music/
- **Downloads:** https://nextleveln87-bot.github.io/Kairo-music/download.html
- **Source and issues:** https://github.com/nextleveln87-bot/Kairo-music
- **Contact:** `[YOUR_EMAIL]` (replace this placeholder before public launch)

The app is built with Kotlin, Jetpack Compose, and Media3. It includes local
library playback, playlists, lyrics, background playback, Android Auto, and
other optional integrations. Availability and behavior depend on device
support and services configured by the user.

## Download and install

Choose the **arm64-v8a** release APK for most modern Android phones. The
**universal** APK is available for compatibility. Download only from the
project's GitHub Releases linked through the website. Android may ask you to
allow your browser or file manager to install an APK; review the installer
prompt and disable that permission afterward if desired.

## Build from source

Use JDK 21 and an Android SDK. See [SETUP.md](SETUP.md) for environment
configuration. The optimized GMS release APK tasks are:

```bash
./gradlew assembleArm64GmsRelease assembleUniversalGmsRelease
```

GitHub Actions runs release compilation and validates the merged manifest and
DEX Application class before uploading build artifacts. Public Releases are
created from version tags.

## License and required source attribution

Kairo Music is a modified GPL-3.0 fork of the
[Echo Music](https://github.com/EchoMusicApp/Echo-Music) Android project.
Upstream source and copyright notices are retained; Kairo-specific changes
are distributed under GPL-3.0 as well. This attribution is required and is
not an endorsement or affiliation. See [LICENSE](LICENSE) and file headers
for applicable notices.

Other upstream project credits and their specific contributions are retained
in the source attribution record. Do not remove copyright notices, licenses,
or legally required attribution when modifying or redistributing this
software.
