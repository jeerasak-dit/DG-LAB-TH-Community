package com.dglab.android.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.dglab.android.R
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class FloatingUiSnapshot(
    val playing: Boolean = false,
    val paused: Boolean = false,
    val targetA: Int = 0,
    val targetB: Int = 0,
    val limitA: Int = 50,
    val limitB: Int = 50,
    val mutedBoth: Boolean = false,
    val statusBadge: String = "พร้อม",
    val isEnglish: Boolean = false
)

object FloatingControlBridge {
    private val _state = MutableStateFlow(FloatingUiSnapshot())
    val state: StateFlow<FloatingUiSnapshot> = _state.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    @Volatile var onDeltaA: ((Int) -> Unit)? = null
    @Volatile var onDeltaB: ((Int) -> Unit)? = null
    @Volatile var onTogglePlayPause: (() -> Unit)? = null
    @Volatile var onToggleMuteBoth: (() -> Unit)? = null
    @Volatile var onEmergencyStop: (() -> Unit)? = null

    fun publish(snapshot: FloatingUiSnapshot) {
        _state.value = snapshot
    }

    internal fun setRunning(on: Boolean) {
        _running.value = on
    }
}

class FloatingControllerService : Service() {

    companion object {
        fun canDraw(context: Context): Boolean = Settings.canDrawOverlays(context)

        fun start(context: Context) {
            if (!canDraw(context)) return
            runCatching { context.startService(Intent(context, FloatingControllerService::class.java)) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, FloatingControllerService::class.java)) }
        }
    }

    private var wm: WindowManager? = null
    private var rootView: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var minimized: Boolean = false
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var statusTextView: TextView? = null
    private var valAView: TextView? = null
    private var valBView: TextView? = null
    private var capAView: TextView? = null
    private var capBView: TextView? = null
    private var playBtnView: TextView? = null
    private var muteBtnView: TextView? = null
    private var stopBtnView: TextView? = null
    private var bubbleAView: TextView? = null
    private var bubbleBView: TextView? = null
    private var expandedPanel: LinearLayout? = null
    private var bubblePanel: LinearLayout? = null

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun roundedBg(fillHex: String, strokeHex: String? = null, radiusDp: Int = 12, strokeDp: Int = 1): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(Color.parseColor(fillHex))
            if (strokeHex != null) setStroke(dp(strokeDp), Color.parseColor(strokeHex))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!canDraw(this)) {
            stopSelf()
            return
        }
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        FloatingControlBridge.setRunning(true)
        attachOverlay()
        uiScope.launch {
            FloatingControlBridge.state.collect { snap -> bindSnapshot(snap) }
        }
    }

    private fun attachOverlay() {
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(160)
        }
        params = lp

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val expanded = buildExpandedCard()
        val bubble = buildBubbleView()
        bubble.visibility = View.GONE
        expandedPanel = expanded
        bubblePanel = bubble

        container.addView(expanded)
        container.addView(bubble)

        installDragListener(expanded)
        installDragListener(bubble) { toggleMinimized(false) }

        rootView = container
        runCatching { wm?.addView(container, lp) }.onFailure { stopSelf() }
    }

    private fun toggleMinimized(toMin: Boolean) {
        minimized = toMin
        expandedPanel?.visibility = if (toMin) View.GONE else View.VISIBLE
        bubblePanel?.visibility = if (toMin) View.VISIBLE else View.GONE
    }

    private fun buildExpandedCard(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg("#F006090F", "#2DD4BF", radiusDp = 16, strokeDp = 2)
            setPadding(dp(10), dp(8), dp(10), dp(10))
            minimumWidth = dp(286)
        }

        val hdr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.app_logo)
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(6) }
        }
        val titleTxt = TextView(this).apply {
            text = "DG-LAB TH"
            setTextColor(Color.WHITE)
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
        }
        val statusTxt = TextView(this).apply {
            text = "• พร้อม"
            setTextColor(Color.parseColor("#2DD4BF"))
            textSize = 10.5f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(6)
            }
        }
        statusTextView = statusTxt

        val minBtn = TextView(this).apply {
            text = "— ย่อ"
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 10.5f
            background = roundedBg("#141923", "#334155", radiusDp = 8)
            setPadding(dp(8), dp(3), dp(8), dp(3))
            setOnClickListener { toggleMinimized(true) }
        }
        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 11f
            background = roundedBg("#141923", "#334155", radiusDp = 8)
            setPadding(dp(8), dp(3), dp(8), dp(3))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(5)
            }
            setOnClickListener { stopSelf() }
        }
        hdr.addView(icon)
        hdr.addView(titleTxt)
        hdr.addView(statusTxt)
        hdr.addView(minBtn)
        hdr.addView(closeBtn)
        card.addView(hdr)

        val abRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
        }
        abRow.addView(buildChannelBox("A", "#2DD4BF", true))
        val spacer = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(8), dp(1)) }
        abRow.addView(spacer)
        abRow.addView(buildChannelBox("B", "#60A5FA", false))
        card.addView(abRow)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val playBtn = TextView(this).apply {
            text = "▶ เล่น"
            setTextColor(Color.WHITE)
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = roundedBg("#0D9488", null, radiusDp = 9)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) }
            setOnClickListener { FloatingControlBridge.onTogglePlayPause?.invoke() }
        }
        playBtnView = playBtn

        val muteBtn = TextView(this).apply {
            text = "🔊 เสียง"
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = roundedBg("#141923", "#334155", radiusDp = 9)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f).apply { marginEnd = dp(5) }
            setOnClickListener { FloatingControlBridge.onToggleMuteBoth?.invoke() }
        }
        muteBtnView = muteBtn

        val stopBtn = TextView(this).apply {
            text = "■ หยุดฉุกเฉิน"
            setTextColor(Color.WHITE)
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = roundedBg("#DC2626", null, radiusDp = 9)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f)
            setOnClickListener { FloatingControlBridge.onEmergencyStop?.invoke() }
        }
        stopBtnView = stopBtn

        btnRow.addView(playBtn)
        btnRow.addView(muteBtn)
        btnRow.addView(stopBtn)
        card.addView(btnRow)
        return card
    }

    private fun buildChannelBox(ch: String, colorHex: String, isA: Boolean): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg("#101520", "#242E42", radiusDp = 10)
            setPadding(dp(7), dp(5), dp(7), dp(7))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val chLbl = TextView(this).apply {
            text = "CH $ch"
            setTextColor(Color.parseColor(colorHex))
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val capLbl = TextView(this).apply {
            text = "/50"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 10f
        }
        if (isA) capAView = capLbl else capBView = capLbl
        topRow.addView(chLbl)
        topRow.addView(capLbl)
        box.addView(topRow)

        val ctrlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            }
        }
        val minusBtn = TextView(this).apply {
            text = "−"
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = roundedBg("#1E2536", "#334155", radiusDp = 16)
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30))
            setOnClickListener { if (isA) FloatingControlBridge.onDeltaA?.invoke(-1) else FloatingControlBridge.onDeltaB?.invoke(-1) }
        }
        val valTxt = TextView(this).apply {
            text = "0"
            setTextColor(Color.parseColor(colorHex))
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        if (isA) valAView = valTxt else valBView = valTxt
        val plusBtn = TextView(this).apply {
            text = "+"
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = roundedBg("#1E2536", "#334155", radiusDp = 16)
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30))
            setOnClickListener { if (isA) FloatingControlBridge.onDeltaA?.invoke(1) else FloatingControlBridge.onDeltaB?.invoke(1) }
        }
        ctrlRow.addView(minusBtn)
        ctrlRow.addView(valTxt)
        ctrlRow.addView(plusBtn)
        box.addView(ctrlRow)
        return box
    }

    private fun buildBubbleView(): LinearLayout {
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg("#F206090F", "#CA8A04", radiusDp = 24, strokeDp = 2)
            setPadding(dp(7), dp(5), dp(8), dp(5))
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.app_logo)
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginEnd = dp(6) }
        }
        val aTxt = TextView(this).apply {
            text = "A 0"
            setTextColor(Color.parseColor("#2DD4BF"))
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(7)
            }
        }
        bubbleAView = aTxt
        val bTxt = TextView(this).apply {
            text = "B 0"
            setTextColor(Color.parseColor("#60A5FA"))
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            }
        }
        bubbleBView = bTxt
        val quickStop = TextView(this).apply {
            text = "■"
            setTextColor(Color.WHITE)
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = roundedBg("#DC2626", null, radiusDp = 12)
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(24))
            setOnClickListener { FloatingControlBridge.onEmergencyStop?.invoke() }
        }
        pill.addView(icon)
        pill.addView(aTxt)
        pill.addView(bTxt)
        pill.addView(quickStop)
        return pill
    }

    private fun bindSnapshot(s: FloatingUiSnapshot) {
        statusTextView?.text = "• ${s.statusBadge}"
        valAView?.text = "${s.targetA}"
        valBView?.text = "${s.targetB}"
        capAView?.text = "/${s.limitA}"
        capBView?.text = "/${s.limitB}"
        bubbleAView?.text = "A ${s.targetA}"
        bubbleBView?.text = "B ${s.targetB}"

        playBtnView?.apply {
            text = when {
                s.playing -> if (s.isEnglish) "⏸ Pause" else "⏸ พัก"
                s.paused -> if (s.isEnglish) "▶ Resume" else "▶ เล่นต่อ"
                else -> if (s.isEnglish) "▶ Play" else "▶ เล่น"
            }
            background = roundedBg(if (s.playing) "#D97706" else "#0D9488", null, radiusDp = 9)
        }
        muteBtnView?.apply {
            text = if (s.mutedBoth) {
                if (s.isEnglish) "🔇 Silent" else "🔇 เงียบ"
            } else {
                if (s.isEnglish) "🔊 Sound" else "🔊 เสียง"
            }
            background = if (s.mutedBoth) roundedBg("#2B0D0D", "#DC2626", radiusDp = 9)
            else roundedBg("#141923", "#334155", radiusDp = 9)
            setTextColor(if (s.mutedBoth) Color.parseColor("#F87171") else Color.parseColor("#E2E8F0"))
        }
        stopBtnView?.text = if (s.isEnglish) "■ E-STOP" else "■ หยุดฉุกเฉิน"
    }

    private fun installDragListener(view: View, onClick: (() -> Unit)? = null) {
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        view.setOnTouchListener { _, ev ->
            val lp = params ?: return@setOnTouchListener false
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = lp.x
                    initY = lp.y
                    touchX = ev.rawX
                    touchY = ev.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - touchX).toInt()
                    val dy = (ev.rawY - touchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    lp.x = initX + dx
                    lp.y = initY + dy
                    runCatching { wm?.updateViewLayout(rootView, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) onClick?.invoke()
                    true
                }
                else -> false
            }
        }
    }

    override fun onDestroy() {
        uiScope.cancel()
        FloatingControlBridge.setRunning(false)
        rootView?.let { v -> runCatching { wm?.removeView(v) } }
        rootView = null
        super.onDestroy()
    }
}
