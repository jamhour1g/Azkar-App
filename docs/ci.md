# CI

The branch flow is **feature PRs → `dev` → `production`**. Both long-lived branches
require PRs and successful checks, including for administrators; no reviewer approval
count is required for the solo-maintainer workflow.

| PR target | Required status | Work |
|---|---|---|
| `dev` | `Azkar CI / Linux` | Linux build/tests/static analysis, packaged-runtime smoke test, release-script self-tests, TypeScript workspace and Chromium checks |
| `production` | Both `Azkar CI / Linux` and `Azkar CI / Installers` | Above plus Windows, Intel/ARM macOS, all eight installers and merged asset validation |

## Repository Actions policy

GitHub [blocks `pull_request_target` by default in public repositories](https://docs.github.com/en/actions/reference/security/securely-using-pull_request_target#default-policy-for-pull_request_target).
A blocked run fails at startup before authorization can publish a status.
A repository administrator must configure [Actions policies](https://docs.github.com/en/actions/how-tos/administer/control-workflow-execution)
under **Settings → Actions → Policies**.

1. Create an **Active** policy targeting only the exact workflow path
   `.github/workflows/ci.yml`. Leave Release and all other workflows outside its scope.
2. Under **Restrict events**, allow only `pull_request_target` and `workflow_dispatch`.
   The latter keeps reviewed contributor runs available.
3. Restrict actors to the repository owner (`jamhour1g`). Keep fork approval,
   token permissions, checkout protections and required statuses unchanged.

For an existing blocked PR, use the owner dispatch below on `dev` after reviewing
the current head. This also works before the policy is installed. After activation,
open or reopen an owner PR from this repository and verify the automatic run in
Actions and the required statuses on the PR head. Check **Policy insights** for
blocks. A workflow edit alone cannot change the repository policy.

## Contributor approval

Anyone can open or update a PR. Owner-triggered events on the owner's same-repository PRs run automatically on open, reopen, new commits, and base-branch changes.
Title and description edits leave any active run in progress. Forks and other authors'
PRs start **no CI runners** until the owner reviews and manually dispatches CI with
both the PR number and its full current head SHA. A new commit requires fresh approval.

After reviewing the code, obtain the SHA and start the trusted default-branch workflow:

```bash
gh pr view 123 --json headRefOid --jq .headRefOid
gh workflow run ci.yml --ref dev -f pr_number=123 -f reviewed_sha=<full-reviewed-SHA>
```

The GitHub Actions “Run workflow” UI exposes the same inputs. Select `dev`, the default
branch, rather than a contributor's branch. The dispatch must be performed by the
repository owner. Retargeted PRs also need a fresh run. To rehearse workflow changes, the owner can
manually select their own same-repository PR branch; its branch and commit must match
the PR exactly. Contributor approvals must always use the trusted default branch.
Add `-f profile_gradle=true` to collect Linux build task timings in the
`linux-gradle-profile` artifact.
Use `-f validate_installers=true` for a full four-runner rehearsal of a dev PR.

For an owner-reviewed documentation-only PR targeting `dev`, the owner can set
`skip_checks=true` to skip the build and site checks:

```bash
gh workflow run ci.yml --ref dev \
  -f pr_number=123 \
  -f reviewed_sha=<full-reviewed-SHA> \
  -f skip_checks=true
```

The trusted authorization job confirms the PR is still open at that exact head and targets `dev`,
then permits the skip only when every changed path is `README.md`, a Markdown file under
`docs/`, or the bundled seed-data notice. Renames check both the old and new paths. The
returned file count must match the PR's changed-file count, and PRs exceeding the API's
3,000-file limit cannot skip checks. It reports the required `Azkar CI / Linux`
status on the reviewed commit without starting build jobs. Production PRs and PRs that
change code or other files cannot use this option. A new commit needs a fresh owner review
and dispatch.

The `pull_request_target` trigger uses trusted base-branch workflow definitions. Its
owner-only authorization job never checks out PR code. It resolves the live PR through
the API and marks the reviewed head pending. It calls the local reusable workflow
`ci-build.yml` from the same trusted revision with only `contents: read` and
explicit inputs. The call passes no secrets. The reusable workflow shares the
caller’s event context, so keep its jobs free of environments, write permissions
and secret inheritance. Only the four job conclusions return to the reporter
through a separate job with no token permissions or checkout.

Build jobs check out GitHub's
PR merge revision and verify both parents match the approved head and selected base.
This catches PR/base races before executing code. Contributors cannot bypass approval
by editing the CI YAML in their PR.

Build jobs use read-only repository permissions, no publishing secrets, and checkout
with `persist-credentials: false`. TypeScript, Chromium, and release-script checks share a runner
alongside the Linux Gradle build. The required `Azkar CI / Linux` status combines both jobs and
accounts for the documentation and site-only cases. CI uses read-only cache tokens on both triggers, and the Linux
build uses the same enhanced Gradle cache provider as Release. Gradle can restore
previous cache entries when a build file or dependency changes. On the default `dev`
branch, Release validation caches the packaging JDK probe and each packaging job saves
its Gradle dependencies. Screenshots and release tags restore caches read-only.

The reporting runner checks out its script from the commit that defines the trusted workflow
and writes the required statuses to the reviewed head from job results. A changed head, base revision, or target branch
cannot receive a successful status from that run. If the base moves after the status
is posted, GitHub branch protection must require the branch to be up to date before merging.
Manual workflow job checks alone do not satisfy PR branch protection, which is why the
explicit `Azkar CI / …` commit statuses are used.
The reporting job also records the reviewed head/base and each job result in the run summary.

Configure GitHub's **approval for all external contributors** as an additional layer
for fork-authored workflows. Do not grant write access to untrusted contributors;
write access permits pushing workflow code to repository branches. New PR-triggered
workflows must preserve this approval model.

## Installer and runtime checks

Zulu JDK 25 is required because ProGuard needs `jmods`; `verifyJdkShipsJmods` fails early
if they are absent. `smokeTestPackagedRuntime` launches the linked release runtime in
headless mode against a fresh temporary database. It does not test native installation,
tray/login behavior or update replacement. See [installed validation](release-validation.md).

Production PRs build Linux DEB/RPM/AppImage, Windows EXE, and macOS DMG/ZIP on Intel and
Apple Silicon. The merger requires all eight files, matching versions, update metadata,
sizes and SHA-512 hashes. Failed/skipped packaging cannot produce a successful installer
status. Native build reports and installer artifacts are retained briefly for diagnosis.

## Release publication

Dev publication batches merged changes: schedules check every 30 minutes and publish only
when app or installer inputs have changed since the latest published Dev tag and six hours
have passed since that release. Manual dispatch from `dev` bypasses the wait and uses the
same change check. PR checks still run per approved PR.
Stable publication
uses explicit `vMAJOR.MINOR.PATCH` tags on `production` and requires current recorded
installed-release evidence. Stable ancestry and installed-release evidence are checked in
the prepare job before packaging or screenshot runners start. Validation, packaging, and
screenshots then run in parallel, and publication requires all three to pass. Failed release
validation uploads test, Detekt, and shrinking logs for diagnosis. The release queue preserves
waiting runs (up to GitHub's 100-pending-run queue limit); Dev and Stable publication is serialized.

CI and release scripts use Bash and Python's standard library on the Ubuntu runners.
Gradle validation retries Maven Central
HTTP 429 errors after waits of 60, 120 and 240 seconds. In CI, Gradle plugin resolution
checks Google Cloud’s Maven Central mirror before the Gradle Plugin Portal.

Repositories contain only the newest Stable and newest Dev DEB/RPM pair. Publication
builds a fresh signed site from those GitHub release assets, deploys it explicitly with
Pages Actions, verifies every live file against the generated site's checksums, and
compares the GitHub draft's asset names and SHA-256 digests with the build before
publishing. If an old asset remains on a resumed draft, remove it before retrying.
No package binaries are committed to Git.
See [releasing](releasing.md) for secrets and recovery.

Local `act` runs cannot upload artifacts or reach publication: all CI/package uploads
exclude `ACT=true`, and publication exits before any release or repository mutation.
Linux containers do not validate native Windows/macOS behavior.

## Local checks

The [workflow scripts index](../.github/scripts/README.md) lists the CI, release, and test entry points.

Run from the repository root:

```bash
python3 -B -m unittest discover -s .github/scripts/tests
./.github/scripts/ci/check_workflows.sh
```

The linter checks workflow expressions and Bash scripts with actionlint and ShellCheck.
Release runs it during preparation. The script masks the exact `queue: max` and
`cache-mode: read` settings in the lint input until actionlint supports them.

Native multi-platform jobs and Pages deployment must still be validated on GitHub after the new workflow definitions
reach the default branch.

Dev PRs limited to `site/src/` and `site/tests/` run site and release-script checks.
Renames are checked at both paths. Installer validation and Gradle profiling request the full build.

After uploading Pages, publication compares the actual tar file list with the expected site
checksums before deployment. For an eligible scheduled Dev release, a prior failure limited to
finalization on the same commit triggers one retry on the original run while its checksum
artifact is available. After a second failure or artifact expiry, the schedule holds that
revision. The run summary links the original failure. Manual dispatch permits a fresh build.
