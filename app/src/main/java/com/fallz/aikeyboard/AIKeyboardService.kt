package com.fallz.aikeyboard

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.SpeechRecognizer
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import com.fallz.aikeyboard.ai.AiClient
import com.fallz.aikeyboard.ai.AiResult
import com.fallz.aikeyboard.core.AiAction
import com.fallz.aikeyboard.core.AiPrompts
import com.fallz.aikeyboard.core.ChatMessage
import com.fallz.aikeyboard.core.ClipHistory
import com.fallz.aikeyboard.core.EmojiCategory
import com.fallz.aikeyboard.core.EmojiData
import com.fallz.aikeyboard.core.FieldKind
import com.fallz.aikeyboard.core.KeyType
import com.fallz.aikeyboard.core.Layouts
import com.fallz.aikeyboard.core.Suggester
import com.fallz.aikeyboard.core.TextOps
import com.fallz.aikeyboard.data.ClipStore
import com.fallz.aikeyboard.data.LearnedWordsStore
import com.fallz.aikeyboard.data.Prefs
import com.fallz.aikeyboard.ui.KeyboardView
import com.fallz.aikeyboard.ui.Panels
import com.fallz.aikeyboard.ui.ShiftState
import com.fallz.aikeyboard.ui.Themes
import com.fallz.aikeyboard.ui.Ui
import com.fallz.aikeyboard.voice.VoiceInput
import java.util.concurrent.Executors

/**
 * AI Keyboard.
 *
 * Susunan (atas ke bawah): toolbar, strip saran/status, lalu isi (papan huruf atau salah satu
 * panel: alat AI, saran balasan, Tanya AI, riwayat klip, emoji).
 */
class AIKeyboardService : InputMethodService(), KeyboardView.Listener {

    private enum class Panel { KEYBOARD, AI_TOOLS, REPLIES, CHAT, CLIPBOARD, EMOJI }
    private enum class Mode { LETTERS, SYMBOLS, NUMERIC }

    /** Pesan di strip; menggantikan saran sampai dibereskan. */
    private class Status(
        val message: String,
        val button: String? = null,
        val busy: Boolean = false,
        val action: (() -> Unit)? = null
    )

    private class Undo(val original: String, val replacement: String, val field: String)

    private lateinit var prefs: Prefs
    private lateinit var clipStore: ClipStore
    private lateinit var learnedStore: LearnedWordsStore
    private lateinit var clipboard: ClipboardManager
    private lateinit var voice: VoiceInput
    private val suggester = Suggester()
    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newCachedThreadPool()

    // ----- View -----
    private var root: LinearLayout? = null
    private lateinit var ui: Ui
    private lateinit var panels: Panels
    private lateinit var toolbar: LinearLayout
    private lateinit var strip: LinearLayout
    private lateinit var body: LinearLayout
    private var keyboard: KeyboardView? = null
    private var chatViews: Panels.ChatViews? = null

    // ----- Keadaan keyboard -----
    private var panel = Panel.KEYBOARD
    private var mode = Mode.LETTERS
    private var numericField = false
    private var symbolPage = 0
    private var shift = ShiftState.OFF
    private var lastShiftTap = 0L
    private var lastSpaceAt = 0L
    private var autoSpaced = false
    private var emojiCategory = -1
    private var emojiReturnsToChat = false

    // ----- Info kolom yang sedang diisi -----
    private var fieldKey = ""
    private var fieldKind = FieldKind.TEXT
    private var isPassword = false
    private var isIncognito = false
    private var isPhone = false
    private var allowSuggestions = true
    private var allowLearning = true

    // ----- AI -----
    private var status: Status? = null
    private var requestId = 0
    private var onRequestAbort: (() -> Unit)? = null
    private var undo: Undo? = null
    private var replies: List<String> = emptyList()
    private var replySource = ""
    private val chatHistory = mutableListOf<ChatMessage>()
    private val chatQuery = StringBuilder()

    private var recentClip: String? = null
    private var recentClipAt = 0L
    private var learnedClearedSeen = 0L

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { onClipCopied() }

    // =====================================================================
    // Siklus hidup
    // =====================================================================

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        clipStore = ClipStore(prefs)
        learnedStore = LearnedWordsStore(this)
        voice = VoiceInput(this)
        suggester.load(learnedStore.read())
        learnedClearedSeen = prefs.learnedClearedAt
        clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.addPrimaryClipChangedListener(clipListener)
    }

    override fun onDestroy() {
        clipboard.removePrimaryClipChangedListener(clipListener)
        voice.cancel()
        saveLearned()
        main.removeCallbacksAndMessages(null)
        executor.shutdownNow()
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        root = view
        rebuild()
        return view
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        readField(attribute)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        readField(info)

        suggester.shortcuts = Suggester.parseShortcuts(prefs.shortcuts)
        if (prefs.learnedClearedAt != learnedClearedSeen) {
            learnedClearedSeen = prefs.learnedClearedAt
            suggester.load("")
        }

        numericField = when ((info?.inputType ?: 0) and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME -> true
            else -> false
        }
        if (!restarting) {
            panel = Panel.KEYBOARD
            mode = if (numericField) Mode.NUMERIC else Mode.LETTERS
            symbolPage = 0
            shift = ShiftState.OFF
            undo = null
            if (status?.busy != true) status = null
        } else if (numericField) {
            mode = Mode.NUMERIC
        } else if (mode == Mode.NUMERIC) {
            mode = Mode.LETTERS
        }
        autoSpaced = false
        lastSpaceAt = 0L
        rebuild()
        updateShiftFromEditor()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        keyboard?.cancelAll()
        if (voice.isListening) {
            voice.cancel()
            status = null
        }
        saveLearned()
        super.onFinishInputView(finishingInput)
    }

    override fun onWindowHidden() {
        keyboard?.cancelAll()
        super.onWindowHidden()
    }

    override fun onFinishInput() {
        super.onFinishInput()
        isPassword = false
        isIncognito = false
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (root == null || !isInputViewShown) return
        updateShiftFromEditor()
        refreshStrip()
    }

    private fun readField(info: EditorInfo?) {
        val type = info?.inputType ?: InputType.TYPE_NULL
        val cls = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION
        val isText = cls == InputType.TYPE_CLASS_TEXT

        isPassword = (isText && (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
            (cls == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        isIncognito = (info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
        isPhone = cls == InputType.TYPE_CLASS_PHONE
        fieldKind = when {
            isText && (variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS) -> FieldKind.EMAIL
            isText && variation == InputType.TYPE_TEXT_VARIATION_URI -> FieldKind.URL
            else -> FieldKind.TEXT
        }
        fieldKey = "${info?.packageName}/${info?.fieldId}/$type"

        val noSuggestions = type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0
        val plainText = isText && !isPassword && !noSuggestions && fieldKind == FieldKind.TEXT
        allowSuggestions = plainText && prefs.suggestions
        allowLearning = plainText && !isIncognito && prefs.learnWords
    }

    // =====================================================================
    // Membangun tampilan
    // =====================================================================

    private val isLandscape: Boolean
        get() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private val rowHeightDp: Int
        get() = if (isLandscape) minOf(prefs.keyHeight, 42) else prefs.keyHeight

    /** Tinggi area gulir panel, disamakan kira-kira dengan tinggi papan huruf. */
    private val panelHeight: Int
        get() = ui.dp(rowHeightDp * 4 - 40)

    private fun rebuild() {
        val view = root ?: return
        ui = Ui(this, Themes.resolve(prefs.theme, resources))
        panels = Panels(ui)
        keyboard?.cancelAll()
        view.removeAllViews()
        view.setBackgroundColor(ui.theme.background)
        view.setPadding(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(4))

        toolbar = ui.row()
        strip = ui.row().apply { setPadding(0, ui.dp(2), 0, ui.dp(2)) }
        body = ui.column().apply {
            clipChildren = false
            clipToPadding = false
        }
        view.addView(toolbar, ui.fullWidth(ui.dp(40)))
        view.addView(strip, ui.fullWidth(ui.dp(42)))
        view.addView(body, ui.fullWidth())
        renderBody()
    }

    private fun renderToolbar() {
        toolbar.removeAllViews()
        fun add(icon: String, description: String, active: Boolean = false, onClick: () -> Unit) {
            val button = ui.button(
                icon,
                if (active) ui.theme.accent else ui.theme.surface,
                if (active) ui.theme.onAccent else ui.theme.text,
                17, onClick
            )
            button.contentDescription = description
            button.ellipsize = null
            button.setPadding(0, 0, 0, 0)
            toolbar.addView(button, ui.weighted(36))
        }
        add("⚙", "Pengaturan") { openSettings() }
        add("📋", "Riwayat klip", panel == Panel.CLIPBOARD) { togglePanel(Panel.CLIPBOARD) }
        add("✨", "Alat AI", panel == Panel.AI_TOOLS || panel == Panel.REPLIES) { togglePanel(Panel.AI_TOOLS) }
        add("💬", "Tanya AI", panel == Panel.CHAT) { togglePanel(Panel.CHAT) }
        add("🎙", "Ketik pakai suara", voice.isListening) { toggleVoice() }
        add("⌨", "Ganti keyboard") { showKeyboardPicker() }
    }

    private fun togglePanel(target: Panel) = switchPanel(if (panel == target) Panel.KEYBOARD else target)

    private fun switchPanel(target: Panel) {
        panel = target
        if (target == Panel.CHAT) mode = Mode.LETTERS
        else if (target == Panel.KEYBOARD) mode = if (numericField) Mode.NUMERIC else Mode.LETTERS
        renderBody()
        updateShiftFromEditor()
    }

    private fun renderBody() {
        keyboard?.cancelAll()
        keyboard = null
        chatViews = null
        body.removeAllViews()
        renderToolbar()

        when (panel) {
            Panel.KEYBOARD -> attachKeyboard(body, rowHeightDp)
            Panel.AI_TOOLS -> body.addView(
                panels.aiTools(
                    height = panelHeight,
                    hasKey = prefs.apiKey.isNotBlank(),
                    hasCustom = prefs.customInstruction.isNotBlank(),
                    onAction = { runTransform(it.instruction, "${it.label}…") },
                    onReply = { runReplies() },
                    onCustom = { runTransform(prefs.customInstruction, "Menjalankan perintahmu…") },
                    onSettings = { openSettings() },
                    onClose = { switchPanel(Panel.KEYBOARD) }
                )
            )
            Panel.REPLIES -> body.addView(
                panels.replies(
                    height = panelHeight,
                    source = replySource,
                    replies = replies,
                    onPick = { reply ->
                        currentInputConnection?.commitText(reply, 1)
                        switchPanel(Panel.KEYBOARD)
                    },
                    onAgain = { runReplies() },
                    onClose = { switchPanel(Panel.KEYBOARD) }
                )
            )
            Panel.CHAT -> renderChat()
            Panel.CLIPBOARD -> body.addView(
                panels.clipboard(
                    height = panelHeight,
                    enabled = prefs.clipboardHistory,
                    clips = if (prefs.clipboardHistory) clipStore.load() else emptyList(),
                    onPaste = { currentInputConnection?.commitText(it, 1) },
                    onPin = { text -> clipStore.update { ClipHistory.togglePin(it, text) }; renderBody() },
                    onDelete = { text -> clipStore.update { ClipHistory.remove(it, text) }; renderBody() },
                    onClear = { clipStore.update { ClipHistory.clearUnpinned(it) }; renderBody() },
                    onClose = { switchPanel(Panel.KEYBOARD) }
                )
            )
            Panel.EMOJI -> renderEmoji()
        }
        refreshStrip()
    }

    private fun attachKeyboard(parent: LinearLayout, heightDp: Int) {
        val view = KeyboardView(
            ui,
            KeyboardView.Options(
                rowHeight = ui.dp(heightDp),
                // Pratinjau huruf dimatikan di kolom password supaya tidak mudah diintip.
                preview = prefs.keyPreview && !isPassword,
                haptic = prefs.haptic,
                enterLabel = enterLabel()
            ),
            this
        )
        keyboard = view
        parent.addView(view, ui.fullWidth())
        applyKeys()
    }

    private fun applyKeys() {
        val view = keyboard ?: return
        val field = if (panel == Panel.CHAT) FieldKind.TEXT else fieldKind
        view.setRows(
            when (mode) {
                // Di Tanya AI baris angka disembunyikan supaya keyboard tidak terlalu tinggi.
                Mode.LETTERS -> Layouts.letters(prefs.numberRow && panel != Panel.CHAT, field)
                Mode.SYMBOLS -> Layouts.symbols(symbolPage, field)
                Mode.NUMERIC -> Layouts.numeric(isPhone)
            }
        )
        view.setShift(shift)
    }

    private fun enterLabel(): String {
        if (panel == Panel.CHAT) return "➤"
        val options = currentInputEditorInfo?.imeOptions ?: 0
        if (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return "↵"
        return when (options and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEARCH -> "🔍"
            EditorInfo.IME_ACTION_SEND -> "➤"
            EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_NEXT -> "→"
            EditorInfo.IME_ACTION_DONE -> "✓"
            else -> "↵"
        }
    }

    // =====================================================================
    // Strip saran / status
    // =====================================================================

    private fun refreshStrip() {
        if (root == null) return
        strip.removeAllViews()
        val current = status
        if (current != null) {
            showStatus(current)
            return
        }
        if (panel != Panel.KEYBOARD) {
            strip.visibility = View.GONE
            return
        }
        strip.visibility = View.VISIBLE

        if (undo != null) {
            chip("↶ Urungkan", accent = true) { undoReplace() }
            chip("✨ Rapikan") { runTransform(AiAction.FIX.instruction, "Merapikan…") }
            chip("✓ Oke") { undo = null; refreshStrip() }
            return
        }
        if (isPassword) {
            strip.addView(ui.label("🔒 Kolom password: AI, saran, dan riwayat dimatikan", 12, ui.theme.textDim).apply {
                gravity = Gravity.CENTER
            }, ui.weighted(38))
            return
        }

        val before = currentInputConnection?.getTextBeforeCursor(CONTEXT_CHARS, 0) ?: ""
        val word = TextOps.currentWord(before)
        val suggestions =
            if (allowSuggestions) suggester.suggest(word, TextOps.previousWord(before)) else emptyList()

        val spark = ui.button("✨", ui.theme.accent, ui.theme.onAccent, 17) {
            runTransform(AiAction.FIX.instruction, "Merapikan…")
        }
        spark.contentDescription = "Rapikan teks"
        strip.addView(spark, ui.wrap(38))

        val clip = recentClip?.takeIf { SystemClock.elapsedRealtime() - recentClipAt < PASTE_OFFER_MS }
        when {
            allowSuggestions && word.isNotEmpty() -> {
                chip(word) { applySuggestion(word, literal = true) }
                suggestions.forEach { s -> chip(s) { applySuggestion(s, literal = false) } }
                repeat(2 - suggestions.size) { chip("") {} }
            }
            clip != null -> {
                chip("📋 ${clip.replace('\n', ' ').take(40)}") {
                    currentInputConnection?.commitText(clip, 1)
                    recentClip = null
                    refreshStrip()
                }
                chip("✕", weight = 0.2f) { recentClip = null; refreshStrip() }
            }
            suggestions.isNotEmpty() -> suggestions.forEach { s -> chip(s) { applySuggestion(s, literal = false) } }
            else -> listOf(AiAction.FORMAL, AiAction.CASUAL, AiAction.TO_EN).forEach { action ->
                chip("${action.icon} ${action.label}") { runTransform(action.instruction, "${action.label}…") }
            }
        }
    }

    private fun chip(text: String, accent: Boolean = false, weight: Float = 1f, onClick: () -> Unit) {
        val view = ui.button(
            text,
            if (accent) ui.theme.accent else ui.theme.surface,
            if (accent) ui.theme.onAccent else ui.theme.text,
            14, onClick
        )
        view.setPadding(ui.dp(4), 0, ui.dp(4), 0)
        strip.addView(view, ui.weighted(38, weight))
    }

    private fun showStatus(current: Status) {
        strip.visibility = View.VISIBLE
        val label = ui.label(current.message, 13).apply {
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(ui.dp(10), 0, ui.dp(10), 0)
            background = ui.rounded(ui.theme.surface)
        }
        strip.addView(label, ui.weighted(38))
        if (current.button != null) {
            strip.addView(
                ui.button(current.button, ui.theme.accent, ui.theme.onAccent, 13) { current.action?.invoke() },
                ui.wrap(38)
            )
        }
        if (!current.busy) label.setOnClickListener { status = null; refreshStrip() }
    }

    /** Pesan singkat yang bisa ditutup; dengan [button] kalau ada tindak lanjut. */
    private fun showNotice(message: String, button: String? = null, action: (() -> Unit)? = null) {
        val notice = if (button == null) Status(message) else Status(message, button) {
            status = null
            action?.invoke()
            refreshStrip()
        }
        status = notice
        refreshStrip()
        if (button == null) {
            main.postDelayed({
                if (status === notice) {
                    status = null
                    refreshStrip()
                }
            }, NOTICE_MS)
        }
    }

    private fun applySuggestion(suggestion: String, literal: Boolean) {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(CONTEXT_CHARS, 0) ?: ""
        val word = TextOps.currentWord(before)
        val previous = TextOps.previousWord(before)
        ic.beginBatchEdit()
        if (word.isNotEmpty()) ic.deleteSurroundingText(word.length, 0)
        ic.commitText("$suggestion ", 1)
        ic.endBatchEdit()
        if (allowLearning) {
            suggester.learn(suggestion, previous)
            // Memilih kata sendiri berarti memang disengaja: langsung anggap dikenal.
            if (literal) suggester.learn(suggestion, previous)
        }
        autoSpaced = true
        lastSpaceAt = 0L
    }

    // =====================================================================
    // Mengetik (KeyboardView.Listener)
    // =====================================================================

    override fun onText(text: String) {
        if (panel == Panel.CHAT) {
            chatQuery.append(text)
            updateChat()
            afterCharacter(text)
            updateShiftFromEditor()
            return
        }
        val ic = currentInputConnection ?: return
        clearTransient()
        if (text == " ") {
            handleSpace(ic)
        } else {
            val punctuation = text.length == 1 && text[0] in ".,!?:;"
            if (autoSpaced && punctuation && ic.getTextBeforeCursor(1, 0)?.toString() == " ") {
                // "kata ," -> "kata, "
                ic.beginBatchEdit()
                ic.deleteSurroundingText(1, 0)
                ic.commitText("$text ", 1)
                ic.endBatchEdit()
            } else {
                if (text.length == 1 && !TextOps.isWordChar(text[0]) && !text[0].isDigit()) learnCurrentWord(ic)
                ic.commitText(text, 1)
            }
            lastSpaceAt = 0L
        }
        autoSpaced = false
        afterCharacter(text)
    }

    private fun afterCharacter(text: String) {
        if (shift == ShiftState.ONCE) setShiftState(ShiftState.OFF)
        if (mode == Mode.SYMBOLS && text == " ") {
            mode = Mode.LETTERS
            applyKeys()
        }
    }

    /** Pesan singkat dan tombol urungkan hilang begitu pengguna lanjut mengetik. */
    private fun clearTransient() {
        val notice = status?.let { !it.busy && it.button == null } == true
        if (undo == null && !notice) return
        undo = null
        if (notice) status = null
        refreshStrip()
    }

    private fun handleSpace(ic: InputConnection) {
        val before = ic.getTextBeforeCursor(CONTEXT_CHARS, 0) ?: ""
        learnCurrentWord(ic)
        val now = SystemClock.uptimeMillis()
        val period = prefs.doubleSpacePeriod && fieldKind == FieldKind.TEXT && !isPassword &&
            now - lastSpaceAt < DOUBLE_TAP_SPACE_MS && TextOps.shouldDoubleSpacePeriod(before)
        if (period) {
            ic.beginBatchEdit()
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
            ic.endBatchEdit()
            lastSpaceAt = 0L
        } else {
            ic.commitText(" ", 1)
            lastSpaceAt = now
        }
    }

    private fun learnCurrentWord(ic: InputConnection) {
        if (!allowLearning) return
        val before = ic.getTextBeforeCursor(CONTEXT_CHARS, 0) ?: return
        val word = TextOps.currentWord(before)
        if (word.isNotEmpty()) suggester.learn(word, TextOps.previousWord(before))
    }

    override fun onBackspace(wholeWord: Boolean) {
        if (panel == Panel.CHAT) {
            deleteFromQuery(wholeWord)
            return
        }
        val ic = currentInputConnection ?: return
        clearTransient()
        autoSpaced = false
        lastSpaceAt = 0L
        // Terminal dan sejenisnya hanya mengerti tombol DEL.
        if (currentInputEditorInfo?.inputType == InputType.TYPE_NULL) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            return
        }
        if (!ic.getSelectedText(0).isNullOrEmpty()) {
            ic.commitText("", 1)
            return
        }
        val before = ic.getTextBeforeCursor(CONTEXT_CHARS, 0)
        if (before.isNullOrEmpty()) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            return
        }
        val count = if (wholeWord) TextOps.lastWordDeleteLength(before) else TextOps.lastGraphemeLength(before)
        ic.deleteSurroundingText(count, 0)
    }

    override fun onFunction(type: KeyType) {
        when (type) {
            KeyType.ENTER -> handleEnter()
            KeyType.SYMBOLS -> {
                mode = Mode.SYMBOLS
                symbolPage = 0
                applyKeys()
            }
            KeyType.LETTERS -> {
                mode = Mode.LETTERS
                applyKeys()
                updateShiftFromEditor()
            }
            KeyType.SYMBOL_PAGE -> {
                symbolPage = (symbolPage + 1) % Layouts.SYMBOL_PAGES
                applyKeys()
            }
            KeyType.EMOJI -> {
                emojiReturnsToChat = panel == Panel.CHAT
                emojiCategory = -1
                switchPanel(Panel.EMOJI)
            }
            else -> Unit
        }
    }

    private fun handleEnter() {
        if (panel == Panel.CHAT) {
            askChat()
            return
        }
        clearTransient()
        currentInputConnection?.let { learnCurrentWord(it) }
        autoSpaced = false
        // Menjalankan aksi kolom (kirim/cari/dst.) kalau ada, kalau tidak baris baru.
        sendKeyChar('\n')
    }

    override fun onShift() {
        val now = SystemClock.uptimeMillis()
        val next = when {
            shift == ShiftState.LOCKED -> ShiftState.OFF
            now - lastShiftTap < DOUBLE_TAP_SHIFT_MS -> ShiftState.LOCKED
            shift == ShiftState.OFF -> ShiftState.ONCE
            else -> ShiftState.OFF
        }
        lastShiftTap = now
        setShiftState(next)
    }

    private fun setShiftState(state: ShiftState) {
        shift = state
        keyboard?.setShift(state)
    }

    private fun updateShiftFromEditor() {
        if (shift == ShiftState.LOCKED || mode != Mode.LETTERS) return
        val capitalize = prefs.autoCap && if (panel == Panel.CHAT) {
            chatQuery.isEmpty()
        } else {
            val type = currentInputEditorInfo?.inputType ?: InputType.TYPE_NULL
            type != InputType.TYPE_NULL && (currentInputConnection?.getCursorCapsMode(type) ?: 0) != 0
        }
        setShiftState(if (capitalize) ShiftState.ONCE else ShiftState.OFF)
    }

    override fun onCursorMove(steps: Int) {
        if (panel == Panel.CHAT) return
        val ic = currentInputConnection ?: return
        repeat(kotlin.math.abs(steps)) {
            // Jangan kirim panah di ujung teks supaya fokus tidak loncat ke kolom lain.
            val room = if (steps < 0) ic.getTextBeforeCursor(1, 0) else ic.getTextAfterCursor(1, 0)
            if (room.isNullOrEmpty()) return
            sendDownUpKeyEvents(if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
        }
    }

    override fun onSpaceLongPress() = showKeyboardPicker()

    override fun onFeedback(type: KeyType) {
        if (prefs.haptic) root?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (prefs.sound) {
            val effect = when (type) {
                KeyType.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
                KeyType.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                KeyType.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                else -> AudioManager.FX_KEYPRESS_STANDARD
            }
            (getSystemService(Context.AUDIO_SERVICE) as AudioManager).playSoundEffect(effect, -1f)
        }
    }

    // =====================================================================
    // Emoji & klip
    // =====================================================================

    private fun renderEmoji() {
        val recent = EmojiCategory("🕘", "Terakhir", prefs.recentEmojis)
        val categories = listOf(recent) + EmojiData.categories
        if (emojiCategory < 0) emojiCategory = if (recent.emojis.isEmpty()) 1 else 0
        body.addView(
            panels.emoji(
                height = panelHeight,
                categories = categories,
                selected = emojiCategory,
                onCategory = { emojiCategory = it; renderBody() },
                onPick = { pickEmoji(it) },
                onSpace = { if (emojiReturnsToChat) appendToQuery(" ") else currentInputConnection?.commitText(" ", 1) },
                onBackspace = { if (emojiReturnsToChat) deleteFromQuery(false) else onBackspace(false) },
                onClose = {
                    val back = if (emojiReturnsToChat) Panel.CHAT else Panel.KEYBOARD
                    emojiReturnsToChat = false
                    switchPanel(back)
                }
            )
        )
    }

    private fun pickEmoji(emoji: String) {
        if (emojiReturnsToChat) appendToQuery(emoji) else currentInputConnection?.commitText(emoji, 1)
        if (!isPassword && !isIncognito) {
            prefs.recentEmojis = (listOf(emoji) + prefs.recentEmojis.filter { it != emoji }).take(32)
        }
    }

    /** null kalau clipboard kosong, tidak bisa dibaca, atau ditandai sensitif. */
    private fun readClipboard(): String? = try {
        val clip = clipboard.primaryClip
        val sensitive = clip?.description?.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true
        if (clip == null || clip.itemCount == 0 || sensitive) null
        else clip.getItemAt(0).coerceToText(this)?.toString()?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        null
    }

    private fun onClipCopied() {
        if (isPassword || isIncognito) return
        val text = readClipboard()
        recentClip = text
        recentClipAt = SystemClock.elapsedRealtime()
        if (text != null && prefs.clipboardHistory) clipStore.update { ClipHistory.add(it, text) }
        if (root != null && isInputViewShown) {
            if (panel == Panel.CLIPBOARD) renderBody() else refreshStrip()
        }
    }

    // =====================================================================
    // Fitur AI
    // =====================================================================

    private fun aiReady(): Boolean {
        if (isPassword) {
            showNotice("🔒 AI dimatikan di kolom password")
            return false
        }
        if (prefs.apiKey.isBlank()) {
            showNotice("API key belum diisi", "Isi") { openSettings() }
            return false
        }
        return true
    }

    /** Kirim ke AI di thread lain. [onFail] dipanggil kalau gagal atau dibatalkan. */
    private fun request(
        label: String,
        messages: List<ChatMessage>,
        onFail: () -> Unit = {},
        onOk: (String) -> Unit
    ) {
        val client = AiClient(prefs.baseUrl, prefs.apiKey, prefs.model)
        stopVoice()
        abortRequest()
        val id = ++requestId
        onRequestAbort = onFail
        undo = null
        status = Status("⏳ $label", "✕ Batal", busy = true) {
            abortRequest()
            status = null
            refreshStrip()
        }
        refreshStrip()
        executor.execute {
            val result = client.chat(messages)
            main.post {
                if (id != requestId) return@post
                onRequestAbort = null
                status = null
                when (result) {
                    is AiResult.Ok -> onOk(result.text)
                    is AiResult.Error -> {
                        onFail()
                        showNotice("⚠️ ${result.message}")
                    }
                }
                refreshStrip()
            }
        }
    }

    private fun abortRequest() {
        requestId++
        val abort = onRequestAbort ?: return
        onRequestAbort = null
        abort()
    }

    private fun runTransform(instruction: String, label: String) {
        if (!aiReady()) return
        if (panel != Panel.KEYBOARD) switchPanel(Panel.KEYBOARD)
        val ic = currentInputConnection ?: return

        val selected = ic.getSelectedText(0)?.toString().orEmpty()
        val useSelection = selected.isNotBlank()
        val source = if (useSelection) selected
        else TextOps.takeTail(ic.getTextBeforeCursor(MAX_SOURCE + 1, 0)?.toString().orEmpty(), MAX_SOURCE)

        if (source.isBlank()) {
            showNotice("Tulis atau blok teksnya dulu")
            return
        }
        if (source.length > MAX_SELECTION) {
            showNotice("Teks yang diblok kepanjangan")
            return
        }
        val field = fieldKey
        request(label, AiPrompts.transform(instruction, source)) { output ->
            val result = TextOps.preserveWhitespace(source, AiPrompts.cleanOutput(output, source))
            applyTransform(source, result, useSelection, field)
        }
    }

    private fun applyTransform(source: String, result: String, wasSelection: Boolean, field: String) {
        val ic = currentInputConnection
        // Jangan menimpa apa pun kalau pengguna sudah mengubah teks sambil menunggu.
        val unchanged = ic != null && field == fieldKey && isInputViewShown &&
            if (wasSelection) ic.getSelectedText(0)?.toString() == source
            else ic.getTextBeforeCursor(source.length, 0)?.toString() == source
        if (ic == null || !unchanged) {
            showNotice("Teksnya sudah berubah. Sisipkan hasilnya di kursor?", "Sisipkan") {
                currentInputConnection?.commitText(result, 1)
            }
            return
        }
        ic.beginBatchEdit()
        if (!wasSelection) ic.deleteSurroundingText(source.length, 0)
        ic.commitText(result, 1)
        ic.endBatchEdit()
        undo = Undo(source, result, field)
    }

    private fun undoReplace() {
        val last = undo ?: return
        undo = null
        val ic = currentInputConnection ?: return
        if (last.field == fieldKey &&
            ic.getTextBeforeCursor(last.replacement.length, 0)?.toString() == last.replacement
        ) {
            ic.beginBatchEdit()
            ic.deleteSurroundingText(last.replacement.length, 0)
            ic.commitText(last.original, 1)
            ic.endBatchEdit()
            refreshStrip()
        } else {
            showNotice("Tidak bisa diurungkan, teksnya sudah berubah")
        }
    }

    private fun runReplies() {
        if (!aiReady()) return
        val message = readClipboard()
        if (message == null) {
            showNotice("Copy dulu pesan yang mau dibalas")
            return
        }
        replySource = message.take(2000)
        if (panel != Panel.KEYBOARD) switchPanel(Panel.KEYBOARD)
        request("Menyusun balasan…", AiPrompts.replies(replySource)) { output ->
            replies = AiPrompts.parseReplies(output)
            if (replies.isEmpty()) showNotice("⚠️ AI tidak memberi balasan")
            else if (isInputViewShown) switchPanel(Panel.REPLIES)
        }
    }

    // ---------- Tanya AI ----------

    private fun renderChat() {
        val views = panels.chat(
            logHeight = ui.dp(if (isLandscape) 56 else 92),
            onNew = {
                abortRequest()
                status = null
                chatHistory.clear()
                chatQuery.clear()
                updateChat()
                updateShiftFromEditor()
                refreshStrip()
            },
            onAddText = { addFieldTextToQuery() },
            onCopy = {
                lastReply()?.let {
                    clipboard.setPrimaryClip(ClipData.newPlainText("Jawaban AI", it))
                    showNotice("Jawaban disalin")
                }
            },
            onInsert = { lastReply()?.let { currentInputConnection?.commitText(it, 1) } },
            onAsk = { askChat() },
            onClose = { switchPanel(Panel.KEYBOARD) }
        )
        chatViews = views
        body.addView(views.root)
        attachKeyboard(views.keyboardHolder, minOf(rowHeightDp, 44))
        updateChat()
    }

    private fun lastReply(): String? = chatHistory.lastOrNull { it.role == "assistant" }?.content

    private fun askChat() {
        if (!aiReady()) return
        val question = chatQuery.toString().trim()
        if (question.isEmpty()) {
            showNotice("Ketik pertanyaannya dulu")
            return
        }
        // Pertanyaan baru menggantikan yang masih ditunggu.
        abortRequest()
        val message = ChatMessage("user", question)
        chatHistory.add(message)
        chatQuery.clear()
        updateChat()
        request(
            "Mikir…",
            AiPrompts.chat(chatHistory.toList()),
            onFail = {
                chatHistory.remove(message)
                if (chatQuery.isEmpty()) chatQuery.append(question)
                updateChat()
            }
        ) { answer ->
            chatHistory.add(ChatMessage("assistant", answer))
            while (chatHistory.size > 20) chatHistory.removeAt(0)
            updateChat()
        }
    }

    private fun addFieldTextToQuery() {
        if (isPassword) {
            showNotice("🔒 Teks password tidak diambil")
            return
        }
        val ic = currentInputConnection ?: return
        val text = ic.getSelectedText(0)?.toString()?.takeIf { it.isNotBlank() }
            ?: ic.getTextBeforeCursor(1000, 0)?.toString()?.takeIf { it.isNotBlank() }
        if (text == null) showNotice("Tidak ada teks di kolom") else appendToQuery(text)
    }

    private fun appendToQuery(text: String) {
        chatQuery.append(text)
        updateChat()
        updateShiftFromEditor()
    }

    private fun deleteFromQuery(wholeWord: Boolean) {
        if (chatQuery.isEmpty()) return
        val count = if (wholeWord) TextOps.lastWordDeleteLength(chatQuery)
        else TextOps.lastGraphemeLength(chatQuery)
        chatQuery.setLength(chatQuery.length - count)
        updateChat()
        updateShiftFromEditor()
    }

    private fun updateChat() {
        val views = chatViews ?: return
        val log = SpannableStringBuilder()
        chatHistory.forEach { message ->
            if (log.isNotEmpty()) log.append("\n\n")
            val start = log.length
            if (message.role == "user") {
                log.append(message.content)
                log.setSpan(ForegroundColorSpan(ui.theme.textDim), start, log.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                log.setSpan(StyleSpan(Typeface.ITALIC), start, log.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else {
                log.append(message.content)
            }
        }
        views.log.text = if (log.isEmpty()) "Tanya apa saja. Obrolan berlanjut sampai kamu tekan Baru." else log
        views.logScroll.post { views.logScroll.fullScroll(View.FOCUS_DOWN) }
        views.query.text = if (chatQuery.isEmpty()) "Ketik pertanyaan…" else "$chatQuery|"
        views.query.setTextColor(if (chatQuery.isEmpty()) ui.theme.textDim else ui.theme.text)
    }

    // =====================================================================
    // Suara, pengaturan, lain-lain
    // =====================================================================

    private fun toggleVoice() {
        if (voice.isListening) {
            voice.finish()
            return
        }
        if (isPassword) {
            showNotice("🔒 Suara dimatikan di kolom password")
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            openSettings(askMicrophone = true)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            showNotice("HP ini tidak punya layanan pengenal suara")
            return
        }
        if (panel != Panel.KEYBOARD) switchPanel(Panel.KEYBOARD)
        abortRequest()
        val field = fieldKey
        fun listening(partial: String) {
            status = Status("🎙 $partial", "Selesai", busy = true) {
                voice.finish()
                // Sebagian HP tidak mengirim hasil; beri jalan keluar.
                status = Status("🎙 Memproses…", "✕ Batal", busy = true) {
                    stopVoice()
                    refreshStrip()
                }
                refreshStrip()
            }
            refreshStrip()
        }
        voice.start(prefs.voiceLanguage, object : VoiceInput.Callback {
            override fun onPartial(text: String) = listening(text)

            override fun onResult(text: String) {
                status = null
                val ic = currentInputConnection
                if (ic != null && field == fieldKey) {
                    val previous = ic.getTextBeforeCursor(1, 0)
                    val space = if (!previous.isNullOrEmpty() && !previous.last().isWhitespace()) " " else ""
                    ic.commitText(space + text, 1)
                }
                renderToolbar()
                refreshStrip()
            }

            override fun onError(message: String) {
                renderToolbar()
                showNotice("⚠️ $message")
            }
        })
        listening("Dengerin…")
        renderToolbar()
    }

    private fun stopVoice() {
        if (!voice.isListening) return
        voice.cancel()
        status = null
        renderToolbar()
    }

    private fun openSettings(askMicrophone: Boolean = false) {
        requestHideSelf(0)
        startActivity(
            Intent(this, SettingsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(SettingsActivity.EXTRA_ASK_MICROPHONE, askMicrophone)
        )
    }

    private fun showKeyboardPicker() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
    }

    private fun saveLearned() {
        if (!suggester.dirty) return
        // Kalau kamus baru saja dihapus dari Pengaturan, jangan tulis ulang data lama.
        if (prefs.learnedClearedAt != learnedClearedSeen) return
        learnedStore.write(suggester.export())
        suggester.markSaved()
    }

    private companion object {
        const val CONTEXT_CHARS = 64
        const val MAX_SOURCE = 2000
        const val MAX_SELECTION = 4000
        const val DOUBLE_TAP_SPACE_MS = 600L
        const val DOUBLE_TAP_SHIFT_MS = 300L
        const val PASTE_OFFER_MS = 120_000L
        const val NOTICE_MS = 4_000L
    }
}
