package com.hydrogen.ff.nativebridge

object NativeBridge {
    init {
        System.loadLibrary("hydrogen")
    }

    external fun nativeCheckSecurity(): Boolean
    external fun nativeIsRootAvailable(): Boolean
    external fun nativeHasValidOffsets(): Boolean
    external fun nativeAttachTarget(): Int
    external fun nativeGetIl2CppBase(): Long
    external fun nativeGetTargetPackage(): String
    external fun nativeSetChamsEnabled(enabled: Boolean)
    external fun nativeCheckTriggerbox(
        screenCx: Float,
        screenCy: Float,
        boxLeft: Float,
        boxTop: Float,
        boxRight: Float,
        boxBottom: Float
    ): Boolean
    external fun nativeSetFeaturePatch(
        key: String,
        offset: Long,
        enabled: Boolean,
        patchType: Int
    ): Boolean
}
