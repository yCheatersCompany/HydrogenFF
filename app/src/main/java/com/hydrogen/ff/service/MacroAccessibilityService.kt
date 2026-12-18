package com.hydrogen.ff.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import com.hydrogen.ff.model.CheatState

class MacroAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: MacroAccessibilityService? = null
            private set
    }

    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    }

    override fun onInterrupt() {
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    /**
     * Fast crouch + gloo wall + fire + stand macro sequence (works without root).
     */
    fun triggerFastGlooMacro() {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()

        tapAt(w * 0.88f, h * 0.84f, 25L)
        handler.postDelayed({ tapAt(w * 0.22f, h * 0.78f, 25L) }, 45L)
        handler.postDelayed({ tapAt(w * 0.86f, h * 0.65f, 35L) }, 95L)
        handler.postDelayed({ tapAt(w * 0.14f, h * 0.42f, 25L) }, 160L)
    }

    /**
     * Executes a calibrated upward drag stroke from the fire button region to snap aim to head.
     */
    fun triggerUpwardDragAssist() {
        val dm = resources.displayMetrics
        val startX = dm.widthPixels * 0.85f
        val startY = dm.heightPixels * 0.66f
        val dragFrac = (CheatState.capaDragStrength.coerceIn(5, 40)) / 100f
        val durationMs = CheatState.capaDragSpeedMs.coerceIn(35, 200).toLong()

        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(startX, (startY - dm.heightPixels * dragFrac).coerceAtLeast(20f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }

    private fun tapAt(x: Float, y: Float, durationMs: Long) {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }
}
