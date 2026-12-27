package com.ashusingh.keyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val PICK_TXT = 101
    private val PICK_WALLPAPER = 102
    private val PICK_PROFILE = 103
    private val prefs by lazy { getSharedPreferences("ashu_kb_prefs", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0B0F19"))
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 96)
        }
        root.addView(layout)

        // Profile Photo (Tap to Change)
        val profileFrame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 16)
        }
        val profileImg = ImageView(this).apply {
            val size = (100 * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1E293B"))
                setStroke(4, Color.parseColor("#00E5FF"))
            }
            clipToOutline = true
            val savedProfile = prefs.getString("profile_uri", null)
            if (savedProfile != null) {
                try {
                    setImageURI(Uri.parse(savedProfile))
                } catch (_: Exception) {
                    setImageResource(android.R.drawable.ic_menu_camera)
                }
            } else {
                setImageResource(android.R.drawable.ic_menu_camera)
                setPadding(48, 48, 48, 48)
            }
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }
                startActivityForResult(intent, PICK_PROFILE)
            }
        }
        profileFrame.addView(profileImg)
        profileFrame.addView(TextView(this).apply {
            text = "Tap karke Profile Photo lagayein"
            textSize = 11f
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, 12, 0, 0)
        })
        layout.addView(profileFrame)

        // Header
        layout.addView(TextView(this).apply {
            text = "ASHU SINGH"
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
            gravity = Gravity.CENTER
        })
        layout.addView(TextView(this).apply {
            text = "v1.0 • Type Different"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 48)
        })

        // Enable / Select Keyboard Buttons
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, 48)
        }
        val enableBtn = Button(this).apply {
            text = "1. Enable Keyboard"
            setBackgroundColor(Color.parseColor("#0284C7"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 12 }
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        }
        val selectBtn = Button(this).apply {
            text = "2. Select Keyboard"
            setBackgroundColor(Color.parseColor("#0EA5E9"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = 12 }
            setOnClickListener {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        }
        btnRow.addView(enableBtn)
        btnRow.addView(selectBtn)
        layout.addView(btnRow)

        // Battle Mode Section
        addSectionTitle(layout, "⚔️ Battle Mode (Auto Typer)")

        addSlider(layout, "Typing Speed (ms)", "Ek character ke baad ka delay (Default: 100)", "typing_speed", 0, 300, 100)

        val txtStatus = TextView(this).apply {
            text = prefs.getString("battle_file_name", "Tap karke .txt file select karein")
            textSize = 13f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, 8, 0, 32)
        }
        addClickableRow(layout, "Choose Battle File (.txt)", txtStatus) {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "text/plain"
            }
            startActivityForResult(intent, PICK_TXT)
        }

        addSwitch(layout, "Auto-Restart Loop", "Text khatam hone par wapas shuru se karein", "auto_loop", false)

        val haterView = TextView(this).apply {
            text = "Hater: ${prefs.getString("hater_name", "Set nahi kiya")}"
            textSize = 13f
            setTextColor(Color.parseColor("#FACC15"))
            setPadding(0, 8, 0, 32)
        }
        addClickableRow(layout, "Hater Ka Naam", haterView) {
            val input = EditText(this).apply {
                setText(prefs.getString("hater_name", ""))
                setTextColor(Color.BLACK)
            }
            AlertDialog.Builder(this)
                .setTitle("Hater Ka Naam")
                .setView(input)
                .setPositiveButton("Save") { _, _ ->
                    val name = input.text.toString().trim()
                    prefs.edit().putString("hater_name", name).apply()
                    haterView.text = "Hater: $name"
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        addSwitch(layout, "Facebook Lite Auto Send", "Auto Send ON — Facebook Lite mein kaam karega", "fb_auto_send", false)

        // Theme Store Section
        addSectionTitle(layout, "🎨 Theme Store")

        val themes = arrayOf(
            "Gboard White", "AMOLED Black", "Neon Cyan", "Cyber Purple",
            "Fire Red", "Emerald Green", "Ocean Blue", "Gold Dark",
            "Pink Glow", "Sunset Orange", "Midnight Slate", "Matrix Green"
        )
        val themeStatus = TextView(this).apply {
            text = "Current: ${prefs.getString("theme_name", "AMOLED Black")}"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 8, 0, 32)
        }
        addClickableRow(layout, "Theme Store — ${themes.size} Themes", themeStatus) {
            AlertDialog.Builder(this)
                .setTitle("Choose Theme")
                .setItems(themes) { _, which ->
                    prefs.edit().putString("theme_name", themes[which]).apply()
                    themeStatus.text = "Current: ${themes[which]}"
                    Toast.makeText(this, "Theme applied: ${themes[which]}", Toast.LENGTH_SHORT).show()
                }
                .show()
        }

        val wallStatus = TextView(this).apply {
            text = if (prefs.getString("wallpaper_uri", null) != null)
                "✅ Wallpaper laga hua hai — tap karo change/hatane ke liye"
            else "Gallery se keyboard background picture lagayein"
            textSize = 13f
            setTextColor(Color.parseColor("#34D399"))
            setPadding(0, 8, 0, 32)
        }
        addClickableRow(layout, "Keyboard Background Picture", wallStatus) {
            AlertDialog.Builder(this)
                .setTitle("Wallpaper")
                .setItems(arrayOf("Choose from Gallery", "Remove Wallpaper")) { _, i ->
                    if (i == 0) {
                        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "image/*"
                        }
                        startActivityForResult(intent, PICK_WALLPAPER)
                    } else {
                        prefs.edit().remove("wallpaper_uri").apply()
                        wallStatus.text = "Gallery se keyboard background picture lagayein"
                    }
                }
                .show()
        }

        // Keyboard Settings Section
        addSectionTitle(layout, "⚙️ Keyboard Settings")

        addSwitch(layout, "Number Row (1–0)", "Upar ki number line on/off karo", "number_row", true)
        addSlider(layout, "Keyboard Height", "Keyboard ki height adjust karo (Default: 50)", "kb_height", 30, 80, 50)
        addSlider(layout, "Key Box Spacing (Gap)", "0 = bilkul paas, 8 = zyada gap (Default: 3)", "key_gap", 0, 8, 3)
        addSwitch(layout, "Vibration ON/OFF", "Key press par vibrate karo", "vibrate_on", false)
        addSlider(layout, "Vibration Strength", "0 = band, 255 = max (Default: 40)", "vibrate_strength", 0, 255, 40)
        addSwitch(layout, "Key Sound ON/OFF", "Key press par click sound karo", "sound_on", true)

        // About Section
        addSectionTitle(layout, "ℹ️ About")
        layout.addView(TextView(this).apply {
            text = "Privacy Policy\nASHU SINGH Keyboard koi data collect nahi karta.\n\nAbout ASHU SINGH Keyboard\nv1.0 • Type Different"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 12, 0, 32)
        })

        setContentView(root)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK || data?.data == null) return
        val uri: Uri = data.data!!
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {}

        when (requestCode) {
            PICK_TXT -> {
                prefs.edit()
                    .putString("battle_file_uri", uri.toString())
                    .putString("battle_file_name", uri.lastPathSegment ?: "file.txt")
                    .apply()
                Toast.makeText(this, "Battle file saved!", Toast.LENGTH_SHORT).show()
                recreate()
            }
            PICK_WALLPAPER -> {
                prefs.edit().putString("wallpaper_uri", uri.toString()).apply()
                Toast.makeText(this, "Wallpaper saved!", Toast.LENGTH_SHORT).show()
                recreate()
            }
            PICK_PROFILE -> {
                prefs.edit().putString("profile_uri", uri.toString()).apply()
                Toast.makeText(this, "Profile photo saved!", Toast.LENGTH_SHORT).show()
                recreate()
            }
        }
    }

    private fun addSectionTitle(parent: LinearLayout, title: String) {
        parent.addView(TextView(this).apply {
            text = title
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, 48, 0, 20)
        })
    }

    private fun addSwitch(parent: LinearLayout, title: String, sub: String, key: String, def: Boolean) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 20, 0, 20)
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(TextView(this).apply {
            text = title; textSize = 15f; setTextColor(Color.WHITE)
        })
        texts.addView(TextView(this).apply {
            text = sub; textSize = 12f; setTextColor(Color.parseColor("#94A3B8"))
        })
        val sw = Switch(this).apply {
            isChecked = prefs.getBoolean(key, def)
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean(key, isChecked).apply()
            }
        }
        row.addView(texts)
        row.addView(sw)
        parent.addView(row)
    }

    private fun addSlider(parent: LinearLayout, title: String, sub: String, key: String, min: Int, max: Int, def: Int) {
        val valView = TextView(this).apply {
            text = prefs.getInt(key, def).toString()
            textSize = 15f
            setTextColor(Color.parseColor("#00E5FF"))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 20, 0, 4)
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(TextView(this).apply {
            text = title; textSize = 15f; setTextColor(Color.WHITE)
        })
        texts.addView(TextView(this).apply {
            text = sub; textSize = 12f; setTextColor(Color.parseColor("#94A3B8"))
        })
        top.addView(texts)
        top.addView(valView)
        parent.addView(top)

        val seek = SeekBar(this).apply {
            this.max = max - min
            progress = (prefs.getInt(key, def) - min).coerceIn(0, this.max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = p + min
                    valView.text = v.toString()
                    prefs.edit().putInt(key, v).apply()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        parent.addView(seek)
    }

    private fun addClickableRow(parent: LinearLayout, title: String, subView: TextView, onClick: () -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 20, 0, 12)
            setOnClickListener { onClick() }
        }
        box.addView(TextView(this).apply {
            text = title; textSize = 15f; setTextColor(Color.WHITE)
        })
        box.addView(subView)
        parent.addView(box)
    }
}
