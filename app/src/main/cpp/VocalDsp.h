#pragma once
#include <cmath>
#include <algorithm>
#include <vector>
#include <atomic>

struct DspParams {
    std::atomic<float> inputGain{1.0f};
    std::atomic<bool> fxEnabled{true};

    // 1. Noise Gate (по умолчанию выключен)
    std::atomic<bool> gateEnabled{false};
    std::atomic<float> gateThresholdDb{-45.0f};

    // 2. EQ (High-Pass + Low Body + High Air)
    std::atomic<bool> eqEnabled{false};
    std::atomic<float> highPassFreq{85.0f};
    std::atomic<float> bodyGainDb{0.0f};
    std::atomic<float> airGainDb{0.0f};

    // 3. De-Esser
    std::atomic<bool> deEsserEnabled{false};
    std::atomic<float> deEsserAmount{0.4f};

    // 4. Compressor
    std::atomic<bool> compEnabled{false};
    std::atomic<float> compThresholdDb{-18.0f};
    std::atomic<float> compRatio{3.5f};
    std::atomic<float> compMakeupDb{3.0f};

    // 5. Warm Saturation
    std::atomic<bool> satEnabled{false};
    std::atomic<float> satDrive{0.25f};

    // 6. Vocal Doubler / Chorus
    std::atomic<bool> doublerEnabled{false};
    std::atomic<float> doublerMix{0.25f};

    // 7. Delay
    std::atomic<bool> delayEnabled{false};
    std::atomic<float> delayMix{0.18f};
    std::atomic<float> delayTimeMs{260.0f};

    // 8. Reverb
    std::atomic<bool> reverbEnabled{false};
    std::atomic<float> reverbMix{0.15f};

    // 9. Limiter
    std::atomic<float> limiterCeilingDb{-0.8f};
};

class VocalDspChain {
public:
    void init(float sampleRate) {
        sr = sampleRate;
        delayBuffer.assign(static_cast<size_t>(sr), 0.0f);
        delayWriteIdx = 0;

        doublerBuffer.assign(static_cast<size_t>(sr * 0.1f), 0.0f);
        doublerIdx = 0;
        lfoPhase = 0.0f;

        const int combLengths[4] = {1557, 1617, 1491, 1422};
        for (int i = 0; i < 4; ++i) {
            size_t len = static_cast<size_t>(combLengths[i] * (sr / 44100.0f));
            combBuffers[i].assign(len, 0.0f);
            combIdx[i] = 0;
        }
    }

    float processSample(float in, const DspParams& p) {
        float x = in * p.inputGain.load(std::memory_order_relaxed);

        if (!p.fxEnabled.load(std::memory_order_relaxed)) {
            return std::clamp(x, -0.98f, 0.98f);
        }

        // 1. EQ (High-Pass + Low Body + Air)
        if (p.eqEnabled.load(std::memory_order_relaxed)) {
            float fc = p.highPassFreq.load(std::memory_order_relaxed);
            float rc = 1.0f / (2.0f * 3.14159265f * fc);
            float dt = 1.0f / sr;
            float alpha = rc / (rc + dt);
            float hp = alpha * (hpPrevOut + x - hpPrevIn);
            hpPrevIn = x;
            hpPrevOut = hp;
            x = hp;

            // Низкая середина ("Тело голоса" ~160 Гц)
            lpBodyState += 0.022f * (x - lpBodyState);
            float bodyLin = dbToLinear(p.bodyGainDb.load(std::memory_order_relaxed)) - 1.0f;
            x += lpBodyState * bodyLin * 0.6f;

            // Высокие частоты ("Воздух")
            float highShelf = x - lpAirState;
            lpAirState += 0.25f * (x - lpAirState);
            float airLin = dbToLinear(p.airGainDb.load(std::memory_order_relaxed)) - 1.0f;
            x += highShelf * airLin * 0.5f;
        }

        // 2. Noise Gate
        if (p.gateEnabled.load(std::memory_order_relaxed)) {
            float absX = std::fabs(x);
            gateEnv = (absX > gateEnv) ? (0.9f * gateEnv + 0.1f * absX)
                                       : (0.9992f * gateEnv + 0.0008f * absX);
            float thresh = dbToLinear(p.gateThresholdDb.load(std::memory_order_relaxed));
            float targetGain = (gateEnv >= thresh) ? 1.0f : 0.04f;
            gateGain = 0.995f * gateGain + 0.005f * targetGain;
            x *= gateGain;
        }

        // 3. De-Esser
        if (p.deEsserEnabled.load(std::memory_order_relaxed)) {
            float sibilance = x - deEssLp;
            deEssLp += 0.45f * (x - deEssLp);
            float sibLevel = std::fabs(sibilance);
            if (sibLevel > 0.12f) {
                float amount = p.deEsserAmount.load(std::memory_order_relaxed);
                float reduction = 1.0f - std::min(0.65f, (sibLevel - 0.12f) * amount * 3.0f);
                x = deEssLp + sibilance * reduction;
            }
        }

        // 4. Compressor
        if (p.compEnabled.load(std::memory_order_relaxed)) {
            float absX = std::fabs(x) + 1e-6f;
            compEnv += (absX > compEnv ? 0.01f : 0.0004f) * (absX - compEnv);
            float envDb = linearToDb(compEnv);
            float threshDb = p.compThresholdDb.load(std::memory_order_relaxed);
            float ratio = std::max(1.0f, p.compRatio.load(std::memory_order_relaxed));
            float makeupDb = p.compMakeupDb.load(std::memory_order_relaxed);

            float gainDb = makeupDb;
            if (envDb > threshDb) {
                gainDb -= (envDb - threshDb) * (1.0f - 1.0f / ratio);
            }
            x *= dbToLinear(gainDb);
        }

        // 5. Warm Saturation
        if (p.satEnabled.load(std::memory_order_relaxed)) {
            float drive = 1.0f + p.satDrive.load(std::memory_order_relaxed) * 3.0f;
            x = std::tanh(x * drive) / std::tanh(drive);
        }

        // 6. Vocal Doubler / Chorus (утолщение голоса)
        if (p.doublerEnabled.load(std::memory_order_relaxed) && !doublerBuffer.empty()) {
            doublerBuffer[doublerIdx] = x;
            lfoPhase += 2.0f * 3.14159265f * 1.4f / sr;
            if (lfoPhase > 6.283185f) lfoPhase -= 6.283185f;
            float modMs = 18.0f + 5.0f * std::sin(lfoPhase);
            size_t offset = static_cast<size_t>((modMs / 1000.0f) * sr);
            size_t rIdx = (doublerIdx + doublerBuffer.size() - offset) % doublerBuffer.size();
            float doubled = doublerBuffer[rIdx];
            doublerIdx = (doublerIdx + 1) % doublerBuffer.size();
            x += doubled * p.doublerMix.load(std::memory_order_relaxed);
        }

        // 7. Delay
        if (p.delayEnabled.load(std::memory_order_relaxed) && !delayBuffer.empty()) {
            size_t delaySamples = std::min(
                delayBuffer.size() - 1,
                static_cast<size_t>((p.delayTimeMs.load(std::memory_order_relaxed) / 1000.0f) * sr)
            );
            size_t readIdx = (delayWriteIdx + delayBuffer.size() - delaySamples) % delayBuffer.size();
            float delayed = delayBuffer[readIdx];
            delayBuffer[delayWriteIdx] = x + delayed * 0.35f;
            delayWriteIdx = (delayWriteIdx + 1) % delayBuffer.size();
            x += delayed * p.delayMix.load(std::memory_order_relaxed);
        }

        // 8. Reverb
        if (p.reverbEnabled.load(std::memory_order_relaxed)) {
            float wet = 0.0f;
            for (int i = 0; i < 4; ++i) {
                if (combBuffers[i].empty()) continue;
                float bufOut = combBuffers[i][combIdx[i]];
                combBuffers[i][combIdx[i]] = x + bufOut * 0.74f;
                combIdx[i] = (combIdx[i] + 1) % combBuffers[i].size();
                wet += bufOut;
            }
            wet *= 0.25f;
            float mix = p.reverbMix.load(std::memory_order_relaxed);
            x = x * (1.0f - mix * 0.4f) + wet * mix;
        }

        // 9. Limiter
        float ceiling = dbToLinear(p.limiterCeilingDb.load(std::memory_order_relaxed));
        return std::clamp(x, -ceiling, ceiling);
    }

private:
    float sr = 48000.0f;
    float hpPrevIn = 0.0f, hpPrevOut = 0.0f;
    float lpBodyState = 0.0f, lpAirState = 0.0f;
    float gateEnv = 0.0f, gateGain = 1.0f;
    float deEssLp = 0.0f;
    float compEnv = 0.0f;

    std::vector<float> doublerBuffer;
    size_t doublerIdx = 0;
    float lfoPhase = 0.0f;

    std::vector<float> delayBuffer;
    size_t delayWriteIdx = 0;

    std::vector<float> combBuffers[4];
    size_t combIdx[4] = {0, 0, 0, 0};

    static inline float dbToLinear(float db) { return std::pow(10.0f, db / 20.0f); }
    static inline float linearToDb(float lin) { return 20.0f * std::log10(std::max(lin, 1e-6f)); }
};
