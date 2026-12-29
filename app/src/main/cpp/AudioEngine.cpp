#include "AudioEngine.h"
#include <vector>
#include <cstring>

AudioEngine::AudioEngine() {
    dsp.init(48000.0f);
}

AudioEngine::~AudioEngine() {
    stopRecording();
    stopEngine();
}

bool AudioEngine::startEngine(int inputDeviceId) {
    stopEngine();
    currentDeviceId = inputDeviceId;

    // 1. Поток вывода (мониторинг в наушники)
    oboe::AudioStreamBuilder outBuilder;
    outBuilder.setDirection(oboe::Direction::Output)
              ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
              ->setSharingMode(oboe::SharingMode::Exclusive)
              ->setFormat(oboe::AudioFormat::Float)
              ->setChannelCount(1)
              ->setSampleRate(48000)
              ->setDataCallback(this)
              ->setErrorCallback(this);

    if (outBuilder.openStream(outputStream) != oboe::Result::OK) {
        return false;
    }

    // 2. Поток ввода (выбранный микрофон)
    oboe::AudioStreamBuilder inBuilder;
    inBuilder.setDirection(oboe::Direction::Input)
             ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
             ->setSharingMode(oboe::SharingMode::Exclusive)
             ->setFormat(oboe::AudioFormat::Float)
             ->setChannelCount(1)
             ->setSampleRate(48000)
             ->setInputPreset(oboe::InputPreset::Unprocessed);

    if (inputDeviceId > 0) {
        inBuilder.setDeviceId(inputDeviceId);
    }

    if (inBuilder.openStream(inputStream) != oboe::Result::OK) {
        outputStream->close();
        outputStream.reset();
        return false;
    }

    dsp.init(static_cast<float>(outputStream->getSampleRate()));

    inputStream->requestStart();
    outputStream->requestStart();
    isEngineRunning = true;
    return true;
}

void AudioEngine::stopEngine() {
    isEngineRunning = false;
    if (inputStream) {
        inputStream->stop();
        inputStream->close();
        inputStream.reset();
    }
    if (outputStream) {
        outputStream->stop();
        outputStream->close();
        outputStream.reset();
    }
}

void AudioEngine::startRecording(const std::string& filePath) {
    std::lock_guard<std::mutex> lock(fileMutex);
    if (wavFile.is_open()) {
        wavFile.close();
    }
    wavFile.open(filePath, std::ios::binary);
    if (wavFile.is_open()) {
        dataBytesWritten = 0;
        writeWavHeader(wavFile, 48000, 1);
        isRecording = true;
    }
}

void AudioEngine::stopRecording() {
    isRecording = false;
    std::lock_guard<std::mutex> lock(fileMutex);
    if (wavFile.is_open()) {
        finalizeWavHeader(wavFile, dataBytesWritten);
        wavFile.close();
    }
}

void AudioEngine::setMonitoringEnabled(bool enabled) {
    isMonitoring = enabled;
}

float AudioEngine::getPeakLevelLinear() {
    return currentPeak.exchange(0.0f);
}

void AudioEngine::resetPeakLevel() {
    currentPeak.store(0.0f);
}

oboe::DataCallbackResult AudioEngine::onAudioReady(
    oboe::AudioStream* audioStream,
    void* audioData,
    int32_t numFrames) {

    float* outBuffer = static_cast<float*>(audioData);
    std::vector<float> inBuffer(numFrames, 0.0f);

    if (inputStream) {
        auto result = inputStream->read(inBuffer.data(), numFrames, 0);
        if (!result) {
            std::memset(outBuffer, 0, numFrames * sizeof(float));
            return oboe::DataCallbackResult::Continue;
        }
    }

    std::vector<int16_t> pcm16Buffer;
    bool recordingNow = isRecording.load(std::memory_order_relaxed);
    if (recordingNow) {
        pcm16Buffer.resize(numFrames);
    }

    float maxPeak = currentPeak.load(std::memory_order_relaxed);
    bool monitorNow = isMonitoring.load(std::memory_order_relaxed);

    for (int32_t i = 0; i < numFrames; ++i) {
        float processed = dsp.processSample(inBuffer[i], params);

        float absVal = std::fabs(processed);
        if (absVal > maxPeak) {
            maxPeak = absVal;
        }

        // Вывод в наушники, только если включён мониторинг
        outBuffer[i] = monitorNow ? processed : 0.0f;

        if (recordingNow) {
            float clamped = std::clamp(processed, -1.0f, 1.0f);
            pcm16Buffer[i] = static_cast<int16_t>(clamped * 32767.0f);
        }
    }

    currentPeak.store(maxPeak, std::memory_order_relaxed);

    if (recordingNow) {
        std::lock_guard<std::mutex> lock(fileMutex);
        if (wavFile.is_open()) {
            uint32_t bytes = numFrames * sizeof(int16_t);
            wavFile.write(reinterpret_cast<const char*>(pcm16Buffer.data()), bytes);
            dataBytesWritten += bytes;
        }
    }

    return oboe::DataCallbackResult::Continue;
}

void AudioEngine::onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) {
    if (isEngineRunning) {
        startEngine(currentDeviceId);
    }
}

void AudioEngine::writeWavHeader(std::ofstream& file, int sampleRate, int channels) {
    uint32_t byteRate = sampleRate * channels * 2;
    uint16_t blockAlign = channels * 2;
    uint16_t bitsPerSample = 16;
    uint32_t subchunk2Size = 0;
    uint32_t chunkSize = 36 + subchunk2Size;

    file.write("RIFF", 4);
    file.write(reinterpret_cast<const char*>(&chunkSize), 4);
    file.write("WAVE", 4);
    file.write("fmt ", 4);
    uint32_t subchunk1Size = 16;
    uint16_t audioFormat = 1; // PCM
    file.write(reinterpret_cast<const char*>(&subchunk1Size), 4);
    file.write(reinterpret_cast<const char*>(&audioFormat), 2);
    uint16_t numChannels = channels;
    file.write(reinterpret_cast<const char*>(&numChannels), 2);
    uint32_t sr = sampleRate;
    file.write(reinterpret_cast<const char*>(&sr), 4);
    file.write(reinterpret_cast<const char*>(&byteRate), 4);
    file.write(reinterpret_cast<const char*>(&blockAlign), 2);
    file.write(reinterpret_cast<const char*>(&bitsPerSample), 2);
    file.write("data", 4);
    file.write(reinterpret_cast<const char*>(&subchunk2Size), 4);
}

void AudioEngine::finalizeWavHeader(std::ofstream& file, uint32_t dataSize) {
    uint32_t chunkSize = 36 + dataSize;
    file.seekp(4, std::ios::beg);
    file.write(reinterpret_cast<const char*>(&chunkSize), 4);
    file.seekp(40, std::ios::beg);
    file.write(reinterpret_cast<const char*>(&dataSize), 4);
}
