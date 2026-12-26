# Release gate

## Current decision

| Gate | Decision | Evidence / reason |
|---|---|---|
| **Training/documentation preview** | **PASS — published prerelease preview** | Release APK builds, is v2-signed with external preview key, installs/launches offline, core tests + instrumentation tests pass, lint 0 errors. Label/help/docs clearly mark preview and limitations. |
| **Public GitHub preview** | **PASS — repository and release published and independently verified** | `gytech2026/GYResus`, tag `v0.1.0-preview.1`, Release workflow run 51930800829 success, CI run 51930786048 success. Anonymous download checksum matches `SHA256SUMS.txt`; apksigner certificate matches. Authoritative release APK SHA-256 `1a54ec238489925ce3ac3827f9491ec4d76bbb4e4d962e6b2f900be24a99ae5a`. |
| **Real-time clinical guidance / real emergency use** | **FAIL / BLOCKED** | No clinically approved protocol or approval record; all real guidance disabled in production registry. |
| **Regulatory clearance/registration** | **NOT OBTAINED** | No MDA Malaysia assessment or registration; no clinical validation claimed. |

The local preview artifact must not be re-labelled as a clinically approved or production medical
device without completing the applicable gates below.

## Preview gate evidence

- [x] Production registry contains only `TRAINING_ONLY` unreviewed drafts plus doc-only recorder;
      no real guidance path selectable in UI; unit tests assert lock for all 4 categories.
- [x] Training entry requires explicit confirmation; amber visual + audio training labels;
      training/real session kinds separate in DB, UI and exports.
- [x] No fabricated reviewer: review records show `UNREVIEWED_DRAFT`, empty approvals.
- [x] No generative AI/network/runtime TTS in clinical path; bundled local audio assets present
      for 22 cues × 3 languages + tones.
- [x] Emergency call is dialer-only; no silent call; no CALL_PHONE/location permission.
- [x] Foreground service declares mediaPlayback type and permissions; tested lock/Home/return audio
      on API 37 emulator; lock-screen test works.
- [x] Event recorder supports all required event types, AED/manual device distinction, actual or
      unknown energy, prepare/administer, structured med fields, airway, rhythm, ROSC, handover,
      end reason, notes, corrections; no dose/energy recommendations.
- [x] Append-only events (no event update/delete DAO); transactional writes; encrypted payloads;
      chain/head/sequence/integrity check; corrections preserve originals.
- [x] CSV/PDF via document picker tested; PDF opened/rendered by Android PdfRenderer in
      instrumentation test; exports class-labelled.
- [x] History real/training tabs, search, category/mode filters, timeline/audit tabs.
- [x] Settings all eight grouped collapsible sections; en/ms/zh UI switching tested manually;
      independent voice language persisted/used; draft translation status displayed.
- [x] Unit tests (protocol, data, audio scheduler/catalog, settings) pass; instrumentation tests
      (Keystore, Room/AES/PDF, audio focus loss) pass; lint 0 errors; release APK signature verified.
- [x] README/NOTICE/CLINICAL_REFERENCES/TRACEABILITY/CHECKLIST/HAZARD_LOG/PRIVACY/AUDIO_ASSETS/
      TESTING/ARCHITECTURE docs complete; screenshots from emulator; limitations honest.

## Real-guidance release gate — required before enabling

### Clinical

- [ ] Named qualified clinical reviewers with documented roles/credentials/COI completed
      [CLINICAL_REVIEW_CHECKLIST.md](CLINICAL_REVIEW_CHECKLIST.md) for the exact protocol version.
- [ ] Full current guideline texts, updates/errata and current Malaysian MOH/NCORT guidance verified.
- [ ] Age/category boundaries, every prompt/transition/timer, single-rescuer scope, newborn
      initial-steps boundary, voice translations and any professional cognitive aids approved.
- [ ] Human-factors/formative/summative validation and independent safety review complete.
- [ ] Hazard log residual risks formally accepted by clinical safety owner.
- [ ] Matching `ClinicalApproval` record added with content digest/reference; code real-mode tests
      updated with non-production fixture or approved content as policy allows.

### Regulatory and quality

- [ ] MDA Malaysia classification/registration/licensing and distribution assessment completed.
- [ ] Quality management system, software lifecycle, risk management (ISO 14971/IEC 62304 as
      applicable), clinical evaluation/validation and post-market surveillance plans approved.
- [ ] Labelling/IFU/contraindications and claims reviewed by regulatory/legal.
- [ ] Privacy/DPIA/PDPA assessment, retention/role policy, security review and incident response
      complete.

### Engineering validation

- [ ] Physical device matrix across supported Android versions/OEMs: airplane-mode cold start;
      manual/automatic lock; background return; incoming call/audio focus; Bluetooth/headset
      disconnect; media volume muted; battery saver/Doze; low storage; process death and reboot
      recovery; large fonts/TalkBack/all languages; repeated taps/accidental end.
- [ ] Fuzzing/failure injection for corrupt DB/Keystore failures/transaction rollback/export
      failures; sustained audio service/hours-long session tests; battery/thermal measurements.
- [ ] Independent security review/threat model; no debug build in production channel; key custody
      and backup/rotation procedure; signed release provenance.
- [ ] Observability without PHI/telemetry: crash reporting decisions, complaint/adverse-event
      process and content rollback plan (currently no analytics/telemetry by design).

### Distribution

- [ ] Authorised GitHub repository/release, protected main/tag rules, environment secrets,
      reproducible CI, signed checksum verification, release notes/README final URLs, no asset
      overwrite. See [RELEASE_HANDOFF.md](RELEASE_HANDOFF.md).

**Only the release owner with documented clinical/regulatory sign-off may approve enabling real
guidance. The current build does not.**
