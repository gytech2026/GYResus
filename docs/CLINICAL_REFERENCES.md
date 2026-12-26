# Clinical references and verification record

**Status date:** 2026-12-26
**Overall review status:** `UNREVIEWED_DRAFT` — **no qualified clinical reviewer has signed off any
GYResus prompt, transition or training pathway.** No reviewer name, credential, approval reference
or approval date is invented in this repository.
**Release use:** Training and documentation preview only. Real-time guidance is locked in
`ProtocolRegistry.Production` for every patient category.

## Primary guideline sources

| ID | Source title | Organisation | URL / identifier | Publication date | Relevant section(s) used for this draft | Access date | Applicable population | Reviewer status |
|---|---|---|---|---|---|---|---|---|
| `aha2025-adult-bls` | Part 7: Adult Basic Life Support: 2025 American Heart Association Guidelines for Cardiopulmonary Resuscitation and Emergency Cardiovascular Care | American Heart Association | https://doi.org/10.1161/CIR.0000000000001369 · Circulation 152(16_suppl_2):S448–S478 | 2025-10-21 | Recognition/emergency activation; high-quality CPR components; compression/ventilation cycles; AED use; switching compressors | 2026-12-26 | Adults and adolescents after onset of puberty | **Not reviewed — no reviewer assigned.** Draft abstraction only. |
| `aha2025-pediatric-bls` | Part 6: Pediatric Basic Life Support: 2025 American Heart Association and American Academy of Pediatrics Guidelines for CPR and ECC | AHA / American Academy of Pediatrics | https://doi.org/10.1161/CIR.0000000000001370 (also Pediatrics 157(1):e2025074350) | 2025-10-21 | Child/infant recognition; high-quality CPR components; compression technique; ventilation; AED use | 2026-12-26 | Infants and children; newborn at delivery is **not** in this cardiac-arrest pathway | **Not reviewed — no reviewer assigned.** Draft abstraction only. |
| `aha2025-neonatal` | Part 5: Neonatal Resuscitation: 2025 American Heart Association and American Academy of Pediatrics Guidelines for CPR and ECC | AHA / AAP | https://doi.org/10.1161/CIR.0000000000001367 · Circulation 152(suppl 2):S385–S423 | 2025-10-21 | Initial steps: drying/warming, airway positioning, stimulating, assessing breathing/heart rate; subsequent neonatal care is out of scope for this draft | 2026-12-26 | Newborn infants at delivery | **Not reviewed — no reviewer assigned.** Draft initial-steps abstraction only. |
| `aha2025-adult-als` | Part 9: Adult Advanced Life Support: 2025 American Heart Association Guidelines for CPR and ECC | American Heart Association | https://cpr.heart.org/en/resuscitation-science/cpr-and-ecc-guidelines/adult-advanced-life-support | 2025-10-21 | ALS context only (post-ROSC wording, team-based care). No drug, energy, airway or shock decision is automated. | 2026-12-26 | Adults with cardiac arrest | **Not reviewed — context only.** Not implemented as real guidance. |
| `aha2025-pediatric-als` | Part 8: Pediatric Advanced Life Support: 2025 American Heart Association and American Academy of Pediatrics Guidelines for CPR and ECC | AHA / AAP | https://cpr.heart.org/en/resuscitation-science/cpr-and-ecc-guidelines/pediatric-advanced-life-support | 2025-10-21 | ALS context only; no medications, energy titration, advanced airway or shock decision is automated. | 2026-12-26 | Infants and children with cardiac arrest | **Not reviewed — context only.** Not implemented as real guidance. |
| `aha2025-hub` | 2025 AHA Guidelines for CPR & ECC — guideline hub | American Heart Association | https://cpr.heart.org/en/resuscitation-science/cpr-and-ecc-guidelines | 2025-10-21 | Hub and publication metadata | 2026-12-26 | All | **Not reviewed — reference metadata only.** |

### Verification evidence and limitations

- **Version checked:** AHA published the 2025 Guidelines on 21 October 2025. Search/indexed
  publisher records (AHA Journals feed, AAP Pediatrics, PubMed-indexed Part 9 record) were used on
  2026-12-26 to confirm the 2025 edition, part numbers, DOI/pages cited above and general section
  scope. The 2025 edition is the current edition found; no later AHA edition was found.
- **Full text not independently verified here:** direct fetches of AHA guideline web pages returned
  HTTP 403 to the automated client. The complete PDFs were not assessed in this build. These
  citations therefore identify sources for a qualified reviewer; they are **not** evidence that
  every used phrase/timing has been checked against the 2025 full text.
- **Errata/updates:** no systematic erratum/focused-update search was completed. A clinical
  reviewer must re-check the AHA hub and all cited sections immediately before approval and on
  every content version change.
- **No endorsement:** AHA/AAP logos are not used. GYResus is not affiliated with or endorsed by
  AHA, AAP, ILCOR or the Ministry of Health Malaysia.

## Malaysian local context (verification still required)

| Source | Organisation | URL / identifier | Date | Use in this build | Access date | Reviewer status |
|---|---|---|---|---|---|---|
| Guidelines for Resuscitation Training (MOH/P/PAK/230.12(GL)) | Ministry of Health Malaysia — National Committee on Resuscitation Training (NCORT), Medical Development Division | https://www3.moh.gov.my/index.php/database_stores/attach_download/681/6 · ISBN 978-967-0399-10-2 | First published January 2012 | Local training-context pointer only. **Not used as the source of any runtime prompt or timer** because its currency versus the 2025 AHA update has not been established. | 2026-12-26 metadata/index check | **Not reviewed; local alignment unverified.** |
| Advanced Life Support Training Manual | Ministry of Health Malaysia — NCORT ALS Subcommittee | https://www2.moh.gov.my/moh/resources/auto%20download%20images/589d71e9bc617.pdf · ISBN 978-967-0399-09-6 | 2022 edition indexed | Local ALS context pointer only; no drug/dose/energy content implemented. | 2026-12-26 metadata/index check | **Not reviewed; local alignment unverified.** |
| Emergency number 999 (Malaysia) | Malaysian emergency services | Configured offline as `EmergencyRegion.MALAYSIA = "999"` | n/a | Dialer shortcut only; no call is placed silently and no location permission is requested. | 2026-12-26 | **Product configuration; local operator/regulator confirmation required before release.** Other region numbers (995, 112, 999, 911, 000, 111) are offline shortcuts and require same re-verification before public release. |

**No current 2025/2026 NCORT BLS/ALS manual or circular was located and verified during this
build.** Qualified Malaysian reviewers must confirm the current local guideline, emergency number
handling and any regional protocol adaptation before real use. Absence of a found local source is
not evidence that none exists.

## Non-clinical / product safety copy

| Key(s) | Purpose | Clinical review needed? |
|---|---|---|
| `startup_safety`, `training_intro`, `training_periodic`, `recovered_announcement`, `audio_resumed`, `lock_test` | Signposting, training label, recovery announcement, audio test | Not clinical instructions; still unreviewed product copy in this preview. |
| `cue_documentation_only` | Tells the user the app is recording only and gives no guidance | Non-clinical; `NOT_APPLICABLE` to a clinical protocol. |
| Event type/detail labels, medication/airway/energy field labels | Documentation vocabulary only; no dose/energy recommendation | Must be reviewed for clinical clarity/human factors, but no clinical preset is encoded. |
| `boundary_*` UI strings | Draft age/category boundaries for training | **Require qualified review** against the selected reviewed guideline before approval. |

## Approval record policy

`ProtocolValidator.isApprovedForRealUse` requires all of:

1. `intendedUse == REAL_GUIDANCE_CANDIDATE`;
2. review `status == APPROVED` with non-blank reviewer, date, approval reference and notes;
3. registry validation passes, including category and source URL;
4. a matching `ClinicalApproval` entry in the compiled registry with the same protocol ID,
   version, reviewer and reference;
5. a SHA-256 content digest matching the exact prompt/transition content.

`ProtocolRegistry.Production` has an **empty approval list**. Training-only definitions cannot be
made real by editing review metadata. A future approval must be a genuine, documented clinical
sign-off; adding a fixture or editing strings does not satisfy this gate.

See [TRACEABILITY_MATRIX.md](TRACEABILITY_MATRIX.md), [CLINICAL_REVIEW_CHECKLIST.md](CLINICAL_REVIEW_CHECKLIST.md),
[HAZARD_LOG.md](HAZARD_LOG.md) and [RELEASE_GATE.md](RELEASE_GATE.md).

