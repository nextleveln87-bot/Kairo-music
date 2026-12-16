# Kairo Music production checklist

## Release build

- [ ] Add the four GitHub Actions repository secrets below before making a public release. `KEYSTORE_FILE` must be the Base64-encoded contents of a JKS keystore.
- [ ] Keep a secure backup of that keystore and its passwords. Losing the signing key prevents signed updates for this application ID.
- [ ] Verify `app/build.gradle.kts` `versionCode` and `versionName`, and synchronize `docs/version.json`.
- [ ] Push to `main` and verify the **Build Kairo Music Release APKs** workflow is green. It builds arm64-v8a and universal GMS Release APKs, checks package metadata and the Application class in the merged manifest and DEX, then uploads both artifacts.
- [ ] Push a `v*` tag to publish a GitHub Release with both APKs, or dispatch **Publish Kairo Music Release** with an existing tag.
- [ ] Verify both release assets are present and that the download page links to them.

### GitHub Actions secrets

| Secret | Value |
| --- | --- |
| `KEYSTORE_FILE` | Base64-encoded JKS keystore file contents |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Signing key alias |
| `KEY_PASSWORD` | Signing key password |

If these secrets are incomplete, CI creates a temporary signing key so validation builds can run. Such APKs are not suitable for stable public distribution or future signed updates. Configure the permanent secrets before release.

## GitHub Pages website

The static website is in `/docs`. Configure repository **Settings → Pages** to deploy from branch `main`, folder `/docs`. Its public address is:

`https://nextleveln87-bot.github.io/Kairo-music/`

The download page reads `docs/version.json`, which must use the exact app `versionCode` and `versionName`. The current release asset names are `Kairo-Music-v<version>-arm64.apk` and `Kairo-Music-v<version>-universal.apk`. The privacy and contact pages contain `[YOUR_EMAIL]`; replace it with a monitored address before launch.

## Advertising

Ad containers are labeled in `docs/index.html` and `docs/download.html` with `AD_SLOT_TOP`, `AD_SLOT_MID`, and `AD_SLOT_BOTTOM` comments and visible “Advertisement” labels. Add provider scripts only after approval, include required consent and disclosures, and update `docs/privacy-policy.html` and `docs/ads.txt` with accurate provider details.

## Source and attribution

The project retains its GPL-3.0 license and required source attribution. Review `LICENSE` and `README.md` before redistributing modified builds.
