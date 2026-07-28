#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>

#include <algorithm>
#include <chrono>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

extern "C" {
#include "tic80.h"
}

namespace {

constexpr char kLogTag[] = "PixtridgeTic80";
constexpr int kWidth = TIC80_WIDTH;
constexpr int kHeight = TIC80_HEIGHT;
constexpr int kAudioSamples = TIC80_SAMPLERATE * TIC80_SAMPLE_CHANNELS / TIC80_FRAMERATE;

std::mutex runtimeMutex;
tic80* runtime = nullptr;
std::vector<uint8_t> cartridge;
std::string runtimeError;
bool exited = false;

uint64_t counter() {
    return static_cast<uint64_t>(std::chrono::steady_clock::now().time_since_epoch().count());
}

uint64_t frequency() {
    using Period = std::chrono::steady_clock::period;
    return static_cast<uint64_t>(Period::den / Period::num);
}

void trace(const char* text, uint8_t) {
    if (text) __android_log_print(ANDROID_LOG_DEBUG, kLogTag, "%s", text);
}

void error(const char* text) {
    runtimeError = text ? text : "Unknown TIC-80 Lua runtime error";
    __android_log_print(ANDROID_LOG_ERROR, kLogTag, "%s", runtimeError.c_str());
    exited = true;
}

void exitRuntime() {
    exited = true;
}

void destroyLocked() {
    if (runtime) tic80_delete(runtime);
    runtime = nullptr;
    cartridge.clear();
    runtimeError.clear();
    exited = false;
}

void createLocked() {
    if (runtime) return;
    runtime = tic80_create(TIC80_SAMPLERATE, TIC80_PIXEL_COLOR_ARGB8888);
    if (!runtime) return;
    runtime->callback.trace = trace;
    runtime->callback.error = error;
    runtime->callback.exit = exitRuntime;
}

uint8_t mapButtons(uint32_t buttons) {
    uint8_t result = 0;
    if (buttons & (1u << 2)) result |= 1u << 0; // up
    if (buttons & (1u << 3)) result |= 1u << 1; // down
    if (buttons & (1u << 0)) result |= 1u << 2; // left
    if (buttons & (1u << 1)) result |= 1u << 3; // right
    if (buttons & (1u << 4)) result |= 1u << 4; // A
    if (buttons & (1u << 5)) result |= 1u << 5; // B
    return result;
}

uint16_t argbToRgb565(uint32_t color) {
    uint8_t red = static_cast<uint8_t>((color >> 16) & 0xff);
    uint8_t green = static_cast<uint8_t>((color >> 8) & 0xff);
    uint8_t blue = static_cast<uint8_t>(color & 0xff);
    return static_cast<uint16_t>(((red & 0xf8) << 8)
            | ((green & 0xfc) << 3) | (blue >> 3));
}

}  // namespace

extern "C" JNIEXPORT void JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeTic80Load(
        JNIEnv* env, jclass, jbyteArray bytes) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    destroyLocked();
    createLocked();
    if (!runtime) {
        jclass type = env->FindClass("java/lang/IllegalStateException");
        env->ThrowNew(type, "Could not create TIC-80 runtime");
        return;
    }
    jsize length = env->GetArrayLength(bytes);
    cartridge.resize(static_cast<size_t>(length));
    env->GetByteArrayRegion(bytes, 0, length,
            reinterpret_cast<jbyte*>(cartridge.data()));
    tic80_load(runtime, cartridge.data(), length);
    runtimeError.clear();
    exited = false;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeTic80RunFrame(
        JNIEnv* env, jclass, jobject bitmap, jshortArray audio, jint buttons) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    if (!runtime || exited) return 0;
    tic80_input input{};
    input.gamepads.first.data = mapButtons(static_cast<uint32_t>(buttons));
    tic80_tick(runtime, input, counter, frequency);
    tic80_sound(runtime);

    AndroidBitmapInfo info{};
    void* pixels = nullptr;
    if (AndroidBitmap_getInfo(env, bitmap, &info) == ANDROID_BITMAP_RESULT_SUCCESS
            && info.format == ANDROID_BITMAP_FORMAT_RGB_565
            && AndroidBitmap_lockPixels(env, bitmap, &pixels) == ANDROID_BITMAP_RESULT_SUCCESS) {
        const uint32_t* source = runtime->screen
                + TIC80_MARGIN_TOP * TIC80_FULLWIDTH + TIC80_MARGIN_LEFT;
        int rows = std::min<int>(info.height, kHeight);
        int columns = std::min<int>(info.width, kWidth);
        for (int y = 0; y < rows; ++y) {
            auto* destination = reinterpret_cast<uint16_t*>(
                    static_cast<uint8_t*>(pixels) + y * info.stride);
            for (int x = 0; x < columns; ++x) {
                destination[x] = argbToRgb565(source[y * TIC80_FULLWIDTH + x]);
            }
        }
        AndroidBitmap_unlockPixels(env, bitmap);
    }

    jsize capacity = env->GetArrayLength(audio);
    jsize count = std::min<jsize>(capacity,
            std::min<jsize>(runtime->samples.count, kAudioSamples));
    if (count > 0) env->SetShortArrayRegion(audio, 0, count, runtime->samples.buffer);
    return count;
}

extern "C" JNIEXPORT void JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeTic80Reset(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    if (!runtime || cartridge.empty()) return;
    tic80_load(runtime, cartridge.data(), static_cast<int32_t>(cartridge.size()));
    runtimeError.clear();
    exited = false;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeTic80GetLastError(
        JNIEnv* env, jclass) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    return env->NewStringUTF(runtimeError.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeTic80Destroy(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    destroyLocked();
}
