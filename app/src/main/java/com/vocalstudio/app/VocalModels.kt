package com.vocalstudio.app

data class AudioInputDevice(
    val id: Int,
    val nameRu: String,
    val nameEn: String
)

data class FxSettings(
    val gateOn: Boolean = true,
    val gateThreshDb: Float = -45f,
    val eqOn: Boolean = true,
    val hpFreq: Float = 85f,
    val airDb: Float = 2.5f,
    val deEssOn: Boolean = true,
    val deEssAmount: Float = 0.4f,
    val compOn: Boolean = true,
    val compThreshDb: Float = -18f,
    val compRatio: Float = 3.5f,
    val compMakeupDb: Float = 3.0f,
    val satOn: Boolean = false,
    val satDrive: Float = 0.25f,
    val delayOn: Boolean = false,
    val delayMix: Float = 0.18f,
    val delayMs: Float = 260f,
    val reverbOn: Boolean = true,
    val reverbMix: Float = 0.15f
) {
    fun applyToNative() {
        NativeAudioBridge.updateDspParams(
            gateOn, gateThreshDb,
            eqOn, hpFreq, airDb,
            deEssOn, deEssAmount,
            compOn, compThreshDb, compRatio, compMakeupDb,
            satOn, satDrive,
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

val DEFAULT_PRESETS = listOf(
    VocalPreset(
        id = "pop",
        nameRu = "Поп-вокал",
        nameEn = "Pop Vocal",
        settings = FxSettings(
            gateOn = true, gateThreshDb = -46f,
            eqOn = true, hpFreq = 90f, airDb = 3.5f,
            deEssOn = true, deEssAmount = 0.45f,
            compOn = true, compThreshDb = -18f, compRatio = 3.5f, compMakeupDb = 3.5f,
            satOn = true, satDrive = 0.15f,
            delayOn = false,
            reverbOn = true, reverbMix = 0.18f
        )
    ),
    VocalPreset(
        id = "rap",
        nameRu = "Рэп / Речитатив",
        nameEn = "Rap / Tight",
        settings = FxSettings(
            gateOn = true, gateThreshDb = -40f,
            eqOn = true, hpFreq = 100f, airDb = 2.0f,
            deEssOn = true, deEssAmount = 0.5f,
            compOn = true, compThreshDb = -15f, compRatio = 5.0f, compMakeupDb = 4.5f,
            satOn = true, satDrive = 0.25f,
            delayOn = false,
            reverbOn = true, reverbMix = 0.06f
        )
    ),
    VocalPreset(
        id = "podcast",
        nameRu = "Подкаст / Диктор",
        nameEn = "Podcast / Broadcast",
        settings = FxSettings(
            gateOn = true, gateThreshDb = -42f,
            eqOn = true, hpFreq = 80f, airDb = 1.5f,
            deEssOn = true, deEssAmount = 0.35f,
            compOn = true, compThreshDb = -16f, compRatio = 4.0f, compMakeupDb = 4.0f,
            satOn = true, satDrive = 0.12f,
            delayOn = false,
            reverbOn = false
        )
    ),
    VocalPreset(
        id = "rock",
        nameRu = "Рок / Драйв",
        nameEn = "Rock / Drive",
        settings = FxSettings(
            gateOn = true, gateThreshDb = -44f,
            eqOn = true, hpFreq = 110f, airDb = 3.0f,
            deEssOn = true, deEssAmount = 0.4f,
            compOn = true, compThreshDb = -14f, compRatio = 6.0f, compMakeupDb = 5.0f,
            satOn = true, satDrive = 0.55f,
            delayOn = true, delayMix = 0.15f, delayMs = 220f,
            reverbOn = true, reverbMix = 0.20f
        )
    ),
    VocalPreset(
        id = "lofi",
        nameRu = "Лоу-фай",
        nameEn = "Lo-Fi Warm",
        settings = FxSettings(
            gateOn = false,
            eqOn = true, hpFreq = 180f, airDb = -2.0f,
            deEssOn = false,
            compOn = true, compThreshDb = -20f, compRatio = 4.0f, compMakeupDb = 3.0f,
            satOn = true, satDrive = 0.70f,
            delayOn = true, delayMix = 0.22f, delayMs = 310f,
            reverbOn = true, reverbMix = 0.28f
        )
    ),
    VocalPreset(
        id = "acoustic",
        nameRu = "Акустика / Эхо",
        nameEn = "Acoustic / Space",
        settings = FxSettings(
            gateOn = true, gateThreshDb = -50f,
            eqOn = true, hpFreq = 75f, airDb = 4.0f,
            deEssOn = true, deEssAmount = 0.3f,
            compOn = true, compThreshDb = -22f, compRatio = 2.5f, compMakeupDb = 2.5f,
            satOn = false,
            delayOn = true, delayMix = 0.20f, delayMs = 340f,
            reverbOn = true, reverbMix = 0.32f
        )
    )
)

data class TakeItem(
    val fileName: String,
    val displayName: String,
    val durationSec: Float,
    val waveform: List<Float>
)
