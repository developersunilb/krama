# web/ — approved web reference (reserved)

## What belongs here

The approved KRAMA web implementation (HTML, CSS, JavaScript and assets) is intended to live in
this folder **unchanged**, as the visual reference for the native Android app.

## Current status: not supplied

The original web artifact was **not available** when this branch was created:

* it is not committed in this repository,
* no download URL was provided in the task, and
* no source bundle was uploaded to the workspace.

To avoid inventing a replacement, this folder intentionally contains only this note. The Android
redesign in `feature/krama-v2-web-design-sync` is an original native interpretation of the product
identity (warm cream + sage, serif voice, circular timer ring, Start/End builder rail), as permitted
by the “Creative Redesign Is Explicitly Allowed” direction.

## How to use it once supplied

1. Drop the original files under `web/` without editing them.
2. Inspect `web/**/*.css` (and any design tokens) for exact colours, fonts, radii and spacing.
3. Update `../ANDROID_WEB_DESIGN_MAPPING.md` and `app/.../ui/theme/Theme.kt` to match those values.
4. Re-run the tests and rebuild (see `../TEST_REPORT.md`).

No web build system or runtime dependency is added here — these files are reference material only.
