package com.vocalstudio.app

object NativeAudioBridge {
    init {
        System.loadLibrary("vocalstudio")
    }

    external fun startEngine(deviceId: Int): Boolean
    external fun stopEngine()
    external fun startRecording(path: String)
    external fun stopRecording()
    external fun setMonitoring(enabled: Boolean)
    external fun getPeakLevel(): Float
    external fun setInputGain(gain: Float)
    external fun setFxEnabled(enabled: Boolean)

    external fun updateDspParams(
        gateOn: Boolean, gateThreshDb: Float,
        eqOn: Boolean, hpFreq: Float, bodyDb: Float, airDb: Float,
        deEssOn: Boolean, deEssAmount: Float,
        compOn: Boolean, compThreshDb: Float, compRatio: Float, compMakeupDb: Float,
        satOn: Boolean, satDrive: Float,
        doublerOn: Boolean, doublerMix: Float,
        delayOn: Boolean, delayMix: Float, delayMs: Float,
        reverbOn: Boolean, reverbMix: Float
    )
}
