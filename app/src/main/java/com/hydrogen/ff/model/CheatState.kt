package com.hydrogen.ff.model

import java.util.concurrent.CopyOnWriteArrayList

data class EspEntity(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val hp: Int,
    val distanceMeters: Int,
    val name: String,
    val weapon: String
)

object CheatState {
    @Volatile var isKeyUnlocked: Boolean = false
    @Volatile var isSecurityClean: Boolean = true

    // Engine / Target Status
    @Volatile var isRootAvailable: Boolean = false
    @Volatile var isRootGranted: Boolean = false
    @Volatile var targetPid: Int = -1
    @Volatile var targetPackage: String = ""
    @Volatile var il2cppBase: Long = 0L

    // Aimbot / Auto-Capa (Non-Root + Root)
    @Volatile var aimbotEnabled: Boolean = false
    @Volatile var silentAim: Boolean = false
    @Volatile var capaBtnEnabled: Boolean = false
    @Volatile var capaDragStrength: Int = 16 // % of screen height
    @Volatile var capaDragSpeedMs: Int = 85  // ms
    @Volatile var fovVisible: Boolean = true
    @Volatile var fovSize: Int = 140
    @Volatile var smoothness: Int = 10
    @Volatile var noRecoil: Boolean = false
    @Volatile var noSpread: Boolean = false
    @Volatile var hs100Assist: Boolean = false

    // ESP / Visual
    @Volatile var espEnabled: Boolean = false
    @Volatile var espChams: Boolean = false
    @Volatile var espBox: Boolean = true
    @Volatile var espLine: Boolean = true
    @Volatile var espSkeleton: Boolean = true
    @Volatile var espHpDistance: Boolean = true
    @Volatile var espNameWeapon: Boolean = true
    @Volatile var espRadar2D: Boolean = false
    @Volatile var rgbChroma: Boolean = true
    @Volatile var espPreviewDemo: Boolean = false

    // Rage / Memória (Root)
    @Volatile var speedHackMultiplier: Float = 1.0f
    @Volatile var highJump: Boolean = false
    @Volatile var wallGhost: Boolean = false
    @Volatile var noFallDamage: Boolean = false
    @Volatile var rapidFire: Boolean = false
    @Volatile var magicBullet: Boolean = false
    @Volatile var flyHack: Boolean = false

    // Sistema / Macros (Non-Root)
    @Volatile var crosshairEnabled: Boolean = false
    @Volatile var crosshairStyle: Int = 2
    @Volatile var macroGelEnabled: Boolean = false

    val espEntities = CopyOnWriteArrayList<EspEntity>()
    var onOverlayConfigChanged: (() -> Unit)? = null

    fun notifyOverlayChanged() {
        onOverlayConfigChanged?.invoke()
    }
}
