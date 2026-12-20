LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE := graphics
LOCAL_SRC_FILES := graphics.cpp
LOCAL_LDLIBS := -landroid -lvulkan
LOCAL_CPPFLAGS := -std=c++17 -Wall -Werror
include $(BUILD_SHARED_LIBRARY)
