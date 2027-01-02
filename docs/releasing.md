# Releasing the desktop app

## Local packaging

Build on the target OS with JDK 25 including `jmods` (CI uses Zulu). Linux also needs
Bun and pnpm for the [GNOME extension](development.md#typescript-workspace) and
`rpmbuild` for RPM packages. On Debian or Ubuntu, install it with `sudo apt install rpm`.

```bash
./gradlew :app:packageCurrentOS
./gradlew :app:packageCurrentOS -PappVersion=0.1.2-beta.1
```

The first command uses the source version. The second builds an example Dev version.
[Packaging tasks](../build-logic/src/main/kotlin/azkar-packaging.gradle.kts) replace the
current platform's staging directory under `build/installers/<platform>/` with installers,
update metadata and `SHA256SUMS`.

| Platform | Artifacts | Update path |
| --- | --- | --- |
| `linux-x64` | DEB, RPM, AppImage | Signed APT or DNF repositories for packages, Nucleus for AppImage |
| `windows-x64` | NSIS EXE | Nucleus downloads the installer after approval |
| `macos-x64`, `macos-arm64` | DMG and ZIP per architecture | Install from DMG, replace from ZIP through Nucleus |

The [release merger](../.github/scripts/release/merge_nucleus_release.py) checks all eight
filenames, versions, channels, manifest entries, sizes and SHA-512 hashes. Linux packages
use `~beta.N` internally so Dev sorts below the corresponding Stable release. Both
channels share an application identity and data directory. Switching to an older
binary leaves database migrations in place.

When checking [native versions and filenames](../build-logic/src/main/kotlin/azkar/buildlogic/AzkarInstallerPlatform.kt),
expect the Windows filename to end in `-nsis.exe` and the macOS bundle major version to
be one higher than the app's. The artifact names keep the full app version.

DEB and RPM [register the GNOME extension system-wide](../app/packaging/linux/gnomeExtension/scripts/gnome-extension-after-install.sh).
The [AppImage](../app/src/linux/kotlin/com/azkar/ui/shell/GnomePrayerExtensionInstall.kt)
can provision a user copy when no system extension is present. If GNOME has yet to
discover the extension, sign out and back in, then launch Azkar.

Packaging runs `./gradlew :app:smokeTestPackagedRuntime`. Run it separately to test the
bundled runtime with a fresh temporary database. If it fails or times out after 90 seconds,
inspect `app/build/reports/packaging/smoke-test.log`. Use the [installed release checklist](release-validation.md)
for real installations, updates, login and tray behavior.

## Dev releases

The [Release workflow](../.github/workflows/release.yml) checks the default branch
`dev` at minutes 8 and 38 of each hour (UTC). After the first Dev release, scheduled
publication requires six hours since the last published Dev release, a revision ahead
of its tag and changes to [app or installer inputs](../.github/scripts/release/metadata.py).
Manual dispatch bypasses the wait and keeps the same change checks.

```bash
gh workflow run release.yml --ref dev
```

Dev versions use the next patch after Stable and a sequential `-beta.N` suffix.
Published releases, drafts and existing tags reserve numbers. Dev and Stable runs
share a queue because both deploy the same site.

## Stable releases

1. Update `defaultAppVersion` in [app/build.gradle.kts](../app/build.gradle.kts) through
   the [PR workflow](ci.md). Build and install candidates from the committed source.
2. Complete [installed release validation](release-validation.md), commit the evidence
   separately and promote the reviewed changes to `production`.
3. From the intended production commit, verify the evidence and push an annotated
   `vMAJOR.MINOR.PATCH` tag matching the source version. Replace the example version below.

```bash
python3 -B .github/scripts/release/check_release_validation.py
git tag -a v0.1.2 -m "Azkar 0.1.2"
git push origin v0.1.2
```

Preparation checks production ancestry and installed evidence before packaging.
Gradle checks that the tag, source version and package version agree.
The release tag ruleset blocks updates and deletions of `v*` tags, including for
administrators. Verify the commit before pushing. If a published version needs a
correction, release a new version.

## Signed Linux repositories

- Restrict the `linux-signing` GitHub environment to `dev` and `v*` tags. Restrict tag
  creation to trusted maintainers. The `publish` job uses environment secrets
  `LINUX_REPO_SIGNING_KEY` (ASCII-armored private key) and `LINUX_REPO_SIGNING_PASSPHRASE`.
- Back up the private key and passphrase outside Git before rotation. The
  [signing script](../.github/scripts/release/repository-site.sh) checks the fingerprint
  against the [pinned public key](../.github/keys/azkar-repository.asc) and tests signing.
  When migrating from repository secrets, verify the environment key and finish older
  runs before removing the repository copies. Avoid rerunning old workflow definitions.
- Set the Pages source to **GitHub Actions** and allow `dev` and `v*` in the
  `github-pages` environment. Only the deployment job needs `pages: write` and
  `id-token: write`.
- The site serves the [public key](https://jamhour1g.github.io/Azkar-App/keys/azkar-repo.asc)
  and the newest DEB/RPM pair for each published channel. Signed metadata covers package
  checksums. Historical assets remain on GitHub Releases. Linux repository signatures
  make no guarantee about Windows signing or macOS notarization.

## Publication and recovery

Source validation, native packaging and [gallery capture](development.md#gallery-images)
run in parallel. After all three pass, publication prepares a draft and a fresh signed
site. It checks the Pages archive before deployment, verifies live files against the
build checksums, then compares draft asset names and SHA-256 digests before publishing.

- **Failure after deployment** — The site may already serve the new packages. Check
  the live `<channel>-version.txt` marker, the failed file and the draft assets.
  Remove stale draft assets before retrying. Never overwrite a published version.
- **Artifacts available** — Rerun failed jobs on the original run to resume the draft.
  For a scheduled Dev run where only finalization failed, the next eligible schedule
  [retries once](../.github/scripts/release/recover_finalize.py) while the checksum
  artifact is available. After another failure or artifact expiry it holds that commit.
- **Rebuild needed** — Inspect the failed step before dispatching Dev manually. A fresh
  build selects a new number if a tag or draft reserves the previous one. For Stable,
  inspect the draft and confirm the tag is still unpublished before rebuilding.

For workflow changes, run the [local script tests and lint](ci.md#local-checks).
Local `act` rehearsals skip artifact uploads and block publication.
