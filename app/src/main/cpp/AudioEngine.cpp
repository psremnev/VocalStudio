#pragma once
#include <oboe/Oboe.h>
#include <fstream>
#include <string>
#include <vector>
#include <atomic>
#include <mutex>
#include <algorithm>
#include "VocalDsp.h"

class AudioEngine : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    DspParams params;

    bool startEngine(int inputDeviceId) {
        std::lock_guard<std::mutex> lock(engineMutex);
        stopEngineInternal();

        // 1. Входной поток (микрофон)
        oboe::AudioStreamBuilder inBuilder;
        inBuilder.setDirection(oboe::Direction::Input)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Shared)
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(oboe::ChannelCount::Mono)
            ->setSampleRate(48000)
            ->setInputPreset(oboe::InputPreset::VoiceRecognition)
            ->setDataCallback(this)
            ->setErrorCallback(this);

        if (inputDeviceId > 0) {
            inBuilder.setDeviceId(inputDeviceId);
        }

        if (inBuilder.openStream(inStream) != oboe::Result::OK || !inStream) {
            // Фолбэк на дефолтное устройство, если USB-ID ещё не готов
            oboe::AudioStreamBuilder fallbackBuilder;
            fallbackBuilder.setDirection(oboe::Direction::Input)
                ->setPerformanceMode(oboe::PerformanceMode::None)
                ->setSharingMode(oboe::SharingMode::Shared)
                ->setFormat(oboe::AudioFormat::Float)
                ->setChannelCount(oboe::ChannelCount::Mono)
                ->setSampleRate(48000)
                ->setDataCallback(this)
                ->setErrorCallback(this);
            if (fallbackBuilder.openStream(inStream) != oboe::Result::OK || !inStream) {
                return false;
            }
        }

        // 2. Выходной поток (наушники для мониторинга)
        oboe::AudioStreamBuilder outBuilder;
        outBuilder.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Shared)
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(oboe::ChannelCount::Mono)
            ->setSampleRate(inStream->getSampleRate())
            ->setErrorCallback(this);

        if (outBuilder.openStream(outStream) != oboe::Result::OK || !outStream) {
            inStream->close();
            inStream.reset();
            return false;
        }

        float actualSr = static_cast<float>(inStream->getSampleRate());
        if (actualSr <= 0.0f) actualSr = 48000.0f;
        dsp.init(actualSr);

        isRunning.store(true);
        outStream->requestStart();
        if (inStream->requestStart() != oboe::Result::OK) {
            stopEngineInternal();
            return false;
        }
        return true;
    }

    void stopEngine() {
        std::lock_guard<std::mutex> lock(engineMutex);
        stopEngineInternal();
    }

    void startRecording(const std::string& filePath) {
        std::lock_guard<std::mutex> lock(fileMutex);
        if (wavFile.is_open()) wavFile.close();
        wavFile.open(filePath, std::ios::binary);
        if (!wavFile.is_open()) return;

        uint32_t sr = inStream ? static_cast<uint32_t>(inStream->getSampleRate()) : 48000;
        writeWavHeader(wavFile, 0, sr);
        recordedBytes = 0;
        isRecording.store(true);
    }

    void stopRecording() {
        isRecording.store(false);
        std::lock_guard<std::mutex> lock(fileMutex);
        if (wavFile.is_open()) {
            uint32_t sr = inStream ? static_cast<uint32_t>(inStream->getSampleRate()) : 48000;
            wavFile.seekp(0);
            writeWavHeader(wavFile, recordedBytes, sr);
            wavFile.close();
        }
    }

    void setMonitoringEnabled(bool enabled) {
        monitoringEnabled.store(enabled);
    }

    float getPeakLevelLinear() {
        return peakLevel.exchange(0.0f);
    }

    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* stream,
        void* audioData,
        int32_t numFrames
    ) override {
        if (!isRunning.load(std::memory_order_acquire) || !audioData || numFrames <= 0) {
            return oboe::DataCallbackResult::Stop;
        }

        float* input = static_cast<float*>(audioData);
        if (tempOut.size() < static_cast<size_t>(numFrames)) {
            tempOut.resize(numFrames);
        }
        if (pcm16Buf.size() < static_cast<size_t>(numFrames)) {
            pcm16Buf.resize(numFrames);
        }

        float localPeak = 0.0f;
        for (int32_t i = 0; i < numFrames; ++i) {
            float processed = dsp.processSample(input[i], params);
            tempOut[i] = processed;

            float absVal = std::fabs(processed);
            if (absVal > localPeak) localPeak = absVal;

            float clamped = std::clamp(processed, -1.0f, 1.0f);
            pcm16Buf[i] = static_cast<int16_t>(clamped * 32767.0f);
        }

        float prevPeak = peakLevel.load();
        if (localPeak > prevPeak) peakLevel.store(localPeak);

        if (isRecording.load(std::memory_order_relaxed)) {
            std::lock_guard<std::mutex> lock(fileMutex);
            if (wavFile.is_open()) {
                size_t bytesToWrite = static_cast<size_t>(numFrames) * sizeof(int16_t);
                wavFile.write(reinterpret_cast<const char*>(pcm16Buf.data()), bytesToWrite);
                recordedBytes += static_cast<uint32_t>(bytesToWrite);
            }
        }

        if (monitoringEnabled.load(std::memory_order_relaxed) && outStream &&
            outStream->getState() == oboe::StreamState::Started) {
            outStream->write(tempOut.data(), numFrames, 0);
        }

        return oboe::DataCallbackResult::Continue;
    }

    void onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) override {
        isRunning.store(false);
    }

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

    void stopEngineInternal() {
        isRunning.store(false);
        if (inStream) {
            inStream->requestStop();
            inStream->close();
            inStream.reset();
        }
        if (outStream) {
            outStream->requestStop();
            outStream->close();
            outStream.reset();
        }
    }

    void writeWavHeader(std::ofstream& out, uint32_t dataSize, uint32_t sampleRate) {
        uint32_t chunkSize = 36 + dataSize;
        uint16_t audioFormat = 1;
        uint16_t numChannels = 1;
        uint16_t bitsPerSample = 16;
        uint32_t byteRate = sampleRate * numChannels * (bitsPerSample / 8);
        uint16_t blockAlign = numChannels * (bitsPerSample / 8);

        out.write("RIFF", 4);
        out.write(reinterpret_cast<const char*>(&chunkSize), 4);
        out.write("WAVE", 4);
        out.write("fmt ", 4);
        uint32_t subchunk1Size = 16;
        out.write(reinterpret_cast<const char*>(&subchunk1Size), 4);
        out.write(reinterpret_cast<const char*>(&audioFormat), 2);
        out.write(reinterpret_cast<const char*>(&numChannels), 2);
        out.write(reinterpret_cast<const char*>(&sampleRate), 4);
        out.write(reinterpret_cast<const char*>(&byteRate), 4);
        out.write(reinterpret_cast<const char*>(&blockAlign), 2);
        out.write(reinterpret_cast<const char*>(&bitsPerSample), 2);
        out.write("data", 4);
        out.write(reinterpret_cast<const char*>(&dataSize), 4);
    }
};
