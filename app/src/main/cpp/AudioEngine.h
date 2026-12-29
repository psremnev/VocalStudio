#pragma once
#include <oboe/Oboe.h>
#include <string>
#include <fstream>
#include <mutex>
#include <atomic>
#include "VocalDsp.h"

class AudioEngine : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    AudioEngine();
    ~AudioEngine();

    bool startEngine(int inputDeviceId);
    void stopEngine();

    void startRecording(const std::string& filePath);
    void stopRecording();

    void setMonitoringEnabled(bool enabled);
    float getPeakLevelLinear();
    void resetPeakLevel();

    DspParams params;

    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* audioStream,
        void* audioData,
        int32_t numFrames) override;

    void onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) override;

private:
    std::shared_ptr<oboe::AudioStream> inputStream;
    std::shared_ptr<oboe::AudioStream> outputStream;
    VocalDspChain dsp;

    std::atomic<bool> isEngineRunning{false};
    std::atomic<bool> isRecording{false};
    std::atomic<bool> isMonitoring{false};
    std::atomic<float> currentPeak{0.0f};

    std::mutex fileMutex;
    std::ofstream wavFile;
    uint32_t dataBytesWritten = 0;
    int32_t currentDeviceId = 0;

    void writeWavHeader(std::ofstream& file, int sampleRate, int channels);
    void finalizeWavHeader(std::ofstream& file, uint32_t dataSize);
};
