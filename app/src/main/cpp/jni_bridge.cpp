#include <jni.h>
#include <string>
#include "AudioEngine.h"

static AudioEngine* engine = nullptr;

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_vocalstudio_app_NativeAudioBridge_startEngine(JNIEnv* env, jobject, jint deviceId) {
    if (!engine) engine = new AudioEngine();
    return engine->startEngine(deviceId) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_vocalstudio_app_NativeAudioBridge_stopEngine(JNIEnv* env, jobject) {
    if (engine) {
        engine->stopRecording();
        engine->stopEngine();
        delete engine;
        engine = nullptr;
    }
}

JNIEXPORT void JNICALL
Java_com_vocalstudio_app_NativeAudioBridge_startRecording(JNIEnv* env, jobject, jstring path) {
    if (!engine) return;
    const char* nativePath = env->GetStringUTFChars(path, nullptr);
    engine->startRecording(std::string(nativePath));
    env->ReleaseStringUTFChars(path, nativePath);
}

JNIEXPORT void JNICALL
Java_com_vocalstudio_app_NativeAudioBridge_stopRecording(JNIEnv* env, jobject) {
    if (engine) engine->stopRecording();
}

JNIEXPORT void JNICALL
Java_com_vocalstudio_app_NativeAudioBridge_setMonitoring(JNIEnv* env, jobject, jboolean enabled) {
    if (engine) engine->setMonitoringEnabled(enabled == JNI_TRUE);
}

JNIEXPORT jfloat JNICALL
Java_com_vocalstudio_app_NativeAudioBridge_getPeakLevel(JNIEnv* env, jobject) {
    return engine ? engine->getPeakLevelLinear() : 0.0f;
}

JNIEXPORT void JNICALL
Java_com_vocalstudio_app_NativeAudioBridge_setInputGain(JNIEnv* env, jobject, jfloat gain) {
    if (engine) engine->params.inputGain.store(gain);
}

JNIEXPORT void JNICALL
Java_com_vocalstudio_app_NativeAudioBridge_setFxEnabled(JNIEnv* env, jobject, jboolean enabled) {
    if (engine) engine->params.fxEnabled.store(enabled == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_vocalstudio_app_NativeAudioBridge_updateDspParams(
    JNIEnv* env, jobject,
    jboolean gateOn, jfloat gateThreshDb,
    jboolean eqOn, jfloat hpFreq, jfloat bodyDb, jfloat airDb,
    jboolean deEssOn, jfloat deEssAmount,
    jboolean compOn, jfloat compThreshDb, jfloat compRatio, jfloat compMakeupDb,
    jboolean satOn, jfloat satDrive,
    jboolean doublerOn, jfloat doublerMix,
    jboolean delayOn, jfloat delayMix, jfloat delayMs,
    jboolean reverbOn, jfloat reverbMix
) {
    if (!engine) return;
    engine->params.gateEnabled.store(gateOn == JNI_TRUE);
    engine->params.gateThresholdDb.store(gateThreshDb);
    engine->params.eqEnabled.store(eqOn == JNI_TRUE);
    engine->params.highPassFreq.store(hpFreq);
    engine->params.bodyGainDb.store(bodyDb);
    engine->params.airGainDb.store(airDb);
    engine->params.deEsserEnabled.store(deEssOn == JNI_TRUE);
    engine->params.deEsserAmount.store(deEssAmount);
    engine->params.compEnabled.store(compOn == JNI_TRUE);
    engine->params.compThresholdDb.store(compThreshDb);
    engine->params.compRatio.store(compRatio);
    engine->params.compMakeupDb.store(compMakeupDb);
    engine->params.satEnabled.store(satOn == JNI_TRUE);
    engine->params.satDrive.store(satDrive);
    engine->params.doublerEnabled.store(doublerOn == JNI_TRUE);
    engine->params.doublerMix.store(doublerMix);
    engine->params.delayEnabled.store(delayOn == JNI_TRUE);
    engine->params.delayMix.store(delayMix);
    engine->params.delayTimeMs.store(delayMs);
    engine->params.reverbEnabled.store(reverbOn == JNI_TRUE);
    engine->params.reverbMix.store(reverbMix);
}

} // extern "C"
