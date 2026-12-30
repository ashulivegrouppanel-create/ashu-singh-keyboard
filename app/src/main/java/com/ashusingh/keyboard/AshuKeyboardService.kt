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
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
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
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.math.abs

class AshuKeyboardService : InputMethodService() {

    private data class KeyboardTheme(
        val name: String,
        val bgTop: Int,
        val bgBottom: Int,
        val keyTop: Int,
        val keyBottom: Int,
        val keyShadow: Int,
        val keyText: Int,
        val accentTop: Int,
        val accentBottom: Int,
        val waveColors: List<Int>,
        val symbolBadge: String = ""
    )

    private val prefs by lazy { getSharedPreferences("ashu_kb_prefs", Context.MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private var isShifted = true // Hamesha ONLY CAPITAL ke liye true
    private var isSymbols = false
    private var isBattleRunning = false
    private var showBgAdjustPanel = false
    private var battleLines: List<String> = emptyList()
    private var currentLineIndex = 0
    private var currentCharIndex = 0

    private val keyButtons = mutableMapOf<String, Button>()
    private val orderedKeys = mutableListOf<Button>()
    private val keyCoords = mutableMapOf<Button, Pair<Int, Int>>() // (row, col)
    private var rippleOrigin: Pair<Int, Int>? = null
    private var rippleRadius = 0
    private var isRippleRunning = false
    private var waveTick = 0
    private var fontStyle = 0

    private fun c(hex: String) = Color.parseColor(hex)

    // Total 50 Stylish 3D Themes (Dil, Broken Heart, Blood Cut + 47 more)
    private val themes50 = listOf(
        KeyboardTheme("3D Love Heart ❤️", c("#4A001F"), c("#990033"), c("#FFF1F2"), c("#FECDD3"), c("#BE123C"), c("#881337"), c("#FF0055"), c("#9F1239"), listOf(c("#FF0055"), c("#FF4D8D"), c("#FF99C8"), c("#FF0040")), "❤️"),
        KeyboardTheme("Broken Heart 💔", c("#1A0005"), c("#4C0519"), c("#2A0A12"), c("#18040A"), c("#000000"), c("#FDA4AF"), c("#E11D48"), c("#881337"), listOf(c("#E11D48"), c("#7F1D1D"), c("#FB7185"), c("#000000")), "💔"),
        KeyboardTheme("Blood Cut 🩸", c("#2B0000"), c("#660000"), c("#3B0A0A"), c("#1F0303"), c("#0A0000"), c("#FECACA"), c("#DC2626"), c("#7F1D1D"), listOf(c("#FF0000"), c("#990000"), c("#DC2626"), c("#450A0A")), "🩸"),
        KeyboardTheme("3D White Classic", c("#E2E8F0"), c("#CBD5E1"), c("#FFFFFF"), c("#E2E8F0"), c("#94A3B8"), c("#1E293B"), c("#F97316"), c("#C2410C"), listOf(c("#FF007F"), c("#00DFD8"), c("#F97316"), c("#3B82F6"))),
        KeyboardTheme("Dark RGB Gamer", c("#09090B"), c("#18181B"), c("#27272A"), c("#18181B"), c("#000000"), c("#FFFFFF"), c("#7928CA"), c("#4C1D95"), listOf(c("#FF007F"), c("#00DFD8"), c("#7928CA"), c("#10B981"), c("#FACC15"))),
        KeyboardTheme("Red Rose 🌹", c("#3F0D12"), c("#7A1624"), c("#FFE4E6"), c("#FDA4AF"), c("#9F1239"), c("#4C0519"), c("#E11D48"), c("#881337"), listOf(c("#FB7185"), c("#E11D48"), c("#BE123C")), "🌹"),
        KeyboardTheme("Crimson Blade ⚔️", c("#1C0A0A"), c("#450A0A"), c("#292524"), c("#1C1917"), c("#000000"), c("#FCA5A5"), c("#EF4444"), c("#7F1D1D"), listOf(c("#EF4444"), c("#FFFFFF"), c("#991B1B")), "⚔️"),
        KeyboardTheme("Dark Skull 💀", c("#0F172A"), c("#020617"), c("#1E293B"), c("#0F172A"), c("#000000"), c("#E2E8F0"), c("#64748B"), c("#334155"), listOf(c("#E2E8F0"), c("#475569"), c("#94A3B8")), "💀"),
        KeyboardTheme("Cyberpunk 2077", c("#090014"), c("#240046"), c("#1B0033"), c("#0E001A"), c("#000000"), c("#00F0FF"), c("#FF007F"), c("#9D0208"), listOf(c("#FF007F"), c("#00F0FF"), c("#FFE600"))),
        KeyboardTheme("Fire Dragon 🔥", c("#431407"), c("#7C2D12"), c("#291005"), c("#1A0802"), c("#000000"), c("#FED7AA"), c("#F97316"), c("#C2410C"), listOf(c("#FF1E00"), c("#FF6D00"), c("#FFD600")), "🔥"),
        KeyboardTheme("Ice Glacier ❄️", c("#082F49"), c("#0284C7"), c("#E0F2FE"), c("#BAE6FD"), c("#0369A1"), c("#0C4A6E"), c("#0EA5E9"), c("#0369A1"), listOf(c("#00F0FF"), c("#38BDF8"), c("#E0F2FE")), "❄️"),
        KeyboardTheme("Matrix Hacker", c("#021407"), c("#052E16"), c("#052E16"), c("#021A0C"), c("#000000"), c("#4ADE80"), c("#16A34A"), c("#14532D"), listOf(c("#00FF41"), c("#22C55E"), c("#008F11"))),
        KeyboardTheme("Gold Royal 👑", c("#271A00"), c("#422006"), c("#FEF08A"), c("#EAB308"), c("#854D0E"), c("#422006"), c("#CA8A04"), c("#713F12"), listOf(c("#FFD700"), c("#FEF08A"), c("#B45309")), "👑"),
        KeyboardTheme("Purple Galaxy", c("#1E1B4B"), c("#3B0764"), c("#2E1065"), c("#1E1B4B"), c("#0F0728"), c("#E9D5FF"), c("#9333EA"), c("#581C87"), listOf(c("#C084FC"), c("#818CF8"), c("#F472B6"))),
        KeyboardTheme("Toxic Acid ☣️", c("#0A1A00"), c("#1A2E05"), c("#1F2E0A"), c("#111A05"), c("#000000"), c("#BEF264"), c("#84CC16"), c("#4D7C0F"), listOf(c("#A3E635"), c("#4ADE80"), c("#FACC15")), "☣️"),
        KeyboardTheme("Sunset Glow", c("#7C2D12"), c("#9D174D"), c("#FFEDD5"), c("#FED7AA"), c("#9A3412"), c("#7C2D12"), c("#EC4899"), c("#9D174D"), listOf(c("#FB923C"), c("#F43F5E"), c("#FACC15"))),
        KeyboardTheme("Ocean Deep", c("#042F2E"), c("#0C4A6E"), c("#155E75"), c("#0E4A5C"), c("#082F49"), c("#CFFAFE"), c("#06B6D4"), c("#0E7490"), listOf(c("#22D3EE"), c("#38BDF8"), c("#2DD4BF"))),
        KeyboardTheme("Pink Barbie 💖", c("#831843"), c("#BE185D"), c("#FCE7F3"), c("#FBCFE8"), c("#9D174D"), c("#831843"), c("#EC4899"), c("#9D174D"), listOf(c("#F472B6"), c("#FFFFFF"), c("#EC4899")), "💖"),
        KeyboardTheme("Black Diamond", c("#000000"), c("#171717"), c("#262626"), c("#171717"), c("#000000"), c("#FFFFFF"), c("#525252"), c("#262626"), listOf(c("#FFFFFF"), c("#A3A3A3"), c("#525252"))),
        KeyboardTheme("Electric Blue", c("#0F172A"), c("#1D4ED8"), c("#1E3A8A"), c("#172554"), c("#020617"), c("#BFDBFE"), c("#3B82F6"), c("#1D4ED8"), listOf(c("#38BDF8"), c("#3B82F6"), c("#60A5FA"))),
        KeyboardTheme("Lava Magma", c("#2A0800"), c("#7F1D1D"), c("#450A0A"), c("#240505"), c("#000000"), c("#FDBA74"), c("#EA580C"), c("#9A3412"), listOf(c("#FF4500"), c("#FF8C00"), c("#B91C1C"))),
        KeyboardTheme("Aurora Sky", c("#064E3B"), c("#1E3A8A"), c("#0F3D3E"), c("#0B2A38"), c("#020617"), c("#A7F3D0"), c("#10B981"), c("#047857"), listOf(c("#34D399"), c("#38BDF8"), c("#A78BFA"))),
        KeyboardTheme("Pastel Candy", c("#FBCFE8"), c("#DDD6FE"), c("#FFFFFF"), c("#F3E8FF"), c("#C4B5FD"), c("#581C87"), c("#A855F7"), c("#7E22CE"), listOf(c("#F9A8D4"), c("#C4B5FD"), c("#93C5FD"))),
        KeyboardTheme("Emerald Luxe", c("#022C22"), c("#065F46"), c("#064E3B"), c("#022C22"), c("#000000"), c("#A7F3D0"), c("#10B981"), c("#047857"), listOf(c("#10B981"), c("#6EE7B7"), c("#059669"))),
        KeyboardTheme("Rose Gold", c("#4C0519"), c("#881337"), c("#FFE4E6"), c("#FECDD3"), c("#9F1239"), c("#4C0519"), c("#FB7185"), c("#BE123C"), listOf(c("#FDA4AF"), c("#FBBF24"), c("#FB7185"))),
        KeyboardTheme("Vaporwave 80s", c("#2E1065"), c("#701A75"), c("#4A044E"), c("#2E1065"), c("#140024"), c("#F5D0FE"), c("#06B6D4"), c("#0E7490"), listOf(c("#FF71CE"), c("#01CDFE"), c("#05FFA1"))),
        KeyboardTheme("Police Siren", c("#09090B"), c("#172554"), c("#1E293B"), c("#0F172A"), c("#000000"), c("#FFFFFF"), c("#EF4444"), c("#991B1B"), listOf(c("#FF0000"), c("#0055FF"), c("#FFFFFF"))),
        KeyboardTheme("Thunder Storm ⚡", c("#0F172A"), c("#334155"), c("#1E293B"), c("#0F172A"), c("#020617"), c("#FEF08A"), c("#EAB308"), c("#A16207"), listOf(c("#FACC15"), c("#FFFFFF"), c("#38BDF8")), "⚡"),
        KeyboardTheme("Cherry Blossom 🌸", c("#FCE7F3"), c("#F9A8D4"), c("#FFF1F2"), c("#FCE7F3"), c("#F472B6"), c("#831843"), c("#EC4899"), c("#BE185D"), listOf(c("#F472B6"), c("#FBCFE8"), c("#FFFFFF")), "🌸"),
        KeyboardTheme("Solar Flare ☀️", c("#451A03"), c("#B45309"), c("#FEF3C7"), c("#FDE68A"), c("#92400E"), c("#451A03"), c("#F59E0B"), c("#B45309"), listOf(c("#FDE047"), c("#FB923C"), c("#EF4444")), "☀️"),
        KeyboardTheme("Teal Neon", c("#042F2E"), c("#115E59"), c("#134E4A"), c("#042F2E"), c("#000000"), c("#99F6E4"), c("#14B8A6"), c("#0F766E"), listOf(c("#2DD4BF"), c("#06B6D4"), c("#5EEAD4"))),
        KeyboardTheme("Royal Indigo", c("#1E1B4B"), c("#312E81"), c("#3730A3"), c("#1E1B4B"), c("#0F0D2E"), c("#E0E7FF"), c("#6366F1"), c("#4338CA"), listOf(c("#818CF8"), c("#C7D2FE"), c("#4F46E5"))),
        KeyboardTheme("Lime Spark", c("#1A2E05"), c("#365314"), c("#3F6212"), c("#1A2E05"), c("#0A1402"), c("#ECFCCB"), c("#84CC16"), c("#4D7C0F"), listOf(c("#A3E635"), c("#D9F99D"), c("#22C55E"))),
        KeyboardTheme("Coral Reef", c("#4C0519"), c("#9A3412"), c("#FFEDD5"), c("#FECDD3"), c("#9F1239"), c("#4C0519"), c("#FB7185"), c("#E11D48"), listOf(c("#FB7185"), c("#FB923C"), c("#38BDF8"))),
        KeyboardTheme("Silver Chrome", c("#334155"), c("#64748B"), c("#F1F5F9"), c("#CBD5E1"), c("#475569"), c("#0F172A"), c("#475569"), c("#1E293B"), listOf(c("#FFFFFF"), c("#CBD5E1"), c("#64748B"))),
        KeyboardTheme("Amber Retro", c("#271A00"), c("#78350F"), c("#451A03"), c("#271A00"), c("#000000"), c("#FDE68A"), c("#D97706"), c("#92400E"), listOf(c("#F59E0B"), c("#FBBF24"), c("#B45309"))),
        KeyboardTheme("Mint Fresh", c("#D1FAE5"), c("#A7F3D0"), c("#FFFFFF"), c("#ECFDF5"), c("#34D399"), c("#064E3B"), c("#10B981"), c("#047857"), listOf(c("#34D399"), c("#6EE7B7"), c("#2DD4BF"))),
        KeyboardTheme("Blue Velvet", c("#172554"), c("#1E3A8A"), c("#1E40AF"), c("#172554"), c("#0B1120"), c("#DBEAFE"), c("#2563EB"), c("#1D4ED8"), listOf(c("#60A5FA"), c("#93C5FD"), c("#3B82F6"))),
        KeyboardTheme("Dark Coffee", c("#291B12"), c("#452C1E"), c("#5C3D2E"), c("#3E2723"), c("#1A100B"), c("#EFEBE9"), c("#8D6E63"), c("#4E342E"), listOf(c("#D7CCC8"), c("#A1887F"), c("#6D4C41"))),
        KeyboardTheme("Army Camo", c("#1B2618"), c("#2D3A26"), c("#3B4A32"), c("#242E1F"), c("#0F140D"), c("#D9F99D"), c("#65A30D"), c("#3F6212"), listOf(c("#84CC16"), c("#4D7C0F"), c("#A3E635"))),
        KeyboardTheme("Sky Blue 3D", c("#BAE6FD"), c("#7DD3FC"), c("#FFFFFF"), c("#E0F2FE"), c("#0284C7"), c("#0C4A6E"), c("#0284C7"), c("#0369A1"), listOf(c("#38BDF8"), c("#0EA5E9"), c("#FFFFFF"))),
        KeyboardTheme("Ruby Glow 💎", c("#4C0519"), c("#9F1239"), c("#BE123C"), c("#881337"), c("#2B020E"), c("#FFE4E6"), c("#FB7185"), c("#E11D48"), listOf(c("#FF0040"), c("#FB7185"), c("#FFFFFF")), "💎"),
        KeyboardTheme("Sapphire Gem", c("#172554"), c("#1E40AF"), c("#1D4ED8"), c("#1E3A8A"), c("#0B1120"), c("#EFF6FF"), c("#38BDF8"), c("#0284C7"), listOf(c("#60A5FA"), c("#00F0FF"), c("#2563EB"))),
        KeyboardTheme("Violet Pulse", c("#2E1065"), c("#5B21B6"), c("#4C1D95"), c("#2E1065"), c("#14042E"), c("#EDE9FE"), c("#A855F7"), c("#7E22CE"), listOf(c("#C084FC"), c("#A855F7"), c("#F472B6"))),
        KeyboardTheme("Peach Soft", c("#FFEDD5"), c("#FED7AA"), c("#FFFFFF"), c("#FFF7ED"), c("#FDBA74"), c("#7C2D12"), c("#F97316"), c("#C2410C"), listOf(c("#FB923C"), c("#FDBA74"), c("#FB7185"))),
        KeyboardTheme("Night Owl", c("#0F172A"), c("#1E293B"), c("#334155"), c("#1E293B"), c("#020617"), c("#E2E8F0"), c("#0EA5E9"), c("#0369A1"), listOf(c("#38BDF8"), c("#818CF8"), c("#34D399"))),
        KeyboardTheme("Neon Lime", c("#09090B"), c("#1A2E05"), c("#18181B"), c("#09090B"), c("#000000"), c("#A3E635"), c("#84CC16"), c("#4D7C0F"), listOf(c("#A3E635"), c("#00FF41"), c("#FACC15"))),
        KeyboardTheme("Blood Moon 🌑", c("#1A0000"), c("#450A0A"), c("#2A0505"), c("#140202"), c("#000000"), c("#FCA5A5"), c("#B91C1C"), c("#7F1D1D"), listOf(c("#FF0000"), c("#DC2626"), c("#F97316")), "🌑"),
        KeyboardTheme("Ghost White", c("#F8FAFC"), c("#E2E8F0"), c("#FFFFFF"), c("#F1F5F9"), c("#CBD5E1"), c("#0F172A"), c("#64748B"), c("#334155"), listOf(c("#94A3B8"), c("#38BDF8"), c("#CBD5E1"))),
        KeyboardTheme("Ashu VIP Special", c("#0B001A"), c("#3B0764"), c("#1E1B4B"), c("#0F172A"), c("#000000"), c("#FFFFFF"), c("#FF007F"), c("#00DFD8"), listOf(c("#FF007F"), c("#00DFD8"), c("#FACC15"), c("#10B981"), c("#A855F7")), "👑")
    )

    // Full-Keyboard 3D Ripple Wave
    private val rippleRunnable = object : Runnable {
        override fun run() {
            val origin = rippleOrigin ?: return
            val theme = currentTheme()
            val alpha = prefs.getInt("key_bg_alpha", 230).coerceIn(0, 255)
            var activeCount = 0

            for (btn in orderedKeys) {
                val rc = keyCoords[btn] ?: continue
                val dist = abs(rc.first - origin.first) + abs(rc.second - origin.second)
                val isEnter = btn == keyButtons["enter"]

                if (dist == rippleRadius || dist == rippleRadius - 1) {
                    val color = theme.waveColors[(rippleRadius + waveTick + dist) % theme.waveColors.size]
                    btn.background = make3dWaveKeyDrawable(color, theme.keyShadow)
                    btn.setTextColor(Color.WHITE)
                    activeCount++
                } else {
                    btn.background = if (isEnter) {
                        make3dAccentKeyDrawable(theme.accentTop, theme.accentBottom)
                    } else {
                        make3dKeyDrawable(theme, alpha)
                    }
                    btn.setTextColor(if (isEnter) Color.WHITE else theme.keyText)
                }
            }

            if (activeCount > 0 || rippleRadius < 14) {
                rippleRadius++
                handler.postDelayed(this, 48L)
            } else {
                isRippleRunning = false
                rippleOrigin = null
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
            // Battle mode me bhi hamesha ONLY CAPITAL
            val plainText = (if (hater.isNotEmpty()) "$hater $rawLine" else rawLine).uppercase()
            val line = applyFancyFont(plainText)
            val speed = prefs.getInt("typing_speed", 80).toLong()
            val autoSend = prefs.getBoolean("fb_auto_send", true)

            if (speed == 0L) {
                ic.commitText(line, 1)
                triggerKeyWave(keyButtons["enter"])
                if (autoSend) triggerAutoSend(ic)
                currentLineIndex++
                currentCharIndex = 0
                handler.postDelayed(this, 180L)
            } else {
                if (currentCharIndex < line.length) {
                    val ch = line[currentCharIndex]
                    ic.commitText(ch.toString(), 1)
                    triggerKeyWave(keyButtons[if (ch == ' ') "space" else ch.lowercaseChar().toString()])
                    currentCharIndex++
                    handler.postDelayed(this, speed)
                } else {
                    triggerKeyWave(keyButtons["enter"])
                    if (autoSend) triggerAutoSend(ic)
                    currentCharIndex = 0
                    currentLineIndex++
                    handler.postDelayed(this, speed + 220L)
                }
            }
        }
    }

    private fun updateKeepScreenOn(enable: Boolean) {
        try {
            val win = window?.window ?: return
            if (enable) {
                win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                win.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        } catch (_: Exception) {
        }
    }

    private fun is3dKeyMode(): Boolean = prefs.getBoolean("key_3d_mode", true)
    private fun currentThemeIndex(): Int = prefs.getInt("theme_50_idx", 0).coerceIn(0, themes50.lastIndex)
    private fun currentTheme(): KeyboardTheme = themes50[currentThemeIndex()]

    private fun triggerKeyWave(btn: Button?) {
        val origin = if (btn != null) keyCoords[btn] else Pair(2, 4)
        rippleOrigin = origin ?: Pair(2, 4)
        rippleRadius = 0
        waveTick++
        if (!isRippleRunning) {
            isRippleRunning = true
            handler.post(rippleRunnable)
        } else {
            handler.removeCallbacks(rippleRunnable)
            handler.post(rippleRunnable)
        }
    }

    private fun applyBgDim(drawable: BitmapDrawable, dimAlpha: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            drawable.colorFilter = BlendModeColorFilter(Color.argb(dimAlpha, 0, 0, 0), BlendMode.SRC_ATOP)
        } else {
            @Suppress("DEPRECATION")
            drawable.setColorFilter(Color.argb(dimAlpha, 0, 0, 0), PorterDuff.Mode.SRC_ATOP)
        }
    }

    override fun onCreateInputView(): View = buildKeyboardView()

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (isBattleRunning) {
            updateKeepScreenOn(true)
        }
        setInputView(buildKeyboardView())
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        handler.removeCallbacks(rippleRunnable)
        isRippleRunning = false
        super.onFinishInputView(finishingInput)
    }

    private fun buildKeyboardView(): View {
        handler.removeCallbacks(rippleRunnable)
        isRippleRunning = false
        keyButtons.clear()
        orderedKeys.clear()
        keyCoords.clear()

        val theme = currentTheme()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(6, 8, 6, 16)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(theme.bgTop, theme.bgBottom)
            )
        }

        // User Wallpaper Background
        val wallUriStr = prefs.getString("wallpaper_uri", null)
        val useWall = prefs.getBoolean("use_wallpaper", true)
        val bgDim = prefs.getInt("bg_dim", 20).coerceIn(0, 180)
        if (useWall && !wallUriStr.isNullOrEmpty()) {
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

        // Top Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.argb(140, 0, 0, 0))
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
                setTextColor(Color.WHITE)
                val size = (32 * resources.displayMetrics.density).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply { rightMargin = 8 }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (fontStyle == idx) theme.accentTop else Color.parseColor("#991E293B"))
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
            setTextColor(Color.WHITE)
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
                setColor(if (showBgAdjustPanel) theme.accentTop else Color.TRANSPARENT)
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
            root.addView(buildThemeAndBgPanel(root))
        }

        val keyGap = prefs.getInt("key_gap", 5).coerceAtLeast(4)
        val kbHeight = prefs.getInt("kb_height", 52)
        val rowHeight = ((kbHeight * 0.92f) * resources.displayMetrics.density).toInt().coerceAtLeast(98)
        val showNumbers = prefs.getBoolean("number_row", true)

        var r = 0
        if (showNumbers) {
            addKeyRow(root, listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), r++, rowHeight - 8, keyGap, theme)
        }
        if (!isSymbols) {
            addKeyRow(root, listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"), r++, rowHeight, keyGap, theme)
            addKeyRow(root, listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"), r++, rowHeight, keyGap, theme)
            addBottomAlphaRow(root, listOf("z", "x", "c", "v", "b", "n", "m"), r++, rowHeight, keyGap, theme)
        } else {
            addKeyRow(root, listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"), r++, rowHeight, keyGap, theme)
            addKeyRow(root, listOf("*", "\"", "'", ":", ";", "!", "?", "~", "`", "|"), r++, rowHeight, keyGap, theme)
            addBottomAlphaRow(root, listOf("%", "^", "=", "{", "}", "[", "]"), r++, rowHeight, keyGap, theme)
        }
        addSpaceRow(root, r, rowHeight, keyGap, theme)
        return root
    }

    private fun buildThemeAndBgPanel(rootView: View): LinearLayout {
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
            max = 255
            progress = prefs.getInt("key_bg_alpha", 230).coerceIn(0, 255)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) {
                        prefs.edit().putInt("key_bg_alpha", p).apply()
                        val theme = currentTheme()
                        orderedKeys.forEach { btn ->
                            if (btn != keyButtons["enter"]) {
                                btn.background = make3dKeyDrawable(theme, p)
                            }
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
                        if (bg is BitmapDrawable) applyBgDim(bg, p)
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        dimRow.addView(dimLabel)
        dimRow.addView(dimSeek)
        panel.addView(dimRow)

        // 3D Toggle + Wallpaper Toggle + Prev/Next + Done
        val navRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 8, 0, 6)
        }
        val mode3dBtn = Button(this).apply {
            text = if (is3dKeyMode()) "3D:ON" else "3D:OFF"
            textSize = 10f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(if (is3dKeyMode()) c("#F97316") else c("#475569"))
                cornerRadius = 14f
            }
            layoutParams = LinearLayout.LayoutParams(110, 66).apply { rightMargin = 5 }
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                playFeedback()
                prefs.edit().putBoolean("key_3d_mode", !is3dKeyMode()).apply()
                setInputView(buildKeyboardView())
            }
        }
        val useWall = prefs.getBoolean("use_wallpaper", true)
        val wallBtn = Button(this).apply {
            text = if (useWall) "Pic:ON" else "Pic:OFF"
            textSize = 10f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(if (useWall) c("#2563EB") else c("#475569"))
                cornerRadius = 14f
            }
            layoutParams = LinearLayout.LayoutParams(110, 66).apply { rightMargin = 5 }
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                playFeedback()
                prefs.edit().putBoolean("use_wallpaper", !useWall).apply()
                setInputView(buildKeyboardView())
            }
        }

        val idx = currentThemeIndex()
        val prevBtn = Button(this).apply {
            text = "◀"
            textSize = 11f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { setColor(c("#334155")); cornerRadius = 14f }
            layoutParams = LinearLayout.LayoutParams(68, 66)
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                playFeedback()
                val next = if (idx - 1 < 0) themes50.lastIndex else idx - 1
                prefs.edit().putInt("theme_50_idx", next).apply()
                setInputView(buildKeyboardView())
            }
        }
        val nameText = TextView(this).apply {
            text = "${idx + 1}/50 ${themes50[idx].name}"
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val nextBtn = Button(this).apply {
            text = "▶"
            textSize = 11f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { setColor(c("#334155")); cornerRadius = 14f }
            layoutParams = LinearLayout.LayoutParams(68, 66).apply { rightMargin = 5 }
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                playFeedback()
                val next = (idx + 1) % themes50.size
                prefs.edit().putInt("theme_50_idx", next).apply()
                setInputView(buildKeyboardView())
            }
        }
        val doneBtn = Button(this).apply {
            text = "Done"
            textSize = 10f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { setColor(c("#10B981")); cornerRadius = 14f }
            layoutParams = LinearLayout.LayoutParams(95, 66)
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                playFeedback()
                showBgAdjustPanel = false
                setInputView(buildKeyboardView())
            }
        }

        navRow.addView(mode3dBtn)
        navRow.addView(wallBtn)
        navRow.addView(prevBtn)
        navRow.addView(nameText)
        navRow.addView(nextBtn)
        navRow.addView(doneBtn)
        panel.addView(navRow)

        // Scrollable 50 Theme Chips
        val chipScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        themes50.forEachIndexed { tIdx, t ->
            val chip = TextView(this).apply {
                text = t.name
                textSize = 10f
                setTextColor(Color.WHITE)
                setPadding(18, 10, 18, 10)
                background = GradientDrawable().apply {
                    setColor(if (tIdx == idx) t.accentTop else c("#1E293B"))
                    cornerRadius = 24f
                    setStroke(2, t.waveColors.firstOrNull() ?: Color.GRAY)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = 8 }
                setOnClickListener {
                    playFeedback()
                    prefs.edit().putInt("theme_50_idx", tIdx).apply()
                    setInputView(buildKeyboardView())
                }
            }
            chipRow.addView(chip)
        }
        chipScroll.addView(chipRow)
        panel.addView(chipScroll)
        return panel
    }

    private fun registerKey(btn: Button, rowIdx: Int, colIdx: Int, id: String? = null) {
        orderedKeys.add(btn)
        keyCoords[btn] = Pair(rowIdx, colIdx)
        val alpha = prefs.getInt("key_bg_alpha", 230).coerceIn(0, 255)
        btn.background = make3dKeyDrawable(currentTheme(), alpha)
        if (id != null) keyButtons[id] = btn
    }

    private fun addKeyRow(parent: LinearLayout, keys: List<String>, rowIdx: Int, heightPx: Int, gap: Int, theme: KeyboardTheme) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, heightPx)
        }
        keys.forEachIndexed { colIdx, k ->
            // Hamesha ONLY CAPITAL type karne ke liye
            val outText = if (!isSymbols) k.uppercase() else k
            val btn = Button(this).apply {
                text = k.uppercase()
                isAllCaps = false
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(theme.keyText)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(gap, gap, gap, gap)
                }
                setPadding(0, 0, 0, 8)
                setOnClickListener { v ->
                    playFeedback()
                    triggerKeyWave(v as Button)
                    currentInputConnection?.commitText(applyFancyFont(outText), 1)
                }
            }
            registerKey(btn, rowIdx, colIdx, k.lowercase())
            row.addView(btn)
        }
        parent.addView(row)
    }

    private fun addBottomAlphaRow(parent: LinearLayout, keys: List<String>, rowIdx: Int, heightPx: Int, gap: Int, theme: KeyboardTheme) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, heightPx)
        }

        val shiftBtn = Button(this).apply {
            text = if (theme.symbolBadge.isNotEmpty() && isShifted) theme.symbolBadge else "⬆"
            textSize = 17f
            setTextColor(Color.WHITE)
            background = make3dAccentKeyDrawable(theme.accentTop, theme.accentBottom)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.4f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setPadding(0, 0, 0, 8)
            setOnClickListener { v ->
                playFeedback()
                isShifted = true // Capital lock rahega
                triggerKeyWave(v as Button)
                setInputView(buildKeyboardView())
            }
        }
        keyCoords[shiftBtn] = Pair(rowIdx, 0)
        row.addView(shiftBtn)

        keys.forEachIndexed { idx, k ->
            // Hamesha ONLY CAPITAL type karne ke liye
            val outText = if (!isSymbols) k.uppercase() else k
            val btn = Button(this).apply {
                text = k.uppercase()
                isAllCaps = false
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(theme.keyText)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(gap, gap, gap, gap)
                }
                setPadding(0, 0, 0, 8)
                setOnClickListener { v ->
                    playFeedback()
                    triggerKeyWave(v as Button)
                    currentInputConnection?.commitText(applyFancyFont(outText), 1)
                }
            }
            registerKey(btn, rowIdx, idx + 1, k.lowercase())
            row.addView(btn)
        }

        val delBtn = Button(this).apply {
            text = "⌫"
            textSize = 16f
            setTextColor(theme.keyText)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.4f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setPadding(0, 0, 0, 8)
            setOnClickListener { v ->
                playFeedback()
                triggerKeyWave(v as Button)
                currentInputConnection?.deleteSurroundingText(1, 0)
            }
        }
        registerKey(delBtn, rowIdx, keys.size + 1)
        row.addView(delBtn)
        parent.addView(row)
    }

    private fun addSpaceRow(parent: LinearLayout, rowIdx: Int, heightPx: Int, gap: Int, theme: KeyboardTheme) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, heightPx)
        }

        val symBtn = Button(this).apply {
            text = if (isSymbols) "ABC" else "?123"
            textSize = 12f
            setTextColor(theme.keyText)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.3f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setPadding(0, 0, 0, 8)
            setOnClickListener {
                playFeedback()
                isSymbols = !isSymbols
                setInputView(buildKeyboardView())
            }
        }
        registerKey(symBtn, rowIdx, 0)

        val commaBtn = Button(this).apply {
            text = ","
            textSize = 18f
            setTextColor(theme.keyText)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.9f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setPadding(0, 0, 0, 8)
            setOnClickListener { v ->
                playFeedback()
                triggerKeyWave(v as Button)
                currentInputConnection?.commitText(",", 1)
            }
        }
        registerKey(commaBtn, rowIdx, 1, ",")

        val emojiBtn = Button(this).apply {
            text = if (theme.symbolBadge.isNotEmpty()) theme.symbolBadge else "😊"
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.0f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setPadding(0, 0, 0, 8)
            setOnClickListener { v ->
                playFeedback()
                triggerKeyWave(v as Button)
                currentInputConnection?.commitText(if (theme.symbolBadge.isNotEmpty()) theme.symbolBadge else "😊", 1)
            }
        }
        registerKey(emojiBtn, rowIdx, 2)

        val spaceBtn = Button(this).apply {
            text = "ASHUㅤ1M࿐"
            isAllCaps = false
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(theme.keyText)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 3.2f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setPadding(0, 0, 0, 8)
            setOnClickListener { v ->
                playFeedback()
                triggerKeyWave(v as Button)
                currentInputConnection?.commitText(" ", 1)
            }
        }
        registerKey(spaceBtn, rowIdx, 4, "space")

        val dotBtn = Button(this).apply {
            text = "."
            textSize = 18f
            setTextColor(theme.keyText)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.9f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setPadding(0, 0, 0, 8)
            setOnClickListener { v ->
                playFeedback()
                triggerKeyWave(v as Button)
                currentInputConnection?.commitText(".", 1)
            }
        }
        registerKey(dotBtn, rowIdx, 6, ".")

        val enterBtn = Button(this).apply {
            text = "➤"
            textSize = 17f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.4f).apply {
                setMargins(gap, gap, gap, gap)
            }
            setPadding(0, 0, 0, 8)
            setOnClickListener { v ->
                playFeedback()
                triggerKeyWave(v as Button)
                currentInputConnection?.let { ic -> triggerAutoSend(ic) }
            }
        }
        registerKey(enterBtn, rowIdx, 8, "enter")
        enterBtn.background = make3dAccentKeyDrawable(theme.accentTop, theme.accentBottom)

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

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun make3dKeyDrawable(theme: KeyboardTheme, alpha: Int): Drawable {
        if (!is3dKeyMode()) {
            return GradientDrawable().apply {
                setColor(withAlpha(theme.keyTop, alpha))
                cornerRadius = 18f
            }
        }
        val baseShadow = GradientDrawable().apply {
            setColor(withAlpha(theme.keyShadow, (alpha * 0.92f).toInt().coerceIn(50, 255)))
            cornerRadius = 22f
        }
        val topCap = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(withAlpha(theme.keyTop, alpha), withAlpha(theme.keyBottom, alpha))
        ).apply {
            cornerRadius = 18f
            setStroke(2, withAlpha(Color.WHITE, (alpha * 0.55f).toInt().coerceIn(20, 180)))
        }
        return LayerDrawable(arrayOf(baseShadow, topCap)).apply {
            setLayerInset(1, 2, 0, 2, 10)
        }
    }

    private fun make3dWaveKeyDrawable(waveColor: Int, shadowColor: Int): Drawable {
        val baseShadow = GradientDrawable().apply {
            setColor(shadowColor)
            cornerRadius = 22f
        }
        val topCap = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(waveColor, withAlpha(waveColor, 200))
        ).apply {
            cornerRadius = 18f
            setStroke(3, Color.WHITE)
        }
        return LayerDrawable(arrayOf(baseShadow, topCap)).apply {
            setLayerInset(1, 2, 0, 2, 10)
        }
    }

    private fun make3dAccentKeyDrawable(topColor: Int, bottomDepthColor: Int): Drawable {
        val baseShadow = GradientDrawable().apply {
            setColor(bottomDepthColor)
            cornerRadius = 22f
        }
        val topCap = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(topColor, bottomDepthColor)
        ).apply {
            cornerRadius = 18f
            setStroke(2, withAlpha(Color.WHITE, 140))
        }
        return LayerDrawable(arrayOf(baseShadow, topCap)).apply {
            setLayerInset(1, 2, 0, 2, 10)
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
                updateKeepScreenOn(true)
                handler.post(battleRunnable)
            }
        } catch (_: Exception) {
            isBattleRunning = false
            updateKeepScreenOn(false)
        }
    }

    private fun stopBattle() {
        isBattleRunning = false
        updateKeepScreenOn(false)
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

    override fun onDestroy() {
        handler.removeCallbacks(rippleRunnable)
        stopBattle()
        super.onDestroy()
    }
}
