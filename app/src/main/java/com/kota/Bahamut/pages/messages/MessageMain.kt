package com.kota.Bahamut.pages.messages

import android.util.Log
import android.view.View
import android.view.View.GONE
import android.view.View.INVISIBLE
import android.view.View.VISIBLE
import android.view.inputmethod.EditorInfo
import android.widget.AbsListView
import android.widget.Button
import android.widget.CheckBox
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import com.kota.Bahamut.R
import com.kota.Bahamut.pages.model.PostEditText
import androidx.core.content.ContextCompat
import com.kota.Bahamut.service.CommonFunctions
import com.kota.Bahamut.service.CommonFunctions.getContextString
import com.kota.Bahamut.service.NotificationSettings
import com.kota.Bahamut.service.TempSettings
import com.kota.Bahamut.service.TempSettings.myContext
import com.kota.asFramework.dialog.ASListDialog
import com.kota.asFramework.dialog.ASListDialogItemClickListener
import com.kota.asFramework.dialog.ASProcessingDialog
import com.kota.asFramework.thread.ASCoroutine
import com.kota.asFramework.ui.ASListView
import com.kota.asFramework.ui.ASToast
import com.kota.telnet.TelnetClient
import com.kota.telnet.TelnetOutputBuilder
import com.kota.telnet.model.TelnetRow
import com.kota.telnet.reference.TelnetKeyboard
import com.kota.telnetUI.TelnetPage
import com.kota.textEncoder.B2UEncoder
import java.util.Vector

class MessageMain:TelnetPage() {
    private lateinit var mainLayout: RelativeLayout
    private lateinit var listView: ASListView
    private lateinit var searchWord: PostEditText
    private lateinit var tabButtons: Array<Button>
    private lateinit var toolbarList: LinearLayout
    private lateinit var btnSettings: Button
    private var isPostDelayedSuccess = false // 同步用 postDelay
    private var isUnderList = false // 是否正在查詢名單
    private var isUserListLoading = false
    private var lastUserListRequestTime = 0L

    override val pageLayout: Int
        get() = R.layout.message_main

    override val isPopupPage: Boolean
        get() = true

    /** 顯示聊天小視窗  */
    private val showHideFloating = CompoundButton.OnCheckedChangeListener {
        _: CompoundButton?, isChecked: Boolean ->
        NotificationSettings.setShowMessageFloating(isChecked)
    }

    /** 搜尋聊天 */
    private val handleSearchWatcher = TextView.OnEditorActionListener { textView, actionId, _ ->
        if (actionId == EditorInfo.IME_ACTION_SEARCH) {
            if (isUnderList) {
                clearUserList()
                TelnetClient.myInstance!!.sendDataToServer(
                    TelnetOutputBuilder.create()
                        .pushString("/") // 請輸入勇者代號：
                        .pushKey(TelnetKeyboard.CTRL_Y) // 清除資料
                        .pushString(textView.text.toString().lowercase()+"\n")
                        .build()
                )
            } else {
                handleSearchChats(textView.text.toString().lowercase())
            }
            return@OnEditorActionListener true
        }
        false
    }
    private fun handleSearchChats(searchWord: String) {
        for (i in 0 until listView.childCount) {
            val view = listView.getChildAt(i)
            if (view is MessageMainChatItem) {
                val subView:MessageMainChatItem = view
                if (subView.getContent().senderName.lowercase().contains(searchWord)) {
                    subView.visibility = VISIBLE
                } else {
                    subView.visibility = GONE
                }
            }
        }
    }

    /** 切換分頁 */
    private val tabClickListener = View.OnClickListener { aView ->
        if (aView.id == R.id.Message_Main_Button_Chat) {
            btnSettings.visibility = VISIBLE
            toolbarList.visibility = GONE
            loadMessageList()
        } else {
            btnSettings.visibility = INVISIBLE
            toolbarList.visibility = VISIBLE
            clearUserList()
            // 送出查詢指令
            TelnetClient.myInstance!!.sendKeyboardInputToServer(TelnetKeyboard.CTRL_U)
        }
        // 切換頁籤
        val selectedBgRes = CommonFunctions.getThemeResourceId(R.attr.bahamut_tabSelectedBackground)
        val unselectedBgRes = CommonFunctions.getThemeResourceId(R.attr.bahamut_tabUnselectedBackground)
        val selectedTextRes = CommonFunctions.getThemeResourceId(R.attr.bahamut_tabSelectedTextColor)
        val unselectedTextRes = CommonFunctions.getThemeResourceId(R.attr.bahamut_tabUnselectedTextColor)
        for (tabButton in tabButtons) {
            val isSelected = (tabButton == aView)
            tabButton.setBackgroundResource(if (isSelected) selectedBgRes else unselectedBgRes)
            tabButton.setTextColor(ContextCompat.getColorStateList(tabButton.context, if (isSelected) selectedTextRes else unselectedTextRes))
        }
    }
    /** 上一頁 */
    private val prevPageClickListener = View.OnClickListener { _ ->// 送出查詢指令
        TelnetClient.myInstance!!.sendKeyboardInputToServer(TelnetKeyboard.PAGE_UP)
    }
    /** 下一頁 */
    private val nextPageClickListener = View.OnClickListener { _ ->// 送出查詢指令
        TelnetClient.myInstance!!.sendKeyboardInputToServer(TelnetKeyboard.PAGE_DOWN)
    }
    /** 最前頁 */
    private val firstPageClickListener = View.OnLongClickListener { _ ->// 送出查詢指令
        if (isUnderList) {
            clearUserList()
        }
        TelnetClient.myInstance!!.sendKeyboardInputToServer(TelnetKeyboard.HOME)
        return@OnLongClickListener true
    }
    /** 最後頁 */
    private val endPageClickListener = View.OnLongClickListener { _ ->// 送出查詢指令
        TelnetClient.myInstance!!.sendKeyboardInputToServer(TelnetKeyboard.END)
        return@OnLongClickListener true
    }

    /** 設定選單 */
    private fun openSettings() {
        ASListDialog.createDialog()
            .setTitle(getContextString(R.string.setting))
            .addItem(getContextString(R.string.message_main_setting01))
            .addItem(getContextString(R.string.message_main_setting02), true)
            .setListener(object : ASListDialogItemClickListener {
                override fun onListDialogItemLongClicked(
                    paramASListDialog: ASListDialog?,
                    index: Int,
                    title: String?
                ): Boolean {
                    return true
                }

                override fun onListDialogItemClicked(
                    paramASListDialog: ASListDialog?,
                    index: Int,
                    title: String?
                ) {
                    if (title == getContextString(R.string.message_main_setting01)) {
                        sendSyncCommand()
                    } else if (title == getContextString(R.string.message_main_setting02)) {
                        val db = MessageDatabase(myContext!!)
                        try {
                            db.clearDb()
                        } catch (e: Exception) {
                            Log.e(javaClass.simpleName, e.message.toString())
                        } finally {
                            db.close()
                        }
                        sendSyncCommand()
                    }
                }
            }).show()
    }

    override fun onPageDidLoad() {
        mainLayout = findViewById(R.id.content_view) as RelativeLayout

        // 分頁
        val btnChat = mainLayout.findViewById<Button>(R.id.Message_Main_Button_Chat)
        val btnList = mainLayout.findViewById<Button>(R.id.Message_Main_Button_List)
        btnChat.setOnClickListener(tabClickListener)
        btnList.setOnClickListener(tabClickListener)
        tabButtons = arrayOf(btnChat, btnList)
        val btnPrevPage = mainLayout.findViewById<Button>(R.id.Message_Main_Button_Prev)
        val btnNextPage = mainLayout.findViewById<Button>(R.id.Message_Main_Button_Next)
        btnPrevPage.setOnClickListener(prevPageClickListener)
        btnPrevPage.setOnLongClickListener(firstPageClickListener)
        btnNextPage.setOnClickListener(nextPageClickListener)
        btnNextPage.setOnLongClickListener(endPageClickListener)

        // 查詢
        searchWord = mainLayout.findViewById(R.id.Message_Main_Search)
        searchWord.setOnEditorActionListener(handleSearchWatcher)
        // 清空查詢
        val searchWordClear:TextView = mainLayout.findViewById(R.id.Message_Main_Search_Clear)
        searchWordClear.setOnClickListener { _->
            searchWord.setText("")
            handleSearchChats("")
        }

        // 切換浮動隱藏
        val checkBox = mainLayout.findViewById<CheckBox>(R.id.Message_Main_Checkbox)
        checkBox.isChecked = NotificationSettings.getShowMessageFloating()
        checkBox.setOnCheckedChangeListener(showHideFloating)
        val checkLayout = mainLayout.findViewById<LinearLayout>(R.id.Message_Main_CheckboxLayout)
        checkLayout.setOnClickListener { _ -> checkBox.isChecked = !checkBox.isChecked }

        val txtEsc = mainLayout.findViewById<TextView>(R.id.Message_Main_Back)
        txtEsc.setOnClickListener{ _-> onBackPressed() }

        listView = mainLayout.findViewById(R.id.Message_Main_Scroll)
        listView.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView?, scrollState: Int) {
                if (isUnderList && scrollState != AbsListView.OnScrollListener.SCROLL_STATE_IDLE) {
                    checkAndRequestMoreUserListIfNeeded()
                }
            }

            override fun onScroll(
                view: AbsListView?,
                firstVisibleItem: Int,
                visibleItemCount: Int,
                totalItemCount: Int
            ) {
                if (isUnderList && totalItemCount > 0) {
                    if (firstVisibleItem + visibleItemCount >= totalItemCount - 3) {
                        requestNextUserListPage()
                    }
                }
            }
        })
        toolbarList = mainLayout.findViewById(R.id.toolbar_List)

        // 重置
        btnSettings = mainLayout.findViewById(R.id.Message_Main_Settings)
        btnSettings.setOnClickListener { _-> openSettings() }

        // 每次登入開啟訊息主視窗先同步一次
        if (TempSettings.isSyncMessageMain) {
            loadMessageList()
        } else {
            sendSyncCommand()
        }
        
        btnChat.performClick()
    }

    override fun getPcShortcutHelpTitle(): String = "鍵盤操作說明 - 即時訊息"

    override fun getPcShortcutHelp(): List<Pair<String, String>> = listOf(
        "Alt+S" to "跳至搜尋欄",
        "Alt+1" to "切換至「聊天」分頁",
        "Alt+2" to "切換至「名單」分頁",
        "Alt+3" to "開啟訊息設定",
        "PgUp / PgDn" to "捲動或切換名單頁",
        "Esc" to "返回"
    )

    /** PC 鍵盤：Alt 組合鍵切換分頁、搜尋與設定 */
    override fun onPcKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (event.isCtrlPressed || event.isMetaPressed) {
            return super.onPcKeyDown(keyCode, event)
        }
        if (event.isAltPressed && !event.isShiftPressed) {
            return when (keyCode) {
                android.view.KeyEvent.KEYCODE_S -> {
                    searchWord.requestFocus()
                    searchWord.setSelection(searchWord.text?.length ?: 0)
                    true
                }
                android.view.KeyEvent.KEYCODE_1,
                android.view.KeyEvent.KEYCODE_NUMPAD_1 -> {
                    mainLayout.findViewById<View>(R.id.Message_Main_Button_Chat)?.performClick()
                    true
                }
                android.view.KeyEvent.KEYCODE_2,
                android.view.KeyEvent.KEYCODE_NUMPAD_2 -> {
                    mainLayout.findViewById<View>(R.id.Message_Main_Button_List)?.performClick()
                    true
                }
                android.view.KeyEvent.KEYCODE_3,
                android.view.KeyEvent.KEYCODE_NUMPAD_3 -> {
                    btnSettings.performClick()
                    true
                }
                else -> false
            }
        }
        if (!event.isAltPressed && !event.isShiftPressed) {
            when (keyCode) {
                android.view.KeyEvent.KEYCODE_ESCAPE -> return onBackPressed()
                android.view.KeyEvent.KEYCODE_PAGE_UP -> {
                    if (isUnderList) {
                        mainLayout.findViewById<View>(R.id.Message_Main_Button_Prev)?.performClick()
                    } else {
                        val delta = (listView.height * 0.85f).toInt().coerceAtLeast(100)
                        listView.smoothScrollBy(-delta, 150)
                    }
                    return true
                }
                android.view.KeyEvent.KEYCODE_PAGE_DOWN -> {
                    if (isUnderList) {
                        mainLayout.findViewById<View>(R.id.Message_Main_Button_Next)?.performClick()
                    } else {
                        val delta = (listView.height * 0.85f).toInt().coerceAtLeast(100)
                        listView.smoothScrollBy(delta, 150)
                    }
                    return true
                }
            }
        }
        return super.onPcKeyDown(keyCode, event)
    }

    override fun onBackPressed(): Boolean {
        // 離開名單
        if (isUnderList) {
            TelnetClient.myInstance!!.sendKeyboardInputToServer(TelnetKeyboard.LEFT_ARROW)
        }

        // 顯示小視窗
        if (TempSettings.getMessageSmall() != null)
            TempSettings.getMessageSmall()?.show()

        return super.onBackPressed()
    }

    /** 顯示訊息清單 */
    fun loadMessageList() {
        // 離開名單
        if (isUnderList) {
            TelnetClient.myInstance!!.sendKeyboardInputToServer(TelnetKeyboard.LEFT_ARROW)
        }

        messageASCoroutine.cancel()
        isPostDelayedSuccess = true

        ASProcessingDialog.dismissProcessingDialog()
        TempSettings.isSyncMessageMain = true

        val db = MessageDatabase(myContext!!)
        try {
            listView.adapter = null

            // 紀錄訊息
            val messageList = db.getAllAndNewestMessage()
            val myAdapter = MessageMainChatAdapter(messageList)
            listView.adapter = myAdapter
        } catch (e: Exception) {
            Log.e(javaClass.simpleName, e.message.toString())
        } finally {
            db.close()
        }
    }
    /** 收到訊息, 只更新特定人物的最新訊息 */
    fun loadMessageList(item:BahaMessage) {
        var findSender = false
        var senderView = MessageMainChatItem(myContext!!)
        for (i in 0 until listView.childCount) {
            val view = listView.getChildAt(i)
            if (view is MessageMainChatItem) {
                if (view.getContent().senderName==item.senderName) {
                    findSender = true
                    senderView = view
                }
            }
        }

        val db = MessageDatabase(myContext!!)
        try {
            val itemSummary = db.getIdNewestMessage(item.senderName)
            ASCoroutine.ensureMainThread {
                // 找到同名人物
                if (findSender) {
                    senderView.setContent(itemSummary)
                } else {
                    val myAdapter:MessageMainChatAdapter = listView.adapter as MessageMainChatAdapter
                    myAdapter.addItem(itemSummary)
                }
            }
        } finally {
            db.close()
        }
    }

    /** 清空線上名單 */
    fun clearUserList() {
        ASCoroutine.ensureMainThread {
            val adapter = listView.adapter
            if (adapter is MessageMainListAdapter) {
                adapter.clear()
            } else {
                listView.adapter = null
            }
        }
    }

    /** 檢查並在接近底部時自動請求下一頁名單 */
    private fun checkAndRequestMoreUserListIfNeeded() {
        if (!isUnderList) return
        val totalCount = listView.count
        val lastVisiblePosition = listView.lastVisiblePosition
        if (totalCount > 0 && lastVisiblePosition >= totalCount - 3) {
            requestNextUserListPage()
        }
    }

    /** 滾動觸發加載下一頁名單 */
    private fun requestNextUserListPage() {
        val now = System.currentTimeMillis()
        if (isUnderList && !isUserListLoading && (now - lastUserListRequestTime > 600L)) {
            isUserListLoading = true
            lastUserListRequestTime = now
            TelnetClient.myInstance!!.sendKeyboardInputToServer(TelnetKeyboard.PAGE_DOWN)
        }
    }

    /** 顯示線上名單 (追加模式，比照 BoardMainPage) */
    fun loadUserList(fromRows:Vector<TelnetRow>) {
        isUnderList = true
        isUserListLoading = false
        val userList:MutableList<MessageMainListItemStructure> = ArrayList()

        // 创建一个新的列表，并复制传入的 rows 的内容
        val rows: Vector<TelnetRow> = Vector(fromRows)

        for (i in 3 until rows.size step 1) {
            val row = rows[i]
            val bytes = row.data
            val senderNameStr = B2UEncoder.instance!!.encodeToString(bytes.copyOfRange(8, 19)).trim()
            if (senderNameStr.isNotEmpty()) {
                val item = MessageMainListItemStructure()
                item.index =
                    B2UEncoder.instance!!.encodeToString(bytes.copyOfRange(1, 5)).trim()
                item.senderName = senderNameStr
                item.nickname =
                    B2UEncoder.instance!!.encodeToString(bytes.copyOfRange(21, 37)).trim()
                item.ip = B2UEncoder.instance!!.encodeToString(bytes.copyOfRange(39, 56)).trim()
                item.status =
                    B2UEncoder.instance!!.encodeToString(bytes.copyOfRange(58, 70)).trim()
                userList.add(item)
            }
        }

        ASCoroutine.ensureMainThread {
            val currentAdapter = listView.adapter
            if (currentAdapter is MessageMainListAdapter) {
                currentAdapter.addItems(userList)
            } else {
                val myAdapter = MessageMainListAdapter(userList)
                listView.adapter = myAdapter
            }
            checkAndRequestMoreUserListIfNeeded()
        }
    }

    override fun onReceivedGestureRight(): Boolean {
        onBackPressed()
        ASToast.showShortToast("返回")
        return true
    }

    /** 同步BBS訊息到DB */
    private fun sendSyncCommand() {
        // 送出查詢指令
        TelnetClient.myInstance!!.sendKeyboardInputToServer(TelnetKeyboard.CTRL_R)

        ASProcessingDialog.showProcessingDialog(getContextString(R.string.message_small_sync_msg01))

        messageASCoroutine.postDelayed(3000L)
        isPostDelayedSuccess = false
    }
    fun receiveSyncCommand(rows: Vector<TelnetRow>) {
        messageASCoroutine.cancel()
        messageASCoroutine.postDelayed(3000L)
        isPostDelayedSuccess = false

        val db = MessageDatabase(myContext!!)
        try {
            var senderName: String
            var message: String

            var startIndex: Int
            var endIndex: Int
            rows.forEach { row->
                val rawString = row.rawString

                if (rawString.startsWith("☆")) {
                    // send
                    startIndex = 1
                    endIndex = rawString.indexOf("(")
                    senderName = rawString.substring(startIndex, endIndex).trim()

                    startIndex = rawString.indexOf("：")+1
                    message = rawString.substring(startIndex).trim()

                    db.syncMessage(senderName, message, 1)
                } else if (rawString.startsWith("★")) {
                    // receive
                    startIndex = 1
                    endIndex = rawString.indexOf("(")
                    senderName = rawString.substring(startIndex, endIndex).trim()

                    startIndex = rawString.indexOf("：")+1
                    message = rawString.substring(startIndex).trim()

                    db.syncMessage(senderName, message, 0)
                }
            }
        } finally {
            db.close()
        }
    }

    // 強制讀取訊息進入讀取完畢
    private var messageASCoroutine: ASCoroutine = object : ASCoroutine() {
        override suspend fun run() {
            if (!isPostDelayedSuccess)
                loadMessageList()
        }
    }
}