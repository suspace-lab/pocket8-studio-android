#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>

#include <algorithm>
#include <array>
#include <cstdarg>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#include "libretro.h"
#include "PicoRam.h"
#include "cart.h"
#include "emojiconversion.h"
#include "vm.h"

extern PicoRam* _memory;
extern Vm* _vm;

namespace {

constexpr char kLogTag[] = "PixtridgeRuntime";
constexpr int kWidth = 128;
constexpr int kHeight = 128;
constexpr size_t kStereoSamplesPerFrame = (22050 / 30) * 2;

std::mutex runtimeMutex;
std::array<uint16_t, kWidth * kHeight> videoFrame{};
std::array<int16_t, kStereoSamplesPerFrame> audioFrame{};
size_t audioSampleCount = 0;
uint32_t buttonMask = 0;
std::string saveDirectory;
std::string systemDirectory;
std::string cartFilename;
std::vector<uint8_t> cartBytes;
std::string runtimeError;
bool initialized = false;
bool gameLoaded = false;

void logPrintf(enum retro_log_level level, const char* format, ...) {
    int priority = level == RETRO_LOG_ERROR ? ANDROID_LOG_ERROR
        : level == RETRO_LOG_WARN ? ANDROID_LOG_WARN
        : level == RETRO_LOG_DEBUG ? ANDROID_LOG_DEBUG
        : ANDROID_LOG_INFO;
    va_list args;
    va_start(args, format);
    __android_log_vprint(priority, kLogTag, format, args);
    va_end(args);
}

bool environment(unsigned command, void* data) {
    switch (command) {
        case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:
            static_cast<retro_log_callback*>(data)->log = logPrintf;
            return true;
        case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:
            *static_cast<const char**>(data) = saveDirectory.c_str();
            return true;
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
            *static_cast<const char**>(data) = systemDirectory.c_str();
            return true;
        case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE:
            *static_cast<bool*>(data) = false;
            return true;
        case RETRO_ENVIRONMENT_GET_VARIABLE:
            static_cast<retro_variable*>(data)->value = nullptr;
            return false;
        case RETRO_ENVIRONMENT_GET_INPUT_DEVICE_CAPABILITIES:
            *static_cast<uint64_t*>(data) = 1ULL << RETRO_DEVICE_JOYPAD;
            return true;
        case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT:
            return *static_cast<retro_pixel_format*>(data) == RETRO_PIXEL_FORMAT_RGB565;
        case RETRO_ENVIRONMENT_SET_SUPPORT_NO_GAME:
        case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS:
        case RETRO_ENVIRONMENT_SET_FRAME_TIME_CALLBACK:
        case RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO:
        case RETRO_ENVIRONMENT_SET_GEOMETRY:
        case RETRO_ENVIRONMENT_SET_VARIABLES:
            return true;
        default:
            return false;
    }
}

void video(const void* data, unsigned width, unsigned height, size_t pitch) {
    if (!data || width == 0 || height == 0) return;
    const auto* source = static_cast<const uint8_t*>(data);
    const unsigned rows = std::min<unsigned>(height, kHeight);
    const unsigned columns = std::min<unsigned>(width, kWidth);
    for (unsigned y = 0; y < rows; ++y) {
        std::memcpy(videoFrame.data() + y * kWidth, source + y * pitch,
                    columns * sizeof(uint16_t));
    }
}

void audioSample(int16_t left, int16_t right) {
    if (audioSampleCount + 2 <= audioFrame.size()) {
        audioFrame[audioSampleCount++] = left;
        audioFrame[audioSampleCount++] = right;
    }
}

size_t audioBatch(const int16_t* data, size_t frames) {
    size_t samples = std::min(frames * 2, audioFrame.size());
    std::memcpy(audioFrame.data(), data, samples * sizeof(int16_t));
    audioSampleCount = samples;
    return frames;
}

void inputPoll() {}

int16_t inputState(unsigned port, unsigned device, unsigned, unsigned id) {
    if (port != 0 || device != RETRO_DEVICE_JOYPAD) return 0;
    switch (id) {
        case RETRO_DEVICE_ID_JOYPAD_LEFT: return (buttonMask & (1u << 0)) != 0;
        case RETRO_DEVICE_ID_JOYPAD_RIGHT: return (buttonMask & (1u << 1)) != 0;
        case RETRO_DEVICE_ID_JOYPAD_UP: return (buttonMask & (1u << 2)) != 0;
        case RETRO_DEVICE_ID_JOYPAD_DOWN: return (buttonMask & (1u << 3)) != 0;
        case RETRO_DEVICE_ID_JOYPAD_B: return (buttonMask & (1u << 4)) != 0;
        case RETRO_DEVICE_ID_JOYPAD_A: return (buttonMask & (1u << 5)) != 0;
        case RETRO_DEVICE_ID_JOYPAD_START: return (buttonMask & (1u << 6)) != 0;
        default: return 0;
    }
}

void throwIllegalState(JNIEnv* env, const char* message) {
    jclass type = env->FindClass("java/lang/IllegalStateException");
    env->ThrowNew(type, message);
}

}  // namespace

extern "C" JNIEXPORT void JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeCreate(
        JNIEnv* env, jclass, jstring saveDir, jstring systemDir) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    if (initialized) return;
    const char* save = env->GetStringUTFChars(saveDir, nullptr);
    const char* system = env->GetStringUTFChars(systemDir, nullptr);
    saveDirectory = save;
    systemDirectory = system;
    env->ReleaseStringUTFChars(saveDir, save);
    env->ReleaseStringUTFChars(systemDir, system);

    retro_set_environment(environment);
    retro_set_video_refresh(video);
    retro_set_audio_sample(audioSample);
    retro_set_audio_sample_batch(audioBatch);
    retro_set_input_poll(inputPoll);
    retro_set_input_state(inputState);
    retro_init();
    initialized = true;
}

extern "C" JNIEXPORT void JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeLoadCart(
        JNIEnv* env, jclass, jbyteArray bytes, jstring filename) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    if (!initialized) {
        throwIllegalState(env, "Runtime is not initialized");
        return;
    }
    jsize length = env->GetArrayLength(bytes);
    cartBytes.resize(static_cast<size_t>(length));
    env->GetByteArrayRegion(bytes, 0, length, reinterpret_cast<jbyte*>(cartBytes.data()));
    const char* name = env->GetStringUTFChars(filename, nullptr);
    cartFilename = name;
    env->ReleaseStringUTFChars(filename, name);
    retro_game_info info{};
    info.path = cartFilename.c_str();
    info.data = cartBytes.data();
    info.size = cartBytes.size();
    info.meta = nullptr;
    if (gameLoaded) {
        retro_unload_game();
        gameLoaded = false;
    }
    if (!retro_load_game(&info)) {
        throwIllegalState(env, "FAKE-08 rejected the cartridge");
    } else {
        gameLoaded = true;
        runtimeError.clear();
    }
}

extern "C" JNIEXPORT jint JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeRunFrame(
        JNIEnv* env, jclass, jobject bitmap, jshortArray audio, jint buttons) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    if (!initialized || !gameLoaded) return 0;
    buttonMask = static_cast<uint32_t>(buttons);
    audioSampleCount = 0;
    retro_run();
    if (_vm) {
        const std::string error = _vm->GetBiosError();
        if (!error.empty() && error != runtimeError) {
            runtimeError = error;
            __android_log_print(ANDROID_LOG_ERROR, kLogTag,
                                "FAKE-08 runtime error: %s", runtimeError.c_str());
        }
    }

    AndroidBitmapInfo info{};
    void* pixels = nullptr;
    if (AndroidBitmap_getInfo(env, bitmap, &info) == ANDROID_BITMAP_RESULT_SUCCESS &&
        info.format == ANDROID_BITMAP_FORMAT_RGB_565 &&
        AndroidBitmap_lockPixels(env, bitmap, &pixels) == ANDROID_BITMAP_RESULT_SUCCESS) {
        for (uint32_t y = 0; y < std::min<uint32_t>(info.height, kHeight); ++y) {
            std::memcpy(static_cast<uint8_t*>(pixels) + y * info.stride,
                        videoFrame.data() + y * kWidth,
                        std::min<uint32_t>(info.width, kWidth) * sizeof(uint16_t));
        }
        AndroidBitmap_unlockPixels(env, bitmap);
    }

    const jsize outputLength = env->GetArrayLength(audio);
    const jsize samples = static_cast<jsize>(std::min<size_t>(audioSampleCount, outputLength));
    if (samples > 0) env->SetShortArrayRegion(audio, 0, samples, audioFrame.data());
    return samples;
}

extern "C" JNIEXPORT void JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeReset(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    if (initialized && gameLoaded && _vm && !cartBytes.empty()) {
        // libretro's FAKE-08 reset path reloads CurrentCartFilename(). That is
        // invalid for a cartridge supplied through retro_game_info::data and
        // can fall through to vm_reload() with no loaded cart. Requeue the
        // immutable bytes owned by this host instead.
        _vm->QueueCartChange(cartBytes.data(), cartBytes.size());
        runtimeError.clear();
        buttonMask = 0;
    }
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeSerialize(JNIEnv* env, jclass) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    if (!initialized || !gameLoaded) return nullptr;
    const size_t size = retro_serialize_size();
    if (size == 0) return nullptr;
    std::vector<uint8_t> state(size);
    if (!retro_serialize(state.data(), state.size())) return nullptr;
    jbyteArray result = env->NewByteArray(static_cast<jsize>(state.size()));
    if (result) env->SetByteArrayRegion(result, 0, static_cast<jsize>(state.size()), reinterpret_cast<const jbyte*>(state.data()));
    return result;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeUnserialize(JNIEnv* env, jclass, jbyteArray bytes) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    if (!initialized || !gameLoaded || !bytes) return JNI_FALSE;
    const jsize length = env->GetArrayLength(bytes);
    std::vector<uint8_t> state(static_cast<size_t>(length));
    env->GetByteArrayRegion(bytes, 0, length, reinterpret_cast<jbyte*>(state.data()));
    return retro_unserialize(state.data(), state.size()) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeExtractResources(JNIEnv* env, jclass) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    if (!initialized || !gameLoaded || cartBytes.empty()) return nullptr;
    // Parse the immutable carrier again instead of reading live PICO RAM. The
    // first emulation frame runs cartridge Lua, whose _init() may modify GFX,
    // map, flags, music, or SFX before the editor has a chance to import them.
    Cart parsed(cartBytes.data(), cartBytes.size());
    if (!parsed.LoadError.empty()) {
        throwIllegalState(env, parsed.LoadError.c_str());
        return nullptr;
    }
    constexpr jsize resourceBytes = 0x4300;
    jbyteArray result = env->NewByteArray(resourceBytes);
    if (result) env->SetByteArrayRegion(result, 0, resourceBytes,
            reinterpret_cast<const jbyte*>(parsed.CartRom.data));
    return result;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeExtractLua(JNIEnv* env, jclass) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    if (!initialized || !gameLoaded || cartBytes.empty()) return nullptr;
    // Cart already contains the decoder used by FAKE-08 for uncompressed,
    // legacy :c: compressed, and modern \0pxa compressed PNG cartridges.
    Cart parsed(cartBytes.data(), cartBytes.size());
    if (!parsed.LoadError.empty()) {
        throwIllegalState(env, parsed.LoadError.c_str());
        return nullptr;
    }
    const std::string utf8 = charset::pico8_to_utf8(parsed.LuaString);
    jbyteArray result = env->NewByteArray(static_cast<jsize>(utf8.size()));
    if (result && !utf8.empty()) {
        env->SetByteArrayRegion(result, 0, static_cast<jsize>(utf8.size()),
                reinterpret_cast<const jbyte*>(utf8.data()));
    }
    return result;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeGetLastError(JNIEnv* env, jclass) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    return env->NewStringUTF(runtimeError.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_pixtridge_studio_NativeRuntime_nativeDestroy(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> lock(runtimeMutex);
    if (!initialized) return;
    if (gameLoaded) retro_unload_game();
    retro_deinit();
    cartBytes.clear();
    runtimeError.clear();
    initialized = false;
    gameLoaded = false;
}
