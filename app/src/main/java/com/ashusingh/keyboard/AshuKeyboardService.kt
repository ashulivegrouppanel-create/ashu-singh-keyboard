package com.ashusingh.keyboard

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import java.io.BufferedReader
import java.io.InputStreamReader

class AshuKeyboardService : InputMethodService() {

    private data class LedTheme(
        val name: String,
        val colors: List<Int>,
        val animated: Boolean = false,
        val flashOnly: Boolean = false,
        val off: Boolean = false,
        val delayMs: Long = 220L,
        val dualSplit: Boolean = false
    )

    private val prefs by lazy { getSharedPreferences("ashu_kb_prefs", Context.MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private var isShifted = false
    private var isSymbols = false
    private var isBattleRunning = false
    private var showBgAdjustPanel = false
    private var battleLines: List<String> = emptyList()
    private var currentLineIndex = 0
    private var currentCharIndex = 0

    private val keyButtons = mutableMapOf<String, Button>()
    private val orderedKeys = mutableListOf<Button>()
    private var lastHighlightedKey: Button? = null

    private var ledWaveStep = 0
    private var colorIndex = 0
    private var fontStyle = 0

    // Total 34 LED / Cooler Designs
    private val ledThemes = listOf(
        LedTheme("RGB Wave", listOf("#FF007F", "#00DFD8", "#7928CA", "#10B981", "#F97316", "#3B82F6", "#FACC15").map(Color::parseColor), animated = true, delayMs = 200L),
        LedTheme("Neon Border", listOf("#FF007F", "#00DFD8", "#7928CA", "#10B981", "#F97316", "#3B82F6", "#FACC15").map(Color::parseColor)),
        LedTheme("Tap Flash", listOf("#FF007F", "#00DFD8", "#7928CA", "#10B981").map(Color::parseColor), flashOnly = true),
        LedTheme("Off", emptyList(), off = true),
        LedTheme("Cyberpunk", listOf("#FF007F", "#00F0FF", "#FF2A85", "#00C8FF").map(Color::parseColor), animated = true, delayMs = 180L),
        LedTheme("Fire Flame", listOf("#FF1E00", "#FF5500", "#FF8800", "#FFCC00").map(Color::parseColor), animated = true, delayMs = 160L),
        LedTheme("Ice Glacier", listOf("#00F0FF", "#38BDF8", "#0284C7", "#E0F2FE").map(Color::parseColor), animated = true, delayMs = 240L),
        LedTheme("Matrix Green", listOf("#00FF41", "#00C832", "#10B981", "#059669").map(Color::parseColor), animated = true, delayMs = 150L),
        LedTheme("Sunset Glow", listOf("#FF512F", "#DD2476", "#F97316", "#EC4899").map(Color::parseColor)),
        LedTheme("Ocean Breeze", listOf("#00C6FF", "#0072FF", "#06B6D4", "#0284C7").map(Color::parseColor), animated = true, delayMs = 250L),
        LedTheme("Galaxy Purple", listOf("#8B5CF6", "#A855F7", "#6366F1", "#EC4899").map(Color::parseColor)),
        LedTheme("Gold Luxury", listOf("#FFD700", "#F59E0B", "#FDE047", "#D97706").map(Color::parseColor)),
        LedTheme("Toxic Acid", listOf("#A3E635", "#84CC16", "#22C55E", "#FACC15").map(Color::parseColor), animated = true, delayMs = 170L),
        LedTheme("Lava Magma", listOf("#DC2626", "#EA580C", "#991B1B", "#F97316").map(Color::parseColor), animated = true, delayMs = 200L),
        LedTheme("Aurora", listOf("#34D399", "#2DD4BF", "#38BDF8", "#818CF8").map(Color::parseColor), animated = true, delayMs = 260L),
        LedTheme("Pastel Candy", listOf("#F9A8D4", "#C4B5FD", "#93C5FD", "#A7F3D0").map(Color::parseColor)),
        LedTheme("Electric Blue", listOf("#2563EB", "#3B82F6", "#00DFD8", "#1D4ED8").map(Color::parseColor), animated = true, delayMs = 180L),
        LedTheme("Blood Crimson", listOf("#EF4444", "#DC2626", "#991B1B", "#F87171").map(Color::parseColor)),
        LedTheme("Emerald Pulse", listOf("#10B981", "#059669", "#34D399", "#047857").map(Color::parseColor), animated = true, delayMs = 220L),
        LedTheme("Rose Gold", listOf("#FB7185", "#FDA4AF", "#F472B6", "#FBBF24").map(Color::parseColor)),
        LedTheme("Vaporwave", listOf("#FF71CE", "#01CDFE", "#05FFA1", "#B967FF").map(Color::parseColor), animated = true, delayMs = 210L),
        LedTheme("Police Strobe", listOf("#FF0000", "#0055FF").map(Color::parseColor), animated = true, delayMs = 120L),
        LedTheme("Breathing RGB", listOf("#FF007F", "#7928CA", "#00DFD8", "#10B981", "#FACC15", "#F97316").map(Color::parseColor), animated = true, delayMs = 300L),
        LedTheme("Disco Party", listOf("#FF00FF", "#00FFFF", "#FFFF00", "#00FF00", "#FF0000").map(Color::parseColor), animated = true, delayMs = 110L),
        LedTheme("Midnight Slate", listOf("#64748B", "#94A3B8", "#475569", "#CBD5E1").map(Color::parseColor)),
        LedTheme("Cherry Blossom", listOf("#F472B6", "#F9A8D4", "#EC4899", "#FBCFE8").map(Color::parseColor)),
        LedTheme("Solar Flare", listOf("#FDE047", "#FACC15", "#FB923C", "#F97316").map(Color::parseColor), animated = true, delayMs = 190L),
        LedTheme("Teal Neon", listOf("#14B8A6", "#2DD4BF", "#0D9488", "#06B6D4").map(Color::parseColor)),
        LedTheme("Royal Indigo", listOf("#4F46E5", "#6366F1", "#4338CA", "#818CF8").map(Color::parseColor)),
        LedTheme("Lime Spark", listOf("#84CC16", "#A3E635", "#65A30D", "#BEF264").map(Color::parseColor)),
        LedTheme("Coral Reef", listOf("#FB7185", "#F97316", "#38BDF8", "#F43F5E").map(Color::parseColor)),
        LedTheme("Silver Chrome", listOf("#E2E8F0", "#CBD5E1", "#94A3B8", "#F8FAFC").map(Color::parseColor)),
        LedTheme("Amber Retro", listOf("#F59E0B", "#D97706", "#FBBF24", "#B45309").map(Color::parseColor)),
        LedTheme("Dual Split", listOf("#FF007F", "#00DFD8").map(Color::parseColor), dualSplit = true)
    )

    private val rainbowPairs = listOf(
        intArrayOf(Color.parseColor("#E6FF007F"), Color.parseColor("#E67928CA")),
        intArrayOf(Color.parseColor("#E600DFD8"), Color.parseColor("#E6007CF0")),
        intArrayOf(Color.parseColor("#E6FF4D4D"), Color.parseColor("#E6F9CB28")),
        intArrayOf(Color.parseColor("#E610B981"), Color.parseColor("#E606B6D4")),
        intArrayOf(Color.parseColor("#E6F97316"), Color.parseColor("#E6EC4899")),
        intArrayOf(Color.parseColor("#E68B5CF6"), Color.parseColor("#E63B82F6"))
    )

    private val ledWaveRunnable = object : Runnable {
        override fun run() {
            val theme = currentLedTheme()
            if (theme.animated && theme.colors.isNotEmpty() && orderedKeys.isNotEmpty()) {
                val bgColor = getKeyBgColor()
                val strokeWidth = getLedStrokeWidth()
                orderedKeys.forEachIndexed { idx, btn ->
                    if (btn != lastHighlightedKey) {
                        val c = if (theme.name == "Breathing RGB" || theme.name == "Police Strobe") {
                            theme.colors[ledWaveStep % theme.colors.size]
                        } else {
                            theme.colors[(idx + ledWaveStep) % theme.colors.size]
                        }
                        btn.background = makeKeyDrawable(bgColor, c, strokeWidth)
                    }
                }
                ledWaveStep = (ledWaveStep + 1) % theme.colors.size
                handler.postDelayed(this, theme.delayMs)
            }
        }
    }

    private val battleRunnable = object : Runnable {
        override fun run() {
            if (!isBattleRunning) return
            val ic = currentInputConnection ?: return
            if (battleLines.isEmpty()) {
                stopBattle()
                return
            }

            if (currentLineIndex >= battleLines.size) {
                if (prefs.getBoolean("auto_loop", false)) {
                    currentLineIndex = 0
                    currentCharIndex = 0
                } else {
                    stopBattle()
                    return
                }
            }

            val rawLine = battleLines[currentLineIndex].trim()
            if (rawLine.isEmpty()) {
                currentLineIndex++
                currentCharIndex = 0
                handler.post(this)
                return
            }

            val hater = prefs.getString("hater_name", "")?.trim().orEmpty()
            val plainText = if (hater.isNotEmpty()) "$hater $rawLine" else rawLine
            val line = applyFancyFont(plainText)
            val speed = prefs.getInt("typing_speed", 80).toLong()
            val autoSend = prefs.getBoolean("fb_auto_send", true)

            if (speed == 0L) {
                ic.commitText(line, 1)
                highlightKey("enter")
                if (autoSend) triggerAutoSend(ic)
                currentLineIndex++
                currentCharIndex = 0
                handler.postDelayed(this, 180L)
            } else {
                if (currentCharIndex < line.length) {
                    val ch = line[currentCharIndex]
                    ic.commitText(ch.toString(), 1)
                    highlightKey(if (ch == ' ') "space" else ch.lowercaseChar().toString())
                    currentCharIndex++
                    handler.postDelayed(this, speed)
                } else {
                    highlightKey("enter")
                    if (autoSend) triggerAutoSend(ic)
                    currentCharIndex = 0
                    currentLineIndex++
                    handler.postDelayed(this, speed + 220L)
                }
            }
        }
    }

    private fun currentLedIndex(): Int = prefs.getInt("led_mode", 0).coerceIn(0, ledThemes.lastIndex)
    private fun currentLedTheme(): LedTheme = ledThemes[currentLedIndex()]

    private fun getKeyBgColor(): Int {
        val alpha = prefs.getInt("key_bg_alpha", 150).coerceIn(0, 240)
        return Color.argb(alpha, 236, 239, 241)
    }

    private fun getKeyTextColor(): Int {
        val alpha = prefs.getInt("key_bg_alpha", 150)
        return if (alpha < 90) Color.WHITE else Color.parseColor("#111827")
    }

    private fun getLedBorderForIndex(idx: Int): Int {
        val theme = currentLedTheme()
        if (theme.off || theme.flashOnly || theme.colors.isEmpty()) return Color.TRANSPARENT
        if (theme.dualSplit) {
            return if (idx < orderedKeys.size / 2) theme.colors[0] else theme.colors[1]
        }
        return theme.colors[idx % theme.colors.size]
    }

    private fun getLedStrokeWidth(): Int {
        val theme = currentLedTheme()
        return if (theme.off || theme.flashOnly) 0
        else (2 * resources.displayMetrics.density).toInt().coerceAtLeast(3)
    }

    private fun startLedWaveIfNeeded() {
        handler.removeCallbacks(ledWaveRunnable)
        if (currentLedTheme().animated) {
            handler.post(ledWaveRunnable)
        }
    }

    private fun applyBgDim(drawable: BitmapDrawable, dimAlpha: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            drawable.colorFilter = BlendModeColorFilter(
                Color.argb(dimAlpha, 0, 0, 0),
                BlendMode.SRC_ATOP
            )
        } else {
            @Suppress("DEPRECATION")
            drawable.setColorFilter(
                Color.argb(dimAlpha, 0, 0, 0),
                PorterDuff.Mode.SRC_ATOP
            )
        }
    }

    private fun makeRainbowDrawable(): GradientDrawable {
        val theme = currentLedTheme()
        val pair = if (theme.colors.size >= 2) {
            val c1 = theme.colors[colorIndex % theme.colors.size]
            val c2 = theme.colors[(colorIndex + 1) % theme.colors.size]
            colorIndex++
            intArrayOf(
                Color.argb(230, Color.red(c1), Color.green(c1), Color.blue(c1)),
                Color.argb(230, Color.red(c2), Color.green(c2), Color.blue(c2))
            )
        } else {
            val p = rainbowPairs[colorIndex % rainbowPairs.size]
            colorIndex++
            p
        }
        return GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, pair).apply {
            cornerRadius = 18f
            setStroke(3, Color.WHITE)
        }
    }

    private fun highlightKey(keyId: String) {
        val btn = keyButtons[keyId] ?: return
        flashButton(btn)
    }

    private fun flashButton(btn: Button) {
        if (currentLedTheme().off) return
        if (lastHighlightedKey != null && lastHighlightedKey != btn) {
            clearKeyHighlight()
        }
        btn.background = makeRainbowDrawable()
        btn.setTextColor(Color.WHITE)
        lastHighlightedKey = btn
        handler.postDelayed({
            if (lastHighlightedKey == btn) {
                clearKeyHighlight()
            }
        }, 120L)
    }

    private fun clearKeyHighlight() {
        lastHighlightedKey?.let { btn ->
            val idx = orderedKeys.indexOf(btn).coerceAtLeast(0)
            btn.background = makeKeyDrawable(
                getKeyBgColor(),
                getLedBorderForIndex(idx),
                getLedStrokeWidth()
            )
            btn.setTextColor(getKeyTextColor())
        }
        lastHighlightedKey = null
    }

    override fun onCreateInputView(): View = buildKeyboardView()

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        setInputView(buildKeyboardView())
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        handler.removeCallbacks(ledWaveRunnable)
        super.onFinishInputView(finishingInput)
    }

    private fun buildKeyboardView(): View {
        handler.removeCallbacks(ledWaveRunnable)
        keyButtons.clear()
        orderedKeys.clear()
        lastHighlightedKey = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(4, 6, 4, 14)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setBackgroundColor(Color.parseColor("#0B0F19"))
        }

        val wallUriStr = prefs.getString("wallpaper_uri", null)
        val bgDim = prefs.getInt("bg_dim", 20).coerceIn(0, 180)
        if (!wallUriStr.isNullOrEmpty()) {
            try {
                val uri = Uri.parse(wallUriStr)
                contentResolver.openInputStream(uri)?.use { stream ->
                    val bitmap = BitmapFactory.decodeStream(stream)
                    if (bitmap != null) {
                        val drawable = BitmapDrawable(resources, bitmap)
                        applyBgDim(drawable, bgDim)
                        root.background = drawable
                    }
                }
            } catch (_: Exception) {
            }
        }

        val topBarAlpha = prefs.getInt("key_bg_alpha", 150).coerceIn(40, 230)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.argb(topBarAlpha, 220, 226, 236))
            setPadding(8, 6, 8, 6)
        }

        val fontScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val fontRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val fontLabels = listOf(
            "Aa", "𝐁", "𝐼", "Ⓑ", "𝔻", "𝙼", "Ｗ",
            "𝑩", "𝒮", "𝓐", "𝔉", "𝕭", "𝗔", "ᴀ", "🅂", "🅑", "🅰", "U̲", "S̶",
            "𝖠", "𝘈", "𝘼", "⒜", "U̳", "O̅", "S̷", "Ḋ", "T̃", "W̰",
            "O̿", "X͓", "Z͛", "R̊", "✦", "★", "•", "»", "[]", "❖"
        )
        fontLabels.forEachIndexed { idx, label ->
            val fBtn = TextView(this).apply {
                text = label
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(if (fontStyle == idx) Color.WHITE else Color.parseColor("#E2E8F0"))
                val size = (32 * resources.displayMetrics.density).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply { rightMargin = 8 }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (fontStyle == idx) Color.parseColor("#2563EB") else Color.parseColor("#CC1E293B"))
                }
                setOnClickListener {
                    playFeedback()
                    fontStyle = idx
                    setInputView(buildKeyboardView())
                }
            }
            fontRow.addView(fBtn)
        }
        fontScroll.addView(fontRow)
        topBar.addView(fontScroll)

        val battleBtn = Button(this).apply {
            text = if (isBattleRunning) "■" else "▷"
            textSize = 14f
            setTextColor(if (isBattleRunning) Color.WHITE else Color.parseColor("#1E293B"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (isBattleRunning) Color.parseColor("#EF4444") else Color.TRANSPARENT)
            }
            val size = (32 * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size)
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                playFeedback()
                if (isBattleRunning) stopBattle() else startBattle()
                setInputView(buildKeyboardView())
            }
        }
        topBar.addView(battleBtn)

        val bgEditBtn = Button(this).apply {
            text = "🖼️"
            textSize = 13f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (showBgAdjustPanel) Color.parseColor("#992563EB") else Color.TRANSPARENT)
            }
            val size = (32 * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size).apply { leftMargin = 2 }
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                playFeedback()
                showBgAdjustPanel = !showBgAdjustPanel
                setInputView(buildKeyboardView())
            }
        }
        topBar.addView(bgEditBtn)

        val editBtn = Button(this).apply {
            text = "🖋️"
            textSize = 13f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
            }
            val size = (32 * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size).apply { leftMargin = 2 }
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                playFeedback()
                val intent = packageManager.getLaunchIntentForPackage(packageName)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(intent)
                }
            }
        }
        topBar.addView(editBtn)
        root.addView(topBar)

        if (showBgAdjustPanel) {
            root.addView(buildBgAdjustPanel(root))
        }

        val keyGap = prefs.getInt("key_gap", 4).coerceAtLeast(3)
        val kbHeight = prefs.getInt("kb_height", 50)
        val rowHeight = ((kbHeight * 0.92f) * resources.displayMetrics.density).toInt().coerceAtLeast(95)
        val showNumbers = prefs.getBoolean("number_row", true)

        val keyBgColor = getKeyBgColor()
        val keyTextColor = getKeyTextColor()
        val blueShiftColor = Color.parseColor("#E62563EB")

        if (showNumbers) {
            addKeyRow(root, listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), rowHeight - 10, keyGap, keyBgColor, keyTextColor)
        }

        if (!isSymbols) {
            addKeyRow(root, listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"), rowHeight, keyGap, keyBgColor, keyTextColor)
            addKeyRow(root, listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"), rowHeight, keyGap, keyBgColor, keyTextColor)
            addBottomAlphaRow(root, listOf("z", "x", "c", "v", "b", "n", "m"), rowHeight, keyGap, keyBgColor, keyTextColor, blueShiftColor)
        } else {
            addKeyRow(root, listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"), rowHeight, keyGap, keyBgColor, keyTextColor)
            addKeyRow(root, listOf("*", "\"", "'", ":", ";", "!", "?", "~", "`", "|"), rowHeight, keyGap, keyBgColor, keyTextColor)
            addBottomAlphaRow(root, listOf("%", "^", "=", "{", "}", "[", "]"), rowHeight, keyGap, keyBgColor, keyTextColor, blueShiftColor)
        }

        addSpaceRow(root, rowHeight, keyGap, keyBgColor, keyTextColor)
        startLedWaveIfNeeded()
        return root
    }

    private fun buildBgAdjustPanel(rootView: View): LinearLayout {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#E60F172A"))
            setPadding(16, 10, 16, 10)
        }

        // Key Opacity
        val keyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val keyLabel = TextView(this).apply {
            text = "Key Opacity:"
            textSize = 11f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(180, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val keySeek = SeekBar(this).apply {
            max = 240
            progress = prefs.getInt("key_bg_alpha", 150).coerceIn(0, 240)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) {
                        prefs.edit().putInt("key_bg_alpha", p).apply()
                        val newText = if (p < 90) Color.WHITE else Color.parseColor("#111827")
                        orderedKeys.forEachIndexed { idx, btn ->
                            btn.background = makeKeyDrawable(
                                Color.argb(p, 236, 239, 241),
                                getLedBorderForIndex(idx),
                                getLedStrokeWidth()
                            )
                            btn.setTextColor(newText)
                        }
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        keyRow.addView(keyLabel)
        keyRow.addView(keySeek)
        panel.addView(keyRow)

        // Photo Dim
        val dimRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dimLabel = TextView(this).apply {
            text = "Photo Dim:"
            textSize = 11f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(180, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val dimSeek = SeekBar(this).apply {
            max = 180
            progress = prefs.getInt("bg_dim", 20).coerceIn(0, 180)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) {
                        prefs.edit().putInt("bg_dim", p).apply()
                        val bg = rootView.background
                        if (bg is BitmapDrawable) {
                            applyBgDim(bg, p)
                        }
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        dimRow.addView(dimLabel)
        dimRow.addView(dimSeek)
        panel.addView(dimRow)

        // Prev / Active Design Name / Next + Done
        val navRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 8, 0, 6)
        }
        val idx = currentLedIndex()
        val prevBtn = Button(this).apply {
            text = "◀"
            textSize = 11f
            setTextColor(Color.WHITE)
            background = makeKeyDrawable(Color.parseColor("#334155"))
            layoutParams = LinearLayout.LayoutParams(90, 68)
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                playFeedback()
                val next = if (idx - 1 < 0) ledThemes.lastIndex else idx - 1
                prefs.edit().putInt("led_mode", next).apply()
                setInputView(buildKeyboardView())
            }
        }
        val nameText = TextView(this).apply {
            text = "${idx + 1}/34 • ${ledThemes[idx].name}"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val nextBtn = Button(this).apply {
            text = "▶"
            textSize = 11f
            setTextColor(Color.WHITE)
            background = makeKeyDrawable(Color.parseColor("#334155"))
            layoutParams = LinearLayout.LayoutParams(90, 68).apply { rightMargin = 8 }
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                playFeedback()
                val next = (idx + 1) % ledThemes.size
                prefs.edit().putInt("led_mode", next).apply()
                setInputView(buildKeyboardView())
            }
        }
        val doneBtn = Button(this).apply {
            text = "Done"
            textSize = 11f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = makeKeyDrawable(Color.parseColor("#10B981"))
            layoutParams = LinearLayout.LayoutParams(120, 68)
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                playFeedback()
                showBgAdjustPanel = false
                setInputView(buildKeyboardView())
            }
        }
        navRow.addView(prevBtn)
        navRow.addView(nameText)
        navRow.addView(nextBtn)
        navRow.addView(doneBtn)
        panel.addView(navRow)

        // Scrollable 34 LED Chips
        val chipScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        ledThemes.forEachIndexed { tIdx, theme ->
            val chip = TextView(this).apply {
                text = theme.name
                textSize = 10f
                setTextColor(Color.WHITE)
                setPadding(18, 10, 18, 10)
                val border = theme.colors.firstOrNull() ?: Color.GRAY
                background = GradientDrawable().apply {
                    setColor(if (tIdx == idx) Color.parseColor("#2563EB") else Color.parseColor("#1E293B"))
                    cornerRadius = 24f
                    setStroke(2, border)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = 8 }
                setOnClickListener {
                    playFeedback()
                    prefs.edit().putInt("led_mode", tIdx).apply()
                    setInputView(buildKeyboardView())
                }
            }
            chipRow.addView(chip)
        }
        chipScroll.addView(chipRow)
        panel.addView(chipScroll)

        return panel
    }

    private fun registerKey(btn: Button, id: String? = null) {
        val idx = orderedKeys.size
        orderedKeys.add(btn)
        btn.background = makeKeyDrawable(
            getKeyBgColor(),
            getLedBorderForIndex(idx),
            getLedStrokeWidth()
        )
        if (id != null) keyButtons[id] = btn
    }

    private fun addKeyRow(parent: LinearLayout, keys: List<String>, heightPx: Int, gap: Int, keyBgColor: Int, keyTextColor: Int) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, heightPx)
        }
        for (k in keys) {
            val outText = if (isShifted && !isSymbols) k.uppercase() else k
            val btn = Button(this).apply {
                text = k.uppercase()
                isAllCaps = false
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(keyTextColor)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(gap, gap, gap, gap)
                }
                setPadding(0, 0, 0, 0)
                setOnClickListener { v ->
                    playFeedback()
                    flashButton(v as Button)
                    currentInputConnection?.commitText(applyFancyFont(outText), 1)
                }
            }
            registerKey(btn, k.lowercase())
            row.addView(btn)
        }
        parent.addView(row)
    }

    private fun addBottomAlphaRow(parent: LinearLayout, keys: List<String>, heightPx: Int, gap: Int, keyBgColor: Int, keyTextColor: Int, blueShiftColor: Int) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, heightPx)
        }

        val shiftBtn = Button(this).apply {
            text = "⬆"
            textSize = 17f
            setTextColor(Color.WHITE)
            background = makeKeyDrawable(if (isShifted) blueShiftColor else Color.parseColor("#E63B82F6"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.4f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                playFeedback()
                isShifted = !isShifted
                setInputView(buildKeyboardView())
            }
        }
        row.addView(shiftBtn)

        for (k in keys) {
            val outText = if (isShifted && !isSymbols) k.uppercase() else k
            val btn = Button(this).apply {
                text = k.uppercase()
                isAllCaps = false
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(keyTextColor)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(gap, gap, gap, gap)
                }
                setPadding(0, 0, 0, 0)
                setOnClickListener { v ->
                    playFeedback()
                    flashButton(v as Button)
                    currentInputConnection?.commitText(applyFancyFont(outText), 1)
                }
            }
            registerKey(btn, k.lowercase())
            row.addView(btn)
        }

        val delBtn = Button(this).apply {
            text = "⌫"
            textSize = 16f
            setTextColor(keyTextColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.4f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setPadding(0, 0, 0, 0)
            setOnClickListener { v ->
                playFeedback()
                flashButton(v as Button)
                currentInputConnection?.deleteSurroundingText(1, 0)
            }
        }
        registerKey(delBtn)
        row.addView(delBtn)
        parent.addView(row)
    }

    private fun addSpaceRow(parent: LinearLayout, heightPx: Int, gap: Int, keyBgColor: Int, keyTextColor: Int) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, heightPx)
        }

        val symBtn = Button(this).apply {
            text = if (isSymbols) "ABC" else "123"
            textSize = 13f
            setTextColor(keyTextColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.3f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener {
                playFeedback()
                isSymbols = !isSymbols
                setInputView(buildKeyboardView())
            }
        }
        registerKey(symBtn)

        val commaBtn = Button(this).apply {
            text = ","
            textSize = 18f
            setTextColor(keyTextColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.9f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener { v ->
                playFeedback()
                flashButton(v as Button)
                currentInputConnection?.commitText(",", 1)
            }
        }
        registerKey(commaBtn, ",")

        val emojiBtn = Button(this).apply {
            text = "😊"
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.0f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener { v ->
                playFeedback()
                flashButton(v as Button)
                currentInputConnection?.commitText("😊", 1)
            }
        }
        registerKey(emojiBtn)

        val spaceBtn = Button(this).apply {
            text = "ASHUㅤ1M࿐"
            isAllCaps = false
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(keyTextColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 3.2f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener { v ->
                playFeedback()
                flashButton(v as Button)
                currentInputConnection?.commitText(" ", 1)
            }
        }
        registerKey(spaceBtn, "space")

        val dotBtn = Button(this).apply {
            text = "."
            textSize = 18f
            setTextColor(keyTextColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.9f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener { v ->
                playFeedback()
                flashButton(v as Button)
                currentInputConnection?.commitText(".", 1)
            }
        }
        registerKey(dotBtn, ".")

        val enterBtn = Button(this).apply {
            text = "➤"
            textSize = 16f
            setTextColor(keyTextColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.4f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener { v ->
                playFeedback()
                flashButton(v as Button)
                currentInputConnection?.let { ic -> triggerAutoSend(ic) }
            }
        }
        registerKey(enterBtn, "enter")

        row.addView(symBtn)
        row.addView(commaBtn)
        row.addView(emojiBtn)
        row.addView(spaceBtn)
        row.addView(dotBtn)
        row.addView(enterBtn)
        parent.addView(row)
    }

    private fun triggerAutoSend(ic: InputConnection) {
        val currentIc = currentInputConnection ?: ic
        var sent = currentIc.performEditorAction(EditorInfo.IME_ACTION_SEND)
        if (!sent) sent = sendDefaultEditorAction(true)
        if (!sent) {
            currentIc.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            currentIc.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    private fun applyFancyFont(input: String): String {
        if (fontStyle == 0) return input
        val sb = StringBuilder()
        for (c in input) {
            sb.append(
                when (fontStyle) {
                    1 -> mapBold(c)
                    2 -> mapItalic(c)
                    3 -> mapBubble(c)
                    4 -> mapDouble(c)
                    5 -> mapMono(c)
                    6 -> mapWide(c)
                    7 -> mapBoldItalic(c)
                    8 -> mapScript(c)
                    9 -> mapBoldScript(c)
                    10 -> mapFraktur(c)
                    11 -> mapBoldFraktur(c)
                    12 -> mapSansBold(c)
                    13 -> mapSmallCaps(c)
                    14 -> mapSquare(c)
                    15 -> mapFilledCircle(c)
                    16 -> mapFilledSquare(c)
                    17 -> "$c\u0332"
                    18 -> "$c\u0336"
                    19 -> mapSans(c)
                    20 -> mapSansItalic(c)
                    21 -> mapSansBoldItalic(c)
                    22 -> mapParen(c)
                    23 -> "$c\u0333"
                    24 -> "$c\u0305"
                    25 -> "$c\u0337"
                    26 -> "$c\u0307"
                    27 -> "$c\u0303"
                    28 -> "$c\u0330"
                    29 -> "$c\u033F"
                    30 -> "$c\u0353"
                    31 -> "$c\u035B"
                    32 -> "$c\u030A"
                    33 -> if (c != ' ') "$c✦" else " "
                    34 -> if (c != ' ') "$c★" else " "
                    35 -> if (c != ' ') "$c•" else " "
                    36 -> if (c != ' ') "$c»" else " "
                    37 -> if (c != ' ') "[$c]" else " "
                    38 -> if (c != ' ') "$c❖" else " "
                    else -> c.toString()
                }
            )
        }
        return sb.toString()
    }

    private fun mapBold(c: Char): String = when (c) {
        in 'A'..'Z' -> String(Character.toChars(0x1D400 + (c - 'A')))
        in 'a'..'z' -> String(Character.toChars(0x1D41A + (c - 'a')))
        else -> c.toString()
    }

    private fun mapItalic(c: Char): String = when (c) {
        in 'A'..'Z' -> String(Character.toChars(0x1D434 + (c - 'A')))
        in 'a'..'z' -> if (c == 'h') "ℎ" else String(Character.toChars(0x1D44E + (c - 'a')))
        else -> c.toString()
    }

    private fun mapBubble(c: Char): String = when (c) {
        in 'A'..'Z' -> String(Character.toChars(0x24B6 + (c - 'A')))
        in 'a'..'z' -> String(Character.toChars(0x24D0 + (c - 'a')))
        else -> c.toString()
    }

    private fun mapDouble(c: Char): String = when (c) {
        in 'A'..'Z' -> String(Character.toChars(0x1D538 + (c - 'A')))
        in 'a'..'z' -> String(Character.toChars(0x1D552 + (c - 'a')))
        else -> c.toString()
    }

    private fun mapMono(c: Char): String = when (c) {
        in 'A'..'Z' -> String(Character.toChars(0x1D670 + (c - 'A')))
        in 'a'..'z' -> String(Character.toChars(0x1D68A + (c - 'a')))
        else -> c.toString()
    }

    private fun mapWide(c: Char): String = when (c) {
        in '!'..'~' -> String(Character.toChars(0xFF01 + (c - '!')))
        else -> c.toString()
    }

    private fun mapBoldItalic(c: Char): String = when (c) {
        in 'A'..'Z' -> String(Character.toChars(0x1D468 + (c - 'A')))
        in 'a'..'z' -> String(Character.toChars(0x1D482 + (c - 'a')))
        else -> c.toString()
    }

    private fun mapScript(c: Char): String = when (c) {
        'B' -> "ℬ"; 'E' -> "ℰ"; 'F' -> "ℱ"; 'H' -> "ℋ"; 'I' -> "ℐ"
        'L' -> "ℒ"; 'M' -> "ℳ"; 'R' -> "ℛ"
        'e' -> "ℯ"; 'g' -> "ℊ"; 'o' -> "ℴ"
        in 'A'..'Z' -> String(Character.toChars(0x1D49C + (c - 'A')))
        in 'a'..'z' -> String(Character.toChars(0x1D4B6 + (c - 'a')))
        else -> c.toString()
    }

    private fun mapBoldScript(c: Char): String = when (c) {
        in 'A'..'Z' -> String(Character.toChars(0x1D4D0 + (c - 'A')))
        in 'a'..'z' -> String(Character.toChars(0x1D4EA + (c - 'a')))
        else -> c.toString()
    }

    private fun mapFraktur(c: Char): String = when (c) {
        'C' -> "ℭ"; 'H' -> "ℌ"; 'I' -> "ℑ"; 'R' -> "ℜ"; 'Z' -> "ℨ"
        in 'A'..'Z' -> String(Character.toChars(0x1D504 + (c - 'A')))
        in 'a'..'z' -> String(Character.toChars(0x1D51E + (c - 'a')))
        else -> c.toString()
    }

    private fun mapBoldFraktur(c: Char): String = when (c) {
        in 'A'..'Z' -> String(Character.toChars(0x1D56C + (c - 'A')))
        in 'a'..'z' -> String(Character.toChars(0x1D586 + (c - 'a')))
        else -> c.toString()
    }

    private fun mapSansBold(c: Char): String = when (c) {
        in 'A'..'Z' -> String(Character.toChars(0x1D5D4 + (c - 'A')))
        in 'a'..'z' -> String(Character.toChars(0x1D5EE + (c - 'a')))
        else -> c.toString()
    }

    private fun mapSans(c: Char): String = when (c) {
        in 'A'..'Z' -> String(Character.toChars(0x1D5A0 + (c - 'A')))
        in 'a'..'z' -> String(Character.toChars(0x1D5BA + (c - 'a')))
        else -> c.toString()
    }

    private fun mapSansItalic(c: Char): String = when (c) {
        in 'A'..'Z' -> String(Character.toChars(0x1D608 + (c - 'A')))
        in 'a'..'z' -> String(Character.toChars(0x1D622 + (c - 'a')))
        else -> c.toString()
    }

    private fun mapSansBoldItalic(c: Char): String = when (c) {
        in 'A'..'Z' -> String(Character.toChars(0x1D63C + (c - 'A')))
        in 'a'..'z' -> String(Character.toChars(0x1D656 + (c - 'a')))
        else -> c.toString()
    }

    private fun mapParen(c: Char): String = when (val l = c.lowercaseChar()) {
        in 'a'..'z' -> String(Character.toChars(0x249C + (l - 'a')))
        else -> c.toString()
    }

    private fun mapSmallCaps(c: Char): String {
        val map = mapOf(
            'a' to "ᴀ", 'b' to "ʙ", 'c' to "ᴄ", 'd' to "ᴅ", 'e' to "ᴇ", 'f' to "ꜰ",
            'g' to "ɢ", 'h' to "ʜ", 'i' to "ɪ", 'j' to "ᴊ", 'k' to "ᴋ", 'l' to "ʟ",
            'm' to "ᴍ", 'n' to "ɴ", 'o' to "ᴏ", 'p' to "ᴘ", 'q' to "ǫ", 'r' to "ʀ",
            's' to "s", 't' to "ᴛ", 'u' to "ᴜ", 'v' to "ᴠ", 'w' to "ᴡ", 'x' to "x",
            'y' to "ʏ", 'z' to "ᴢ"
        )
        return map[c.lowercaseChar()] ?: c.toString()
    }

    private fun mapSquare(c: Char): String = when (val u = c.uppercaseChar()) {
        in 'A'..'Z' -> String(Character.toChars(0x1F130 + (u - 'A')))
        else -> c.toString()
    }

    private fun mapFilledCircle(c: Char): String = when (val u = c.uppercaseChar()) {
        in 'A'..'Z' -> String(Character.toChars(0x1F150 + (u - 'A')))
        else -> c.toString()
    }

    private fun mapFilledSquare(c: Char): String = when (val u = c.uppercaseChar()) {
        in 'A'..'Z' -> String(Character.toChars(0x1F170 + (u - 'A')))
        else -> c.toString()
    }

    private fun startBattle() {
        val uriStr = prefs.getString("battle_file_uri", null) ?: return
        try {
            val uri = Uri.parse(uriStr)
            val rawText = contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream)).readText()
            }.orEmpty()

            val lines = rawText
                .split(Regex("\\r?\\n|\\r"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            if (lines.isNotEmpty()) {
                battleLines = lines
                currentLineIndex = 0
                currentCharIndex = 0
                isBattleRunning = true
                handler.post(battleRunnable)
            }
        } catch (_: Exception) {
            isBattleRunning = false
        }
    }

    private fun stopBattle() {
        isBattleRunning = false
        clearKeyHighlight()
        handler.removeCallbacks(battleRunnable)
    }

    private fun playFeedback() {
        if (prefs.getBoolean("sound_on", true)) {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD)
        }
        if (prefs.getBoolean("vibrate_on", false)) {
            val strength = prefs.getInt("vibrate_strength", 40).coerceIn(1, 255)
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(25L, strength))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(25L)
            }
        }
    }

    private fun makeKeyDrawable(
        color: Int,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidth: Int = 0
    ): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = 18f
        if (strokeWidth > 0 && strokeColor != Color.TRANSPARENT) {
            setStroke(strokeWidth, strokeColor)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(ledWaveRunnable)
        stopBattle()
        super.onDestroy()
    }
}
