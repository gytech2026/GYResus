# Bundled audio assets, offline voice and licences

## Contents

- `core/audio/src/main/res/raw/voice_<lang>_<cue>.ogg` — **66 synthetic voice files**: 22 cues ×
  English (`en`), Bahasa Melayu (`ms`), Simplified Chinese (`zh_cn` raw-name form, runtime tag
  `zh-CN`). Total about 3.5 MB, Ogg Vorbis mono ~22.05 kHz.
- `core/audio/src/main/res/raw/tick.wav` — original 75 ms ~1180 Hz pacing tone.
- `core/audio/src/main/res/raw/alert.wav` — original three-beep fallback/interruption alert.
- `core/audio/src/main/res/raw/confirm.wav` — original short confirmation tone.
- `core/audio/src/main/kotlin/.../VoiceResources.kt` — generated compile-time map, so resource
  shrinking cannot remove voice files and no runtime identifier lookup is required.

## Generation (development-time only)

`scripts/generate_voice_assets.py` contains the **single source of truth** for English, Malay and
Simplified Chinese prompt text. It uses:

- `espeakng-loader 0.2.4` Python wheel (development tool) for eSpeak NG 1.52.0 shared library and
  voice data;
- eSpeak NG voices `en-us`, `ms`, `cmn`, rate 160 wpm, PCM 22.05 kHz 16-bit mono;
- FFmpeg 9.1 (`libvorbis`, quality 4) to encode WAV → OGG.

Commands used in this build:

```powershell
python -m pip install --target .tooling/pydeps espeakng-loader
python scripts/generate_voice_assets.py          # 66 OGG files
python scripts/generate_tone_assets.py           # tick/alert/confirm WAV files
python scripts/generate_voice_catalog.py         # VoiceResources.kt
```

The app runtime does **not** use eSpeak, an Android TTS engine, cloud TTS or the network. All
prompts are local assets. `MediaPlayer` plays a voice queue; `SoundPool` plays the metronome/alerts.
Speech speed is applied at playback through `PlaybackParams` (bounded 0.8–1.2; default 1.0).
If a resource fails, the engine emits an alert tone, sets an `AudioNotice`, and the prompter always
shows the full prompt text as fallback. It never silently bypasses a missing voice with an
unrelated prompt.

## Licence considerations

- eSpeak NG itself is GPL-3.0-or-later. Its binary/shared library and voice data are **not bundled**
  in the APK; they exist only under `.tooling/` on the development machine (gitignored).
- Generated speech output from eSpeak NG is used as synthetic audio. Whether and how GPL applies
  to generated output is a distribution-law question; the project takes the conservative step of
  attributing eSpeak NG and its GPL licence in `NOTICE` and this file. Before commercial/public
  distribution, GYTech should confirm the asset licence position or replace the voice assets with
  in-house recorded/professionally licensed speech.
- FFmpeg and espeakng-loader are development tools, not redistributed in the APK. Their notices
  are retained in `NOTICE`/this document. Review their exact licence terms before redistributing
  any tool binaries.
- Tone assets and original translated prompt scripts were authored for GYResus under the project's
  Apache-2.0 licence. No AHA audio, logo or copyrighted algorithm is included.

## Voice/text review status

All 22 cues are **unreviewed drafts**. English is the source copy; Malay and Simplified Chinese are
draft translations (AI-authored) with no independent linguistic or clinical review. Synthetic
eSpeak pronunciation of medical terms/numbers/acronyms (AED, CPR, ROSC) is not verified by a
clinician or native-speaker review. The Settings language section states this per language.
The startup audio, training intro/periodic labels and recovery/audio-resumed messages are product
safety copy rather than clinical instructions; they are still draft product copy.

## Audio timing / device behaviour

- The metronome uses absolute anchored beat times, not accumulated coroutine delays. Fake-clock
  tests (`MetronomeSchedulerTest`) cover ten minutes of irregular polling and the 30-beat round
  boundary.
- The foreground service's voice/metronome jobs do not depend on an Activity. A bounded partial
  wake lock keeps scheduling CPU awake while guidance is PLAYING; it is released when paused,
  interrupted, ended or service-destroyed.
- Audio focus loss, noisy disconnect and output-route changes pause guidance and set an
  interruption. On resume, the coordinator announces the current state; missed cues are never
  replayed. The on-screen text and interruption warning remain available if audio fails.
- Preview limitation: synthetic eSpeak voice is robotic; future clinical-use audio must be
  produced/reviewed with appropriate intelligibility and human-factors testing.

