package com.kota.Bahamut.pages.mailPage

import android.util.Log
import android.view.View
import android.view.View.OnLongClickListener
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.Button
import android.widget.ListAdapter
import android.widget.ListView
import com.kota.Bahamut.BahamutPage
import com.kota.Bahamut.R
import com.kota.Bahamut.command.BahamutCommandDeleteArticle
import com.kota.Bahamut.command.BahamutCommandSearchArticle
import com.kota.Bahamut.command.BahamutCommandSendMail
import com.kota.Bahamut.command.TelnetCommand
import com.kota.Bahamut.dialogs.DialogSearchArticleListener
import com.kota.Bahamut.dialogs.DialogSelectArticle
import com.kota.Bahamut.dialogs.DialogSelectArticleListener
import com.kota.Bahamut.listPage.TelnetListPage
import com.kota.Bahamut.listPage.TelnetListPageBlock
import com.kota.Bahamut.listPage.TelnetListPageItem
import com.kota.Bahamut.pages.model.MailBoxPageBlock
import com.kota.Bahamut.pages.model.MailBoxPageHandler
import com.kota.Bahamut.pages.model.MailBoxPageItem
import com.kota.Bahamut.service.CommonFunctions.getContextString
import com.kota.asFramework.dialog.ASAlertDialog
import com.kota.asFramework.ui.ASListView
import com.kota.asFramework.ui.ASToast.showShortToast
import com.kota.telnet.TelnetOutputBuilder.Companion.create
import com.kota.telnet.logic.ItemUtils
import com.kota.telnet.reference.TelnetKeyboard
import com.kota.telnetUI.TelnetHeaderItemView
import java.util.Vector

class MailBoxPage : TelnetListPage(), ListAdapter, DialogSearchArticleListener,
    DialogSelectArticleListener, SendMailPageListener, View.OnClickListener,
    OnLongClickListener {
    lateinit var backButton: Button
    lateinit var headerItemView: TelnetHeaderItemView
    lateinit var listEmptyView: View
    lateinit var myListView: ListView
    lateinit var pageDownButton: Button
    lateinit var pageUpButton: Button

    override val pageType: Int
        get() = BahamutPage.BAHAMUT_MAIL_BOX

    override val pageLayout: Int
        get() = R.layout.mail_box_page

    override fun onPageDidLoad() {
        super.onPageDidLoad()
        myListView = findViewById(R.id.MailBoxPage_listView) as ListView
        listEmptyView = findViewById(R.id.MailBoxPage_listEmptyView) as View
        myListView.emptyView = listEmptyView
        bindListView(myListView)
        backButton = findViewById(R.id.Mail_backButton) as Button
        backButton.setOnClickListener(this)
        backButton.setOnLongClickListener(this)
        pageUpButton = findViewById(R.id.Mail_pageUpButton) as Button
        pageUpButton.setOnClickListener(this)
        pageUpButton.setOnLongClickListener(this)
        pageDownButton = findViewById(R.id.Mail_pageDownButton) as Button
        pageDownButton.setOnClickListener(this)
        pageDownButton.setOnLongClickListener(this)
        findViewById(R.id.Mail_SearchButton)?.setOnClickListener(this)
        headerItemView = findViewById(R.id.MailBox_headerView) as TelnetHeaderItemView
    }

    override fun loadPage(): TelnetListPageBlock? {
        return MailBoxPageHandler.instance.load()
    }

    @Synchronized
    override fun onPageRefresh() {
        super.onPageRefresh()
        val myListCount = getItemSize()
        val hasNotification = com.kota.Bahamut.BahamutStateHandler.bahamutStateHandler?.hasSystemNotification == true
        val title = if (hasNotification) "系統精靈送信來了" else "我的信箱"
        headerItemView.setData(title, "您有 $myListCount 封信在信箱內", "")
    }

    override fun onBackPressed(): Boolean {
        clear()
        navigationController.popViewController()
        create().pushKey(TelnetKeyboard.LEFT_ARROW).pushKey(TelnetKeyboard.LEFT_ARROW)
            .sendToServer(1)
        return true
    }

    /** PC 模式：回覆目前焦點信件 */
    private fun replyFocusedMail(): Boolean {
        val pos = pcFocusPosition
        if (pos !in 0 until count) return false
        val item = getItem(pos) as? MailBoxPageItem ?: return false
        if (item.isDeleted) return false
        val sendMailPage = SendMailPage()
        sendMailPage.setListener(this)
        navigationController.pushViewController(sendMailPage)
        item.author?.trim()?.let { if (it.isNotEmpty()) sendMailPage.setReceiver(it) }
        val rawTitle = item.title?.trim() ?: ""
        if (rawTitle.isNotEmpty()) {
            val replyTitle = if (rawTitle.startsWith("Re:", ignoreCase = true)) rawTitle else "Re: $rawTitle"
            sendMailPage.setPostTitle(replyTitle)
        }
        return true
    }

    override fun getPcShortcutHelpTitle(): String = "鍵盤操作說明 - 我的信箱"

    override fun getPcShortcutHelp(): List<Pair<String, String>> = listOf(
        "p / ↑" to "前一封信件",
        "n / ↓" to "下一封信件",
        "P / PgUp" to "前一頁",
        "N / PgDn" to "下一頁",
        "1~9" to "輸入編號跳至該信件",
        "End / $" to "跳到最後一筆",
        "r / → / Enter" to "讀信",
        "y / R" to "回信",
        "d" to "刪除信件",
        "q / ← / Esc" to "返回主選單"
    )

    /** PC 鍵盤：電子信箱操作熱鍵對應 */
    override fun onPcKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) {
            return super.onPcKeyDown(keyCode, event)
        }
        val asListView = listView as? ASListView

        // Shift 組合鍵：P 前一頁、N 下一頁、$ (Shift+4) 最後一筆、R 回信
        if (event.isShiftPressed) {
            return when (keyCode) {
                android.view.KeyEvent.KEYCODE_P -> asListView?.movePcFocusPage(-1) ?: false
                android.view.KeyEvent.KEYCODE_N -> asListView?.movePcFocusPage(1) ?: false
                android.view.KeyEvent.KEYCODE_4 -> {
                    if (count > 0) {
                        setPcFocusTarget(count - 1)
                        setManualLoadPage()
                        moveToLastPosition()
                        true
                    } else false
                }
                android.view.KeyEvent.KEYCODE_R -> replyFocusedMail()
                else -> false
            }
        }

        // 數字鍵 1~9：跳到第 ## 筆信件
        val digit: String? = when (keyCode) {
            android.view.KeyEvent.KEYCODE_1, android.view.KeyEvent.KEYCODE_NUMPAD_1 -> "1"
            android.view.KeyEvent.KEYCODE_2, android.view.KeyEvent.KEYCODE_NUMPAD_2 -> "2"
            android.view.KeyEvent.KEYCODE_3, android.view.KeyEvent.KEYCODE_NUMPAD_3 -> "3"
            android.view.KeyEvent.KEYCODE_4, android.view.KeyEvent.KEYCODE_NUMPAD_4 -> "4"
            android.view.KeyEvent.KEYCODE_5, android.view.KeyEvent.KEYCODE_NUMPAD_5 -> "5"
            android.view.KeyEvent.KEYCODE_6, android.view.KeyEvent.KEYCODE_NUMPAD_6 -> "6"
            android.view.KeyEvent.KEYCODE_7, android.view.KeyEvent.KEYCODE_NUMPAD_7 -> "7"
            android.view.KeyEvent.KEYCODE_8, android.view.KeyEvent.KEYCODE_NUMPAD_8 -> "8"
            android.view.KeyEvent.KEYCODE_9, android.view.KeyEvent.KEYCODE_NUMPAD_9 -> "9"
            else -> null
        }
        if (digit != null) {
            val dialog = DialogSelectArticle()
            dialog.setListener(this)
            dialog.setInitialInput(digit)
            dialog.show()
            return true
        }

        return when (keyCode) {
            // (p)(↑) 前一封信件
            android.view.KeyEvent.KEYCODE_P,
            android.view.KeyEvent.KEYCODE_DPAD_UP -> asListView?.movePcFocusBy(-1) ?: false

            // (n)(↓) 下一封信件
            android.view.KeyEvent.KEYCODE_N,
            android.view.KeyEvent.KEYCODE_DPAD_DOWN -> asListView?.movePcFocusBy(1) ?: false

            // (PgUp) 前一頁、(PgDn) 下一頁
            android.view.KeyEvent.KEYCODE_PAGE_UP -> asListView?.movePcFocusPage(-1) ?: false
            android.view.KeyEvent.KEYCODE_PAGE_DOWN -> asListView?.movePcFocusPage(1) ?: false

            // (End) 跳到最後一筆
            android.view.KeyEvent.KEYCODE_MOVE_END -> {
                if (count > 0) {
                    setPcFocusTarget(count - 1)
                    setManualLoadPage()
                    moveToLastPosition()
                    true
                } else false
            }

            // (r)(→)(Enter) 讀信
            android.view.KeyEvent.KEYCODE_R,
            android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
            android.view.KeyEvent.KEYCODE_ENTER,
            android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
            android.view.KeyEvent.KEYCODE_DPAD_CENTER -> asListView?.activatePcFocusItem() ?: false

            // (y) 回信
            android.view.KeyEvent.KEYCODE_Y -> replyFocusedMail()

            // (d) 殺掉此信
            android.view.KeyEvent.KEYCODE_D -> {
                val pos = pcFocusPosition
                if (pos in 0 until count && isItemCanLoadAtIndex(pos)) {
                    onDeleteArticle(null, pos + 1)
                    true
                } else false
            }

            // (q)(←)(Esc) 返回主選單
            android.view.KeyEvent.KEYCODE_Q,
            android.view.KeyEvent.KEYCODE_DPAD_LEFT,
            android.view.KeyEvent.KEYCODE_ESCAPE -> onBackPressed()

            else -> super.onPcKeyDown(keyCode, event)
        }
    }

    override fun onListViewItemLongClicked(itemView: View?, index: Int): Boolean {
        if (isItemCanLoadAtIndex(index)) {
            onDeleteArticle(itemView, index + 1)
            return true
        }
        return false
    }

    /**
     * 顯示選擇文章視窗
     */
    fun showSelectArticleDialog() {
        val dialog = DialogSelectArticle()
        dialog.setListener(this)
        dialog.show()
    }

    override fun onSearchDialogSearchButtonClickedWithValues(vector: Vector<String>) {
        pushCommand(
            BahamutCommandSearchArticle(
                vector[0]!!,
                vector[1],
                if (vector[2] == "YES") "y" else "n",
                vector[3]
            )
        )
    }

    override fun onSelectDialogDismissWIthIndex(str: String) {
        var itemIndex = -1
        try {
            itemIndex = str.toInt() - 1
        } catch (e: Exception) {
            Log.e(javaClass.simpleName, (if (e.message != null) e.message else "")!!)
        }
        if (itemIndex >= 0) {
            setPcFocusTarget(itemIndex)
            setListViewSelection(itemIndex)
        }
    }

    override fun onSendMailDialogSendButtonClicked(
        sendMailPage: SendMailPage,
        receiver: String,
        title: String,
        content: String
    ) {
        pushCommand(BahamutCommandSendMail(receiver, title, content))
    }

    /**
     * 點下文章先做檢查
     */
    override fun isItemCanLoadAtIndex(index: Int): Boolean {
        val mailBoxPageItem = getItem(index) as MailBoxPageItem?
        if (mailBoxPageItem == null || mailBoxPageItem.isDeleted) {
            showShortToast("此信件已被刪除")
            return false
        }
        return true
    }

    /**
     * 刪除文章
     */
    fun onDeleteArticle(view: View?, itemIndex: Int) {
        ASAlertDialog.createDialog()
            .setTitle(getContextString(R.string.delete))
            .setMessage(getContextString(R.string.del_this_mail))
            .addButton(getContextString(R.string.cancel))
            .addButton(getContextString(R.string.delete))
            .setListener { aDialog: ASAlertDialog?, index: Int ->
                if (index == 1) {
                    // data
                    val mailBoxPageItem = getItem(itemIndex - 1) as MailBoxPageItem?
                    mailBoxPageItem?.isDeleted = true

                    // telnet
                    val command: TelnetCommand = BahamutCommandDeleteArticle(itemIndex)
                    this@MailBoxPage.pushCommand(command)
                }
            }.scheduleDismissOnPageDisappear(this).show()
    }

    override fun onLongClick(aView: View): Boolean {
        val getId = aView.id
        return if (getId == R.id.Mail_pageDownButton) {
            true
        } else {
            getId == R.id.Mail_pageUpButton
        }
    }

    override fun onClick(aView: View) {
        val getId = aView.id
        when (getId) {
            R.id.Mail_backButton -> {
                onPostButtonClicked()
            }
            R.id.Mail_pageDownButton -> {
                setManualLoadPage()
                moveToLastPosition()
                showShortToast(getContextString(R.string.already_to_bottom))
            }
            R.id.Mail_pageUpButton -> {
                moveToFirstPosition()
                showShortToast(getContextString(R.string.already_to_top))
            }
            R.id.Mail_SearchButton -> {
                showSelectArticleDialog()
            }
        }
    }

    override fun onReceivedGestureRight(): Boolean {
        onBackPressed()
        showShortToast(getContextString(R.string._back))
        return true
    }

    fun onPostButtonClicked() {
        val sendMailPage = SendMailPage()
        sendMailPage.setListener(this)
        navigationController.pushViewController(sendMailPage)
    }

    fun loadPreviousArticle() {
        val targetNumber = loadingItemNumber - 1
        if (targetNumber < 1) {
            showShortToast(getContextString(R.string.already_to_top))
        } else {
            loadItemAtNumber(targetNumber)
        }
    }

    fun loadNextArticle() {
        val targetIndex = loadingItemNumber + 1
        if (targetIndex > getItemSize()) {
            showShortToast(getContextString(R.string.already_to_bottom))
        } else {
            loadItemAtNumber(targetIndex)
        }
    }

    override val isAutoLoadEnable: Boolean
        get() = false

    override var listName: String = ""
        get() = "[MailBox]"

    override fun getView(i: Int, view: View?, viewGroup: ViewGroup?): View? {
        var view = view
        val itemIndex = i + 1
        val itemBlock = ItemUtils.getBlock(itemIndex)
        val item = getItem(i) as MailBoxPageItem?
        val currentBlock = currentBlock
        if (item == null && currentBlock != itemBlock && !isLoadingBlock(itemIndex)) {
            loadBoardBlock(itemBlock)
        }

        if (view == null) {
            view = MailBoxPageItemView(context)
            view.layoutParams = AbsListView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val itemView = view as MailBoxPageItemView
        itemView.setItem(item)
        itemView.setIndex(itemIndex)

        return view
    }

    override fun recycleBlock(telnetListPageBlock: TelnetListPageBlock) {
        MailBoxPageBlock.recycle(telnetListPageBlock as MailBoxPageBlock)
    }

    override fun recycleItem(telnetListPageItem: TelnetListPageItem) {
        MailBoxPageItem.recycle(telnetListPageItem as MailBoxPageItem)
    }

    fun recoverPost() {
        // nothing
    }

    fun finishPost() {
        // nothing
    }

    override fun onSearchDialogCancelButtonClicked() {
    }
}
