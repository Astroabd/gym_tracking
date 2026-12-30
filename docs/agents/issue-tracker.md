# GitHub Issues

Use `gh` in the checkout. Before filing an issue, verify that
`gh repo view --json nameWithOwner` returns `Astroabd/gym_tracking`.

- Publish issues and specs with `gh issue create --title "..." --body-file <file>`.
- Read a ticket with `gh issue view <number> --comments`.
- List open tickets with `gh issue list --state open`. Filter with `--label`.
- Change labels with `gh issue edit <number> --add-label` or `--remove-label`
  followed by the label name.
- Comment with `gh issue comment <number> --body "..."`.
  Explain the resolution before running `gh issue close <number>`.

**PRs as a request surface: no.**

## Wayfinding

Keep notes, decisions and open questions in a `wayfinder:map` issue.
Create children with `--parent <map-number>` and a `wayfinder:<type>` label
using research, prototype, grilling or task. Use `--blocked-by <numbers>`
for dependencies. Pick the first open, unassigned child in map order
whose blockers are all closed. Assign it to the developer before starting.
Comment with the answer, close the child and link it from the map's
“Decisions so far” section.
