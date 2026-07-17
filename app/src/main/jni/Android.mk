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

include $(CLEAR_VARS)
LOCAL_MODULE := pocket8
LOCAL_SRC_FILES := pocket8_jni.cpp
LOCAL_C_INCLUDES := $(CORE_DIR)/platform/libretro $(CORE_DIR)/source $(CORE_DIR)/libs/z8lua
LOCAL_SHARED_LIBRARIES := fake08
LOCAL_LDLIBS := -llog -ljnigraphics
LOCAL_LDFLAGS := -Wl,-z,max-page-size=16384
LOCAL_CPPFLAGS := -std=c++17 -Wall -Wextra
include $(BUILD_SHARED_LIBRARY)
