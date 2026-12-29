package com.vocalstudio.app

import kotlin.math.abs

data class AudioInputDevice(
    val id: Int,
    val nameRu: String,
    val nameEn: String,
    val isExternal: Boolean = false
)

data class EqSubPreset(
    val id: String,
    val nameRu: String,
    val nameEn: String,
    val hpFreq: Float,
    val bodyDb: Float,
    val airDb: Float
)

data class CompSubPreset(
    val id: String,
    val nameRu: String,
    val nameEn: String,
    val threshDb: Float,
    val ratio: Float,
    val makeupDb: Float
)

val EQ_SUB_PRESETS = listOf(
    EqSubPreset("flat", "Ровный", "Flat", 60f, 0f, 0f),
    EqSubPreset("presence", "Чёткость", "Presence", 95f, 1.0f, 3.5f),
    EqSubPreset("warm", "Тёплый низ", "Warm Low", 75f, 4.5f, 1.5f),
    EqSubPreset("bright", "Яркий верх", "Bright Air", 110f, -1.0f, 5.0f)
)

val COMP_SUB_PRESETS = listOf(
    CompSubPreset("soft", "Мягкий", "Soft", -22f, 2.5f, 2.5f),
    CompSubPreset("vocal", "Вокальный", "Vocal", -18f, 3.8f, 3.5f),
    CompSubPreset("dense", "Плотный", "Dense", -14f, 5.5f, 5.0f)
)

data class FxSettings(
    val gateOn: Boolean = false,
    val gateThreshDb: Float = -45f,
    val eqOn: Boolean = false,
    val hpFreq: Float = 85f,
    val bodyDb: Float = 0f,
    val airDb: Float = 0f,
    val deEssOn: Boolean = false,
    val deEssAmount: Float = 0.4f,
    val compOn: Boolean = false,
    val compThreshDb: Float = -18f,
    val compRatio: Float = 3.5f,
    val compMakeupDb: Float = 3.0f,
    val satOn: Boolean = false,
    val satDrive: Float = 0.25f,
    val doublerOn: Boolean = false,
    val doublerMix: Float = 0.25f,
    val delayOn: Boolean = false,
    val delayMix: Float = 0.18f,
    val delayMs: Float = 260f,
    val reverbOn: Boolean = false,
    val reverbMix: Float = 0.15f
) {
    fun getActiveEqPresetName(isRu: Boolean): String {
        val found = EQ_SUB_PRESETS.find {
            abs(it.hpFreq - hpFreq) < 2f &&
            abs(it.bodyDb - bodyDb) < 0.2f &&
            abs(it.airDb - airDb) < 0.2f
        }
        return if (found != null) {
            if (isRu) found.nameRu else found.nameEn
        } else {
            if (isRu) "Свой" else "Custom"
        }
    }

    fun getActiveCompPresetName(isRu: Boolean): String {
        val found = COMP_SUB_PRESETS.find {
            abs(it.threshDb - compThreshDb) < 0.5f &&
            abs(it.ratio - compRatio) < 0.2f &&
            abs(it.makeupDb - compMakeupDb) < 0.2f
        }
        return if (found != null) {
            if (isRu) found.nameRu else found.nameEn
        } else {
            if (isRu) "Свой" else "Custom"
        }
    }

    fun applyToNative() {
        NativeAudioBridge.updateDspParams(
            gateOn, gateThreshDb,
            eqOn, hpFreq, bodyDb, airDb,
            deEssOn, deEssAmount,
            compOn, compThreshDb, compRatio, compMakeupDb,
            satOn, satDrive,
            doublerOn, doublerMix,
            delayOn, delayMix, delayMs,
            reverbOn, reverbMix
        )
    }
}

data class VocalPreset(
    val id: String,
    val nameRu: String,
    val nameEn: String,
    val settings: FxSettings
)

// Фирменные пресеты в стиле ПО Maono
val MAONO_PRESETS = listOf(
    VocalPreset(
        id = "original",
        nameRu = "Original",
        nameEn = "Original",
        settings = FxSettings() // Все эффекты выключены
    ),
    VocalPreset(
        id = "podcast",
        nameRu = "Podcast",
        nameEn = "Podcast",
        settings = FxSettings(
            gateOn = true, gateThreshDb = -42f,
            eqOn = true, hpFreq = 95f, bodyDb = 1.0f, airDb = 3.5f,
            deEssOn = true, deEssAmount = 0.4f,
            compOn = true, compThreshDb = -18f, compRatio = 3.8f, compMakeupDb = 3.5f,
            satOn = true, satDrive = 0.15f
        )
    ),
    VocalPreset(
        id = "singing",
        nameRu = "Singing",
        nameEn = "Singing",
        settings = FxSettings(
            gateOn = true, gateThreshDb = -48f,
            eqOn = true, hpFreq = 110f, bodyDb = -1.0f, airDb = 5.0f,
            deEssOn = true, deEssAmount = 0.45f,
            compOn = true, compThreshDb = -18f, compRatio = 3.8f, compMakeupDb = 3.5f,
            doublerOn = true, doublerMix = 0.22f,
            reverbOn = true, reverbMix = 0.20f
        )
    ),
    VocalPreset(
        id = "deep_voice",
        nameRu = "Deep Voice",
        nameEn = "Deep Voice",
        settings = FxSettings(
            gateOn = true, gateThreshDb = -44f,
            eqOn = true, hpFreq = 75f, bodyDb = 4.5f, airDb = 1.5f,
            deEssOn = true, deEssAmount = 0.35f,
            compOn = true, compThreshDb = -14f, compRatio = 5.5f, compMakeupDb = 5.0f,
            satOn = true, satDrive = 0.30f
        )
    ),
    VocalPreset(
        id = "asmr",
        nameRu = "ASMR",
        nameEn = "ASMR",
        settings = FxSettings(
            gateOn = false,
            eqOn = true, hpFreq = 60f, bodyDb = 0f, airDb = 0f,
            deEssOn = true, deEssAmount = 0.5f,
            compOn = true, compThreshDb = -22f, compRatio = 2.5f, compMakeupDb = 2.5f
        )
    )
)

data class TakeItem(
    val fileName: String,
    val displayName: String,
    val durationSec: Float,
    val waveform: List<Float>
)
