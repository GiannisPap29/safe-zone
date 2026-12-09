## What and why

<!-- One or two sentences: what this pull request changes and why. Link the TODO item / requirement (R-…) / ADR. -->

## How it was tested

<!-- Commands you ran and their result, e.g. "./mvnw test: 136 passed", "npx ng test: 59 passed", a manual check. -->

## Checklist (author)

- [ ] The check **`jenkins`** is green: tests, SonarQube quality gate `safe-zone` (no new bug / vulnerability /
      unreviewed hotspot, new code ≥ 80 % covered, ≤ 3 % duplicated)
- [ ] SonarQube issues on this branch are fixed, or marked with a written reason (false positive / accepted)
      — project `safe-zone-<backend|frontend>-branch-<branch>` on http://localhost:9000
- [ ] Docs updated where the change affects them (at least `docs/ROADMAP.md`; API / ARCHITECTURE / README if needed)
- [ ] No secrets, `.env` files or generated files (`target/`, `coverage/`, `.scannerwork/`) in the diff
- [ ] Java changes formatted with `ecommerce-platform/format.sh`

## Review (reviewer)

<!-- The reviewer approves only when the check is green and the code and the SonarQube results were read.
     New commits dismiss the approval: review again. -->
