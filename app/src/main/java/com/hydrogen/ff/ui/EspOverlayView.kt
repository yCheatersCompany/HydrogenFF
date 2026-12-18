package com.hydrogen.ff.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.hydrogen.ff.model.CheatState
import com.hydrogen.ff.model.EspEntity
import kotlin.math.min

class EspOverlayView(context: Context) : View(context) {

    private val fovPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.0f
    }

    private val fovGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 9.0f
        alpha = 60
    }

    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
    }

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }

    private val skeletonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.0f
        color = Color.WHITE
    }

    private val hpBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(180, 15, 18, 25)
    }

    private val hpFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 26f
        isFakeBoldText = true
        setShadowLayer(4f, 0f, 1f, Color.BLACK)
    }

    private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00F0FF")
        strokeWidth = 4f
        style = Paint.Style.STROKE
    }

    private val watermarkBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(175, 10, 13, 20)
        style = Paint.Style.FILL
    }

    private val radarDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private var hue = 0f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f

        val activeColor = if (CheatState.rgbChroma) {
            hue = (hue + 2.0f) % 360f
            Color.HSVToColor(floatArrayOf(hue, 0.92f, 1.0f))
        } else {
            Color.parseColor("#00F0FF")
        }

        // 1. FOV Circle
        if ((CheatState.aimbotEnabled || CheatState.silentAim) && CheatState.fovVisible) {
            val maxRadius = min(w, h) * 0.48f
            val radius = (CheatState.fovSize / 360f) * maxRadius + 24f
            fovGlowPaint.color = activeColor
            fovGlowPaint.alpha = 55
            fovPaint.color = activeColor
            canvas.drawCircle(cx, cy, radius, fovGlowPaint)
            canvas.drawCircle(cx, cy, radius, fovPaint)
        }

        // 2. Custom Crosshair
        if (CheatState.crosshairEnabled) {
            crosshairPaint.color = activeColor
            when (CheatState.crosshairStyle) {
                0 -> {
                    canvas.drawLine(cx - 18f, cy, cx - 6f, cy, crosshairPaint)
                    canvas.drawLine(cx + 6f, cy, cx + 18f, cy, crosshairPaint)
                    canvas.drawLine(cx, cy - 18f, cx, cy - 6f, crosshairPaint)
                    canvas.drawLine(cx, cy + 6f, cx, cy + 18f, crosshairPaint)
                }
                1 -> {
                    crosshairPaint.style = Paint.Style.FILL
                    canvas.drawCircle(cx, cy, 5.5f, crosshairPaint)
                    crosshairPaint.style = Paint.Style.STROKE
                }
                else -> {
                    canvas.drawCircle(cx, cy, 14f, crosshairPaint)
                    crosshairPaint.style = Paint.Style.FILL
                    canvas.drawCircle(cx, cy, 3.5f, crosshairPaint)
                    crosshairPaint.style = Paint.Style.STROKE
                }
            }
        }

        // 3. ESP Entities + Radar 2D
        if (CheatState.espEnabled) {
            drawWatermark(canvas, w, activeColor)

            val list: List<EspEntity> = if (CheatState.espPreviewDemo && CheatState.espEntities.isEmpty()) {
                listOf(
                    EspEntity(w * 0.28f, h * 0.34f, 120f, 240f, 88, 34, "ALVO_01", "MP40"),
                    EspEntity(w * 0.68f, h * 0.30f, 95f, 190f, 45, 62, "ALVO_02", "M1887")
                )
            } else {
                CheatState.espEntities
            }

            for (e in list) {
                drawEntityEsp(canvas, w, e, activeColor)
            }

            if (CheatState.espRadar2D) {
                drawRadar2D(canvas, w, list, activeColor)
            }
        }

        val needsAnimation = CheatState.espEnabled ||
            ((CheatState.aimbotEnabled || CheatState.silentAim) && CheatState.fovVisible && CheatState.rgbChroma) ||
            (CheatState.crosshairEnabled && CheatState.rgbChroma)
        if (needsAnimation) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawWatermark(canvas: Canvas, screenW: Float, accent: Int) {
        val label = buildString {
            append("HYDROGEN FF VIP")
            if (CheatState.targetPid > 0) append(" • PID:${CheatState.targetPid}")
            if (CheatState.silentAim) append(" • SILENT")
            if (CheatState.noRecoil) append(" • NO-RECOIL")
            if (CheatState.noSpread) append(" • NO-SPREAD")
        }
        textPaint.textSize = 23f
        val tw = textPaint.measureText(label)
        val left = (screenW - tw) / 2f - 22f
        val right = (screenW + tw) / 2f + 22f
        val rect = RectF(left, 24f, right, 70f)
        canvas.drawRoundRect(rect, 22f, 22f, watermarkBgPaint)
        fovPaint.color = accent
        fovPaint.strokeWidth = 2f
        canvas.drawRoundRect(rect, 22f, 22f, fovPaint)
        fovPaint.strokeWidth = 3f
        textPaint.color = Color.WHITE
        canvas.drawText(label, left + 22f, 55f, textPaint)
    }

    private fun drawRadar2D(canvas: Canvas, screenW: Float, entities: List<EspEntity>, accent: Int) {
        val rSize = 150f
        val rLeft = screenW - rSize - 28f
        val rTop = 92f
        val rCx = rLeft + rSize / 2f
        val rCy = rTop + rSize / 2f

        val rect = RectF(rLeft, rTop, rLeft + rSize, rTop + rSize)
        canvas.drawRoundRect(rect, 18f, 18f, watermarkBgPaint)
        fovPaint.color = accent
        fovPaint.strokeWidth = 2f
        canvas.drawRoundRect(rect, 18f, 18f, fovPaint)
        fovPaint.strokeWidth = 3f

        // Center local player dot
        radarDotPaint.color = Color.parseColor("#00FF88")
        canvas.drawCircle(rCx, rCy, 5f, radarDotPaint)

        // Enemy dots
        radarDotPaint.color = Color.parseColor("#FF3366")
        for (e in entities) {
            val dx = ((e.x - screenW / 2f) / (screenW / 2f)) * (rSize * 0.42f)
            val dy = ((e.distanceMeters.coerceIn(0, 100) / 100f) - 0.5f) * (rSize * 0.7f)
            canvas.drawCircle(rCx + dx, rCy + dy, 5f, radarDotPaint)
        }
    }

    private fun drawEntityEsp(canvas: Canvas, screenW: Float, e: EspEntity, accent: Int) {
        val left = e.x - e.width / 2f
        val top = e.y - e.height / 2f
        val right = e.x + e.width / 2f
        val bottom = e.y + e.height / 2f

        if (CheatState.espLine) {
            linePaint.color = accent
            canvas.drawLine(screenW / 2f, 70f, e.x, top, linePaint)
        }

        if (CheatState.espBox) {
            boxPaint.color = accent
            val cw = e.width * 0.28f
            val ch = e.height * 0.22f
            canvas.drawLine(left, top, left + cw, top, boxPaint)
            canvas.drawLine(left, top, left, top + ch, boxPaint)
            canvas.drawLine(right, top, right - cw, top, boxPaint)
            canvas.drawLine(right, top, right, top + ch, boxPaint)
            canvas.drawLine(left, bottom, left + cw, bottom, boxPaint)
            canvas.drawLine(left, bottom, left, bottom - ch, boxPaint)
            canvas.drawLine(right, bottom, right - cw, bottom, boxPaint)
            canvas.drawLine(right, bottom, right, bottom - ch, boxPaint)
        }

        if (CheatState.espSkeleton) {
            val headY = top + e.height * 0.12f
            val neckY = top + e.height * 0.24f
            val pelvisY = top + e.height * 0.56f
            canvas.drawCircle(e.x, headY, e.width * 0.14f, skeletonPaint)
            canvas.drawLine(e.x, neckY, e.x, pelvisY, skeletonPaint)
            canvas.drawLine(e.x - e.width * 0.28f, neckY + 12f, e.x + e.width * 0.28f, neckY + 12f, skeletonPaint)
            canvas.drawLine(e.x, pelvisY, left + e.width * 0.22f, bottom, skeletonPaint)
            canvas.drawLine(e.x, pelvisY, right - e.width * 0.22f, bottom, skeletonPaint)
        }

        if (CheatState.espHpDistance) {
            val barLeft = left - 12f
            val barRight = left - 5f
            canvas.drawRect(barLeft, top, barRight, bottom, hpBgPaint)
            val hpRatio = (e.hp.coerceIn(0, 100)) / 100f
            hpFillPaint.color = when {
                e.hp > 60 -> Color.parseColor("#00FF88")
                e.hp > 30 -> Color.parseColor("#FFD166")
                else -> Color.parseColor("#FF3366")
            }
            val fillTop = bottom - (bottom - top) * hpRatio
            canvas.drawRect(barLeft, fillTop, barRight, bottom, hpFillPaint)

            textPaint.textSize = 23f
            val distTxt = "${e.distanceMeters}m"
            val dw = textPaint.measureText(distTxt)
            canvas.drawText(distTxt, e.x - dw / 2f, bottom + 25f, textPaint)
        }

        if (CheatState.espNameWeapon) {
            textPaint.textSize = 23f
            val info = "${e.name} [${e.weapon}]"
            val iw = textPaint.measureText(info)
            canvas.drawText(info, e.x - iw / 2f, top - 12f, textPaint)
        }
    }
}
