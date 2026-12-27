package com.ashusingh.keyboard

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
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
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import java.io.BufferedReader
import java.io.InputStreamReader

class AshuKeyboardService : InputMethodService() {

    private val prefs by lazy { getSharedPreferences("ashu_kb_prefs", Context.MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private var isShifted = false
    private var isSymbols = false
    private var isBattleRunning = false
    private var showBgAdjustPanel = false
    private var battleLines: List<String> = emptyList()
    private var currentLineIndex = 0
    private var currentCharIndex = 0

    // Keyboard ke sabhi buttons track karne ke liye taaki typing highlight dikhe
    private val keyButtons = mutableMapOf<String, Button>()
    private var lastHighlightedKey: Button? = null

    // Rainbow / changing color palette (har key press par agla color)
    private var colorIndex = 0
    private val rainbowPairs = listOf(
        intArrayOf(Color.parseColor("#E6FF007F"), Color.parseColor("#E67928CA")), // Pink -> Purple
        intArrayOf(Color.parseColor("#E600DFD8"), Color.parseColor("#E6007CF0")), // Cyan -> Blue
        intArrayOf(Color.parseColor("#E6FF4D4D"), Color.parseColor("#E6F9CB28")), // Red -> Yellow
        intArrayOf(Color.parseColor("#E610B981"), Color.parseColor("#E606B6D4")), // Green -> Teal
        intArrayOf(Color.parseColor("#E6F97316"), Color.parseColor("#E6EC4899")), // Orange -> Pink
        intArrayOf(Color.parseColor("#E68B5CF6"), Color.parseColor("#E63B82F6"))  // Violet -> Blue
    )

    // Total 39 Fonts (0..38)
    private var fontStyle = 0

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
                if (autoSend) {
                    triggerAutoSend(ic)
                }
                currentLineIndex++
                currentCharIndex = 0
                handler.postDelayed(this, 180L)
            } else {
                if (currentCharIndex < line.length) {
                    val ch = line[currentCharIndex]
                    ic.commitText(ch.toString(), 1)
                    highlightKey(
                        if (ch == ' ') "space" else ch.lowercaseChar().toString()
                    )
                    currentCharIndex++
                    handler.postDelayed(this, speed)
                } else {
                    highlightKey("enter")
                    if (autoSend) {
                        triggerAutoSend(ic)
                    }
                    currentCharIndex = 0
                    currentLineIndex++
                    handler.postDelayed(this, speed + 220L)
                }
            }
        }
    }

    private fun getKeyBgColor(): Int {
        val alpha = prefs.getInt("key_bg_alpha", 150).coerceIn(0, 240)
        return Color.argb(alpha, 236, 239, 241)
    }

    private fun getKeyTextColor(): Int {
        val alpha = prefs.getInt("key_bg_alpha", 150)
        return if (alpha < 90) Color.WHITE else Color.parseColor("#111827")
    }

    private fun makeRainbowDrawable(): GradientDrawable {
        val pair = rainbowPairs[colorIndex % rainbowPairs.size]
        colorIndex++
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
        }, 110L)
    }

    private fun clearKeyHighlight() {
        lastHighlightedKey?.let { btn ->
            btn.background = makeKeyDrawable(getKeyBgColor())
            btn.setTextColor(getKeyTextColor())
        }
        lastHighlightedKey = null
    }

    override fun onCreateInputView(): View = buildKeyboardView()

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        setInputView(buildKeyboardView())
    }

    private fun buildKeyboardView(): View {
        keyButtons.clear()
        lastHighlightedKey = null

        val outerFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setBackgroundColor(Color.parseColor("#0B0F19"))
        }

        // Background Photo Layer (Crop ya Fit ke saath + Dim control)
        val wallUriStr = prefs.getString("wallpaper_uri", null)
        val bgDim = prefs.getInt("bg_dim", 20).coerceIn(0, 180)
        val useCenterCrop = prefs.getBoolean("bg_center_crop", true)

        if (!wallUriStr.isNullOrEmpty()) {
            try {
                val uri = Uri.parse(wallUriStr)
                contentResolver.openInputStream(uri)?.use { stream ->
                    val bitmap = BitmapFactory.decodeStream(stream)
                    if (bitmap != null) {
                        val bgImage = ImageView(this).apply {
                            setImageBitmap(bitmap)
                            scaleType = if (useCenterCrop) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        }
                        outerFrame.addView(bgImage)
                    }
                }
            } catch (_: Exception) {
            }
        }

        // Background Dark Overlay (kam/zyada adjust karne ke liye)
        val dimView = View(this).apply {
            setBackgroundColor(Color.argb(bgDim, 0, 0, 0))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        outerFrame.addView(dimView)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(4, 6, 4, 14)
        }

        // Top Font Style Toolbar + Battle Play/Stop + Photo Adjust (🖼️) + Edit (🖋️)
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

        // Battle Mode Play/Stop button (▷ / ■)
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

        // Photo Adjust button (🖼️)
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

        // Edit / Pen button (🖋️) - direct MainActivity / Settings kholne ke liye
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

        // Wallpaper & Button Opacity Adjust Panel (jab 🖼️ button dabaye)
        if (showBgAdjustPanel) {
            root.addView(buildBgAdjustPanel(dimView))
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
        outerFrame.addView(root)
        return outerFrame
    }

    private fun buildBgAdjustPanel(dimView: View): LinearLayout {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#D90F172A"))
            setPadding(20, 12, 20, 12)
        }

        // Key Opacity (button ki transparency kam/zyada)
        val keyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val keyLabel = TextView(this).apply {
            text = "Key Opacity:"
            textSize = 11f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(190, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val keySeek = SeekBar(this).apply {
            max = 240
            progress = prefs.getInt("key_bg_alpha", 150).coerceIn(0, 240)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) {
                        prefs.edit().putInt("key_bg_alpha", p).apply()
                        val newBg = makeKeyDrawable(Color.argb(p, 236, 239, 241))
                        val newText = if (p < 90) Color.WHITE else Color.parseColor("#111827")
                        keyButtons.values.forEach { btn ->
                            btn.background = newBg.constantState?.newDrawable()?.mutate() ?: newBg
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

        // Photo Dim (photo dark/bright adjust)
        val dimRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dimLabel = TextView(this).apply {
            text = "Photo Dim:"
            textSize = 11f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(190, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val dimSeek = SeekBar(this).apply {
            max = 180
            progress = prefs.getInt("bg_dim", 20).coerceIn(0, 180)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) {
                        prefs.edit().putInt("bg_dim", p).apply()
                        dimView.setBackgroundColor(Color.argb(p, 0, 0, 0))
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        dimRow.addView(dimLabel)
        dimRow.addView(dimSeek)
        panel.addView(dimRow)

        // Crop vs Fit toggle + Close button
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 8, 0, 0)
        }
        val useCrop = prefs.getBoolean("bg_center_crop", true)
        val cropBtn = Button(this).apply {
            text = if (useCrop) "Mode: Fill (Crop)" else "Mode: Full (Fit)"
            textSize = 11f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = makeKeyDrawable(Color.parseColor("#2563EB"))
            layoutParams = LinearLayout.LayoutParams(0, 74, 1f).apply { rightMargin = 10 }
            setOnClickListener {
                playFeedback()
                prefs.edit().putBoolean("bg_center_crop", !useCrop).apply()
                setInputView(buildKeyboardView())
            }
        }
        val doneBtn = Button(this).apply {
            text = "Done"
            textSize = 11f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = makeKeyDrawable(Color.parseColor("#10B981"))
            layoutParams = LinearLayout.LayoutParams(150, 74)
            setOnClickListener {
                playFeedback()
                showBgAdjustPanel = false
                setInputView(buildKeyboardView())
            }
        }
        btnRow.addView(cropBtn)
        btnRow.addView(doneBtn)
        panel.addView(btnRow)

        return panel
    }

    private fun addKeyRow(
        parent: LinearLayout,
        keys: List<String>,
        heightPx: Int,
        gap: Int,
        keyBgColor: Int,
        keyTextColor: Int
    ) {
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
                background = makeKeyDrawable(keyBgColor)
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
            keyButtons[k.lowercase()] = btn
            row.addView(btn)
        }
        parent.addView(row)
    }

    private fun addBottomAlphaRow(
        parent: LinearLayout,
        keys: List<String>,
        heightPx: Int,
        gap: Int,
        keyBgColor: Int,
        keyTextColor: Int,
        blueShiftColor: Int
    ) {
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
                background = makeKeyDrawable(keyBgColor)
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
            keyButtons[k.lowercase()] = btn
            row.addView(btn)
        }

        val delBtn = Button(this).apply {
            text = "⌫"
            textSize = 16f
            setTextColor(keyTextColor)
            background = makeKeyDrawable(keyBgColor)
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
        row.addView(delBtn)
        parent.addView(row)
    }

    private fun addSpaceRow(
        parent: LinearLayout,
        heightPx: Int,
        gap: Int,
        keyBgColor: Int,
        keyTextColor: Int
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, heightPx)
        }

        val symBtn = Button(this).apply {
            text = if (isSymbols) "ABC" else "123"
            textSize = 13f
            setTextColor(keyTextColor)
            background = makeKeyDrawable(keyBgColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.3f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener {
                playFeedback()
                isSymbols = !isSymbols
                setInputView(buildKeyboardView())
            }
        }
        val commaBtn = Button(this).apply {
            text = ","
            textSize = 18f
            setTextColor(keyTextColor)
            background = makeKeyDrawable(keyBgColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.9f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener { v ->
                playFeedback()
                flashButton(v as Button)
                currentInputConnection?.commitText(",", 1)
            }
        }
        keyButtons[","] = commaBtn

        val emojiBtn = Button(this).apply {
            text = "😊"
            textSize = 16f
            background = makeKeyDrawable(keyBgColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.0f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener { v ->
                playFeedback()
                flashButton(v as Button)
                currentInputConnection?.commitText("😊", 1)
            }
        }
        val spaceBtn = Button(this).apply {
            text = "ASHUㅤ1M࿐"
            isAllCaps = false
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(keyTextColor)
            background = makeKeyDrawable(keyBgColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 3.2f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener { v ->
                playFeedback()
                flashButton(v as Button)
                currentInputConnection?.commitText(" ", 1)
            }
        }
        keyButtons["space"] = spaceBtn

        val dotBtn = Button(this).apply {
            text = "."
            textSize = 18f
            setTextColor(keyTextColor)
            background = makeKeyDrawable(keyBgColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.9f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener { v ->
                playFeedback()
                flashButton(v as Button)
                currentInputConnection?.commitText(".", 1)
            }
        }
        keyButtons["."] = dotBtn

        val enterBtn = Button(this).apply {
            text = "➤"
            textSize = 16f
            setTextColor(keyTextColor)
            background = makeKeyDrawable(keyBgColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.4f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener { v ->
                playFeedback()
                flashButton(v as Button)
                currentInputConnection?.let { ic -> triggerAutoSend(ic) }
            }
        }
        keyButtons["enter"] = enterBtn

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

        if (!sent) {
            sent = sendDefaultEditorAction(true)
        }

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

    private fun makeKeyDrawable(color: Int): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = 18f
    }

    override fun onDestroy() {
        stopBattle()
        super.onDestroy()
    }
}
