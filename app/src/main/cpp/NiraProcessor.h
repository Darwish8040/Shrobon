#pragma once

#include <jni.h>
#include <android/api-level.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <memory>
#include <thread>
#include "deepfilter_bridge.h"
#include "NiraSourceEngine.h"
#include "NiraVoiceLeveler.h"

namespace shrobon {

class NiraProcessor {
public:
    static constexpr int Hop = NiraSourceEngine::Hop;

    static bool supported() {
#if defined(__aarch64__)
        return android_get_device_api_level() >= 29;
#else
        return false;
#endif
    }

    ~NiraProcessor() { release(); }

    bool configure(JNIEnv *, const uint8_t *bytes, size_t length) {
        release();
        if (!supported() || !bytes || length == 0 || length > 32U * 1024U * 1024U) return false;
        mCore = std::make_unique<NiraSourceEngine>();
        if (!mCore->configure(bytes, length) || !warmup()) return false;
        mGeneration.store(1);
        mFailed.store(false);
        mStop.store(false);
        mReady.store(true);
        mWorker = std::thread([this] { run(); });
        return true;
    }

    void release() {
        mStop.store(true, std::memory_order_release);
        if (mWorker.joinable()) mWorker.join();
        mCore.reset();
        mReady.store(false);
        mFailed.store(false);
        mIncoming.clear();
        mOutgoing.clear();
        mFrameMicros.store(0);
        mOverruns.store(0);
        mSequence.store(0);
        mExpiredFrames.store(0);
        mProcessedFrames.store(0);
    }

    void resetStreamingState() {
        mReady.store(false, std::memory_order_release);
        mGeneration.fetch_add(1, std::memory_order_acq_rel);
    }

    void setSuppression(float preference) {
        mSuppression.store(std::isfinite(preference) ? std::clamp(preference, 0.0F, 1.0F) : 0.90F);
    }

    bool process(const float *input, float *output, ShrobonDfMetadata &metadata) {
        std::fill_n(output, Hop, 0.0F);
        metadata = {};
        metadata.abi_version = 1;
        const auto sequence = mSequence.fetch_add(1, std::memory_order_acq_rel) + 1;
        if (mFailed.load(std::memory_order_acquire)) return false;
        if (!mReady.load(std::memory_order_acquire)) return true;
        Packet packet;
        packet.generation = mGeneration.load(std::memory_order_acquire);
        packet.sequence = sequence;
        std::copy_n(input, Hop, packet.samples.begin());
        if (!mIncoming.push(packet)) {
            mFailed.store(true, std::memory_order_release);
            return false;
        }
        while (mOutgoing.pop(packet)) {
            if (packet.generation == mGeneration.load(std::memory_order_acquire)) {
                if (expired(packet.sequence)) {
                    expireStreamingState();
                    break;
                }
                std::copy(packet.samples.begin(), packet.samples.end(), output);
                break;
            }
        }
        return true;
    }

    uint32_t frameMicros() const { return mFrameMicros.load(std::memory_order_relaxed); }
    uint32_t takeOverruns() { return mOverruns.exchange(0, std::memory_order_relaxed); }
    uint32_t processedFrames() const { return mProcessedFrames.load(std::memory_order_relaxed); }
    uint32_t expiredFrames() const { return mExpiredFrames.load(std::memory_order_relaxed); }

#ifndef NDEBUG
    void stallWorkerForTesting(uint32_t millis) { mTestStallMillis.store(millis); }
    uint32_t expiredFramesForTesting() const { return mExpiredFrames.load(); }
    bool processSynchronouslyForTesting(const float *input, float *output, float strength) {
        return mReady.load() && mCore && mCore->process(input, output, strength);
    }
#endif

private:
    struct Packet {
        uint32_t generation = 0;
        uint32_t sequence = 0;
        std::array<float, Hop> samples{};
    };

    class Queue {
    public:
        bool push(const Packet &packet) {
            const auto write = mWrite.load(std::memory_order_relaxed);
            if (write - mRead.load(std::memory_order_acquire) >= Capacity) return false;
            mPackets[write % Capacity] = packet;
            mWrite.store(write + 1, std::memory_order_release);
            return true;
        }
        bool pop(Packet &packet) {
            const auto read = mRead.load(std::memory_order_relaxed);
            if (read == mWrite.load(std::memory_order_acquire)) return false;
            packet = mPackets[read % Capacity];
            mRead.store(read + 1, std::memory_order_release);
            return true;
        }
        void clear() { mRead.store(0); mWrite.store(0); }
    private:
        static constexpr uint32_t Capacity = 8;
        std::array<Packet, Capacity> mPackets{};
        std::atomic<uint32_t> mRead{0}, mWrite{0};
    };

    bool warmup() {
        std::array<float, Hop> zero{}, output{};
        for (int frame = 0; frame < 4; ++frame)
            if (!mCore->process(zero.data(), output.data(), 100.0F)) return false;
        return true;
    }

    bool expired(uint32_t sequence) const {
        return mSequence.load(std::memory_order_acquire) - sequence > 4;
    }

    void expireStreamingState() {
        mExpiredFrames.fetch_add(1, std::memory_order_relaxed);
        resetStreamingState();
    }

    void run() {
        uint32_t generation = 1;
        NiraVoiceLeveler leveler;
        Packet packet;
        while (!mStop.load(std::memory_order_acquire) && !mFailed.load(std::memory_order_acquire)) {
            const auto requested = mGeneration.load(std::memory_order_acquire);
            if (requested != generation) {
                mCore->reset();
                leveler.reset();
                generation = requested;
                if (!warmup()) {
                    mFailed.store(true, std::memory_order_release);
                    break;
                }
                if (generation == mGeneration.load(std::memory_order_acquire))
                    mReady.store(true, std::memory_order_release);
            }
            if (!mIncoming.pop(packet)) {
                std::this_thread::sleep_for(std::chrono::milliseconds(1));
                continue;
            }
            if (packet.generation != generation) continue;
#ifndef NDEBUG
            const auto stall = mTestStallMillis.exchange(0);
            if (stall > 0) std::this_thread::sleep_for(std::chrono::milliseconds(stall));
#endif
            if (expired(packet.sequence)) {
                expireStreamingState();
                continue;
            }
            const auto started = std::chrono::steady_clock::now();
            std::array<float, Hop> output{};
            if (!mCore->process(packet.samples.data(), output.data(),
                                mSuppression.load(std::memory_order_relaxed) * 100.0F)) {
                mFailed.store(true, std::memory_order_release);
                break;
            }
            leveler.process(output.data(), output.size(), mCore->retainedVoiceBand());
            packet.samples = output;
            mProcessedFrames.fetch_add(1, std::memory_order_relaxed);
            const auto elapsed = std::chrono::duration_cast<std::chrono::microseconds>(
                std::chrono::steady_clock::now() - started).count();
            mFrameMicros.store(static_cast<uint32_t>(std::min<int64_t>(elapsed, UINT32_MAX)));
            if (elapsed > 10000) mOverruns.fetch_add(1, std::memory_order_relaxed);
            if (expired(packet.sequence)) {
                expireStreamingState();
                continue;
            }
            mOutgoing.push(packet);
        }
    }

    std::unique_ptr<NiraSourceEngine> mCore;
    std::thread mWorker;
    Queue mIncoming, mOutgoing;
    std::atomic<bool> mStop{true}, mFailed{false}, mReady{false};
    std::atomic<uint32_t> mGeneration{1}, mFrameMicros{0}, mOverruns{0};
    std::atomic<uint32_t> mSequence{0}, mExpiredFrames{0}, mProcessedFrames{0};
#ifndef NDEBUG
    std::atomic<uint32_t> mTestStallMillis{0};
#endif
    std::atomic<float> mSuppression{0.90F};
};

}
