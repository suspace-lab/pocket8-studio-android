#include <algorithm>
#include <array>
#include <cstdarg>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <string>

#include <emscripten/emscripten.h>

#include "libretro.h"
#include "vm.h"

extern Vm* _vm;

namespace {

constexpr unsigned kWidth = 128;
constexpr unsigned kHeight = 128;
constexpr size_t kAudioCapacity = 8192;

std::array<uint16_t, kWidth * kHeight> videoFrame{};
std::array<int16_t, kAudioCapacity> audioFrame{};
size_t audioSampleCount = 0;
uint32_t buttonMask = 0;
std::string cartName = "exported.p8";
std::string lastError;
std::string saveDirectory = "/save/default";
const uint8_t* cartData = nullptr;
size_t cartSize = 0;

void logPrintf(enum retro_log_level, const char* format, ...) {
    va_list args;
    va_start(args, format);
    std::vfprintf(stderr, format, args);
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
            *static_cast<const char**>(data) = "/";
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
    if (!data) return;
    const auto* source = static_cast<const uint8_t*>(data);
    const unsigned rows = std::min(height, kHeight);
    const unsigned columns = std::min(width, kWidth);
    for (unsigned y = 0; y < rows; ++y) {
        std::memcpy(videoFrame.data() + y * kWidth, source + y * pitch,
                    columns * sizeof(uint16_t));
    }
}

void audioSample(int16_t left, int16_t right) {
    if (audioSampleCount + 2 > audioFrame.size()) return;
    audioFrame[audioSampleCount++] = left;
    audioFrame[audioSampleCount++] = right;
}

size_t audioBatch(const int16_t* data, size_t frames) {
    const size_t samples = std::min(frames * 2, audioFrame.size() - audioSampleCount);
    std::memcpy(audioFrame.data() + audioSampleCount, data, samples * sizeof(int16_t));
    audioSampleCount += samples;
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

}  // namespace

extern "C" {

EMSCRIPTEN_KEEPALIVE int web_init() {
    retro_set_environment(environment);
    retro_set_video_refresh(video);
    retro_set_audio_sample(audioSample);
    retro_set_audio_sample_batch(audioBatch);
    retro_set_input_poll(inputPoll);
    retro_set_input_state(inputState);
    retro_init();
    return 1;
}

EMSCRIPTEN_KEEPALIVE void web_set_save_directory(const uint8_t* bytes, size_t size) {
    saveDirectory.assign(reinterpret_cast<const char*>(bytes), size);
}

EMSCRIPTEN_KEEPALIVE int web_load(const uint8_t* bytes, size_t size) {
    cartData = bytes;
    cartSize = size;
    retro_game_info info{};
    info.path = cartName.c_str();
    info.data = bytes;
    info.size = size;
    lastError.clear();
    return retro_load_game(&info) ? 1 : 0;
}

EMSCRIPTEN_KEEPALIVE void web_frame() {
    audioSampleCount = 0;
    retro_run();
    if (_vm) lastError = _vm->GetBiosError();
}

EMSCRIPTEN_KEEPALIVE void web_reset() {
    if (!cartData || cartSize == 0) return;
    retro_unload_game();
    retro_game_info info{};
    info.path = cartName.c_str();
    info.data = cartData;
    info.size = cartSize;
    retro_load_game(&info);
    lastError.clear();
}

EMSCRIPTEN_KEEPALIVE void web_set_buttons(uint32_t mask) { buttonMask = mask; }
EMSCRIPTEN_KEEPALIVE void web_flush_cartdata() { if (_vm) _vm->FlushCartData(); }
EMSCRIPTEN_KEEPALIVE uintptr_t web_video_ptr() { return reinterpret_cast<uintptr_t>(videoFrame.data()); }
EMSCRIPTEN_KEEPALIVE uintptr_t web_audio_ptr() { return reinterpret_cast<uintptr_t>(audioFrame.data()); }
EMSCRIPTEN_KEEPALIVE int web_audio_count() { return static_cast<int>(audioSampleCount); }
EMSCRIPTEN_KEEPALIVE uintptr_t web_error_ptr() { return reinterpret_cast<uintptr_t>(lastError.c_str()); }

}
