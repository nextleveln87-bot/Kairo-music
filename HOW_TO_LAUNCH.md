# Kairo Music launch checklist

## Files changed or added

- `app/build.gradle.kts` — Android namespace and application ID.
- `app/src/main/res/values/strings.xml` — app name and English UI labels.
- `app/src/main/res/values/app_name.xml` — removed after moving the resource into `strings.xml`.
- `app/src/main/res/values/echo_strings.xml` and `app/src/main/res/values/updater_strings.xml` — English product labels.
- `app/src/main/kotlin/echo/music/iad1tya/GeneratedResourceAliases.kt` — keeps existing source references compiling against the new generated namespace.
- `app/src/main/kotlin/echo/music/iad1tya/UpdateChecker.kt` — checks the public GitHub version file and presents the update dialog.
- `app/src/main/kotlin/com/music/echo/MainActivity.kt` — starts the update check and updates the home title.
- `app/src/main/kotlin/com/music/echo/echomusic/AudioDeviceBottomSheet.kt` — desktop discovery label.
- `app/src/main/kotlin/com/music/echo/ui/screens/WelcomeDialog.kt` and `SettingDialoge.kt` — visible product labels.
- `app/src/main/kotlin/com/music/echo/ui/screens/wrapped/WrappedShareHelper.kt`, `WrappedScreen.kt`, `WrappedAnalytics.kt`, `EchoWrappedViewModel.kt`, `WrappedShareEditor.kt`, and `WrappedShareCard.kt` — visible Kairo Music labels in Wrapped screens and sharing.
- `app/src/main/kotlin/com/music/echo/ui/screens/settings/DiscordSettings.kt`, `EchoConnectSettingsScreen.kt`, `DiscordExperimental.kt`, `AboutScreen.kt`, `SearchableSettings.kt`, and `PlayerSettings.kt` — settings and integration labels.
- `app/src/main/kotlin/com/music/echo/utils/DiscordRPC.kt` — default activity button label.
- `website/version.json` — version information consumed by the app.
- `website/index.html` — public landing page and ad-slot placeholders.
- `website/privacy.html` — privacy policy template.
- `HOW_TO_LAUNCH.md` — this checklist.

## Before release

- [ ] Replace `YOUR_GITHUB_RELEASE_APK_URL` in `website/index.html` with the direct APK URL from your GitHub Release.
- [ ] Replace `YOUR_CONTACT_EMAIL` in `website/privacy.html` with a monitored address and make sure the policy matches the app’s actual data, analytics, permissions, and ad-provider practices.
- [ ] `website/version.json` starts synchronized with app version code `173` and name `1.4.12`. When you publish version code `174`, update `latestVersionCode` to `174` and set the matching `latestVersionName`.
- [ ] Set `latestVersionName` and ensure `downloadPage` points to the release/download page you want the app to open.
- [ ] Confirm OAuth/Firebase providers are registered for package ID `com.custom.musicplayer` before distributing. The source authentication flows were left unchanged, but providers may bind credentials or redirects to the old package ID.
- [ ] Update translated resource copies before distributing in those locales; the product-name substitutions in this change cover the default English strings and visible English labels.
- [ ] Preserve the repository's GPL-3.0 license and attribution when publishing this derivative.
- [ ] Configure a release signing key in Android Studio. Keep the keystore and passwords private and backed up; do not commit them to GitHub.

## Sign and publish the APK

1. Open the project in Android Studio and allow it to sync.
2. Select **Build → Generate Signed Bundle / APK… → APK**.
3. Create or select your release keystore, key alias, and passwords. Store these securely; use the same signing key for future updates.
4. Choose the release build variant and finish the wizard. Locate the generated signed APK from Android Studio’s completion dialog.
5. Test-install the APK on a device and verify playback, permissions, and sign-in integrations.
6. On GitHub, create a Release with a version tag and upload the signed APK. Copy the release asset URL.
7. Update the download link and version metadata in `website/index.html` and `website/version.json`, commit, and push those changes.

## Deploy `/website` to Vercel

1. Import the GitHub repository in Vercel.
2. Set **Root Directory** to `website` and select the **Other** framework preset. No build command is needed for these static HTML files.
3. Deploy and verify the home page, privacy page, and `/version.json` are publicly reachable over HTTPS.
4. Confirm the deployed JSON has the same version code/name and download page intended for the release.
5. The app reads version metadata directly from `https://raw.githubusercontent.com/nextleveln87-bot/Kairo-music/main/website/version.json`; update that file in the repository when publishing newer versions.

## Connect Adsterra or Monetag

1. Apply to the chosen ad network using the live site and a real, complete privacy policy.
2. Add the network’s site verification and consent requirements, if provided.
3. After approval, copy the exact ad unit code from the network dashboard.
4. Put the top ad code in the comment-marked area immediately after `ad-slot-top`, and the second unit after `ad-slot-bottom` in `website/index.html`.
5. Follow the provider’s consent, placement, and disclosure rules. Test on desktop and mobile, and do not add scripts from untrusted sources.
