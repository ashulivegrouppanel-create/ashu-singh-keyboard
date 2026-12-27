package com.ashusingh.keyboard

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout

class AshuKeyboardService : InputMethodService() {

    private var isCaps = false
    private var isSymbols = false

    override fun onCreateInputView(): View {
        return buildKeyboard()
    }

    override fun onStartInputView(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        setInputView(buildKeyboard())
    }

    private fun buildKeyboard(): View {
        val prefs = getSharedPreferences("ashu_kb_prefs", Context.MODE_PRIVATE)
        val showNumberRow = prefs.getBoolean("number_row", true)
        val kbHeight = prefs.getInt("kb_height", 50)
        val gap = prefs.getInt("key_gap", 3) * 2
        val theme = prefs.getString("theme_name", "AMOLED Black") ?: "AMOLED Black"

        val (bgColor, keyColor, textColor) = when (theme) {
            "Gboard White" -> Triple("#ECEFF1", "#FFFFFF", "#111827")
            "Neon Cyan" -> Triple("#050B14", "#0C2233", "#00E5FF")
            "Cyber Purple" -> Triple("#12071F", "#2A1245", "#E879F9")
            "Fire Red" -> Triple("#180606", "#381010", "#FF5252")
            "Emerald Green" -> Triple("#051611", "#0D3529", "#34D399")
            "Ocean Blue" -> Triple("#061325", "#112D4E", "#7DD3FC")
            "Gold Dark" -> Triple("#121007", "#2B240E", "#FACC15")
            else -> Triple("#090C12", "#1C212E", "#FFFFFF")
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor(bgColor))
            setPadding(gap, 12, gap, 18)
        }

        val rowHeight = (kbHeight * 2.4f).toInt().coerceIn(85, 190)

        val rows = mutableListOf<List<String>>()
        if (showNumberRow && !isSymbols) {
            rows.add(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"))
        }

        if (!isSymbols) {
            rows.add(listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"))
            rows.add(listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"))
            rows.add(listOf("⇧", "z", "x", "c", "v", "b", "n", "m", "⌫"))
        } else {
            rows.add(listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"))
            rows.add(listOf("*", "\"", "'", ":", ";", "!", "?", "~", "`"))
            rows.add(listOf("ABC", ".", ",", "%", "=", "[", "]", "⌫"))
        }
        rows.add(listOf(if (isSymbols) "ABC" else "?123", ",", "ASHU SINGH", ".", "↵"))

        for (r in rows) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    rowHeight
                )
            }
            for (label in r) {
                val weight = when (label) {
                    "ASHU SINGH" -> 4f
                    "⇧", "⌫", "?123", "ABC", "↵" -> 1.5f
                    else -> 1f
                }
                val btn = Button(this).apply {
                    text = if (!isSymbols && label.length == 1 && isCaps) label.uppercase() else label
                    isAllCaps = false
                    textSize = if (label == "ASHU SINGH") 12f else 17f
                    setTextColor(Color.parseColor(textColor))
                    gravity = Gravity.CENTER
                    setPadding(0, 0, 0, 0)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor(keyColor))
                        cornerRadius = 14f
                    }
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight).apply {
                        setMargins(gap, 6, gap, 6)
                    }
                    setOnClickListener { handleKey(label) }
                }
                rowLayout.addView(btn)
            }
            root.addView(rowLayout)
        }
        return root
    }

    private fun handleKey(label: String) {
        val prefs = getSharedPreferences("ashu_kb_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("sound_on", true)) {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.playSoundEffect(AudioManager.FX_KEY_CLICK)
        }
        if (prefs.getBoolean("vibrate_on", false)) {
            val strength = prefs.getInt("vibrate_strength", 40).coerceIn(1, 255)
            val vib = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(25, strength))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(25)
            }
        }

        val ic = currentInputConnection ?: return
        when (label) {
            "⌫" -> ic.deleteSurroundingText(1, 0)
            "↵" -> ic.commitText("\n", 1)
            "ASHU SINGH" -> ic.commitText(" ", 1)
            "⇧" -> { isCaps = !isCaps; setInputView(buildKeyboard()) }
            "?123" -> { isSymbols = true; setInputView(buildKeyboard()) }
            "ABC" -> { isSymbols = false; setInputView(buildKeyboard()) }
            else -> {
                val out = if (!isSymbols && isCaps) label.uppercase() else label
                ic.commitText(out, 1)
            }
        }
    }
}
