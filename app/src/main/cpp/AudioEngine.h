#pragma once
#include <oboe/Oboe.h>
#include <fstream>
#include <string>
#include <vector>
#include <atomic>
#include <mutex>
#include "VocalDsp.h"

class AudioEngine : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    DspParams params;

    AudioEngine() = default;
    ~AudioEngine() override { stopEngine(); }

    bool startEngine(int inputDeviceId);
    void stopEngine();
    void startRecording(const std::string& filePath);
    void stopRecording();
    void setMonitoringEnabled(bool enabled);
    float getPeakLevelLinear();

    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* stream,
        void* audioData,
        int32_t numFrames
    ) override;

    void onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) override;

private:
    std::shared_ptr<oboe::AudioStream> inStream;
    std::shared_ptr<oboe::AudioStream> outStream;
    VocalDspChain dsp;

    std::vector<float> tempOut;
    std::vector<int16_t> pcm16Buf;

    std::atomic<bool> isRunning{false};
    std::atomic<bool> isRecording{false};
    std::atomic<bool> monitoringEnabled{false};
    std::atomic<float> peakLevel{0.0f};

    std::mutex engineMutex;
    std::mutex fileMutex;
    std::ofstream wavFile;
    uint32_t recordedBytes = 0;

    void stopEngineInternal();
    void writeWavHeader(std::ofstream& out, uint32_t dataSize, uint32_t sampleRate);
};
