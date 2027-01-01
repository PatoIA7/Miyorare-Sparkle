# Miyorare Sparkle — Agent Rules

1. **Upstream Sync & Protected Customizations (`Noirero/Miyorare`):**
   - **No Raw Merges:** When porting fixes or features from `upstream`, NEVER run `git merge`. Inspect the target commits and cleanly adapt the code into our codebase.
   - **Never Overwrite Identity & Workflows:** Keep our release app name (`"Miyorare Sparkle"`), debug app name (`"Miyorare Sparkle Beta"`), release `applicationId` (`com.patola7.miyoraresparkle`), debug `applicationIdSuffix` (`.debug`), our custom app launcher icon in `app/src/main/res`, `app/src/debug/res`, and `app/src/release/res`, `sparkle_splash` branding assets, and custom GitHub Actions workflows: `.github/workflows/main-build.yml` ("Amain") and `.github/workflows/amain2-apk-build.yml` ("Amain2 APK Build").
   - **Keep Permanently Deleted:** Never restore the **Manga Showcase** in Explore, the **6 preset Modern visual themes** (keep only `"Custom"`), or **extra language folders** (keep only English `values` and Spanish `values-es`).

2. **Tooling, Git & Release Conventions (Manual Approval Only):**
   - **Commands & No Local Builds:** Use `find` instead of `rg` to search files, and NEVER run local Gradle builds or verification tasks unless explicitly requested.
   - **Manual Git Control & Concise Output:** NEVER run `git commit` or `git push` automatically. Wait for my explicit confirmation; once confirmed, commit and push to `main` and reply ONLY with the modified files and the commit hash.
   - **Commit Format:** When asked to commit, write the title in English using Conventional Commits (`<type>(<scope>): <short description>`, using `feat`, `fix`, `ui`, `perf`, `refactor`, `i18n`, `ci`, or `chore`) plus a concise body (2–3 lines or bullet points) summarizing what changed and why.
   - **Release Notes (Changelog):** When asked to prepare a stable release, review all commits since the previous release tag and generate a clean, categorized changelog (Features, Fixes, UI Improvements) summarizing everything added.

## Surface Style & AMOLED Baseline
- **Mandatory Visual Foundation:** Every new screen, dialog, bottom sheet, floating window, overlay, menu, card, or custom button **must** inherit the user's active **Surface Style** (`Solid`, `Liquid Glass`, or `Luminous Glass`) from `AppSettings` using the app's existing glass/surface helpers—never plain opaque Material 3 defaults.
- **AMOLED Contrast:** Ensure high contrast for all secondary text, links, arrows (`->`), and icons on `#000000` backgrounds without bright outlines.
- **AMOLED Text Contrast Rule:** On AMOLED dark backgrounds (`#000000` / `#121212`), always specify explicit high-contrast text colors (`MaterialTheme.colorScheme.onSurface` or `onSurface.copy(alpha = 0.78f)`) for `Text`, `TextButton`, and selected `FilterChip` labels. Never rely on default unstyled `TextButton` or dark `primary` colors that blend into dark surfaces.

## Project Architecture (Brief Overview)
- **Modules (`settings.gradle`):** `:app`, `:kotatsu-runtime`, and `:kotatsu-runtime-fixture`.
- **Tech Stack (`build.gradle`):** Android Gradle project using Jetpack Compose, Hilt, KSP, Room, Kotlin Parcelize, and Kotlinx Serialization.
- **Runtime Isolation:** `:app` bundles a self-contained `:kotatsu-runtime` APK into `generated/kotatsu-runtime-assets/<sourceSetName>` via `.github/scripts/prepare-bundled-kotatsu-runtime.py` without adding parser classes to `:app`'s classpath (`debug` uses debug-signed runtime; `preview` and `release` use release-signed runtime).
- **Source Layout:** `app/src/main` contains `aidl/`, `assets/`, `java/`, `kotlin/`, `res/`, and `AndroidManifest.xml`. Supporting directories include `browser-auth-helper/`, `compatibility/`, `extensions/`, `docs/`, and `.github/workflows/`.
