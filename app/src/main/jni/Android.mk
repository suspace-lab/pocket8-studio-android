LOCAL_PATH := $(call my-dir)
CORE_DIR := $(LOCAL_PATH)/../../../../third_party/fake08

include $(CORE_DIR)/platform/libretro/Makefile.common

include $(CLEAR_VARS)
LOCAL_MODULE := fake08
LOCAL_CPP_EXTENSION := .cpp .c
LOCAL_SRC_FILES := $(SOURCES_C) $(SOURCES_CXX)
LOCAL_C_INCLUDES := $(MY_INCLUDES)
LOCAL_CFLAGS := -DANDROID -D__LIBRETRO__ -ffunction-sections
LOCAL_CPPFLAGS := -DANDROID -D__LIBRETRO__ -std=c++17 -fno-rtti -fexceptions -Wall -Wno-deprecated -ffunction-sections
LOCAL_LDFLAGS := -Wl,--gc-sections -Wl,-z,max-page-size=16384
include $(BUILD_SHARED_LIBRARY)

TIC80_DIR := $(LOCAL_PATH)/../../../../third_party/tic80
TIC80_REL := ../../../../third_party/tic80

include $(CLEAR_VARS)
LOCAL_MODULE := tic80runtime
LOCAL_CPP_EXTENSION := .cpp
LOCAL_SRC_FILES := \
    tic80_jni.cpp \
    $(TIC80_REL)/src/core/core.c \
    $(TIC80_REL)/src/core/languages.c \
    $(TIC80_REL)/src/core/draw.c \
    $(TIC80_REL)/src/core/io.c \
    $(TIC80_REL)/src/core/sound.c \
    $(TIC80_REL)/src/api/lua.c \
    $(TIC80_REL)/src/tic.c \
    $(TIC80_REL)/src/cart.c \
    $(TIC80_REL)/src/tools.c \
    $(TIC80_REL)/src/zip.c \
    $(TIC80_REL)/src/tilesheet.c \
    $(TIC80_REL)/vendor/blip-buf/blip_buf.c \
    $(TIC80_REL)/vendor/lpeg/lpcap.c \
    $(TIC80_REL)/vendor/lpeg/lpcode.c \
    $(TIC80_REL)/vendor/lpeg/lpprint.c \
    $(TIC80_REL)/vendor/lpeg/lptree.c \
    $(TIC80_REL)/vendor/lpeg/lpvm.c \
    $(TIC80_REL)/vendor/lua/lapi.c \
    $(TIC80_REL)/vendor/lua/lcode.c \
    $(TIC80_REL)/vendor/lua/lctype.c \
    $(TIC80_REL)/vendor/lua/ldebug.c \
    $(TIC80_REL)/vendor/lua/ldo.c \
    $(TIC80_REL)/vendor/lua/ldump.c \
    $(TIC80_REL)/vendor/lua/lfunc.c \
    $(TIC80_REL)/vendor/lua/lgc.c \
    $(TIC80_REL)/vendor/lua/llex.c \
    $(TIC80_REL)/vendor/lua/lmem.c \
    $(TIC80_REL)/vendor/lua/lobject.c \
    $(TIC80_REL)/vendor/lua/lopcodes.c \
    $(TIC80_REL)/vendor/lua/lparser.c \
    $(TIC80_REL)/vendor/lua/lstate.c \
    $(TIC80_REL)/vendor/lua/lstring.c \
    $(TIC80_REL)/vendor/lua/ltable.c \
    $(TIC80_REL)/vendor/lua/ltm.c \
    $(TIC80_REL)/vendor/lua/lundump.c \
    $(TIC80_REL)/vendor/lua/lvm.c \
    $(TIC80_REL)/vendor/lua/lzio.c \
    $(TIC80_REL)/vendor/lua/lauxlib.c \
    $(TIC80_REL)/vendor/lua/lbaselib.c \
    $(TIC80_REL)/vendor/lua/lbitlib.c \
    $(TIC80_REL)/vendor/lua/lcorolib.c \
    $(TIC80_REL)/vendor/lua/ldblib.c \
    $(TIC80_REL)/vendor/lua/liolib.c \
    $(TIC80_REL)/vendor/lua/lmathlib.c \
    $(TIC80_REL)/vendor/lua/loslib.c \
    $(TIC80_REL)/vendor/lua/lstrlib.c \
    $(TIC80_REL)/vendor/lua/ltablib.c \
    $(TIC80_REL)/vendor/lua/lutf8lib.c \
    $(TIC80_REL)/vendor/lua/loadlib.c \
    $(TIC80_REL)/vendor/lua/linit.c \
    $(TIC80_REL)/vendor/zlib/adler32.c \
    $(TIC80_REL)/vendor/zlib/compress.c \
    $(TIC80_REL)/vendor/zlib/crc32.c \
    $(TIC80_REL)/vendor/zlib/deflate.c \
    $(TIC80_REL)/vendor/zlib/inflate.c \
    $(TIC80_REL)/vendor/zlib/infback.c \
    $(TIC80_REL)/vendor/zlib/inftrees.c \
    $(TIC80_REL)/vendor/zlib/inffast.c \
    $(TIC80_REL)/vendor/zlib/trees.c \
    $(TIC80_REL)/vendor/zlib/uncompr.c \
    $(TIC80_REL)/vendor/zlib/zutil.c
LOCAL_C_INCLUDES := \
    $(TIC80_DIR)/include \
    $(TIC80_DIR)/src \
    $(TIC80_DIR)/vendor/lua \
    $(TIC80_DIR)/vendor/lpeg \
    $(TIC80_DIR)/vendor/blip-buf \
    $(TIC80_DIR)/vendor/zlib
LOCAL_CFLAGS := -DTIC_BUILD_WITH_LUA=1 -DLUA_COMPAT_5_2 -ffunction-sections -Wall
LOCAL_CPPFLAGS := -std=c++17 -fno-rtti -fexceptions -Wall -Wextra -ffunction-sections
LOCAL_LDLIBS := -llog -ljnigraphics
LOCAL_LDFLAGS := -Wl,--gc-sections -Wl,-z,max-page-size=16384
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := pixtridge
LOCAL_SRC_FILES := pixtridge_jni.cpp
LOCAL_C_INCLUDES := $(CORE_DIR)/platform/libretro $(CORE_DIR)/source $(CORE_DIR)/libs/z8lua
LOCAL_SHARED_LIBRARIES := fake08
LOCAL_LDLIBS := -llog -ljnigraphics
LOCAL_LDFLAGS := -Wl,-z,max-page-size=16384
LOCAL_CPPFLAGS := -std=c++17 -Wall -Wextra
include $(BUILD_SHARED_LIBRARY)
