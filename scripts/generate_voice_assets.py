#!/usr/bin/env python3
"""Generate the bundled, offline voice prompts using eSpeak NG.

Requirements (development machine only; not needed to build or run the app):
  pip install espeakng-loader
  ffmpeg with libvorbis on PATH

Usage:
  python scripts/generate_voice_assets.py

Outputs:
  core/audio/src/main/res/raw/voice_<lang>_<cue>.ogg

The app never calls a TTS engine at runtime. All prompts are local OGG assets. The English text is
the source copy; Malay and Simplified Chinese voices are unreviewed drafts generated from the
translations below. See docs/CLINICAL_REFERENCES.md and docs/AUDIO_ASSETS.md.
"""
from __future__ import annotations

import ctypes
import os
from pathlib import Path
import shutil
import subprocess
import sys
import wave

ROOT = Path(__file__).resolve().parents[1]
RAW_DIR = ROOT / "core" / "audio" / "src" / "main" / "res" / "raw"
WAV_DIR = ROOT / ".tooling" / "voice_wav"

VOICES = {"en": "en-us", "ms": "ms", "zh-CN": "cmn"}
LANG_FILE = {"en": "en", "ms": "ms", "zh-CN": "zh-CN"}
RAW_LANG = {"en": "en", "ms": "ms", "zh-CN": "zh_cn"}

TEXTS = {
    "startup_safety": {
        "en": "Emergency? Call your local emergency number now. GYResus real-time guidance is not approved for real use. Enter Training Mode to practise.",
        "ms": "Kecemasan? Hubungi nombor kecemasan tempatan sekarang. Panduan masa nyata GYResus belum diluluskan untuk kegunaan sebenar. Masuk Mod Latihan untuk berlatih.",
        "zh-CN": "紧急情况？请立即拨打当地急救电话。GYResus 实时指导尚未获批用于真实急救。请进入训练模式进行练习。",
    },
    "training_intro": {
        "en": "Training simulation. This is not a real emergency. These prompts are unreviewed drafts for practice only.",
        "ms": "Simulasi latihan. Ini bukan kecemasan sebenar. Gesaan ini ialah draf yang belum disemak dan hanya untuk latihan.",
        "zh-CN": "训练模拟。这不是真实紧急情况。以下提示为未经审核的练习草稿，仅用于训练。",
    },
    "training_periodic": {
        "en": "Training simulation. Not a real emergency.",
        "ms": "Simulasi latihan. Bukan kecemasan sebenar.",
        "zh-CN": "训练模拟。不是真实紧急情况。",
    },
    "recovered_announcement": {
        "en": "Session recovered. Audio is starting at the current step. Missed prompts will not be replayed.",
        "ms": "Sesi dipulihkan. Audio bermula pada langkah semasa. Gesaan yang terlepas tidak akan dimainkan semula.",
        "zh-CN": "会话已恢复。音频将从当前步骤开始。错过的提示不会重播。",
    },
    "audio_resumed": {
        "en": "Audio resumed. Continue from the current step.",
        "ms": "Audio disambung semula. Teruskan dari langkah semasa.",
        "zh-CN": "音频已恢复。请从当前步骤继续。",
    },
    "cue_documentation_only": {
        "en": "Documentation-only session. No clinical guidance will be given. Record only what actually happens.",
        "ms": "Sesi dokumentasi sahaja. Tiada panduan klinikal diberikan. Catatkan hanya apa yang benar-benar berlaku.",
        "zh-CN": "仅记录模式。不会提供临床指导。只记录实际发生的事件。",
    },
    "lock_test": {
        "en": "GYResus lock-screen audio test. If you can hear this after locking the screen, background audio is working.",
        "ms": "Ujian audio skrin kunci GYResus. Jika anda mendengar ini selepas mengunci skrin, audio latar berfungsi.",
        "zh-CN": "GYResus 锁屏音频测试。如果锁定屏幕后仍能听到此语音，说明后台音频正常工作。",
    },
    "cue_adult_assess": {
        "en": "Check response and normal breathing. Call emergency services and get an AED. If the adult is unresponsive and not breathing normally, begin CPR.",
        "ms": "Periksa tindak balas dan pernafasan normal. Hubungi perkhidmatan kecemasan dan dapatkan AED. Jika orang dewasa tidak bertindak balas dan tidak bernafas normal, mulakan CPR.",
        "zh-CN": "检查反应和正常呼吸。呼叫急救服务并取得 AED。如果成人无反应且呼吸不正常，开始心肺复苏。",
    },
    "cue_child_assess": {
        "en": "Check response and normal breathing. Call emergency services and get an AED. If the child is unresponsive and not breathing normally, begin CPR.",
        "ms": "Periksa tindak balas dan pernafasan normal. Hubungi perkhidmatan kecemasan dan dapatkan AED. Jika kanak-kanak tidak bertindak balas dan tidak bernafas normal, mulakan CPR.",
        "zh-CN": "检查反应和正常呼吸。呼叫急救服务并取得 AED。如果儿童无反应且呼吸不正常，开始心肺复苏。",
    },
    "cue_infant_assess": {
        "en": "Check response and normal breathing. Call emergency services and get an AED. If the infant is unresponsive and not breathing normally, begin CPR. This pathway is not for a newborn at delivery.",
        "ms": "Periksa tindak balas dan pernafasan normal. Hubungi perkhidmatan kecemasan dan dapatkan AED. Jika bayi tidak bertindak balas dan tidak bernafas normal, mulakan CPR. Laluan ini bukan untuk bayi baru lahir semasa kelahiran.",
        "zh-CN": "检查反应和正常呼吸。呼叫急救服务并取得 AED。如果婴儿无反应且呼吸不正常，开始心肺复苏。此流程不适用于出生时的新生儿。",
    },
    "cue_adult_compress": {
        "en": "Compress the centre of the chest, hard and fast. Let the chest come fully back up.",
        "ms": "Tekan bahagian tengah dada dengan kuat dan cepat. Biarkan dada kembali penuh.",
        "zh-CN": "在胸部中央用力快速按压。让胸廓完全回弹。",
    },
    "cue_child_compress": {
        "en": "Compress the lower half of the breastbone, hard and fast. Let the chest come fully back up.",
        "ms": "Tekan separuh bawah tulang dada dengan kuat dan cepat. Biarkan dada kembali penuh.",
        "zh-CN": "在胸骨下半部用力快速按压。让胸廓完全回弹。",
    },
    "cue_infant_compress": {
        "en": "For a lone rescuer, compress with two fingers just below the nipple line. Let the chest come fully back up.",
        "ms": "Bagi seorang penyelamat, tekan dengan dua jari di bawah garis puting. Biarkan dada kembali penuh.",
        "zh-CN": "单人施救时，用两根手指在乳头连线正下方按压。让胸廓完全回弹。",
    },
    "cue_two_breaths": {
        "en": "Give two breaths. Watch for chest rise. Then resume compressions.",
        "ms": "Berikan dua hembusan nafas. Perhatikan dada naik. Kemudian sambung mampatan.",
        "zh-CN": "给予两次人工呼吸。观察胸廓是否起伏。然后继续按压。",
    },
    "cue_cpr_paused": {
        "en": "Compressions paused. Resume chest compressions as soon as you can.",
        "ms": "Mampatan dijeda. Sambung mampatan dada secepat mungkin.",
        "zh-CN": "按压已暂停。请尽快恢复胸外按压。",
    },
    "cue_aed_check": {
        "en": "Use the AED if available. Follow its prompts. Resume compressions as soon as possible.",
        "ms": "Gunakan AED jika ada. Ikut gesaannya. Sambung mampatan secepat mungkin.",
        "zh-CN": "如有 AED，请立即使用。按照 AED 的语音提示操作。尽快恢复按压。",
    },
    "cue_cycle_check": {
        "en": "Five cycles complete. Check the rhythm if trained, and switch compressors. Resume compressions as soon as possible.",
        "ms": "Lima kitaran selesai. Periksa irama jika terlatih, dan tukar pemberi mampatan. Sambung mampatan secepat mungkin.",
        "zh-CN": "已完成五个循环。如受过培训，请检查心律并更换按压者。尽快恢复按压。",
    },
    "cue_post_rosc": {
        "en": "Return of spontaneous circulation recorded. Provide post-cardiac arrest care according to your protocol.",
        "ms": "Kembalinya peredaran spontan telah direkodkan. Berikan rawatan selepas henti jantung mengikut protokol anda.",
        "zh-CN": "已记录自主循环恢复。请按照您的方案进行心脏骤停后治疗。",
    },
    "cue_resume_compressions": {
        "en": "Resume chest compressions now.",
        "ms": "Sambung mampatan dada sekarang.",
        "zh-CN": "立即恢复胸外按压。",
    },
    "cue_newborn_initial": {
        "en": "Newborn at delivery. Dry and warm the newborn. Position the airway. Clear secretions only if needed. Stimulate. Assess breathing and heart rate.",
        "ms": "Bayi baru lahir semasa kelahiran. Keringkan dan panaskan bayi. Kedudukan saluran udara. Bersihkan rembesan hanya jika perlu. Rangsang. Nilai pernafasan dan kadar jantung.",
        "zh-CN": "出生时的新生儿。擦干并保暖。摆正气道。仅在需要时清除分泌物。给予刺激。评估呼吸和心率。",
    },
    "cue_newborn_routine": {
        "en": "Breathing and tone are reassuring in this simulation. Continue routine newborn care and monitoring under your local protocol.",
        "ms": "Pernafasan dan tona meyakinkan dalam simulasi ini. Teruskan penjagaan rutin bayi baru lahir dan pemantauan mengikut protokol tempatan anda.",
        "zh-CN": "在此模拟中，呼吸和肌张力令人放心。请按照当地方案继续常规新生儿护理和监测。",
    },
    "cue_newborn_escalate": {
        "en": "This training pack covers initial steps only. Call the neonatal resuscitation team and follow your local reviewed neonatal protocol.",
        "ms": "Pakej latihan ini hanya merangkumi langkah awal. Panggil pasukan resusitasi neonatal dan ikut protokol neonatal tempatan anda yang telah disemak.",
        "zh-CN": "本训练包仅涵盖初始步骤。请呼叫新生儿复苏团队，并遵循当地已审核的新生儿方案。",
    },
}


def locate_loader() -> str:
    candidates = [
        os.environ.get("ESPEAKNG_LOADER_PATH", ""),
        str(ROOT / ".tooling" / "pydeps"),
    ]
    for candidate in candidates:
        if candidate and (Path(candidate) / "espeakng_loader").exists():
            sys.path.insert(0, candidate)
            import espeakng_loader  # type: ignore
            return espeakng_loader.get_library_path(), espeakng_loader.get_data_path()
    raise SystemExit("espeakng-loader not found. Run: pip install --target .tooling/pydeps espeakng-loader")


def synth(dll_path: str, data_path: str, voice: str, text: str, wav_path: Path) -> None:
    lib = ctypes.CDLL(dll_path)
    lib.espeak_Initialize.argtypes = [ctypes.c_int, ctypes.c_int, ctypes.c_char_p, ctypes.c_int]
    lib.espeak_Initialize.restype = ctypes.c_int
    lib.espeak_SetSynthCallback.argtypes = [ctypes.c_void_p]
    lib.espeak_SetSynthCallback.restype = ctypes.c_int
    lib.espeak_SetVoiceByName.argtypes = [ctypes.c_char_p]
    lib.espeak_SetVoiceByName.restype = ctypes.c_int
    lib.espeak_SetParameter.argtypes = [ctypes.c_int, ctypes.c_int, ctypes.c_int]
    lib.espeak_SetParameter.restype = ctypes.c_int
    lib.espeak_Synth.argtypes = [
        ctypes.c_char_p, ctypes.c_size_t, ctypes.c_uint, ctypes.c_int,
        ctypes.c_uint, ctypes.c_uint, ctypes.POINTER(ctypes.c_uint), ctypes.c_void_p,
    ]
    lib.espeak_Synth.restype = ctypes.c_int
    lib.espeak_Synchronize.argtypes = []
    lib.espeak_Synchronize.restype = ctypes.c_int

    # AUDIO_OUTPUT_RETRIEVAL = 1 delivers PCM to the callback rather than playing it.
    initialized = lib.espeak_Initialize(1, 0, data_path.encode("utf-8"), 0)
    if initialized <= 0:
        raise RuntimeError("eSpeak NG failed to initialize")
    chunks: list[bytes] = []
    callback_type = ctypes.CFUNCTYPE(ctypes.c_int, ctypes.POINTER(ctypes.c_int16), ctypes.c_int, ctypes.c_void_p)

    def on_audio(wav, numsamples, _events):
        if numsamples > 0 and wav:
            chunks.append(ctypes.string_at(wav, numsamples * 2))
        return 0

    callback = callback_type(on_audio)
    lib.espeak_SetSynthCallback(ctypes.cast(callback, ctypes.c_void_p))
    rc = lib.espeak_SetVoiceByName(voice.encode("utf-8"))
    if rc != 0:
        raise RuntimeError(f"eSpeak voice {voice!r} unavailable (rc={rc})")
    lib.espeak_SetParameter(1, 160, 0)  # espeakRATE = 160 words per minute
    encoded = text.encode("utf-8")
    unique = ctypes.c_uint(0)
    rc = lib.espeak_Synth(encoded, len(encoded) + 1, 0, 1, 0, 1, ctypes.byref(unique), None)
    if rc != 0:
        raise RuntimeError(f"eSpeak synth failed (rc={rc})")
    lib.espeak_Synchronize()
    pcm = b"".join(chunks)
    if len(pcm) < 1000:
        raise RuntimeError(f"No audio produced for {voice} {text[:40]!r}")
    wav_path.parent.mkdir(parents=True, exist_ok=True)
    with wave.open(str(wav_path), "wb") as handle:
        handle.setnchannels(1)
        handle.setsampwidth(2)
        handle.setframerate(22050)
        handle.writeframes(pcm)


def main() -> int:
    dll_path, data_path = locate_loader()
    ffmpeg = shutil.which("ffmpeg")
    if not ffmpeg:
        raise SystemExit("ffmpeg not found on PATH")
    RAW_DIR.mkdir(parents=True, exist_ok=True)
    WAV_DIR.mkdir(parents=True, exist_ok=True)
    total = 0
    for cue, translations in TEXTS.items():
        for lang in ("en", "ms", "zh-CN"):
            wav = WAV_DIR / f"voice_{LANG_FILE[lang]}_{cue}.wav"
            ogg = RAW_DIR / f"voice_{RAW_LANG[lang]}_{cue}.ogg"
            synth(dll_path, data_path, VOICES[lang], translations[lang], wav)
            subprocess.run(
                [ffmpeg, "-y", "-loglevel", "error", "-i", str(wav), "-ar", "22050", "-ac", "1",
                 "-c:a", "libvorbis", "-q:a", "4", str(ogg)],
                check=True,
            )
            total += 1
            print(f"{ogg.name}: {ogg.stat().st_size} bytes")
    print(f"Generated {total} voice assets. Cues={len(TEXTS)} languages=3")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
