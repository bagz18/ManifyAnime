---
name: manify-android
description: Develop the native Kotlin Manify Anime app in Termux, its Android media player, profile, community, API integration, layout, signing and APK release checks.
---
# Manify Anime

Work in ~/ManifyAnime. Preserve com.zax.manifyanime, signing/manify.p12, the signing password, user progress, saved episodes and existing builds. Never include signing material in archives. Increase versionCode for updates. Publish to production channels only when requested.

## Architecture
MainActivity.kt owns native screens and window insets. Apply the maximum occupied bottom inset for navigation and IME outside the content and bottom bar. Keep the Android 8–10 fallback compatible with system window fitting. Browse.kt provides the compact three-or-more poster grid and asymmetric spotlight. Use Manify's warm neutral or dark background, Plus Jakarta Sans, red-orange active states, 48 dp actions and consistent gutters. Preserve the order of home, detail with episode list, then stream with episode comments. Artwork.kt migrates offline data from v0.1 only. Never load untrusted code there.

Library.kt owns history and saved anime. Community.kt owns profile, chat, rankings and comments. Keep verified Google email read-only. Count paid Plus transactions once per order. Never count giveaways received, pending orders or free admin awards as purchases. Player.kt handles native playback, quality selection and watch party sync. Bridge.java handles HTTPS, auth callbacks, Keystore sessions and entitled media access. Do not embed server secrets, bypass guest quotas or send messages during tests.

## Data and verification
Read existing /keiplay/v1 schemas. Catalog search uses q. Normalize anime_id and id. Keep server WIB release estimates without reapplying subtitle delay. Respect the data boundary between guest history and account history.

Use bootstrap.sh, build.sh, verify.sh and tests/run.sh. Record checks and unverified scenarios in AUDIT.md. Check Android package, signature certificate continuity, permissions, layout unit tests and archive exclusions. Android device tests of navbar insets, OAuth return, video, account edits, group sync and navigation are distinct from JVM or server tests. Keep unverified status explicit. Release to Download using a new versioned filename.
