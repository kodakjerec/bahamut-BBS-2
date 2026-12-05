package com.kota.Bahamut.dialogs

import android.util.TypedValue
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.kota.Bahamut.R
import com.kota.asFramework.dialog.ASDialog

/**
 * [DialogPcShortcutHelp] - PC 模式專用的頁面鍵盤操作說明小視窗。
 *
 * 由 [com.kota.asFramework.pageController.ASNavigationController] 在按下 F1 (或 Alt+/) 時自動開啟，
 * 顯示目前頁面的鍵盤對應清單；按 F1 / Alt+/ / Esc / Enter 可快速關閉。
 */
class DialogPcShortcutHelp(
    title: String,
    shortcuts: List<Pair<String, String>>
) : ASDialog() {

    override val name: String
        get() = "DialogPcShortcutHelp"

    init {
        requestWindowFeature(1)
        setContentView(R.layout.dialog_pc_shortcut_help)
        window?.setBackgroundDrawable(null)
        // PC 兩欄大字排版：對話框寬度佔螢幕 92%，確保左右兩排寬敞好讀
        val screenWidth = context.resources.displayMetrics.widthPixels
        window?.setLayout((screenWidth * 0.92f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)

        val titleView = findViewById<TextView>(R.id.pc_help_title)
        titleView.text = title

        val listContainer = findViewById<LinearLayout>(R.id.pc_help_list)
        val density = context.resources.displayMetrics.density
        val rowPaddingV = (6 * density).toInt()
        val colGap = (14 * density).toInt()
        val keyGap = (10 * density).toInt()
        val textSizeSp = 32f
        val keyColor = resolveThemeColor(R.attr.bahamut_boardItemStatusColor)
        val descColor = resolveThemeColor(R.attr.bahamut_defaultTextColor)
        val dividerColor = resolveThemeColor(R.attr.bahamut_dividerColor)

        if (shortcuts.isEmpty()) {
            val emptyView = TextView(context).apply {
                text = "此頁面目前沒有專屬鍵盤熱鍵。"
                setTextColor(descColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
                setPadding(0, rowPaddingV, 0, rowPaddingV)
            }
            listContainer.addView(emptyView)
        } else {
            val splitIndex = (shortcuts.size + 1) / 2
            val leftItems = shortcuts.subList(0, splitIndex)
            val rightItems = shortcuts.subList(splitIndex, shortcuts.size)

            fun buildRow(keyText: String, descText: String): LinearLayout {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    setPadding(0, rowPaddingV, 0, rowPaddingV)
                }
                val keyView = TextView(context).apply {
                    text = keyText
                    setTextColor(keyColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
                    setPadding(0, 0, keyGap, 0)
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        0.42f
                    )
                }
                val descView = TextView(context).apply {
                    text = descText
                    setTextColor(descColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        0.58f
                    )
                }
                row.addView(keyView)
                row.addView(descView)
                return row
            }

            if (rightItems.isEmpty()) {
                for ((k, d) in leftItems) {
                    listContainer.addView(buildRow(k, d))
                }
            } else {
                val columnsRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                val leftCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, 0, colGap, 0)
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                    )
                }
                val rightCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(colGap, 0, 0, 0)
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                    )
                }
                val divider = android.view.View(context).apply {
                    setBackgroundColor(dividerColor)
                    layoutParams = LinearLayout.LayoutParams(
                        (1 * density).toInt().coerceAtLeast(1),
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
                for ((k, d) in leftItems) leftCol.addView(buildRow(k, d))
                for ((k, d) in rightItems) rightCol.addView(buildRow(k, d))

                columnsRow.addView(leftCol)
                columnsRow.addView(divider)
                columnsRow.addView(rightCol)
                listContainer.addView(columnsRow)
            }
        }

        findViewById<Button>(R.id.pc_help_close_button).setOnClickListener {
            dismiss()
        }
    }

    private fun resolveThemeColor(attrRes: Int): Int {
        val tv = TypedValue()
        return if (context.theme.resolveAttribute(attrRes, tv, true)) tv.data else 0xFFFFFFFF.toInt()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val isHelpToggle = event.keyCode == KeyEvent.KEYCODE_F1 ||
                (event.isAltPressed && event.keyCode == KeyEvent.KEYCODE_SLASH)
            if (isHelpToggle ||
                event.keyCode == KeyEvent.KEYCODE_ESCAPE ||
                event.keyCode == KeyEvent.KEYCODE_ENTER ||
                event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
            ) {
                dismiss()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
