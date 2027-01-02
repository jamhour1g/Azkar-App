# Development

## Requirements and first run

Install JDK 25 (Zulu in CI) and select it for Gradle in your shell and IDE.
Release shrinking requires a JDK with `jmods`. On Linux, also install Bun and pnpm
for the bundled GNOME extension.

```bash
git clone https://github.com/jamhour1g/Azkar-App.git
cd Azkar-App
./gradlew :app:run
```

On Windows, use `.\gradlew.bat :app:run` in PowerShell. The wrapper downloads Gradle
and dependencies on the first run. Run the commands below from the repository root.

## Testing beside an installed copy

Launch through Gradle. Each module test run gets a fresh home under its own
`build/tmp/test/`. Local desktop runs keep their settings, library, covers, logs
and update cache in `app/build/profiles/<task>/` until you clean the build.
The nested GNOME session uses the run profile. Mock updates use a disposable library.

Gradle launches skip installed-app activation, login registration, background
handoff and real update installation. Use `:app:runMockUpdate` to simulate a restart
and `:app:runGnomePanel` to exercise the extension in a nested session. These
protections apply to Gradle tasks. Opening a packaged launcher directly or running
the main class outside Gradle can use your installed profile.

## Local checks

```bash
./gradlew test
CI=true ./gradlew build
```

Use `test` for the module suites. The CI build also checks formatting and static
analysis. Without `CI`, a local build applies Spotless formatting. In PowerShell,
set `$env:CI = "true"` before running `.\gradlew.bat build`.

See [CI](ci.md) for contributor approval, [logging](logging.md) for diagnostics
and [releasing](releasing.md) for packaging.

## Coverage

Run `./gradlew test deltaCoverage` to compare with `origin/dev`. For a stacked
change, pass `-PcoverageBase=origin/your-parent-branch`. Use the actual base
commit to exclude unrelated changes. Review the changed lines in
`build/reports/coverage-reports/` and the full report for each module at
`<module>/build/reports/jacoco/test/html/index.html`. Linux PR builds publish
both in the `coverage-reports` artifact and compare the merge with its first parent.

### Linux desktop coverage

Install Xvfb, xauth and dbus-daemon. Run the same desktop checks as Linux CI with

```sh
xvfb-run -a ./gradlew test jacocoTestCoverageVerification -Pazkar.desktopSmoke=true
```

Linux CI checks at least 95% line coverage in each module. The extra JVM uses a fresh profile, software rendering and no session bus. It opens
the notification overlay, requests the main window and closes it after the bundled
library has loaded. The app report combines both JVMs. GNOME protocol tests launch
their own private bus. Preview layout checks run without recording images.

## Preview images

Record Compose previews for review when changing the UI.

```bash
./gradlew :app:recordRoborazziJvm -Pazkar.previewScanner=true
```

The opt-in scanner includes private previews in `com.azkar.ui`. Review and commit the
changed WebP files under [app/src/preview/images](../app/src/preview/images/).
The [preview tester](../app/src/test/kotlin/com/azkar/ui/preview/AzkarDesktopPreviewTester.kt)
also checks for unexpected recomposition. CI does not compare images against baselines.
Include before-and-after screenshots or a recording in the [PR](../.github/pull_request_template.md).

Choose a [preview annotation](../app/src/main/kotlin/com/azkar/ui/theme/AzkarPreviewAnnotations.kt)
to match the surface.

- `@AzkarPreview` renders the default English light theme. Use `@AzkarDarkPreview`,
  `@AzkarArabicPreview`, `@AzkarCompactPreview` or `@AzkarMediumPreview` for a single variant.
- `@AzkarVariantsPreview` covers light and dark themes, English and Arabic, and portrait
  and landscape layouts. `@AzkarComponentVariantsPreview` and `@AzkarControlVariantsPreview`
  use smaller canvases for the same eight combinations.

On Linux with GNOME Shell installed, run `./gradlew :app:captureGnomePanelPreviews`
to capture the schedule, actions, pause options and paused state in an isolated session.
Review the [extension previews](../app/packaging/linux/gnomeExtension/previews/) separately.

## Gallery images

```bash
./gradlew :app:captureDownloadScreenshots
```

[Gallery.kt](../app/src/gallery/kotlin/com/azkar/Gallery.kt) renders six scenes in both
themes into `site/public/images/` using [gallery fixtures](../app/src/preview/galleryFixtures/).
The Release workflow publishes these images for the download site and README.

## TypeScript workspace

The download site and GNOME extension share Bun, pnpm, TypeScript, ESLint and Prettier.

```bash
pnpm install --frozen-lockfile --ignore-scripts
bun run check
bun --cwd site --bun playwright install --only-shell chromium
bun run test:browser
```

Install Chromium once before running the browser tests. They build and serve the site
automatically. See [package.json](../package.json) for the workspace commands.

| Command | Purpose |
| --- | --- |
| `bun run dev` | Start Vite at `http://127.0.0.1:5173/` |
| `bun run build` | Install dependencies, render the gallery and build static HTML into `site/build/` |
| `bun run build:site` | Build with existing dependencies and gallery images |
| `bun run preview` | Build and serve the static site |
| `bun run test:site` | Run the site's Vitest unit tests |
| `pnpm --filter azkar-gnome-extension run check` | Check just the GNOME extension |

## Mock app updates

```bash
./gradlew :app:runMockUpdate
./gradlew :app:runMockUpdate --args='download-failed rpm'
```

Open **Settings → Updates** in the temporary profile. The local fixture simulates
download, checksum verification, installation and restart without launching an
installer. Close and rerun to reset. Use `success` (default), `current`, `check-failed`
or `download-failed` as the first argument. On Linux, the second argument selects
`deb` (default), `rpm` or `appimage`. Windows and macOS use their native formats.

## Project layout

| Path | Responsibility |
| --- | --- |
| [app](../app/) | Desktop UI, startup, settings, prayer times and [reminder overlays](notification-overlay.md) |
| [app/assets/icons](../app/assets/icons/) | Packaging icons and shared SVGs for Compose and GNOME |
| [domain](../domain/) | Library models, repository contracts and services |
| [data](../data/) | H2 persistence, schema, repositories and the [bundled library](../data/src/main/resources/db/seed/SEED_DATA_NOTICE.md) |
| [build-logic](../build-logic/) | Shared Gradle conventions and packaging tasks |
| [site](../site/) | Download page, gallery and icons |
