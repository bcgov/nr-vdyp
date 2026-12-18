---
description: Full local pre-review before opening a PR
---
Review the changes on this branch vs main (`git diff main...HEAD`).

1. Summarize the change in 3-5 bullets as a reviewer would understand it.
2. Check scope: list any changed files that don't seem related to the purpose.
3. Check tests against @docs/conventions/testing.md. Flag weak assertions and any
   modified pre-existing tests.
4. Use the security-reviewer subagent on the diff.
5. Use the test-quality-reviewer subagent on new/changed tests.
6. Use the sonar-analyzer subagent when the branch changes Java files. Merge its new issues into
   the findings with the severity it gives, and report a `Skipped:` or `Build failed:` reply as is.
7. Check against the reviewer checklist in @docs/conventions/review-checklist.md.

Output: a prioritized findings list (blocker / should-fix / nit), then a draft PR
description following .github/pull_request_template.md. Do not modify code.