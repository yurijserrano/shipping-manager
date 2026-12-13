# Shipping Manager development methodology

## Scope and authorization

Use Divide & Conquer. A [phase](ROADMAP.md) defines the authorized scope. Split it into
small increments that each leave the project usable, tested and ready to push. Combine
closely related changes when they need the same validation. Avoid empty, artificial or
deliberately incomplete commits.

Work autonomously within the phase the owner authorized. Stop at its boundary. Report
material blockers and obtain explicit approval before changing the [MVP](docs/MVP.md),
methodology or phase scope. Preserve unrelated work. Keep the repository private.
Do not change credentials, install system-wide tools or perform destructive actions
without authorization. Write code, commits and technical documentation in English.
Report execution to the owner in Brazilian Portuguese.

## Design and code review

- Apply SOLID and Clean Code through clear names, cohesive types, explicit dependencies
  and small operations. Keep business rules in one place. Separate domain, application,
  HTTP, persistence and integration responsibilities.
- Use constructor injection and keep shared services free of request state. Apply Strategy,
  Facade, Spring singleton scope, Adapter, State and Repository where specified. Justify
  any extra complexity before introducing a pattern or dependency.
- Record decisions, alternatives that matter and their consequences in [project status](PROJECT_STATUS.md).
  Verify stable dependency versions against official sources and Maven Central. Use Boot's
  managed versions unless an exception has a documented technical reason.
- Review REST constraints and HTTP behavior independently of Richardson Maturity Model
  Level 3. Check negotiation, caching, status codes, headers, errors and statelessness.
  Test HAL and HAL-FORMS discovery and actions against server-side rules. Follow the full
  audit in MVP sections 5, 6 and 9.
- Code review is mandatory for every increment. Inspect correctness, boundaries,
  maintainability, edge cases, compatibility, exposure of sensitive data and test quality.
  Review generated files too. Fix confirmed problems and repeat affected checks.

## Increment workflow

1. Inspect the working tree, branch, remotes and recent history. Confirm scope and
   resolve any previous synchronization issue first.
2. Implement only this increment. Add or update tests for changed behavior, including
   failure cases. Add regression coverage for defects. Use deterministic time, simulated
   upstream HTTP and isolated databases where relevant. Never call ViaCEP in tests.
3. Run targeted checks and the applicable regression suite. Use `.\mvnw.cmd clean verify`
   on Windows or `./mvnw clean verify` on Unix with Java 21. Never suppress or skip a
   failing test. Check documentation against the approved requirements and actual code.
4. Perform technical review. Inspect `git status --short`, `git --no-pager diff`,
   `git diff --check` and the contents of untracked files. Stage only intended paths.
5. Inspect `git --no-pager diff --cached` and run `git diff --cached --check`. Check
   modes, whitespace, secrets and build artifacts. Recheck after corrections.
6. Commit using Gitmoji + Conventional Commits. Use a short English subject such as
   `🎉 chore: initialize Spring Boot project`. For multiple changes, add a concise
   English body with hyphen bullets. Omit unnecessary bodies and AI co-author trailers.
7. Push every versionable increment with `git push origin main`. Use `-u` on the first
   push to set tracking. Never amend published commits, rewrite history or force-push.
8. Run the checks below. Require an empty short status and identical hashes before
   starting the next increment. If a push fails, inspect the cause and reconcile safely
   without overwriting remote work. Record the blocker if it remains unresolved.

```sh
git fetch origin
git status --short
git rev-parse HEAD
git rev-parse origin/main
```

## Phase closure

Update ROADMAP.md and PROJECT_STATUS.md with completed and pending work, decisions,
commits, actual commands and results, issues and the next phase. Change METHODOLOGY.md
only for approved process changes and docs/MVP.md only for approved specification
changes. Review, commit, push and verify documentation using the same workflow.
Identify a document's own commit by purpose to avoid circular references.

Issue **GO** only when every phase criterion has evidence, required tests and builds
pass, review findings are resolved or documented as non-blocking, and the clean local
branch matches the verified private remote. Otherwise issue **NO-GO** with the unmet
criteria, evidence and remaining work. Report test counts, failures, errors, skips,
corrective actions, commit and push status, branch hashes and limitations. A GO
indicates readiness. The owner must authorize the next phase separately.

## Interruption and session recovery

When time, quota or a blocker interrupts work, preserve the working tree and record
the last synchronized commit, changes still in progress, checks run and outstanding,
blocker and next safe step in PROJECT_STATUS.md when possible. Do not push broken
work to create a checkpoint. If synchronization is blocked, report what remains local.

On resumption, read METHODOLOGY.md, docs/MVP.md, ROADMAP.md and PROJECT_STATUS.md in
that order. Inspect the actual files, Git history, status and remote state. Compare
the evidence with the checkpoint and repeat checks as needed. Surface discrepancies
and resolve them explicitly before relying on the checkpoint. Identify the next
authorized increment and stop if its phase has no approval.
