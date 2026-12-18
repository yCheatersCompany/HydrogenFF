ARCHS = arm64
TARGET = iphone:clang:latest:14.0
include $(THEOS)/makefiles/common.mk

TWEAK_NAME = HydrogenFF
HydrogenFF_FILES = HydrogenMenu.mm
HydrogenFF_FRAMEWORKS = UIKit Foundation CoreGraphics
HydrogenFF_CFLAGS = -fobjc-arc -std=c++17 -O2 -fvisibility=hidden

include $(THEOS_MAKE_PATH)/tweak.mk
