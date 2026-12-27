package com.ashusingh.keyboard

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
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
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.io.BufferedReader
import java.io.InputStreamReader

class AshuKeyboardService : InputMethodService() {

    private val prefs by lazy { getSharedPreferences("ashu_kb_prefs", Context.MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private var isShifted = false
    private var isSymbols = false
    private var isBattleRunning = false
    private var battleLines: List<String> = emptyList()
    private var currentLineIndex = 0
    private var currentCharIndex = 0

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

            val rawLine = battleLines[currentLineIndex]
            val hater = prefs.getString("hater_name", "")?.trim().orEmpty()
            val line = if (hater.isNotEmpty()) "$hater $rawLine" else rawLine
            val speed = prefs.getInt("typing_speed", 100).toLong()
            val autoSend = prefs.getBoolean("fb_auto_send", false)

            if (speed == 0L) {
                // 0 ms par ekdam instant (poori line ek sath) type aur send karega
                ic.commitText(line, 1)
                if (autoSend) {
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                }
                currentLineIndex++
                currentCharIndex = 0
                // Next line ke liye 10ms (1 centisecond) ka gap
                handler.postDelayed(this, 10L)
            } else {
                // 1ms se 300ms par character-by-character speed se type karega
                if (currentCharIndex < line.length) {
                    ic.commitText(line[currentCharIndex].toString(), 1)
                    currentCharIndex++
                    handler.postDelayed(this, speed)
                } else {
                    if (autoSend) {
                        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                    }
                    currentCharIndex = 0
                    currentLineIndex++
                    handler.postDelayed(this, speed)
                }
            }
        }
    }

    override fun onCreateInputView(): View {
        return buildKeyboardView()
    }

    override fun onStartInputView(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        setInputView(buildKeyboardView())
    }

    private fun buildKeyboardView(): View {
        val themeName = prefs.getString("theme_name", "AMOLED Black") ?: "AMOLED Black"
        val (bgColor, keyBgColor, keyTextColor, accentColor) = getThemeColors(themeName)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(4, 6, 4, 12)
        }

        // Apply custom wallpaper if set
        val wallUriStr = prefs.getString("wallpaper_uri", null)
        if (!wallUriStr.isNullOrEmpty()) {
            try {
                val uri = Uri.parse(wallUriStr)
                contentResolver.openInputStream(uri)?.use { stream ->
                    val bitmap = BitmapFactory.decodeStream(stream)
                    if (bitmap != null) {
                        root.background = BitmapDrawable(resources, bitmap)
                    } else {
                        root.setBackgroundColor(bgColor)
                    }
                }
            } catch (_: Exception) {
                root.setBackgroundColor(bgColor)
            }
        } else {
            root.setBackgroundColor(bgColor)
        }

        // Top toolbar with Battle Mode Start/Stop button
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12, 4, 12, 6)
        }
        val titleView = TextView(this).apply {
            text = "ASHU SINGH"
            textSize = 12f
            setTextColor(accentColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val battleBtn = Button(this).apply {
            text = if (isBattleRunning) "STOP" else "BATTLE"
            textSize = 11f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(if (isBattleRunning) Color.parseColor("#EF4444") else accentColor)
                cornerRadius = 16f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (28 * resources.displayMetrics.density).toInt()
            )
            setPadding(24, 0, 24, 0)
            setOnClickListener {
                if (isBattleRunning) {
                    stopBattle()
                    text = "BATTLE"
                    background = GradientDrawable().apply {
                        setColor(accentColor)
                        cornerRadius = 16f
                    }
                } else {
                    startBattle()
                    if (isBattleRunning) {
                        text = "STOP"
                        background = GradientDrawable().apply {
                            setColor(Color.parseColor("#EF4444"))
                            cornerRadius = 16f
                        }
                    }
                }
            }
        }
        toolbar.addView(titleView)
        toolbar.addView(battleBtn)
        root.addView(toolbar)

        val keyGap = prefs.getInt("key_gap", 3)
        val kbHeight = prefs.getInt("kb_height", 50)
        val rowHeight = ((kbHeight * 0.9f) * resources.displayMetrics.density).toInt().coerceAtLeast(90)
        val showNumbers = prefs.getBoolean("number_row", true)

        if (showNumbers) {
            addKeyRow(root, listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), rowHeight - 15, keyGap, keyBgColor, keyTextColor)
        }

        if (!isSymbols) {
            addKeyRow(root, listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"), rowHeight, keyGap, keyBgColor, keyTextColor)
            addKeyRow(root, listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"), rowHeight, keyGap, keyBgColor, keyTextColor)
            addBottomAlphaRow(root, listOf("z", "x", "c", "v", "b", "n", "m"), rowHeight, keyGap, keyBgColor, keyTextColor, accentColor)
        } else {
            addKeyRow(root, listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"), rowHeight, keyGap, keyBgColor, keyTextColor)
            addKeyRow(root, listOf("*", "\"", "'", ":", ";", "!", "?", "~", "`", "|"), rowHeight, keyGap, keyBgColor, keyTextColor)
            addBottomAlphaRow(root, listOf("%", "^", "=", "{", "}", "[", "]"), rowHeight, keyGap, keyBgColor, keyTextColor, accentColor)
        }

        addSpaceRow(root, rowHeight, keyGap, keyBgColor, keyTextColor, accentColor)
        return root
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
            val label = if (isShifted && !isSymbols) k.uppercase() else k
            val btn = Button(this).apply {
                text = label
                isAllCaps = false
                textSize = 18f
                setTextColor(keyTextColor)
                background = makeKeyDrawable(keyBgColor)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(gap, gap, gap, gap)
                }
                setPadding(0, 0, 0, 0)
                setOnClickListener {
                    playFeedback()
                    currentInputConnection?.commitText(label, 1)
                }
            }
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
        accentColor: Int
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, heightPx)
        }

        val shiftBtn = Button(this).apply {
            text = if (isShifted) "⬆" else "⇧"
            textSize = 16f
            setTextColor(if (isShifted) accentColor else keyTextColor)
            background = makeKeyDrawable(keyBgColor)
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
            val label = if (isShifted && !isSymbols) k.uppercase() else k
            val btn = Button(this).apply {
                text = label
                isAllCaps = false
                textSize = 18f
                setTextColor(keyTextColor)
                background = makeKeyDrawable(keyBgColor)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(gap, gap, gap, gap)
                }
                setPadding(0, 0, 0, 0)
                setOnClickListener {
                    playFeedback()
                    currentInputConnection?.commitText(label, 1)
                }
            }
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
            setOnClickListener {
                playFeedback()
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
        keyTextColor: Int,
        accentColor: Int
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, heightPx)
        }

        val symBtn = Button(this).apply {
            text = if (isSymbols) "ABC" else "?123"
            textSize = 13f
            setTextColor(keyTextColor)
            background = makeKeyDrawable(keyBgColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.5f).apply {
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
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener {
                playFeedback()
                currentInputConnection?.commitText(",", 1)
            }
        }
        val spaceBtn = Button(this).apply {
            text = "ASHU SINGH"
            isAllCaps = false
            textSize = 12f
            setTextColor(keyTextColor)
            background = makeKeyDrawable(keyBgColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 4f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener {
                playFeedback()
                currentInputConnection?.commitText(" ", 1)
            }
        }
        val dotBtn = Button(this).apply {
            text = "."
            textSize = 18f
            setTextColor(keyTextColor)
            background = makeKeyDrawable(keyBgColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener {
                playFeedback()
                currentInputConnection?.commitText(".", 1)
            }
        }
        val enterBtn = Button(this).apply {
            text = "↵"
            textSize = 18f
            setTextColor(Color.WHITE)
            background = makeKeyDrawable(accentColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.5f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setOnClickListener {
                playFeedback()
                currentInputConnection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                currentInputConnection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
        }

        row.addView(symBtn)
        row.addView(commaBtn)
        row.addView(spaceBtn)
        row.addView(dotBtn)
        row.addView(enterBtn)
        parent.addView(row)
    }

    private fun startBattle() {
        val uriStr = prefs.getString("battle_file_uri", null) ?: return
        try {
            val uri = Uri.parse(uriStr)
            val lines = mutableListOf<String>()
            contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream)).use { reader ->
                    reader.forEachLine { line ->
                        if (line.isNotBlank()) lines.add(line.trim())
                    }
                }
            }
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

    private fun makeKeyDrawable(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = 12f
        }
    }

    private data class ThemePalette(val bg: Int, val keyBg: Int, val text: Int, val accent: Int)

    private fun getThemeColors(name: String): ThemePalette {
        return when (name) {
            "Gboard White" -> ThemePalette(Color.parseColor("#ECEFF1"), Color.parseColor("#FFFFFF"), Color.parseColor("#1F2937"), Color.parseColor("#0284C7"))
            "Neon Cyan" -> ThemePalette(Color.parseColor("#04151F"), Color.parseColor("#0B2A3A"), Color.parseColor("#E0F2FE"), Color.parseColor("#00E5FF"))
            "Cyber Purple" -> ThemePalette(Color.parseColor("#12091E"), Color.parseColor("#25153B"), Color.parseColor("#F3E8FF"), Color.parseColor("#A855F7"))
            "Fire Red" -> ThemePalette(Color.parseColor("#1C0A0A"), Color.parseColor("#351414"), Color.parseColor("#FEE2E2"), Color.parseColor("#EF4444"))
            "Emerald Green" -> ThemePalette(Color.parseColor("#051914"), Color.parseColor("#0D3329"), Color.parseColor("#D1FAE5"), Color.parseColor("#10B981"))
            "Ocean Blue" -> ThemePalette(Color.parseColor("#061326"), Color.parseColor("#0F2747"), Color.parseColor("#DBEAFE"), Color.parseColor("#3B82F6"))
            "Gold Dark" -> ThemePalette(Color.parseColor("#161206"), Color.parseColor("#2C240E"), Color.parseColor("#FEF3C7"), Color.parseColor("#F59E0B"))
            "Pink Glow" -> ThemePalette(Color.parseColor("#1C0915"), Color.parseColor("#36132A"), Color.parseColor("#FCE7F3"), Color.parseColor("#EC4899"))
            "Sunset Orange" -> ThemePalette(Color.parseColor("#1C0F06"), Color.parseColor("#361E0D"), Color.parseColor("#FFEDD5"), Color.parseColor("#F97316"))
            "Midnight Slate" -> ThemePalette(Color.parseColor("#0F172A"), Color.parseColor("#1E293B"), Color.parseColor("#F1F5F9"), Color.parseColor("#38BDF8"))
            "Matrix Green" -> ThemePalette(Color.parseColor("#020A04"), Color.parseColor("#061C0B"), Color.parseColor("#4ADE80"), Color.parseColor("#22C55E"))
            else -> ThemePalette(Color.parseColor("#000000"), Color.parseColor("#1A1A1A"), Color.parseColor("#FFFFFF"), Color.parseColor("#00E5FF"))
        }
    }

    override fun onDestroy() {
        stopBattle()
        super.onDestroy()
    }
}
