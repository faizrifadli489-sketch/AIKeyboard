package com.fallz.aikeyboard

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.fallz.aikeyboard.ai.AiClient
import com.fallz.aikeyboard.ai.AiResult
import com.fallz.aikeyboard.core.ChatMessage
import com.fallz.aikeyboard.data.ClipStore
import com.fallz.aikeyboard.data.LearnedWordsStore
import com.fallz.aikeyboard.data.Prefs
import com.fallz.aikeyboard.ui.Themes
import kotlin.concurrent.thread

/** Halaman pembuka aplikasi: panduan mengaktifkan keyboard + semua pengaturan. */
class SettingsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var content: LinearLayout
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(40))
        }
        setContentView(ScrollView(this).apply { addView(content) })
        build()
        if (savedInstanceState == null) handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    // Dialog pemilih keyboard tidak memicu onResume.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refreshStatus()
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_ASK_MICROPHONE, false) == true) askMicrophone()
    }

    private fun build() {
        section("Mulai di sini")
        statusText = note("")
        button("1. Aktifkan AI Keyboard") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        button("2. Pilih sebagai keyboard") { inputMethodManager().showInputMethodPicker() }
        add(EditText(this).apply {
            hint = "3. Coba ketik di sini"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE
        })

        section("AI")
        val key = field("API key", prefs.apiKey, "kios_live_…", PASSWORD_INPUT) { prefs.apiKey = it }
        add(CheckBox(this).apply {
            text = "Tampilkan API key"
            setOnCheckedChangeListener { _, checked ->
                key.inputType = if (checked) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                else PASSWORD_INPUT
            }
        })
        field("Base URL", prefs.baseUrl, Prefs.DEFAULT_BASE_URL, URL_INPUT) { prefs.baseUrl = it }
        field("Model", prefs.model, Prefs.DEFAULT_MODEL, PLAIN_INPUT) { prefs.model = it }
        button("Tes koneksi AI") { testConnection(it) }
        field(
            "Perintah buatanmu (tombol ⚡)", prefs.customInstruction,
            "Contoh: ubah jadi bahasa Jawa halus", MULTILINE_INPUT
        ) { prefs.customInstruction = it }
        note(
            "Teks hanya dikirim ke server AI saat kamu menekan tombol AI. " +
                "Di kolom password tombol AI dimatikan."
        )

        section("Tampilan")
        choice("Tema", Themes.choices, prefs.theme) { prefs.theme = it }
        slider("Tinggi tombol", Prefs.MIN_KEY_HEIGHT, Prefs.MAX_KEY_HEIGHT, prefs.keyHeight) { prefs.keyHeight = it }
        toggle("Baris angka", prefs.numberRow) { prefs.numberRow = it }
        toggle("Pratinjau huruf saat ditekan", prefs.keyPreview) { prefs.keyPreview = it }

        section("Mengetik")
        toggle("Getar saat ditekan", prefs.haptic) { prefs.haptic = it }
        toggle("Suara saat ditekan", prefs.sound) { prefs.sound = it }
        toggle("Huruf besar otomatis", prefs.autoCap) { prefs.autoCap = it }
        toggle("Dua kali spasi jadi titik", prefs.doubleSpacePeriod) { prefs.doubleSpacePeriod = it }
        toggle("Saran kata", prefs.suggestions) { prefs.suggestions = it }
        toggle("Belajar dari ketikanku (disimpan di HP saja)", prefs.learnWords) { prefs.learnWords = it }
        field(
            "Singkatan (satu per baris)", prefs.shortcuts,
            "almt=Jalan Merdeka No. 1\nrek=BCA 123456 a.n. Saya", MULTILINE_INPUT
        ) { prefs.shortcuts = it }
        choice("Bahasa suara", listOf("id-ID" to "Indonesia", "en-US" to "English (US)"), prefs.voiceLanguage) {
            prefs.voiceLanguage = it
        }
        button("Izinkan mikrofon (untuk ketik suara)") { askMicrophone() }

        section("Privasi")
        toggle("Simpan riwayat klip", prefs.clipboardHistory) { prefs.clipboardHistory = it }
        button("Hapus semua riwayat klip") {
            confirm("Hapus semua riwayat klip, termasuk yang dipin?") { ClipStore(prefs).save(emptyList()) }
        }
        button("Hapus kata yang dipelajari") {
            confirm("Hapus semua kata yang sudah dipelajari keyboard?") {
                prefs.learnedClearedAt = System.currentTimeMillis()
                LearnedWordsStore(this).clear()
            }
        }
    }

    private fun refreshStatus() {
        val enabled = inputMethodManager().enabledInputMethodList.any { it.packageName == packageName }
        val selected = try {
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                ?.startsWith("$packageName/") == true
        } catch (e: SecurityException) {
            false
        }
        statusText.text = when {
            selected -> "✅ AI Keyboard sudah aktif dan terpilih."
            enabled -> "Sudah aktif. Tinggal pilih sebagai keyboard (langkah 2)."
            else -> "Belum aktif. Mulai dari langkah 1."
        }
    }

    private fun askMicrophone() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            toast("Mikrofon sudah diizinkan")
        } else {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MICROPHONE)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode != REQUEST_MICROPHONE) return
        val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        toast(if (granted) "Mikrofon diizinkan. Tekan 🎙 lagi di keyboard." else "Tanpa izin mikrofon, ketik suara tidak bisa dipakai")
    }

    private fun testConnection(button: Button) {
        button.isEnabled = false
        button.text = "Mengetes…"
        val client = AiClient(prefs.baseUrl, prefs.apiKey, prefs.model)
        thread {
            val result = client.chat(listOf(ChatMessage("user", "Balas dengan satu kata: OK")))
            runOnUiThread {
                button.isEnabled = true
                button.text = "Tes koneksi AI"
                toast(
                    when (result) {
                        is AiResult.Ok -> "✅ Tersambung: ${result.text.take(60)}"
                        is AiResult.Error -> "⚠️ ${result.message}"
                    }
                )
            }
        }
    }

    // ---------- Pembuat komponen ----------

    private fun <T : View> add(view: T): T {
        content.addView(view, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        return view
    }

    private fun section(title: String) {
        add(TextView(this).apply {
            text = title
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#2F55E8"))
            setPadding(0, dp(24), 0, dp(8))
        })
    }

    private fun note(message: String): TextView = add(TextView(this).apply {
        text = message
        textSize = 13f
        setPadding(0, dp(4), 0, dp(4))
    })

    private fun button(label: String, onClick: (Button) -> Unit): Button = add(Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick(this) }
    })

    private fun toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
        add(Switch(this).apply {
            text = label
            textSize = 15f
            isChecked = value
            setPadding(0, dp(10), 0, dp(10))
            setOnCheckedChangeListener { _, checked -> onChange(checked) }
        })
    }

    private fun field(
        label: String,
        value: String,
        placeholder: String,
        type: Int,
        onChange: (String) -> Unit
    ): EditText {
        note(label).setPadding(0, dp(12), 0, 0)
        return add(EditText(this).apply {
            inputType = type
            hint = placeholder
            setText(value)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) = onChange(s?.toString().orEmpty())
            })
        })
    }

    private fun choice(label: String, options: List<Pair<String, String>>, current: String, onPick: (String) -> Unit) {
        note(label).setPadding(0, dp(12), 0, 0)
        add(Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SettingsActivity, android.R.layout.simple_spinner_dropdown_item, options.map { it.second }
            )
            setSelection(options.indexOfFirst { it.first == current }.coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) =
                    onPick(options[position].first)

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        })
    }

    private fun slider(label: String, min: Int, max: Int, value: Int, onChange: (Int) -> Unit) {
        val title = note("$label: $value")
        title.setPadding(0, dp(12), 0, 0)
        add(SeekBar(this).apply {
            this.max = max - min
            progress = value - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    title.text = "$label: ${min + progress}"
                    if (fromUser) onChange(min + progress)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        })
    }

    private fun confirm(message: String, action: () -> Unit) {
        AlertDialog.Builder(this)
            .setMessage(message)
            .setPositiveButton("Hapus") { _, _ -> action(); toast("Sudah dihapus") }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun inputMethodManager() = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_ASK_MICROPHONE = "ask_microphone"
        private const val REQUEST_MICROPHONE = 1
        private const val PASSWORD_INPUT = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        private const val URL_INPUT = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        private const val PLAIN_INPUT = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        private const val MULTILINE_INPUT = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
    }
}
