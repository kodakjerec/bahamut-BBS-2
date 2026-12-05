package com.kota.Bahamut.pages.mailPage

import android.text.Selection
import android.view.View
import android.view.View.OnFocusChangeListener
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import com.kota.Bahamut.BahamutPage
import com.kota.Bahamut.R
import com.kota.Bahamut.dataModels.ArticleTempStore
import com.kota.Bahamut.dialogs.DialogInsertExpression
import com.kota.Bahamut.dialogs.DialogInsertExpressionListener
import com.kota.Bahamut.dialogs.DialogInsertSymbol
import com.kota.Bahamut.dialogs.DialogInsertSymbolListener
import com.kota.Bahamut.dialogs.DialogPaintColor
import com.kota.Bahamut.dialogs.DialogPaintColorListener
import com.kota.Bahamut.pages.blockListPage.ArticleExpressionListPage
import com.kota.Bahamut.service.CommonFunctions.getThemeColor
import com.kota.Bahamut.service.UserSettings.Companion.articleExpressions
import com.kota.asFramework.dialog.ASAlertDialog
import com.kota.telnetUI.TelnetPage
import java.util.Vector

/**
 * 寫信畫面, 有 標題、收件人
 */
class SendMailPage : TelnetPage(), View.OnClickListener, OnFocusChangeListener,
    DialogInsertSymbolListener, DialogPaintColorListener {
    var myContent: String? = null
    lateinit var contentField: EditText // 內文
    var sendMailPageListener: SendMailPageListener? = null
    lateinit var insertSymbolButton: Button // 符號按鈕 
    lateinit var paintColorButton: Button // 上色按鈕
    lateinit var postButton: Button // 發信按鈕
    lateinit var insertExpressionButton: Button // 表情按鈕
    var fromReceiver: String = "" // 外部傳來的收件人
    lateinit var receiverField: EditText // 寫信時, 收件人
    lateinit var receiverFieldBackground: TextView // 閱讀時, 收件人
    var fromTitle: String = "" // 外部傳來的標題
    lateinit var titleBlock: View // 標題和收件人所處的區塊
    var isTitleBlockHidden: Boolean = false // 判斷區塊是否隱藏
    lateinit var titleField: EditText // 寫信時, 標題
    lateinit var titleFieldBackground: TextView // 閱讀時, 標題
    var recover: Boolean = false // 內文過長時標記使用

    val name: String
        get() = "BahamutSendMailDialog"

    fun setListener(aListener: SendMailPageListener?) {
        sendMailPageListener = aListener
    }

    override val pageLayout: Int
        get() = R.layout.send_mail_page

    override val pageType: Int
        get() = BahamutPage.BAHAMUT_SEND_MAIL

    override val isPopupPage: Boolean
        get() = true

    /** 取得目前畫面上可見的工具列按鈕清單 */
    private fun visibleToolbarButtons(): List<View> {
        val result = mutableListOf<View>()
        val toolbar = findViewById(R.id.toolbar) as? android.view.ViewGroup ?: return result
        for (i in 0 until toolbar.childCount) {
            val child = toolbar.getChildAt(i)
            if (child.id != View.NO_ID && child.visibility == View.VISIBLE) {
                result.add(child)
            }
        }
        return result
    }

    override fun getPcShortcutHelpTitle(): String = "鍵盤操作說明 - 撰寫／回覆信件"

    override fun getPcShortcutHelp(): List<Pair<String, String>> = buildList {
        add("Alt+H" to "跳至標題欄")
        add("Alt+R" to "跳至收件人欄")
        add("Alt+C" to "跳至內文欄")
        visibleToolbarButtons().take(10).forEachIndexed { idx, btn ->
            val keyNum = if (idx == 9) "0" else (idx + 1).toString()
            val label = (btn as? TextView)?.text?.toString()?.trim().orEmpty().ifEmpty { "按鈕 $keyNum" }
            add("Alt+$keyNum" to label)
        }
        add("Esc" to "取消／返回")
    }

    /** PC 鍵盤：Alt 組合鍵跳轉區塊與觸發底部工具列按鈕 */
    override fun onPcKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (event.isCtrlPressed || event.isMetaPressed) {
            return super.onPcKeyDown(keyCode, event)
        }
        if (event.isAltPressed && !event.isShiftPressed) {
            val slotIndex = when (keyCode) {
                android.view.KeyEvent.KEYCODE_1, android.view.KeyEvent.KEYCODE_NUMPAD_1 -> 0
                android.view.KeyEvent.KEYCODE_2, android.view.KeyEvent.KEYCODE_NUMPAD_2 -> 1
                android.view.KeyEvent.KEYCODE_3, android.view.KeyEvent.KEYCODE_NUMPAD_3 -> 2
                android.view.KeyEvent.KEYCODE_4, android.view.KeyEvent.KEYCODE_NUMPAD_4 -> 3
                android.view.KeyEvent.KEYCODE_5, android.view.KeyEvent.KEYCODE_NUMPAD_5 -> 4
                android.view.KeyEvent.KEYCODE_6, android.view.KeyEvent.KEYCODE_NUMPAD_6 -> 5
                android.view.KeyEvent.KEYCODE_7, android.view.KeyEvent.KEYCODE_NUMPAD_7 -> 6
                android.view.KeyEvent.KEYCODE_8, android.view.KeyEvent.KEYCODE_NUMPAD_8 -> 7
                android.view.KeyEvent.KEYCODE_9, android.view.KeyEvent.KEYCODE_NUMPAD_9 -> 8
                android.view.KeyEvent.KEYCODE_0, android.view.KeyEvent.KEYCODE_NUMPAD_0 -> 9
                else -> -1
            }
            if (slotIndex >= 0) {
                val target = visibleToolbarButtons().getOrNull(slotIndex) ?: return false
                target.performClick()
                return true
            }
            return when (keyCode) {
                android.view.KeyEvent.KEYCODE_H -> {
                    titleField.requestFocus()
                    titleField.setSelection(titleField.text?.length ?: 0)
                    true
                }
                android.view.KeyEvent.KEYCODE_R -> {
                    receiverField.requestFocus()
                    receiverField.setSelection(receiverField.text?.length ?: 0)
                    true
                }
                android.view.KeyEvent.KEYCODE_C -> {
                    contentField.requestFocus()
                    true
                }
                else -> false
            }
        }
        if (!event.isAltPressed && !event.isShiftPressed && keyCode == android.view.KeyEvent.KEYCODE_ESCAPE) {
            return onBackPressed()
        }
        return super.onPcKeyDown(keyCode, event)
    }

    override fun onPageDidLoad() {
        initial()
        if (recover) {
            loadTempArticle(8)
            recover = false
        }
    }

    fun refreshTitleField() {
        titleField.setText(fromTitle)
        if (fromTitle.isNotEmpty()) {
            Selection.setSelection(titleField.text, 1)
        }
        fromTitle = ""
    }

    fun refreshReceiverField() {
        receiverField.setText(fromReceiver)
        fromReceiver = ""
    }

    fun refreshContentField() {
        if (myContent != null) {
            contentField.setText(myContent)
            if (myContent!!.isNotEmpty()) {
                Selection.setSelection(contentField.text, myContent?.length!!)
            }
            myContent = null
        }
    }

    override fun onPageRefresh() {
        refreshTitleField()
        refreshContentField()
        refreshReceiverField()
    }

    fun initial() {
        titleField = findViewById(R.id.SendMail_TitleField) as EditText
        titleField.onFocusChangeListener = this
        titleFieldBackground = findViewById(R.id.SendMail_TitleFieldBackground) as TextView

        receiverField = findViewById(R.id.SendMail_ReceiverField) as EditText
        receiverField.onFocusChangeListener = this
        receiverFieldBackground =
            findViewById(R.id.SendMail_ReceiverFieldBackground) as TextView

        contentField = findViewById(R.id.SendMailDialog_EditField) as EditText

        postButton = findViewById(R.id.SendMailDialog_Post) as Button
        postButton.setOnClickListener(this)

        insertExpressionButton = findViewById(R.id.SendMailDialog_Symbol) as Button
        insertExpressionButton.setOnClickListener(this)

        insertSymbolButton = findViewById(R.id.SendMailDialog_Cancel) as Button
        insertSymbolButton.setOnClickListener(this)

        paintColorButton = findViewById(R.id.ArticlePostDialog_Color) as Button
        paintColorButton.setOnClickListener(this)

        findViewById(R.id.SendMailDialog_change)?.setOnClickListener(this)
        titleBlock = findViewById(R.id.SendMail_TitleBlock) as View
        refresh()
    }

    override fun clear() {
        receiverField.setText("")
        titleField.setText("")
        contentField.setText("")
        sendMailPageListener = null
    }

    fun setPostTitle(aTitle: String) {
        fromTitle = aTitle
        refreshTitleField()
    }

    fun setPostContent(aContent: String) {
        myContent = aContent
        refreshContentField()
    }

    override fun onClick(view: View) {
        if (view === postButton) {
            if (sendMailPageListener != null) {
                val receiver = receiverField.text.toString().replace("\n", "")
                val title = titleField.text.toString().replace("\n", "")
                val content = contentField.text.toString()
                val errMsg = StringBuilder()
                val empty = Vector<String?>()
                if (receiver.isEmpty()) {
                    empty.add("收件人")
                }
                if (title.isEmpty()) {
                    empty.add("標題")
                }
                if (content.isEmpty()) {
                    empty.add("內文")
                }
                if (empty.isNotEmpty()) {
                    for (i in empty.indices) {
                        errMsg.append(empty[i])
                        if (i == empty.size - 2) {
                            errMsg.append("與")
                        } else if (i < empty.size - 2) {
                            errMsg.append("、")
                        }
                    }
                    errMsg.append("不可為空")
                }
                if (errMsg.isNotEmpty()) {
                    ASAlertDialog.createDialog().setTitle("錯誤").setMessage(errMsg.toString())
                        .addButton("確定").show()
                    return
                }
                val sendReceiver = receiver
                val sendTitle = title
                val sendContent = content
                ASAlertDialog.createDialog().addButton("取消").addButton("送出").setTitle("確認")
                    .setMessage("您是否確定要送出此信件?")
                    .setListener { aDialog: ASAlertDialog?, index: Int ->
                        if (index == 1) {
                            sendMailPageListener?.onSendMailDialogSendButtonClicked(
                                this@SendMailPage,
                                sendReceiver,
                                sendTitle,
                                sendContent
                            )
                            navigationController.popViewController()
                            clear()
                        }
                    }.show()
            }
        } else if (view === insertExpressionButton) {
            // 表情符號

            val items: Array<String> = articleExpressions
            DialogInsertExpression.createDialog().setTitle("表情符號").addItems(items)
                .setListener(object : DialogInsertExpressionListener {
                    override fun onListDialogItemClicked(
                        paramASListDialog: DialogInsertExpression,
                        paramInt: Int,
                        paramString: String
                    ) {
                        val symbol = items[paramInt]
                        contentField.editableText!!.insert(contentField.selectionStart, symbol)
                    }

                    override fun onListDialogSettingClicked() {
                        // 將當前內容存檔, pushView會讓當前頁面消失
                        setRecover()
                        navigationController.pushViewController(ArticleExpressionListPage())
                    }
                }).scheduleDismissOnPageDisappear(this).show()
        } else if (view === insertSymbolButton) {
            onInsertSymbolButtonClicked()
        } else if (view === paintColorButton) {
            val dialog = DialogPaintColor()
            dialog.setListener(this)
            dialog.show()
        } else if (view.id == R.id.SendMailDialog_change) {
            changeViewMode()
        }
    }

    fun setRecover() {
        recover = true
        saveTempArticle(8)
    }

    fun refresh() {
        if (isTitleBlockHidden) {
            titleBlock.visibility = View.GONE
        } else {
            titleBlock.visibility = View.VISIBLE
        }
    }

    override fun onFocusChange(v: View?, hasFocus: Boolean) {
        val textColor = getThemeColor(R.attr.bahamut_defaultTextColor)
        if (v === receiverField) {
            if (hasFocus) {
                receiverField.isSingleLine = false
                receiverFieldBackground.setTextColor(0)
                receiverField.setTextColor(textColor)
            } else {
                receiverField.isSingleLine = true
                receiverField.setTextColor(0)
                receiverFieldBackground.setTextColor(textColor)
                receiverFieldBackground.text = receiverField.text.toString()
            }
        }
        if (v !== titleField) {
            return
        }
        if (hasFocus) {
            titleField.isSingleLine = false
            titleField.setTextColor(textColor)
            titleFieldBackground.setTextColor(0)
            return
        }
        titleField.isSingleLine = true
        titleField.setTextColor(0)
        titleFieldBackground.setTextColor(textColor)
        titleFieldBackground.text = titleField.text.toString()
    }

    fun changeViewMode() {
        isTitleBlockHidden = !isTitleBlockHidden
        refresh()
    }

    fun onInsertSymbolButtonClicked() {
        val dialog = DialogInsertSymbol()
        dialog.setListener(this)
        dialog.show()
    }

    override fun onSymbolDialogDismissWithSymbol(str: String) {
        contentField.editableText!!.insert(contentField.selectionStart, str)
    }

    fun setReceiver(aReceiver: String) {
        fromReceiver = aReceiver
        refreshReceiverField()
    }

    override val isKeepOnOffline: Boolean
        get() = true

    override fun onPaintColorDone(str: String) {
        contentField.editableText!!.insert(contentField.selectionStart, str)
    }

    // 讀取暫存檔
    private fun loadTempArticle(index: Int) {
        val articleTemp = ArticleTempStore(context).articles[index]
        receiverField.setText(articleTemp.header)
        titleField.setText(articleTemp.title)
        contentField.setText(articleTemp.content)
    }

    // 儲存暫存檔
    private fun saveTempArticle(index: Int) {
        val store = ArticleTempStore(context)
        val articleTemp = store.articles[index]
        // 收信者
        articleTemp.header = receiverField.text.toString()
        // 標題
        articleTemp.title = titleField.text.toString()
        // 內文
        articleTemp.content = contentField.text.toString()

        // 存檔
        store.store()
    }
}
