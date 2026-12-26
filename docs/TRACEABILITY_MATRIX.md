# Clinical content traceability matrix

**Protocol family:** `gyresus-training-*-aha2025` · **Version:** `0.1.0-training-draft.1`
**Source edition:** AHA 2025 CPR & ECC Guidelines (published 2025-10-21; accessed 2026-12-26)
**Review status of every row:** `UNREVIEWED_DRAFT` · `TRAINING_ONLY` · **not for real-world guidance**

This matrix records the design intent and the exact source section a qualified reviewer must check.
It is not a claim that a reviewer has confirmed the wording, timing or clinical meaning. Source IDs
are defined in [CLINICAL_REFERENCES.md](CLINICAL_REFERENCES.md) and
`TrainingProtocols.sources`.

## 1. Prompt traceability

| UI/voice key | Where used | Original GYResus draft meaning (summary) | Primary source / section | GYResus-specific design choice that needs review | Review status |
|---|---|---|---|---|---|
| `cue_adult_assess` | Adult initial state `adult_assess` | Check response/normal breathing; call emergency services and get AED; begin CPR if unresponsive and not breathing normally | `aha2025-adult-bls`: recognition, emergency activation | Wording combines recognition, activation and AED retrieval in one prompt; adult only | UNREVIEWED_DRAFT |
| `cue_child_assess` | Child initial state `child_assess` | Same recognition/activation sequence for a child | `aha2025-pediatric-bls`: recognition/activation | Child boundary and wording; not newborn at delivery | UNREVIEWED_DRAFT |
| `cue_infant_assess` | Infant initial state `infant_assess` | Same sequence for an infant; explicitly not a newborn at delivery | `aha2025-pediatric-bls`: infant recognition; `aha2025-neonatal` boundary | Wording must not blur infant cardiac arrest and delivery-room neonatal care | UNREVIEWED_DRAFT |
| `cue_adult_compress` | `adult_compress_1..5` | Compress centre of chest hard/fast; allow full chest recoil | `aha2025-adult-bls`: high-quality CPR components (compressions) | Short coaching phrasing; no numeric depth/rate spoken; educational simplification | UNREVIEWED_DRAFT |
| `cue_child_compress` | `child_compress_1..5` | Compress lower half of breastbone hard/fast; full recoil | `aha2025-pediatric-bls`: high-quality CPR components/compression technique | Single-rescuer training abstraction; exact landmark wording needs review | UNREVIEWED_DRAFT |
| `cue_infant_compress` | `infant_compress_1..5` | Lone rescuer: two fingers just below nipple line; full recoil | `aha2025-pediatric-bls`: infant compression technique | Only lone-rescuer two-finger technique is described; two-thumb encircling and two-rescuer ratio are not modelled | UNREVIEWED_DRAFT |
| `cue_two_breaths` | Every `*_breathe_1..5` | Give two breaths, watch chest rise, then resume compressions | `aha2025-adult-bls` / `aha2025-pediatric-bls`: ventilation/compression-ventilation cycles | A fixed 6-second ventilation window is a GYResus training timer, not stated as guideline timing | UNREVIEWED_DRAFT |
| `cue_cpr_paused` | `*_paused` | Compressions paused; resume as soon as possible | Adult/pediatric BLS: minimizing interruptions | User-initiated simulation state | UNREVIEWED_DRAFT |
| `cue_resume_compressions` | Resume transitions from paused/AED/check states | Resume chest compressions now | Adult/pediatric BLS: high-quality CPR/minimizing pauses | Transition cue is GYResus wording | UNREVIEWED_DRAFT |
| `cue_aed_check` | `*_aed` | Use AED if available, follow prompts, resume as soon as possible | Adult/pediatric BLS: AED use, minimizing interruptions | Cue does not tell the user to deliver a shock; AED's own prompts/qualified provider govern | UNREVIEWED_DRAFT |
| `cue_cycle_check` | `*_cycle_check` | Five cycles complete; check rhythm if trained and switch compressors; resume ASAP | Adult/pediatric BLS: rhythm check/team switch context | **Five rounds** is a GYResus count marker, not an assertion that five cycles equals exactly two minutes with the chosen timers. Timed 10-second check window is a training prompt delay. | UNREVIEWED_DRAFT |
| `cue_post_rosc` | `*_rosc` | ROSC recorded; provide post-cardiac arrest care per protocol | `aha2025-adult-als` / `aha2025-pediatric-als`: post-arrest context | Context-only wording; no post-ROSC targets, drugs or ventilation parameters implemented | UNREVIEWED_DRAFT |
| `cue_newborn_initial` | `newborn_initial` | Dry/warm, position airway, clear secretions only if needed, stimulate, assess breathing and heart rate | `aha2025-neonatal`: initial steps/assessment | Only initial steps; no PPV, oxygen, chest compressions, epinephrine or cord-management instructions are implemented | UNREVIEWED_DRAFT |
| `cue_newborn_routine` | `newborn_routine` | Breathing/tone reassuring in this simulation; continue routine care/monitoring per local protocol | `aha2025-neonatal`: routine transition context | “Reassuring in this simulation” is synthetic scenario language, not a diagnosis | UNREVIEWED_DRAFT |
| `cue_newborn_escalate` | `newborn_escalate` | Training pack covers initial steps only; call neonatal team and follow local reviewed protocol | `aha2025-neonatal`: indication for escalation/team care context | Deliberate scope boundary; does not teach PPV or neonatal CPR | UNREVIEWED_DRAFT |
| `cue_documentation_only` | Documentation-only definition | No clinical guidance will be given; record only what actually happened | No clinical guideline; product safety copy | Not a clinical protocol | NOT_APPLICABLE |
| `startup_safety` | Startup audio preview | Emergency number, real guidance not approved, Training Mode to practise | No clinical guideline; product safety copy | Start prompt is intentionally non-clinical because no real protocol is approved | Product copy unreviewed |
| `training_intro`, `training_periodic` | Start of each training session; every 45 s when voice is idle | Training simulation, not a real emergency; prompts are unreviewed drafts | Product safety copy | 45 s period is a GYResus UX choice | Product copy unreviewed |
| `recovered_announcement`, `audio_resumed` | Recovery/resume of active guidance | Starting/resuming at current step; missed prompts not replayed | Product safety/human factors | Announcement strategy chosen to avoid stale prompts | Product copy unreviewed |
| `lock_test` | Settings lock-screen playback test | GYResus audio test; verifies background playback after locking screen | Product test copy | No clinical instruction | Not clinical |

UI resources mirror these keys in English, Bahasa Melayu and Simplified Chinese. The bundled eSpeak
NG audio files are generated from the same translations in `scripts/generate_voice_assets.py`.

## 2. State and transition traceability

All rows are `TRAINING_ONLY`, `UNREVIEWED_DRAFT`, protocol version `0.1.0-training-draft.1`.
Transition targets are deterministic.

| Category | State ID(s) | State kind | Automatic transition (GYResus training design) | Human actions → target | Source context | Review status |
|---|---|---|---|---|---|---|
| Adult | `adult_assess` | Assessment | None — waits indefinitely for a human | `START_CPR` → `adult_compress_1` | AHA 2025 Part 7 recognition/activation | UNREVIEWED_DRAFT |
| Child | `child_assess` | Assessment | None | `START_CPR` → `child_compress_1` | AHA 2025 Part 6 recognition/activation | UNREVIEWED_DRAFT |
| Infant | `infant_assess` | Assessment | None | `START_CPR` → `infant_compress_1` | AHA 2025 Part 6; Part 5 boundary | UNREVIEWED_DRAFT |
| Adult/Child/Infant | `*_compress_1..5` | Compressions, 110/min, 30 beats | After **16,364 ms** (30 beats at 110/min) → same round `*_breathe_n` | `PAUSE_CPR` → `*_paused`; `AED_CHECK` → `*_aed`; `ROSC_RECORDED` → `*_rosc` | AHA 2025 Part 7/6 high-quality CPR/AED context | UNREVIEWED_DRAFT; 110/min and 30-beat round are fixed training choices inside the guideline's domain, not reviewed settings |
| Adult/Child/Infant | `*_breathe_1..4` | Ventilation | After **6,000 ms** → `*_compress_(n+1)` | None in this state | AHA 2025 Part 7/6 ventilation cycle | UNREVIEWED_DRAFT; 6 s window is a GYResus timer |
| Adult/Child/Infant | `*_breathe_5` | Ventilation | After **6,000 ms** → `*_cycle_check` | None | AHA 2025 Part 7/6 ventilation/check context | UNREVIEWED_DRAFT |
| Adult/Child/Infant | `*_cycle_check` | Rhythm-check pause | After **10,000 ms** → `*_compress_1` | `RESUME_CPR` → `*_compress_1` | AHA 2025 Part 7/6 minimizing pauses/team switch context | UNREVIEWED_DRAFT; 10 s is a GYResus training delay, not a measured quality target |
| Adult/Child/Infant | `*_paused` | CPR paused | None | `RESUME_CPR` → `*_compress_1` | Human-factors pause state; BLS minimizing interruptions | UNREVIEWED_DRAFT |
| Adult/Child/Infant | `*_aed` | AED/rhythm check pause | After **10,000 ms** → `*_compress_1` | `RESUME_CPR` → `*_compress_1` | AHA 2025 Part 7/6 AED use/minimizing interruptions | UNREVIEWED_DRAFT; no shock decision or energy is generated |
| Adult/Child/Infant | `*_rosc` | Post-ROSC context | None; no more metronome/compressions cues | No protocol actions; user may end session separately | AHA 2025 ALS post-arrest context | UNREVIEWED_DRAFT |
| Newborn at delivery | `newborn_initial` | Newborn initial assessment | None | `STABLE_NEWBORN` → `newborn_routine`; `NEEDS_NEONATAL_TEAM` → `newborn_escalate` | AHA 2025 Part 5 neonatal initial steps | UNREVIEWED_DRAFT |
| Newborn at delivery | `newborn_routine` | Routine transition (training) | None | None | AHA 2025 Part 5 routine transition context | UNREVIEWED_DRAFT |
| Newborn at delivery | `newborn_escalate` | Scope boundary/escalation | None | None | AHA 2025 Part 5 escalation context | UNREVIEWED_DRAFT |
| Professional documentation | `doc_only` | Documentation only | None | None | No guideline | NOT_APPLICABLE |

### Deliberate training-model limits

- The CPR abstraction is **single-rescuer 30:2** for adult, child and infant. Compression-only CPR,
  two-rescuer pediatric 15:2, and device-specific AED prompts are not simulated.
- The engine never administers, recommends or reminds about medication, shock energy, oxygen or
  fluids. The event recorder only stores actual user-entered facts.
- Newborn-at-delivery training is **initial steps only**. It is not newborn CPR and contains no
  compression/ventilation prescription. `ProtocolValidator` rejects compression/ventilation states
  in this category.
- The metronome runs at the fixed 110/min value declared in the reviewed-content schema validation
  range 100–120/min only for `COMPRESSIONS` states. It is a pacing cue, not a CPR quality monitor.
- Timers use the device boot-monotonic clock and continue regardless of audio pause. Ending is
  always a deliberate user action with a required reason; the protocol never ends care on its own.

## 3. Event-recording field traceability

Event capture is **documentation**, not clinical advice. Fields exist because the product brief
requires recording the actual event. There are no default doses, preparation recipes, energy
suggestions or administration reminders.

| Field/action | Source of allowed values | Clinical advice encoded? | Validation/review status |
|---|---|---|---|
| Event type list (15 types + correction) | Product brief | No | Not a recommendation; user initiates every entry |
| Shock device: AED / manual defibrillator | User selection | No | Required for shock event; device unknown is not inferred |
| Actual energy (J) or unknown | User-entered actual value; optional | No suggested or permitted clinical range; only a non-negative sanity bound ≤1000 J | Requires clinical review of field wording and units |
| AED analysis result | User-selected: shock advised / non-shockable / unknown | No interpretation | Requires clinical review |
| Medication name, preparation, concentration, volume, actual dose, unit, route | Free text/numeric actual documentation; no presets | **No** doses, recipes, frequencies or reminders | Requires clinical review; free-text fields have no clinical validation beyond name required/numeric checks |
| Advanced airway type/size/confirmation | User-entered; types endotracheal/supraglottic/other | No suggestion of which airway to place | Requires clinical review |
| Rhythm assessment | User free text | No interpretation | Requires clinical review |
| End reason / handover | User-entered | No decision to stop | Required reason for end, optional closing notes |
| Corrections | New linked append-only row with mandatory reason | No automatic changes | Audit-preserving; original immutable |

## 4. Content change control

Any change to a protocol key, state, duration, transition, action, metronome rate, category or
source changes `ProtocolValidator.contentDigest`. A real-use approval is bound to that digest; an
edited prompt fails approval validation. Changes require a new protocol version, updated source
matrix, updated clinical review, new tests and a release-gate review. The frozen protocol ID and
version are stored in each session.

