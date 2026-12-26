# Clinical review checklist

**This checklist is unfilled. Completing it requires named, qualified humans with documented roles,
date, scope and approval reference. GYResus has not been clinically reviewed.**

## A. Reviewer and scope record

| Field | Required entry | Current value |
|---|---|---|
| Lead clinical reviewer name / role / credential / registration | Named qualified reviewer | **Not assigned** |
| Second independent reviewer (e.g. paediatric/neonatal/emergency) | Named | **Not assigned** |
| Local Malaysian clinical advisor(s) | Named | **Not assigned** |
| Institution / committee / approval reference | Documented | **Not assigned** |
| Review date(s) | ISO date | **Not reviewed** |
| Scope: adult / child / infant / newborn / event docs / translations / UI | Explicit | **None approved** |
| Protocol ID/version and `ProtocolValidator.contentDigest` reviewed | Exact digest | **None** |
| Conflict-of-interest declarations | Documented | **Not collected** |

## B. Source and version verification

- [ ] Current AHA 2025 CPR & ECC full texts for Parts 7 (adult BLS), 6 (pediatric BLS), 5
      (neonatal) obtained/read directly, including any focused updates/errata/expressions of concern.
- [ ] Parts 9 (adult ALS) and 8 (pediatric ALS) checked only for context/ROSC wording; confirm no
      accidental advanced-life-support instruction was introduced.
- [ ] Current Malaysian MOH/NCORT guidance and any local circular identified and compared with the
      2025 AHA source; differences resolved explicitly.
- [ ] Emergency numbers/regions checked against current official sources, including 999 Malaysia.
- [ ] Source URLs, publication dates, section/page citations and access dates re-verified.
- [ ] No copied algorithm/diagram/substantial text; AHA/AAP endorsement not implied.

## C. Category boundaries and pathways

- [ ] Adult/child/infant/newborn-at-delivery definitions and age boundaries are explicitly stated
      from the selected reviewed guideline and are correct in every UI/voice language.
- [ ] Infant CPR is not conflated with newborn resuscitation immediately after birth; training
      code's separation is confirmed clinically adequate.
- [ ] Single-rescuer 30:2 abstraction is acceptable as training only and does not omit a safety-
      critical alternative (compression-only/two-rescuer/newborn PPV) without an explicit scope
      warning.
- [ ] Delivery-room newborn pathway is initial-steps-only and escalation wording is safe; no
      implied permission to omit indicated PPV/neonatal resuscitation.

## D. Prompt-by-prompt review

- [ ] Every key in [TRACEABILITY_MATRIX.md](TRACEABILITY_MATRIX.md) read in English, Malay and
      Simplified Chinese; meaning is accurate, unambiguous, actionable and consistent.
- [ ] Recognition/assessment prompts do not trigger compression instructions unconditionally;
      emergency activation and AED retrieval are correctly worded.
- [ ] Adult/child/infant compression rate, depth, hand/finger position, recoil and ventilation
      wording are checked against the full 2025 source.
- [ ] 30 compressions/2 breaths and 110/min pacing are within the reviewed guideline domain and
      acceptable for each modelled population.
- [ ] 6 s ventilation window, 16,364 ms compression state, 5-cycle check marker and 10 s check
      timer are reviewed as UX design choices; no false claim that they equal mandated timing.
- [ ] AED/rhythm check, pause/resume and ROSC wording do not imply a shock decision, energy,
      medication, or readiness to stop CPR that the app cannot make.
- [ ] Newborn initial steps (drying/warming, airway position, secretion clearance only if needed,
      stimulation, breathing/heart-rate assessment) and escalation wording are reviewed.
- [ ] Post-ROSC wording contains no unapproved targets/medication/oxygen instructions.

## E. Event-recorder and cognitive-aid review

- [ ] All 15 event types + correction labels are clear and distinguish actual events from prompts.
- [ ] Shock device distinction (AED/manual defibrillator), actual-energy or unknown semantics,
      number/unit handling and upper sanity bound do not suggest a clinical target.
- [ ] Medication fields (name, preparation, concentration, volume, actual dose, unit, route)
      contain no implicit recipe/dose/reminder; preparation vs administration is distinct.
- [ ] Airway type/size/confirmation and rhythm free-text fields are appropriate for documentation.
- [ ] End-reason/handover prompts do not pressure users to stop/continue resuscitation; no automatic
      stop decision exists.
- [ ] Quick-entry defaults, late-entry occurrence editing, corrections (reason required, original
      preserved) meet clinical documentation and human-factors requirements.

## F. Audio, accessibility and human factors

- [ ] Bundled English/Malay/Chinese voice pronunciation/meaning intelligible and acceptable;
      synthetic voice limitations/disclosure accepted or replaced with licensed recordings.
- [ ] Audio start prompt, training label/periodic label, recovery announcement and resume-state
      wording do not confuse real vs simulation.
- [ ] Visual beat indicator/metronome/timers can never reasonably be interpreted as CPR quality
      measurement; disclaimers are clear in all languages.
- [ ] Focus-loss/output-change/muted-volume warnings and pause/resume flow reviewed.
- [ ] TalkBack reading order/actions, large system font, high contrast, button size and 48dp touch
      targets manually tested across all supported languages.
- [ ] Emergency dialer shortcut verified never silently calls; no location permission required.
- [ ] Deliberate End flow (separate control, required reason, explicit checkbox, confirmation) and
      accidental-tap/mis-touch risk reviewed; anchored quick-record bar verified.

## G. Validation, privacy and regulatory

- [ ] Hazard log reviewed, owners assigned, residual risk accepted for the intended use.
- [ ] Human-factors/formative usability testing performed with representative bystanders and
      professionals; summative validation plan approved if pursuing real guidance.
- [ ] Malaysian Medical Device Authority classification/registration and distribution policy
      assessed by qualified regulatory professional; any required registration completed.
- [ ] PDPA/privacy impact assessment, institution retention/role policy, plaintext-export handling
      and security review completed.
- [ ] Backup/restore/key-loss, export integrity and forensic limitations understood and accepted.
- [ ] Version/change-control, post-market surveillance, adverse-event and content-update process
      documented.

## H. Approval result (to be completed only after all applicable items pass)

| Decision | `[ ] NOT APPROVED — current state` · `[ ] APPROVED for training only` · `[ ] APPROVED for real use within defined scope` |
|---|---|
| Approved protocol IDs/versions/digests | |
| Exclusions/contraindications/scope limits | |
| Reviewer signatures + dates + approval reference | |
| Registry `ClinicalApproval` record author/date | |
| Next review due | |

Until this section is genuinely completed and a matching digest-bound `ClinicalApproval` is added
to a reviewed build, every real-time guidance path must remain disabled.

