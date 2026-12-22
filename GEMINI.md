# Miyorare Sparkle — Project Rules

1. **Protected Brand & Package Identity:**
   - NEVER overwrite the release app name (`"Miyorare Sparkle"`) or debug app name (`"Miyorare Sparkle Beta"`).
   - NEVER overwrite the release `applicationId` (`com.patola7.miyoraresparkle`) or debug `applicationIdSuffix` (`.debug`).
   - NEVER overwrite our custom launcher icons in `app/src/main/res`, `app/src/debug/res`, or `app/src/release/res`.
   - NEVER overwrite or delete our custom GitHub Actions workflows: `.github/workflows/main-build.yml` ("Amain") and `.github/workflows/amain2-apk-build.yml` ("Amain2 APK Build").
   - **Splash Screen & Branding:** Preserve the custom `sparkle_splash` image used on the startup splash screen (`windowSplashScreenAnimatedIcon`) and across the app UI (About screen, menus, etc.). Never revert or overwrite it with the original purple flower logo from upstream.

2. **Upstream Sync Strategy (`https://github.com/Noirero/Miyorare`):**
   - When asked to bring features or fixes from `upstream` (`https://github.com/Noirero/Miyorare`), NEVER perform a raw `git merge` that overwrites our custom UI, workflows, icons, or package IDs.
   - Instead, inspect the target upstream commit(s) and cleanly adapt/port the specific functionality into our existing codebase.

3. **Permanently Removed Features:**
   - **Manga Showcase (Explore):** The "Manga Showcase" feature in Explore has been completely removed from the codebase and must remain permanently deleted. NEVER restore or re-add it during future upstream merges or UI updates.
   - **Preset Modern Visual Themes:** The 6 preset Modern visual themes ("Miyorare", "Sakura", "Violet", "Cyan", "Emerald", and "Amber") and their background assets have been permanently deleted, leaving ONLY "Custom" as the sole and default Modern visual theme (with Colour palette = "Match theme", Use colors from background = false, and Custom accent = #000000 on fresh installs). NEVER restore or re-add them during future upstream merges.

