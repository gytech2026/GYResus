# Contributing to GYResus

Thank you for helping improve an offline-first resuscitation training/documentation tool. Clinical
safety and audit integrity take priority over feature speed.

## Non-negotiable safety rules

1. **Do not enable real-world clinical guidance.** All production protocols stay `TRAINING_ONLY`
   and `UNREVIEWED_DRAFT` until qualified clinical and regulatory approval is documented. Never
   add a production `ClinicalApproval`, edit review status to `APPROVED`, or fabricate reviewer
   names/dates/approval references.
2. **Do not invent clinical instructions, doses, preparation recipes, energy recommendations,
   drug reminders or timing rules.** Training abstractions must be traceable to a cited official
   source, marked as GYResus design choices where applicable, and reviewed. Keep newborn-at-delivery
   separate from infant CPR. Preserve single-rescuer scope warnings.
3. **Never auto-record an intervention from a prompt, timer, metronome or guidance step.** Only
   explicit manual event actions create events; originals remain append-only; corrections preserve
   originals.
4. **Do not weaken training/real separation, backup/privacy statements or limitations.** No
   analytics, ads, accounts, location/phone/storage permissions, runtime network/LLM/TTS in the
   clinical path.
5. **Never commit secrets, keystores, passwords, GitHub tokens, real patient data or private
   exports.** Use synthetic test records only.

If you find a safety/security issue, stop and disclose privately per [SECURITY.md](SECURITY.md);
do not attach real patient data.

## Development workflow

- Open a focused issue/PR; describe clinical/user impact and test evidence. For clinical content
  changes attach the source/version/review implications and update `docs/TRACEABILITY_MATRIX.md`.
- Fork/branch from `main`; keep changes small; no unrelated formatting churn.
- Use Kotlin/Compose conventions already in the repo; no hardcoded clinical prompt text in UI or
  audio code—use protocol keys and localized resources/voice scripts.
- Migrations: never use destructive Room migration. Add schema/version migration and tests.
- Build/test commands are in [docs/BUILD.md](docs/BUILD.md) and [docs/TESTING.md](docs/TESTING.md).
  PRs must run unit tests, lint and relevant instrumentation/device tests; state what was not run.
- Update docs, changelog, version/code only through the release process; never overwrite an
  existing release asset/tag.

## Commit/PR checklist

- [ ] Safety rules above upheld; no unreviewed content enabled for real use.
- [ ] Tests added/updated for state, timing, audit, persistence, exports, validation, recovery or
      UI behaviors changed.
- [ ] `:core:protocol:test :core:audio:testDebugUnitTest :core:data:testDebugUnitTest` pass.
- [ ] `:app:lintDebug` has no new errors; `assembleDebug` passes.
- [ ] Instrumentation/physical-device impact described honestly, including what was not tested.
- [ ] No secrets/PHI/keystore/export test files added; privacy/backup implications updated.
- [ ] Docs/changelog updated; screenshots refreshed only from synthetic data and labelled if debug.

By contributing, you agree your original contribution is licensed under Apache-2.0 and that you
have the right to submit it. Be respectful and follow [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).

