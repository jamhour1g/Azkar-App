# Pull request checks

Open feature PRs against `dev`. Promote `dev` to `production` through a PR.
[Release publication](releasing.md) runs separately.

| Target | Required commit statuses |
| --- | --- |
| `dev` | `Azkar CI / Linux` |
| `production` | `Azkar CI / Linux` and `Azkar CI / Installers` |

The Linux status combines two jobs. One runs the Gradle build, static checks, packaged
runtime smoke test and gallery capture. The other checks the TypeScript workspace,
the site in Chromium and the release scripts. Installer checks also build on Windows
and both macOS architectures and validate [all eight artifacts](releasing.md#local-packaging).

## Contributor approval

Owner-triggered events on the owner's same-repository PRs run automatically on open,
reopen, new commits and base changes. Title and description edits leave active runs
alone. For all other PRs, including those from Dependabot and forks, the owner
reviews the changes and dispatches the [CI workflow](../.github/workflows/ci.yml)
from the trusted default branch, `dev`.

Get the current head, review that exact revision, then submit its full SHA.

```bash
gh pr view 123 --json headRefOid --jq .headRefOid
gh workflow run ci.yml --ref dev -f pr_number=123 -f reviewed_sha=FULL_REVIEWED_SHA
```

Replace `123` and `FULL_REVIEWED_SHA` with the PR number and reviewed 40-character SHA.
Review new commits again and rerun CI after retargeting. Only the owner can rehearse
workflow changes on their own same-repository PR branch by using it as `--ref`. The
branch and SHA must match the PR head exactly.

| Optional dispatch input | Effect |
| --- | --- |
| `-f validate_installers=true` | Run the full installer checks on a Dev PR. |
| `-f profile_gradle=true` | Upload Linux task timings as `linux-gradle-profile`. |
| `-f skip_checks=true` | From `dev`, report the required status for a reviewed documentation-only Dev PR without running builds. Incompatible with installer checks. |

[Authorization](../.github/scripts/ci/authorize-pr.sh) checks both names of a rename
and requires a complete file list of at most 3,000 files for either shortcut.

- Documentation skips allow only `README.md`, Markdown under `docs/` and the
  [seed data notice](../data/src/main/resources/db/seed/SEED_DATA_NOTICE.md).
- Dev PRs limited to `site/src/` and `site/tests/` automatically run just the site
  and scripts job. Profiling or installer validation restores the full build.

## Repository Actions policy

For [Actions policies](https://docs.github.com/en/actions/how-tos/administer/control-workflow-execution),
scope the active event policy to `.github/workflows/ci.yml` alone. Allow
`pull_request_target` and `workflow_dispatch` for the repository owner (`jamhour1g`).
Require approval for all external contributors, read-only default permissions and
full commit SHAs for external actions.

The [branch rulesets](https://github.com/jamhour1g/Azkar-App/rules) apply to administrators
too. Both require a PR, resolved review threads and the up-to-date statuses listed
above from GitHub Actions. They block force pushes and deletion. Keep the approval
count at zero so the sole maintainer can merge their own PRs.

If a run is blocked before it posts a status, check **Policy insights** and use the
owner dispatch above after review. Verify automatic runs on an owner PR after policy
changes.

## Dependency updates

On a fork, enable version updates explicitly in **Settings → Advanced Security**.
[Dependabot](../.github/dependabot.yml) checks Gradle, GitHub Actions and the pnpm
workspace weekly. It groups minor and patch updates by ecosystem and proposes major
updates separately. Security updates run independently of this schedule.

For a bot PR, the owner-only policy can show a startup failure before any jobs run.
Review the diff, including action SHAs and lockfile changes, then dispatch CI for
the reviewed head as described above.

## How review is enforced

The trusted workflow authorizes the live PR and marks the approved head pending.
[Build jobs](../.github/workflows/ci-build.yml) receive read-only permissions, read-only
cache access and no publishing secrets. They verify the merge revision's parents
against the selected base and head before running PR code. Keep environments, write
permissions and inherited secrets out of these jobs.

The [reporter](../.github/scripts/ci/report-status.sh) runs trusted code separately.
It checks that the PR is still open with the same head, base commit and target before
posting success. Check the run summary for the selected revisions and job results.

## Local checks

Use the [development guide](development.md#local-checks) for app checks. For workflow
changes, run the [script fixtures and lint](../.github/scripts/README.md) from the root.

```bash
python3 -B -m unittest discover -s .github/scripts/tests
./.github/scripts/ci/check_workflows.sh
```

Use hosted installer checks for native builds and the [installed release checklist](release-validation.md)
for launch, login, tray and update behavior.
