package com.hydrogen.ff.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.hydrogen.ff.R
import com.hydrogen.ff.model.CheatState
import com.hydrogen.ff.nativebridge.NativeBridge
import com.hydrogen.ff.security.KeyAuthManager
import com.hydrogen.ff.ui.EspOverlayView
import com.hydrogen.ff.util.RootHelper
import kotlin.math.abs

class FloatingPanelService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var espOverlayView: EspOverlayView
    private lateinit var bubbleView: FrameLayout
    private lateinit var panelRoot: LinearLayout
    private lateinit var macroBtnView: TextView
    private lateinit var capaBtnView: TextView

    private lateinit var bubbleParams: WindowManager.LayoutParams
    private lateinit var panelParams: WindowManager.LayoutParams
    private lateinit var macroParams: WindowManager.LayoutParams
    private lateinit var capaParams: WindowManager.LayoutParams

    private val handler = Handler(Looper.getMainLooper())
    private var isPanelOpen = false
    private var isMacroBtnAdded = false
    private var isCapaBtnAdded = false
    private var activeTab = 0

    private lateinit var tabContentContainer: LinearLayout
    private val tabButtons = mutableListOf<TextView>()
    private lateinit var statusBadge: TextView

    companion object {
        const val ACTION_STOP = "com.hydrogen.ff.ACTION_STOP"
        const val NOTIF_ID = 4040
        const val CHANNEL_ID = "hydrogen_overlay_channel"
        @Volatile var isRunning = false
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        startForegroundNotification()
        initEspOverlay()
        initFloatingBubble()
        initFloatingPanel()
        initMacroButton()
        initCapaButton()

        CheatState.onOverlayConfigChanged = {
            handler.post {
                espOverlayView.invalidate()
                updateActionButtonsVisibility()
            }
        }

        startTargetWatchdog()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        handler.removeCallbacksAndMessages(null)
        CheatState.onOverlayConfigChanged = null
        runCatching { windowManager.removeView(espOverlayView) }
        runCatching { windowManager.removeView(bubbleView) }
        runCatching { windowManager.removeView(panelRoot) }
        if (isMacroBtnAdded) runCatching { windowManager.removeView(macroBtnView) }
        if (isCapaBtnAdded) runCatching { windowManager.removeView(capaBtnView) }
    }

    private fun startForegroundNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("HydrogenFF VIP")
            .setContentText("Painel Flutuante + Macro Engine ativos")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .build()
        startForeground(NOTIF_ID, notif)
    }

    private fun overlayType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun initEspOverlay() {
        espOverlayView = EspOverlayView(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        windowManager.addView(espOverlayView, params)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun initFloatingBubble() {
        val sizePx = dp(56)
        bubbleView = FrameLayout(this).apply {
            setBackgroundResource(R.drawable.bg_bubble_neon)
            elevation = dp(10).toFloat()
        }
        val logo = TextView(this).apply {
            text = "H"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#00F0FF"))
            gravity = Gravity.CENTER
        }
        bubbleView.addView(logo, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        bubbleParams = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(160)
        }

        attachDraggableClick(bubbleView, bubbleParams) { togglePanel() }
        windowManager.addView(bubbleView, bubbleParams)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun initFloatingPanel() {
        val widthPx = dp(340)
        val heightPx = dp(460)

        panelRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_panel_glass)
            setPadding(dp(12), dp(10), dp(12), dp(12))
            visibility = View.GONE
            alpha = 0f
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(8))
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleTxt = TextView(this).apply {
            text = "HYDROGEN FF • VIP"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#00F0FF"))
        }
        statusBadge = TextView(this).apply {
            text = "FREE FIRE • AGUARDANDO"
            textSize = 10f
            setTextColor(Color.parseColor("#00FF88"))
        }
        titleCol.addView(titleTxt)
        titleCol.addView(statusBadge)

        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#F4F7FF"))
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(4), dp(10), dp(4))
            setOnClickListener { togglePanel() }
        }
        header.addView(titleCol)
        header.addView(closeBtn)

        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(8))
        }
        val tabNames = listOf("CAPA/AIM", "ESP", "RAGE", "SISTEMA")
        tabButtons.clear()
        tabNames.forEachIndexed { idx, label ->
            val btn = TextView(this).apply {
                text = label
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(9), dp(4), dp(9))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = if (idx < tabNames.lastIndex) dp(4) else 0
                }
                setOnClickListener { selectTab(idx) }
            }
            tabButtons.add(btn)
            tabBar.addView(btn)
        }

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            isVerticalScrollBarEnabled = false
        }
        tabContentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(tabContentContainer)

        panelRoot.addView(header)
        panelRoot.addView(tabBar)
        panelRoot.addView(scroll)

        panelParams = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        header.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = panelParams.x
                    initY = panelParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    panelParams.x = initX + (event.rawX - touchX).toInt()
                    panelParams.y = initY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(panelRoot, panelParams)
                    true
                }
                else -> false
            }
        }

        windowManager.addView(panelRoot, panelParams)
        selectTab(0)
    }

    private fun initMacroButton() {
        macroBtnView = TextView(this).apply {
            text = "GEL"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_bubble_neon)
        }
        macroParams = WindowManager.LayoutParams(
            dp(50),
            dp(50),
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(24)
            y = dp(240)
        }
        attachDraggableClick(macroBtnView, macroParams, isEndGravity = true) {
            val svc = MacroAccessibilityService.instance
            if (svc != null) {
                svc.triggerFastGlooMacro()
            } else {
                Toast.makeText(this, "Ative 'HydrogenFF Macro Engine' em Acessibilidade", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun initCapaButton() {
        capaBtnView = TextView(this).apply {
            text = "CAPA"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#00FF88"))
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_bubble_neon)
        }
        capaParams = WindowManager.LayoutParams(
            dp(54),
            dp(54),
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(24)
            y = dp(310)
        }
        attachDraggableClick(capaBtnView, capaParams, isEndGravity = true) {
            val svc = MacroAccessibilityService.instance
            if (svc != null) {
                svc.triggerUpwardDragAssist()
            } else {
                Toast.makeText(this, "Ative 'HydrogenFF Macro Engine' em Acessibilidade", Toast.LENGTH_SHORT).show()
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDraggableClick(
        view: View,
        params: WindowManager.LayoutParams,
        isEndGravity: Boolean = false,
        onClick: () -> Unit
    ) {
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = if (isEndGravity) (touchX - event.rawX).toInt() else (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    params.x = initX + dx
                    params.y = initY + dy
                    windowManager.updateViewLayout(view, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) onClick()
                    true
                }
                else -> false
            }
        }
    }

    private fun updateActionButtonsVisibility() {
        if (CheatState.macroGelEnabled && !isMacroBtnAdded) {
            runCatching {
                windowManager.addView(macroBtnView, macroParams)
                isMacroBtnAdded = true
            }
        } else if (!CheatState.macroGelEnabled && isMacroBtnAdded) {
            runCatching {
                windowManager.removeView(macroBtnView)
                isMacroBtnAdded = false
            }
        }

        if (CheatState.capaBtnEnabled && !isCapaBtnAdded) {
            runCatching {
                windowManager.addView(capaBtnView, capaParams)
                isCapaBtnAdded = true
            }
        } else if (!CheatState.capaBtnEnabled && isCapaBtnAdded) {
            runCatching {
                windowManager.removeView(capaBtnView)
                isCapaBtnAdded = false
            }
        }
    }

    private fun togglePanel() {
        isPanelOpen = !isPanelOpen
        if (isPanelOpen) {
            panelRoot.visibility = View.VISIBLE
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 180
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    val v = it.animatedValue as Float
                    panelRoot.alpha = v
                    panelRoot.scaleX = 0.92f + 0.08f * v
                    panelRoot.scaleY = 0.92f + 0.08f * v
                }
                start()
            }
        } else {
            panelRoot.visibility = View.GONE
        }
    }

    private fun selectTab(index: Int) {
        activeTab = index
        tabButtons.forEachIndexed { idx, tv ->
            if (idx == index) {
                tv.setBackgroundResource(R.drawable.bg_tab_selected)
                tv.setTextColor(Color.parseColor("#00F0FF"))
            } else {
                tv.setBackgroundColor(Color.TRANSPARENT)
                tv.setTextColor(Color.parseColor("#8E9BB5"))
            }
        }
        renderTabContent(index)
    }

    private fun renderTabContent(index: Int) {
        tabContentContainer.removeAllViews()
        when (index) {
            0 -> buildAimbotTab()
            1 -> buildEspTab()
            2 -> buildRageTab()
            3 -> buildSystemTab()
        }
    }

    private fun buildAimbotTab() {
        addToggle("Botão Auto-Capa (Sem Root ✓)", "Puxada automática calibrada p/ cabeça", CheatState.capaBtnEnabled) {
            CheatState.capaBtnEnabled = it
            CheatState.notifyOverlayChanged()
        }
        addSlider("Força da Puxada", 5, 40, CheatState.capaDragStrength, "%") {
            CheatState.capaDragStrength = it
        }
        addSlider("Velocidade da Puxada", 35, 180, CheatState.capaDragSpeedMs, "ms") {
            CheatState.capaDragSpeedMs = it
        }
        addToggle("Círculo FOV na Tela (Sem Root ✓)", "Desenha o raio FOV sobre o jogo", CheatState.fovVisible) {
            CheatState.fovVisible = it
            CheatState.aimbotEnabled = it
            CheatState.notifyOverlayChanged()
        }
        addSlider("Raio FOV", 10, 360, CheatState.fovSize, "°") {
            CheatState.fovSize = it
            CheatState.notifyOverlayChanged()
        }
        addToggle("Aimbot Memória (Requer Root)", "Trava na cabeça via libil2cpp.so", CheatState.aimbotEnabled) {
            CheatState.aimbotEnabled = it
            CheatState.notifyOverlayChanged()
        }
        addToggle("No Recoil (Requer Root)", "Remove recuo da arma", CheatState.noRecoil) {
            CheatState.noRecoil = it
            CheatState.notifyOverlayChanged()
        }
    }

    private fun buildEspTab() {
        addToggle("ESP Master (HUD)", "Ativa barra superior + camada visual", CheatState.espEnabled) {
            CheatState.espEnabled = it
            CheatState.notifyOverlayChanged()
        }
        addToggle("Radar 2D Mini-Mapa", "Mini-mapa em tempo real no canto", CheatState.espRadar2D) {
            CheatState.espRadar2D = it
            CheatState.notifyOverlayChanged()
        }
        addToggle("ESP Box (Cantos)", "Caixa 2D estilizada nos alvos", CheatState.espBox) {
            CheatState.espBox = it
            CheatState.notifyOverlayChanged()
        }
        addToggle("ESP Linha (Snapline)", "Linha do topo até o alvo", CheatState.espLine) {
            CheatState.espLine = it
            CheatState.notifyOverlayChanged()
        }
        addToggle("ESP Esqueleto", "Ossos e posição da cabeça", CheatState.espSkeleton) {
            CheatState.espSkeleton = it
            CheatState.notifyOverlayChanged()
        }
        addToggle("ESP Vida & Distância", "Barra de HP + metros exatos", CheatState.espHpDistance) {
            CheatState.espHpDistance = it
            CheatState.notifyOverlayChanged()
        }
        addToggle("Modo RGB Chroma", "Cores neon animadas em tempo real", CheatState.rgbChroma) {
            CheatState.rgbChroma = it
            CheatState.notifyOverlayChanged()
        }
        addToggle("Preview ESP (Demo)", "Mostra alvos simulados para testar layout", CheatState.espPreviewDemo) {
            CheatState.espPreviewDemo = it
            CheatState.notifyOverlayChanged()
        }
    }

    private fun buildRageTab() {
        addSlider("Speed Hack (Root)", 10, 50, (CheatState.speedHackMultiplier * 10).toInt(), "x/10") {
            CheatState.speedHackMultiplier = it / 10f
        }
        addToggle("Pulo Alto (Root)", "Multiplica altura do salto", CheatState.highJump) {
            CheatState.highJump = it
        }
        addToggle("Atravessar Parede (Root)", "Desativa colisão de paredes", CheatState.wallGhost) {
            CheatState.wallGhost = it
        }
        addToggle("Tiro Rápido (Root)", "Acelera cadência de disparo", CheatState.rapidFire) {
            CheatState.rapidFire = it
        }
        addToggle("Balas Mágicas (Root)", "Expande hitbox dos alvos", CheatState.magicBullet) {
            CheatState.magicBullet = it
        }
    }

    private fun buildSystemTab() {
        addToggle("Mira Customizada (Sem Root ✓)", "Ponto/Cruz fixa no centro da tela", CheatState.crosshairEnabled) {
            CheatState.crosshairEnabled = it
            CheatState.notifyOverlayChanged()
        }
        addCycleSelector("Estilo da Mira", listOf("Cruz", "Ponto", "Dinâmica"), CheatState.crosshairStyle) {
            CheatState.crosshairStyle = it
            CheatState.notifyOverlayChanged()
        }
        addToggle("Botão Macro Gel (Sem Root ✓)", "Agacha + Gel + Tira + Levanta", CheatState.macroGelEnabled) {
            CheatState.macroGelEnabled = it
            CheatState.notifyOverlayChanged()
        }
        addActionButton("Key Ativa: ${KeyAuthManager.getActiveKeyInfo(this)}", "#151B28") {
            Toast.makeText(this, "HWID: ${KeyAuthManager.getHwid(this)}", Toast.LENGTH_LONG).show()
        }
        addActionButton("Limpar Logs Anti-Ban (Root)", "#1C2436") {
            Thread {
                val ok = RootHelper.cleanAntiBanLogs()
                handler.post {
                    Toast.makeText(
                        this,
                        if (ok) "Logs limpos com sucesso!" else "Root necessário para limpeza profunda.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }.start()
        }
        addActionButton("Fechar Painel Flutuante", "#3B1522") {
            stopSelf()
        }
    }

    private fun startTargetWatchdog() {
        val runnable = object : Runnable {
            override fun run() {
                Thread {
                    val safe = NativeBridge.nativeCheckSecurity()
                    CheatState.isSecurityClean = safe
                    val pid = NativeBridge.nativeAttachTarget()
                    val base = NativeBridge.nativeGetIl2CppBase()
                    CheatState.targetPid = pid
                    CheatState.il2cppBase = base

                    handler.post {
                        val modeStr = if (CheatState.isRootGranted) "ROOT" else "MACRO+OVERLAY"
                        val secStr = if (safe) "ENC✓" else "DBG!"
                        statusBadge.text = if (pid > 0) {
                            "FREE FIRE • $modeStr • $secStr • PID:$pid"
                        } else {
                            "FREE FIRE • $modeStr • $secStr"
                        }
                    }
                }.start()
                handler.postDelayed(this, 3000L)
            }
        }
        handler.post(runnable)
    }

    private fun addToggle(title: String, subtitle: String, initial: Boolean, onChange: (Boolean) -> Unit) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_card_neon)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(this).apply {
            text = title
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#F4F7FF"))
        })
        textCol.addView(TextView(this).apply {
            text = subtitle
            textSize = 10f
            setTextColor(Color.parseColor("#8E9BB5"))
        })

        @SuppressLint("UseSwitchCompatOrMaterialCode")
        val sw = Switch(this).apply {
            isChecked = initial
            trackDrawable = ContextCompat.getDrawable(this@FloatingPanelService, R.drawable.switch_track)
            thumbDrawable = ContextCompat.getDrawable(this@FloatingPanelService, R.drawable.switch_thumb)
            setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
        }

        card.addView(textCol)
        card.addView(sw)
        tabContentContainer.addView(card)
    }

    private fun addSlider(title: String, min: Int, max: Int, current: Int, unit: String, onChange: (Int) -> Unit) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card_neon)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }
        val titleTv = TextView(this).apply {
            text = title
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#F4F7FF"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valueTv = TextView(this).apply {
            text = "$current$unit"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#00F0FF"))
        }
        topRow.addView(titleTv)
        topRow.addView(valueTv)

        val seek = SeekBar(this).apply {
            this.max = max - min
            progress = (current - min).coerceIn(0, max - min)
            progressDrawable = ContextCompat.getDrawable(this@FloatingPanelService, R.drawable.seekbar_progress)
            thumb = ContextCompat.getDrawable(this@FloatingPanelService, R.drawable.seekbar_thumb)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = min + p
                    valueTv.text = "$v$unit"
                    if (fromUser) onChange(v)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        card.addView(topRow)
        card.addView(seek)
        tabContentContainer.addView(card)
    }

    private fun addCycleSelector(title: String, options: List<String>, initialIndex: Int, onSelect: (Int) -> Unit) {
        var idx = initialIndex.coerceIn(0, options.lastIndex)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_card_neon)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val titleTv = TextView(this).apply {
            text = title
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#F4F7FF"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val pill = TextView(this).apply {
            text = options[idx]
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#00F0FF"))
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2200F0FF"))
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), Color.parseColor("#6600F0FF"))
            }
        }
        card.setOnClickListener {
            idx = (idx + 1) % options.size
            pill.text = options[idx]
            onSelect(idx)
        }
        card.addView(titleTv)
        card.addView(pill)
        tabContentContainer.addView(card)
    }

    private fun addActionButton(label: String, bgHex: String, onClick: () -> Unit) {
        val btn = TextView(this).apply {
            text = label
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#4400F0FF"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setOnClickListener { onClick() }
        }
        tabContentContainer.addView(btn)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
