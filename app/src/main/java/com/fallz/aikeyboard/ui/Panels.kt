package com.fallz.aikeyboard.ui

import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.fallz.aikeyboard.core.AiAction
import com.fallz.aikeyboard.core.Clip
import com.fallz.aikeyboard.core.EmojiCategory

/** Panel-panel yang menggantikan papan huruf. Semua aksi dikembalikan lewat lambda. */
class Panels(private val ui: Ui) {
    private val theme = ui.theme

    private fun panel(): LinearLayout = ui.column().apply {
        background = ui.rounded(theme.surface, 10)
        setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6))
    }

    private fun scroller(height: Int, content: View): ScrollView = ScrollView(ui.context).apply {
        isVerticalScrollBarEnabled = false
        addView(content)
        layoutParams = ui.fullWidth(height)
    }

    private fun emptyText(text: String): TextView = ui.label(text, 13, theme.textDim).apply {
        gravity = Gravity.CENTER
        setPadding(ui.dp(8), ui.dp(24), ui.dp(8), ui.dp(24))
    }

    // ---------- Alat AI ----------

    fun aiTools(
        height: Int,
        hasKey: Boolean,
        hasCustom: Boolean,
        onAction: (AiAction) -> Unit,
        onReply: () -> Unit,
        onCustom: () -> Unit,
        onSettings: () -> Unit,
        onClose: () -> Unit
    ): View = panel().apply {
        addView(ui.header("✨ Alat AI", "⌨" to onClose))
        val content = ui.column()
        if (!hasKey) {
            content.addView(
                ui.button("⚠️ API key belum diisi. Buka Pengaturan", theme.accent, theme.onAccent, onClick = onSettings),
                ui.fullWidth(ui.dp(40))
            )
        }
        val tiles = AiAction.values().map { action -> "${action.icon} ${action.label}" to { onAction(action) } } +
            listOf(
                "💬 Balas pesan" to onReply,
                (if (hasCustom) "⚡ Perintahku" else "⚡ Atur perintah") to if (hasCustom) onCustom else onSettings
            )
        tiles.chunked(3).forEach { chunk ->
            val row = ui.row().apply { setPadding(0, ui.dp(4), 0, 0) }
            chunk.forEach { (label, action) ->
                row.addView(ui.button(label, sizeDp = 13, onClick = action), ui.weighted(44))
            }
            repeat(3 - chunk.size) { row.addView(View(ui.context), ui.weighted(44)) }
            content.addView(row)
        }
        content.addView(
            ui.label(
                "Berlaku untuk teks yang diblok, atau teks sebelum kursor. Teks itu dikirim ke server AI.",
                11, theme.textDim
            ).apply { setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(4)) }
        )
        addView(scroller(height, content))
    }

    // ---------- Saran balasan ----------

    fun replies(
        height: Int,
        source: String,
        replies: List<String>,
        onPick: (String) -> Unit,
        onAgain: () -> Unit,
        onClose: () -> Unit
    ): View = panel().apply {
        addView(ui.header("💬 Saran balasan", "↻" to onAgain, "⌨" to onClose))
        val content = ui.column()
        content.addView(ui.label("Membalas: $source", 12, theme.textDim).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(ui.dp(4), 0, ui.dp(4), ui.dp(4))
        })
        replies.forEach { reply ->
            val card = ui.label(reply, 14).apply {
                setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10))
                background = ui.pressable(theme.key)
                setOnClickListener { onPick(reply) }
            }
            content.addView(card, ui.fullWidth().apply { bottomMargin = ui.dp(5) })
        }
        addView(scroller(height, content))
    }

    // ---------- Riwayat klip ----------

    fun clipboard(
        height: Int,
        enabled: Boolean,
        clips: List<Clip>,
        onPaste: (String) -> Unit,
        onPin: (String) -> Unit,
        onDelete: (String) -> Unit,
        onClear: () -> Unit,
        onClose: () -> Unit
    ): View = panel().apply {
        addView(ui.header("📋 Riwayat klip", "Hapus" to onClear, "⌨" to onClose))
        val content = ui.column()
        if (!enabled) content.addView(emptyText("Riwayat klip dimatikan di Pengaturan"))
        else if (clips.isEmpty()) content.addView(emptyText("Belum ada yang di-copy"))
        clips.forEach { clip ->
            val row = ui.row()
            val text = ui.label(clip.text.take(200), 13).apply {
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER_VERTICAL
                setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6))
                background = ui.pressable(if (clip.pinned) theme.keyPressed else theme.key)
                setOnClickListener { onPaste(clip.text) }
            }
            row.addView(text, LinearLayout.LayoutParams(0, ui.dp(46), 1f))
            row.addView(ui.button(if (clip.pinned) "📌" else "📍", theme.keySpecial) { onPin(clip.text) }.apply {
                contentDescription = if (clip.pinned) "Lepas pin" else "Pin"
                alpha = if (clip.pinned) 1f else 0.6f
            }, ui.wrap(46))
            row.addView(ui.button("✕", theme.keySpecial) { onDelete(clip.text) }.apply {
                contentDescription = "Hapus klip"
            }, ui.wrap(46))
            content.addView(row, ui.fullWidth().apply { bottomMargin = ui.dp(4) })
        }
        addView(scroller(height, content))
        addView(ui.label("Tap untuk tempel · 📍 pin supaya tidak terhapus", 11, theme.textDim).apply {
            setPadding(ui.dp(4), ui.dp(4), ui.dp(4), 0)
        })
    }

    // ---------- Emoji ----------

    /** [categories] indeks 0 = "terakhir dipakai". */
    fun emoji(
        height: Int,
        categories: List<EmojiCategory>,
        selected: Int,
        onCategory: (Int) -> Unit,
        onPick: (String) -> Unit,
        onSpace: () -> Unit,
        onBackspace: () -> Unit,
        onClose: () -> Unit
    ): View = panel().apply {
        val tabs = ui.row()
        categories.forEachIndexed { index, category ->
            tabs.addView(ui.button(category.icon, if (index == selected) theme.accent else theme.surface, sizeDp = 16) {
                onCategory(index)
            }.apply {
                setPadding(0, 0, 0, 0)
                ellipsize = null
                contentDescription = category.name
            }, ui.weighted(36, marginDp = 0))
        }
        addView(tabs)

        val emojis = categories[selected].emojis
        if (emojis.isEmpty()) {
            addView(emptyText("Emoji yang sering kamu pakai muncul di sini"), ui.fullWidth(height))
        } else {
            val grid = GridView(ui.context).apply {
                numColumns = 8
                isVerticalScrollBarEnabled = false
                adapter = object : BaseAdapter() {
                    override fun getCount() = emojis.size
                    override fun getItem(position: Int) = emojis[position]
                    override fun getItemId(position: Int) = position.toLong()
                    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                        val cell = convertView as? TextView ?: ui.label("", 26).apply {
                            gravity = Gravity.CENTER
                            layoutParams = AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(44))
                        }
                        cell.text = emojis[position]
                        return cell
                    }
                }
                setOnItemClickListener { _, _, position, _ -> onPick(emojis[position]) }
            }
            addView(grid, ui.fullWidth(height))
        }

        val bottom = ui.row()
        bottom.addView(ui.button("ABC", theme.keySpecial, onClick = onClose), ui.weighted(44, 1.5f))
        bottom.addView(ui.button("spasi", color = theme.textDim, onClick = onSpace), ui.weighted(44, 4f))
        val delete = ui.button("⌫", theme.keySpecial, sizeDp = 18) {}.apply { contentDescription = "Hapus" }
        ui.repeatOnHold(delete, onBackspace)
        bottom.addView(delete, ui.weighted(44, 1.5f))
        addView(bottom)
    }

    // ---------- Tanya AI ----------

    class ChatViews(
        val root: View,
        val logScroll: ScrollView,
        val log: TextView,
        val query: TextView,
        val keyboardHolder: LinearLayout
    )

    fun chat(
        logHeight: Int,
        onNew: () -> Unit,
        onAddText: () -> Unit,
        onCopy: () -> Unit,
        onInsert: () -> Unit,
        onAsk: () -> Unit,
        onClose: () -> Unit
    ): ChatViews {
        val root = panel()
        root.addView(ui.header("💬 Tanya AI", "Baru" to onNew, "⌨" to onClose))

        val log = ui.label("", 14).apply { setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8)) }
        val logScroll = scroller(logHeight, log).apply { background = ui.rounded(theme.keySpecial, 8) }
        root.addView(logScroll)

        val query = ui.label("", 14).apply {
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.START
            minHeight = ui.dp(36)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6))
            background = ui.rounded(theme.key, 8)
        }
        root.addView(query, ui.fullWidth().apply { topMargin = ui.dp(4) })

        val actions = ui.row().apply { setPadding(0, ui.dp(4), 0, ui.dp(2)) }
        actions.addView(ui.button("+ Teks", theme.keySpecial, sizeDp = 13, onClick = onAddText), ui.weighted(34))
        actions.addView(ui.button("Salin", theme.keySpecial, sizeDp = 13, onClick = onCopy), ui.weighted(34))
        actions.addView(ui.button("Sisip", theme.keySpecial, sizeDp = 13, onClick = onInsert), ui.weighted(34))
        actions.addView(ui.button("Tanya ➤", theme.accent, theme.onAccent, 13, onAsk), ui.weighted(34))
        root.addView(actions)

        val holder = ui.column().apply {
            clipChildren = false
            clipToPadding = false
        }
        root.addView(holder, ui.fullWidth())
        root.clipChildren = false
        root.clipToPadding = false
        return ChatViews(root, logScroll, log, query, holder)
    }
}
