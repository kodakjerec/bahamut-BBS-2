package com.kota.Bahamut.pages.articlePage

import android.annotation.SuppressLint
import android.content.Intent
import android.text.util.Linkify
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.view.View.OnLongClickListener
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.AdapterView.OnItemLongClickListener
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.core.net.toUri
import androidx.core.view.size
import com.kota.Bahamut.BahamutPage
import com.kota.Bahamut.PageContainer
import com.kota.Bahamut.R
import com.kota.Bahamut.command.BahamutCommandDeleteArticle
import com.kota.Bahamut.command.BahamutCommandLocateArticle
import com.kota.Bahamut.command.TelnetCommand
import com.kota.Bahamut.dialogs.DialogQueryHero
import com.kota.Bahamut.pages.PostArticlePage
import com.kota.Bahamut.pages.boardPage.BoardMainPage
import com.kota.Bahamut.pages.model.ToolBarFloating
import com.kota.Bahamut.service.CommonFunctions.getContextString
import com.kota.Bahamut.service.EditFromLinkedStep
import com.kota.Bahamut.service.NotificationSettings.getShowTopBottomButton
import com.kota.Bahamut.service.NotificationSettings.setShowTopBottomButton
import com.kota.Bahamut.service.TempSettings
import com.kota.Bahamut.service.UserSettings.Companion.blockList
import com.kota.Bahamut.service.UserSettings.Companion.exchangeArticleViewMode
import com.kota.Bahamut.service.UserSettings.Companion.isBlockListContains
import com.kota.Bahamut.service.UserSettings.Companion.propertiesArticleMoveEnable
import com.kota.Bahamut.service.UserSettings.Companion.propertiesArticleViewMode
import com.kota.Bahamut.service.UserSettings.Companion.propertiesBlockListEnable
import com.kota.Bahamut.service.UserSettings.Companion.propertiesExternalToolbarEnable
import com.kota.Bahamut.service.UserSettings.Companion.propertiesGestureOnBoardEnable
import com.kota.Bahamut.service.UserSettings.Companion.propertiesToolbarLocation
import com.kota.Bahamut.service.UserSettings.Companion.propertiesToolbarOrder
import com.kota.Bahamut.service.UserSettings.Companion.propertiesUsername
import com.kota.asFramework.dialog.ASAlertDialog
import com.kota.asFramework.dialog.ASListDialog
import com.kota.asFramework.dialog.ASListDialogItemClickListener
import com.kota.asFramework.dialog.ASProcessingDialog.Companion.dismissProcessingDialog
import com.kota.asFramework.dialog.ASProcessingDialog.Companion.showProcessingDialog
import com.kota.asFramework.thread.ASCoroutine
import com.kota.asFramework.ui.ASListView
import com.kota.asFramework.ui.ASScrollView
import com.kota.asFramework.ui.ASToast.showLongToast
import com.kota.asFramework.ui.ASToast.showShortToast
import com.kota.telnet.TelnetArticle
import com.kota.telnet.TelnetArticleItem
import com.kota.telnet.TelnetClient
import com.kota.telnetUI.TelnetPage
import com.kota.telnetUI.TelnetView
import java.util.Locale
import java.util.Vector

class ArticlePage : TelnetPage() {
    lateinit var mainLayout: RelativeLayout
    var telnetArticle: TelnetArticle? = null
    var telnetView: TelnetView? = null
    lateinit var listEmptyView: TextView
    var boardMainPage: BoardMainPage? = null
    var isFullScreen: Boolean = false
    var listAdapter: BaseAdapter = object : BaseAdapter() {
        private var pushLength = 0 // 推文長度
        private var editRecordLength = 0 // 修改紀錄長度

        // android.widget.Adapter
        override fun getCount(): Int {
            if (telnetArticle != null) {
                pushLength = telnetArticle!!.pushSize
                editRecordLength = telnetArticle!!.editRecordSize
                // 內文個數 + header + PostTime + push + editRecord
                return telnetArticle!!.itemSize.plus(2) + pushLength + editRecordLength
            }
            return 0
        }

        // android.widget.Adapter
        override fun getItem(itemIndex: Int): TelnetArticleItem? {
            if (telnetArticle == null) {
                return null
            }
            return telnetArticle!!.getItem(itemIndex - 1)
        }

        // android.widget.Adapter
        override fun getItemId(itemIndex: Int): Long {
            return itemIndex.toLong()
        }

        override fun getItemViewType(itemIndex: Int): Int {
            if (itemIndex == 0) {
                // header
                return ArticlePageItemType.Companion.HEADER
            } else if (itemIndex == getCount() - 1 - pushLength - editRecordLength) {
                // postTime
                return ArticlePageItemType.Companion.POST_TIME
            } else if (itemIndex >= getCount() - pushLength - editRecordLength && itemIndex < getCount() - editRecordLength) {
                // push
                return ArticlePageItemType.Companion.PUSH
            } else if (itemIndex >= getCount() - editRecordLength) {
                // editRecord
                return ArticlePageItemType.Companion.EDIT_RECORD
            }
            // content
            val returnItem = getItem(itemIndex)
            return returnItem?.type ?: ArticlePageItemType.Companion.CONTENT
        }

        // android.widget.Adapter
        override fun getView(itemIndex: Int, itemViewFrom: View?, parentView: ViewGroup?): View {
            val type = getItemViewType(itemIndex)
            val item = getItem(itemIndex)
            var itemViewOrigin = itemViewFrom

            val isMatch = when (type) {
                ArticlePageItemType.Companion.HEADER -> itemViewOrigin is ArticlePageHeaderItemView
                ArticlePageItemType.Companion.SIGN -> itemViewOrigin is ArticlePageTelnetItemView
                ArticlePageItemType.Companion.POST_TIME -> itemViewOrigin is ArticlePageTimeTimeView
                ArticlePageItemType.Companion.PUSH -> itemViewOrigin is ArticlePagePushItemView
                ArticlePageItemType.Companion.EDIT_RECORD -> itemViewOrigin is ArticlePageEditRecordItemView
                else -> itemViewOrigin is ArticlePageTextItemView
            }

            if (!isMatch) {
                itemViewOrigin = when (type) {
                    ArticlePageItemType.Companion.HEADER -> ArticlePageHeaderItemView(context)
                    ArticlePageItemType.Companion.SIGN -> ArticlePageTelnetItemView(context)
                    ArticlePageItemType.Companion.POST_TIME -> ArticlePageTimeTimeView(context)
                    ArticlePageItemType.Companion.PUSH -> ArticlePagePushItemView(context!!)
                    ArticlePageItemType.Companion.EDIT_RECORD -> ArticlePageEditRecordItemView(context!!)
                    else -> ArticlePageTextItemView(context)
                }
            }

            if (itemViewOrigin is ArticlePageTextItemView) {
                if (item != null) {
                    itemViewOrigin.setAuthor(item.author, item.nickname)
                    itemViewOrigin.setQuote(item.quoteLevel)
                    itemViewOrigin.setContent(item.content, item.frame!!.rows)
                    // 分隔線
                    itemViewOrigin.setDividerHidden(itemIndex >= getCount() - 2)
                    // 黑名單檢查
                    itemViewOrigin.setVisible(
                        !propertiesBlockListEnable || !isBlockListContains(
                            item.author
                        )
                    )
                }
            } else if (itemViewOrigin is ArticlePageTelnetItemView) {
                if (item != null) itemViewOrigin.setFrame(item.frame!!)
                // 分隔線
                itemViewOrigin.setDividerHidden(itemIndex >= getCount() - 2)
            } else if (itemViewOrigin is ArticlePageHeaderItemView) {
                var author: String? = null
                var title: String? = null
                var boardName: String? = null
                if (telnetArticle != null) {
                    author = telnetArticle!!.author
                    title = telnetArticle!!.title
                    boardName = telnetArticle!!.boardName
                    if (telnetArticle!!.nickName != null) {
                        author = author + "(" + telnetArticle!!.nickName + ")"
                    }
                }
                itemViewOrigin.setData(title, author, boardName)
                itemViewOrigin.setMenuButtonClickListener(mMenuListener)
            } else if (itemViewOrigin is ArticlePageTimeTimeView) {
                itemViewOrigin.setTime("《" + telnetArticle!!.dateTime + "》")
                itemViewOrigin.setIP(telnetArticle!!.fromIP)
            } else if (itemViewOrigin is ArticlePagePushItemView) {
                val tempIndex = itemIndex - (getCount() - pushLength - editRecordLength) // itemIndex - 本文長度
                val itemPush = telnetArticle!!.getPush(tempIndex)
                if (itemPush != null) {
                    itemViewOrigin.setContent(itemPush)
                    itemViewOrigin.setFloor(tempIndex + 1)
                }
            } else if (itemViewOrigin is ArticlePageEditRecordItemView) {
                val tempIndex = itemIndex - (getCount() - editRecordLength) // itemIndex - 修改紀錄開始位置
                val itemEditRecord = telnetArticle!!.getEditRecord(tempIndex)
                if (itemEditRecord != null) {
                    itemViewOrigin.setContent(itemEditRecord)
                }
            }

            return itemViewOrigin!!
        }

        /** 一共有多少种不同的视图类型  */
        override fun getViewTypeCount(): Int {
            return 6
        }

        override fun hasStableIds(): Boolean {
            return false
        }

        override fun isEmpty(): Boolean {
            return getCount() == 0
        }

        override fun areAllItemsEnabled(): Boolean {
            return false
        }

        override fun isEnabled(itemIndex: Int): Boolean {
            val type = getItemViewType(itemIndex)
            return type == 0 || type == 1
        }
    }

    /** 長按內文  */
    var listLongClickListener: OnItemLongClickListener =
        OnItemLongClickListener { var1: AdapterView<*>?, view: View?, itemIndex: Int, pressTime: Long ->
            if (view?.javaClass == ArticlePageTelnetItemView::class.java) {
                // 開啟切換模式
                val item = telnetArticle!!.getItem(itemIndex - 1)

                val viewMode = item?.type
                when (viewMode) {
                    0 -> {
                        item.type = 1
                        listAdapter.notifyDataSetChanged()
                        return@OnItemLongClickListener true
                    }
                    1 -> {
                        item.type = 0
                        listAdapter.notifyDataSetChanged()
                        return@OnItemLongClickListener true
                    }
                    else -> {
                        return@OnItemLongClickListener true
                    }
                }
            }
            false
        }

    /** 最前篇  */
    var actionDelay: Long = 500L
    var topAction: ASCoroutine? = object : ASCoroutine() {
        override suspend fun run() {
            moveToTopArticle()
        }
    }
    var bottomAction: ASCoroutine? = object : ASCoroutine() {
        override suspend fun run() {
            moveToBottomArticle()
        }
    }
    var pageTopListener: OnLongClickListener = OnLongClickListener { v: View? ->
        if (propertiesArticleMoveEnable) {
            topAction?.cancel()
            topAction?.postDelayed(actionDelay)
        }
        true
    }

    /** 上一篇  */
    var pageUpListener: View.OnClickListener = View.OnClickListener { v: View? ->
        topAction?.cancel()
        if (!TelnetClient.myInstance!!.telnetConnector!!.isConnecting || boardMainPage == null) {
            showConnectionClosedToast()
        } else {
            boardMainPage?.loadTheSameTitleUp()
        }
    }

    /** 最後篇  */
    var pageBottomListener: OnLongClickListener = OnLongClickListener { v: View? ->
        if (propertiesArticleMoveEnable) {
            bottomAction?.cancel()
            bottomAction?.postDelayed(actionDelay)
        }
        true
    }

    /** 下一篇  */
    var pageDownListener: View.OnClickListener = View.OnClickListener { v: View? ->
        bottomAction?.cancel()
        if (!TelnetClient.myInstance!!.telnetConnector!!.isConnecting || boardMainPage == null) {
            showConnectionClosedToast()
        } else {
            boardMainPage?.loadTheSameTitleDown()
        }
    }

    /** 選單  */
    val mMenuListener: View.OnClickListener = View.OnClickListener { v: View? -> onMenuClicked() }

    /** 推薦  */
    val mDoGyListener: View.OnClickListener =
        View.OnClickListener { v: View? -> onGYButtonClicked() }

    /** 切換模式  */
    val mChangeModeListener: View.OnClickListener = View.OnClickListener { v: View? ->
        changeViewMode()
        refreshExternalToolbar()
    }

    /** 開啟連結  */
    val mShowLinkListener: View.OnClickListener =
        View.OnClickListener { v: View? -> onOpenLinkClicked() }

    /** 靠左對其  */
    var btnLLListener: View.OnClickListener = View.OnClickListener { view: View? ->
        propertiesToolbarLocation = 1
        this@ArticlePage.changeToolbarLocation()
    }

    /** 靠右對其  */
    var btnRRListener: View.OnClickListener = View.OnClickListener { view: View? ->
        propertiesToolbarLocation = 2
        this@ArticlePage.changeToolbarLocation()
    }

    override val pageType: Int
        get() = BahamutPage.BAHAMUT_ARTICLE

    override val pageLayout: Int
        get() = R.layout.article_page

    override val isPopupPage: Boolean
        get() = true

    override fun onPageDidLoad() {
        mainLayout = findViewById(R.id.content_view) as RelativeLayout

        telnetView = mainLayout.findViewById(R.id.Article_contentTelnetView)
        reloadTelnetLayout()
        val listView = mainLayout.findViewById<ASListView>(R.id.Article_contentList)
        listEmptyView = mainLayout.findViewById(R.id.Article_listEmptyView)
        listView.adapter = listAdapter
        listView.emptyView = listEmptyView
        listView.onItemLongClickListener = listLongClickListener

        val backButton = mainLayout.findViewById<Button>(R.id.Article_backButton)
        backButton.setOnClickListener(replyListener)

        val pageUpButton = mainLayout.findViewById<Button>(R.id.Article_pageUpButton)
        pageUpButton.setOnClickListener(pageUpListener)
        pageUpButton.setOnLongClickListener(pageTopListener)

        val pageDownButton = mainLayout.findViewById<Button>(R.id.Article_pageDownButton)
        pageDownButton.setOnClickListener(pageDownListener)
        pageDownButton.setOnLongClickListener(pageBottomListener)

        val doGyButton = mainLayout.findViewById<Button>(R.id.do_gy)
        doGyButton.setOnClickListener(mDoGyListener)
        val changeModeButton = mainLayout.findViewById<Button>(R.id.change_mode)
        changeModeButton.setOnClickListener(mChangeModeListener)
        val showLinkButton = mainLayout.findViewById<Button>(R.id.show_link)
        showLinkButton.setOnClickListener(mShowLinkListener)

        mainLayout.findViewById<View>(R.id.BoardPageLLButton).setOnClickListener(btnLLListener)
        mainLayout.findViewById<View>(R.id.BoardPageRRButton).setOnClickListener(btnRRListener)

        refreshExternalToolbar()
        showNotification()

        // 工具列位置
        changeToolbarLocation()
        changeToolbarOrder()
    }

    /** 變更工具列位置  */
    fun changeToolbarLocation() {
        val toolbar = mainLayout.findViewById<LinearLayout>(R.id.toolbar)
        val toolbarContainer = mainLayout.findViewById<LinearLayout>(R.id.toolbar_container)
        val toolbarBlock = mainLayout.findViewById<LinearLayout>(R.id.toolbar_block)
        val toolBarFloating =
            mainLayout.findViewById<ToolBarFloating>(R.id.ToolbarFloatingComponent)
        toolBarFloating.visibility = View.GONE

        // 最左邊最右邊
        val btnLL = toolbar.findViewById<Button>(R.id.BoardPageLLButton)
        val btnLLDivider = toolbar.findViewById<View>(R.id.toolbar_divider_0)
        val btnRR = toolbar.findViewById<Button>(R.id.BoardPageRRButton)
        val btnRRDivider = toolbar.findViewById<View>(R.id.toolbar_divider_3)
        btnLL.visibility = View.GONE
        btnLLDivider.visibility = View.GONE
        btnRR.visibility = View.GONE
        btnRRDivider.visibility = View.GONE

        val layoutParams = toolbar.layoutParams as LinearLayout.LayoutParams
        val choiceToolbarLocation = propertiesToolbarLocation // 0-中間 1-靠左 2-靠右 3-浮動
        when (choiceToolbarLocation) {
            1 -> {
                // 底部-最左邊
                toolbarContainer?.visibility = View.VISIBLE
                toolbar.visibility = View.VISIBLE
                toolbarBlock.visibility = View.VISIBLE
                layoutParams.width = ViewGroup.LayoutParams.MATCH_PARENT
                layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT
                btnRR.visibility = View.VISIBLE
                btnRRDivider.visibility = View.VISIBLE
            }

            2 -> {
                // 底部-最右邊
                toolbarContainer?.visibility = View.VISIBLE
                toolbar.visibility = View.VISIBLE
                toolbarBlock.visibility = View.VISIBLE
                layoutParams.width = ViewGroup.LayoutParams.MATCH_PARENT
                layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT
                btnLL.visibility = View.VISIBLE
                btnLLDivider.visibility = View.VISIBLE
            }

            3 -> {
                // 浮動
                // 去除 原本工具列
                toolbarContainer?.visibility = View.GONE
                toolbar.visibility = View.GONE
                // 去除底部卡位用view
                toolbarBlock.visibility = View.GONE
                // 浮動工具列
                toolBarFloating.visibility = View.VISIBLE
                // button setting
                toolBarFloating.setOnClickListenerSetting(replyListener)
                toolBarFloating.setTextSetting(getContextString(R.string.reply))
                // button 1
                toolBarFloating.setOnClickListener1(pageUpListener)
                toolBarFloating.setOnLongClickListener1(pageTopListener)
                toolBarFloating.setText1(getContextString(R.string.prev_article))
                // button 2
                toolBarFloating.setOnClickListener2(pageDownListener)
                toolBarFloating.setOnLongClickListener2(pageBottomListener)
                toolBarFloating.setText2(getContextString(R.string.next_article))
            }

            else -> {
                // 底部-中間
                toolbarContainer?.visibility = View.VISIBLE
                toolbar.visibility = View.VISIBLE
                toolbarBlock.visibility = View.VISIBLE
                layoutParams.width = ViewGroup.LayoutParams.MATCH_PARENT
                layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT
            }
        }

        toolbar.layoutParams = layoutParams
    }

    /** 反轉按鈕順序  */
    fun changeToolbarOrder() {
        val toolbar = mainLayout.findViewById<LinearLayout>(R.id.toolbar)

        val choiceToolbarOrder = propertiesToolbarOrder
        if (choiceToolbarOrder == 1) {
            // 最左邊最右邊
            val btnLL = toolbar.findViewById<Button?>(R.id.BoardPageLLButton)
            val btnLLDivider = toolbar.findViewById<View>(R.id.toolbar_divider_0)
            val btnRR = toolbar.findViewById<Button?>(R.id.BoardPageRRButton)
            val btnRRDivider = toolbar.findViewById<View>(R.id.toolbar_divider_3)

            // 擷取中間的元素
            val allViews = ArrayList<View?>()
            for (i in toolbar.size - 3 downTo 2) {
                val view = toolbar.getChildAt(i)
                allViews.add(view)
            }

            // 清空
            toolbar.removeAllViews()

            // 插入
            toolbar.addView(btnLL)
            toolbar.addView(btnLLDivider)
            for (j in allViews.indices) {
                toolbar.addView(allViews[j])
            }
            toolbar.addView(btnRRDivider)
            toolbar.addView(btnRR)
        }
    }

    /** 第一次進入的提示訊息  */
    fun showNotification() {
        val showTopBottomFunction = getShowTopBottomButton()
        if (!showTopBottomFunction) {
            showLongToast(getContextString(R.string.notification_article_top_bottom_function))
            setShowTopBottomButton(true)
        }
    }

    // com.kota.asFramework.pageController.ASViewController
    override fun onPageWillAppear() {
        reloadViewMode()
    }

    // com.kota.asFramework.pageController.ASViewController
    override fun onPageDidDisappear() {
        telnetView = null
        super.onPageDidDisappear()
    }

    // com.kota.asFramework.pageController.ASViewController
    override fun onBackPressed(): Boolean {
        navigationController.popViewController()
        PageContainer.instance!!.cleanArticlePage()
        return true
    }

    /** PC 模式：上下捲動文章內容 (direction: -1 往上捲一頁, +1 往下捲一頁) */
    private fun scrollArticlePage(direction: Int): Boolean {
        if (propertiesArticleViewMode == ArticleViewMode.Companion.MODE_TEXT) {
            val listView = mainLayout.findViewById<ASListView?>(R.id.Article_contentList) ?: return false
            val delta = (listView.height * 0.85f).toInt().coerceAtLeast(100) * direction
            listView.smoothScrollBy(delta, 150)
            return true
        } else {
            val scrollView = mainLayout.findViewById<ASScrollView?>(R.id.Article_contentTelnetViewBlock) ?: return false
            val delta = (scrollView.height * 0.85f).toInt().coerceAtLeast(100) * direction
            scrollView.scrollByClamped(0, delta)
            return true
        }
    }

    override fun getPcShortcutHelpTitle(): String = "鍵盤操作說明 - 文章閱讀"

    override fun getPcShortcutHelp(): List<Pair<String, String>> = listOf(
        "[ / ↑ / - / <" to "同主題上一篇",
        "] / ↓ / + / >" to "同主題下一篇",
        "= / \\" to "同主題最前篇",
        ";" to "同主題最後篇",
        "PgUp" to "內文往上捲動一頁",
        "PgDn / 空白鍵" to "內文往下捲動一頁",
        "g" to "寫得好！（推薦文章）",
        "y" to "回應文章",
        "/ / ?" to "搜尋標題",
        "a / A" to "搜尋作者",
        "q / ← / Esc" to "返回看板列表",
        "F2" to "開啟文章選項選單",
        "Alt+1" to "推文",
        "Alt+2" to "切換文字／Telnet 模式",
        "Alt+3" to "開啟／隱藏工具列",
        "Alt+4" to "加入黑名單",
        "Alt+5" to "開啟連結",
        "Alt+6" to "轉寄至信箱",
        "Alt+7" to "載入全部圖片",
        "Alt+E / Alt+D" to "修改／刪除文章（限本人）"
    )

    /** PC 鍵盤：BBS 文章選讀與 App 選項選單熱鍵對應 */
    override fun onPcKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (event.isCtrlPressed || event.isMetaPressed) {
            return super.onPcKeyDown(keyCode, event)
        }

        // F2：開啟文章選項選單
        if (!event.isAltPressed && !event.isShiftPressed && event.repeatCount == 0 &&
            keyCode == android.view.KeyEvent.KEYCODE_F2
        ) {
            onMenuClicked()
            return true
        }

        // Alt 組合鍵：App 專屬文章選項功能
        if (event.isAltPressed && !event.isShiftPressed && event.repeatCount == 0) {
            return when (keyCode) {
                android.view.KeyEvent.KEYCODE_1,
                android.view.KeyEvent.KEYCODE_NUMPAD_1 -> {
                    onPushArticleButtonClicked()
                    true
                }
                android.view.KeyEvent.KEYCODE_2,
                android.view.KeyEvent.KEYCODE_NUMPAD_2 -> {
                    changeViewMode()
                    refreshExternalToolbar()
                    true
                }
                android.view.KeyEvent.KEYCODE_3,
                android.view.KeyEvent.KEYCODE_NUMPAD_3 -> {
                    onExternalToolbarClicked()
                    true
                }
                android.view.KeyEvent.KEYCODE_4,
                android.view.KeyEvent.KEYCODE_NUMPAD_4 -> {
                    onAddBlockListClicked()
                    true
                }
                android.view.KeyEvent.KEYCODE_5,
                android.view.KeyEvent.KEYCODE_NUMPAD_5 -> {
                    onOpenLinkClicked()
                    true
                }
                android.view.KeyEvent.KEYCODE_6,
                android.view.KeyEvent.KEYCODE_NUMPAD_6 -> {
                    boardMainPage?.funSendMail()
                    true
                }
                android.view.KeyEvent.KEYCODE_7,
                android.view.KeyEvent.KEYCODE_NUMPAD_7 -> {
                    onLoadAllImageClicked()
                    true
                }
                android.view.KeyEvent.KEYCODE_E -> {
                    val author = telnetArticle?.author?.lowercase(Locale.getDefault())
                    val logonUser = propertiesUsername.lowercase(Locale.getDefault())
                    if (author != null && author == logonUser) {
                        onEditButtonClicked()
                        true
                    } else false
                }
                android.view.KeyEvent.KEYCODE_D -> {
                    val author = telnetArticle?.author?.lowercase(Locale.getDefault())
                    val logonUser = propertiesUsername.lowercase(Locale.getDefault())
                    if (author != null && author == logonUser) {
                        onDeleteButtonClicked()
                        true
                    } else false
                }
                else -> false
            }
        }

        if (event.isAltPressed) return false

        // 捲動內文（允許長按連發）：PgUp 往上捲、PgDn / Space 往下捲
        when (keyCode) {
            android.view.KeyEvent.KEYCODE_PAGE_UP -> return scrollArticlePage(-1)
            android.view.KeyEvent.KEYCODE_PAGE_DOWN,
            android.view.KeyEvent.KEYCODE_SPACE -> return scrollArticlePage(1)
        }

        // 以下切換文章／功能指令不重複觸發
        if (event.repeatCount > 0) return true

        // Shift 組合鍵：< 上一篇、> / + 下一篇、? 搜尋標題、A 搜尋作者
        if (event.isShiftPressed) {
            return when (keyCode) {
                android.view.KeyEvent.KEYCODE_COMMA -> {
                    pageUpListener.onClick(null)
                    true
                }
                android.view.KeyEvent.KEYCODE_PERIOD,
                android.view.KeyEvent.KEYCODE_EQUALS -> {
                    pageDownListener.onClick(null)
                    true
                }
                android.view.KeyEvent.KEYCODE_SLASH -> {
                    boardMainPage?.showSearchArticleDialog()
                    true
                }
                android.view.KeyEvent.KEYCODE_A -> {
                    boardMainPage?.let { board ->
                        val dialog = com.kota.Bahamut.dialogs.DialogSearchArticle()
                        dialog.setListener(board)
                        dialog.focusAuthorOnShow()
                        dialog.show()
                        true
                    } ?: false
                }
                else -> false
            }
        }

        return when (keyCode) {
            // (g) 寫得好!
            android.view.KeyEvent.KEYCODE_G -> {
                onGYButtonClicked()
                true
            }

            // (y) 回應
            android.view.KeyEvent.KEYCODE_Y -> {
                replyListener.onClick(null)
                true
            }

            // ([)(↑)(-) 上一篇（同主題上一篇）
            android.view.KeyEvent.KEYCODE_LEFT_BRACKET,
            android.view.KeyEvent.KEYCODE_DPAD_UP,
            android.view.KeyEvent.KEYCODE_MINUS,
            android.view.KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> {
                pageUpListener.onClick(null)
                true
            }

            // (])(↓)(+) 下一篇（同主題下一篇）
            android.view.KeyEvent.KEYCODE_RIGHT_BRACKET,
            android.view.KeyEvent.KEYCODE_DPAD_DOWN,
            android.view.KeyEvent.KEYCODE_PLUS,
            android.view.KeyEvent.KEYCODE_NUMPAD_ADD -> {
                pageDownListener.onClick(null)
                true
            }

            // (=)(\) 同主題最前篇
            android.view.KeyEvent.KEYCODE_EQUALS,
            android.view.KeyEvent.KEYCODE_BACKSLASH -> {
                moveToTopArticle()
                true
            }

            // (;) 同主題最後篇
            android.view.KeyEvent.KEYCODE_SEMICOLON -> {
                moveToBottomArticle()
                true
            }

            // (/) 搜尋標題
            android.view.KeyEvent.KEYCODE_SLASH -> {
                boardMainPage?.showSearchArticleDialog()
                true
            }

            // (a) 搜尋作者
            android.view.KeyEvent.KEYCODE_A -> {
                boardMainPage?.let { board ->
                    val dialog = com.kota.Bahamut.dialogs.DialogSearchArticle()
                    dialog.setListener(board)
                    dialog.focusAuthorOnShow()
                    dialog.show()
                    true
                } ?: false
            }

            // (q)(←)(Esc) 返回看板
            android.view.KeyEvent.KEYCODE_Q,
            android.view.KeyEvent.KEYCODE_DPAD_LEFT,
            android.view.KeyEvent.KEYCODE_ESCAPE -> onBackPressed()

            else -> super.onPcKeyDown(keyCode, event)
        }
    }

    // com.kota.asFramework.pageController.ASViewController
    override fun onMenuButtonClicked(): Boolean {
        onMenuClicked()
        return true
    }

    fun onMenuClicked() {
        if (telnetArticle != null) {
            val author = telnetArticle!!.author.lowercase(Locale.getDefault())
            val logonUser = propertiesUsername.lowercase(Locale.getDefault())
            val extToolbarEnable = propertiesExternalToolbarEnable
            val externalToolbarEnableTitle =
                if (extToolbarEnable) getContextString(R.string.hide_toolbar) else getContextString(
                    R.string.open_toolbar
                )
            ASListDialog.createDialog()
                .addItem(getContextString(R.string.do_gy))
                .addItem(getContextString(R.string.do_push))
                .addItem(getContextString(R.string.change_mode))
                .addItem(if (author == logonUser) getContextString(R.string.edit_article) else null)
                .addItem(if (author == logonUser) getContextString(R.string.delete_article) else null, true)
                .addItem(externalToolbarEnableTitle)
                .addItem(getContextString(R.string.insert) + getContextString(R.string.system_setting_page_chapter_blocklist))
                .addItem(getContextString(R.string.open_url))
                .addItem(getContextString(R.string.board_page_item_long_click_1))
                .addItem(getContextString(R.string.board_page_item_load_all_image))
                .setListener(object : ASListDialogItemClickListener {
                    // com.kota.asFramework.dialog.ASListDialogItemClickListener
                    override fun onListDialogItemClicked(
                        paramASListDialog: ASListDialog?,
                        index: Int,
                        title: String?
                    ) {
                        when (index) {
                            0 -> onGYButtonClicked()
                            1 -> onPushArticleButtonClicked()
                            2 -> {
                                changeViewMode()
                                refreshExternalToolbar()
                            }

                            3 -> onEditButtonClicked()
                            4 -> onDeleteButtonClicked()
                            5 -> onExternalToolbarClicked()
                            6 -> onAddBlockListClicked()
                            7 -> onOpenLinkClicked()
                            8 -> boardMainPage?.funSendMail()
                            9 -> onLoadAllImageClicked()
                            else -> {}
                        }
                    }

                    // com.kota.asFramework.dialog.ASListDialogItemClickListener
                    override fun onListDialogItemLongClicked(
                        paramASListDialog: ASListDialog?,
                        index: Int,
                        title: String?
                    ): Boolean {
                        return true
                    }
                }).scheduleDismissOnPageDisappear(this).show()
        }
    }

    /** 載入全部圖片  */
    fun onLoadAllImageClicked() {
        val listView = mainLayout.findViewById<ASListView>(R.id.Article_contentList)
        val childCount = listView.size
        for (childIndex in 0..<childCount) {
            val view = listView.getChildAt(childIndex)
            if (view.javaClass == ArticlePageTextItemView::class.java) {
                val firstLLayout = (view as ArticlePageTextItemView).getChildAt(0) as LinearLayout
                val secondLLayout = firstLLayout.getChildAt(0) as LinearLayout
                val childCount2 = secondLLayout.childCount
                for (childIndex2 in 0..<childCount2) {
                    val view1 = secondLLayout.getChildAt(childIndex2)
                    if (view1.javaClass == ThumbnailItemView::class.java) {
                        (view1 as ThumbnailItemView).prepareLoadImage()
                    }
                }
            }
        }
    }

    /** 變更telnetView大小  */
    fun reloadTelnetLayout() {
        val textWidth = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            20.0f,
            context!!.resources.displayMetrics
        ).toInt()
        var telnetViewWidth = (textWidth / 2) * 80
        val screenWidth: Int = if (navigationController.currentOrientation == 2) {
            navigationController.screenHeight
        } else {
            navigationController.screenWidth
        }
        if (telnetViewWidth <= screenWidth) {
            telnetViewWidth = -1
            isFullScreen = true
        } else {
            isFullScreen = false
        }
        val layoutParams = telnetView!!.layoutParams!!
        layoutParams.width = telnetViewWidth
        layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT
        telnetView?.layoutParams = layoutParams
    }

    fun moveToTopArticle() {
        if (TelnetClient.myInstance!!.telnetConnector!!.isConnecting && boardMainPage != null) {
            boardMainPage?.loadTheSameTitleTop()
        } else {
            showConnectionClosedToast()
        }
    }

    fun moveToBottomArticle() {
        if (TelnetClient.myInstance!!.telnetConnector!!.isConnecting && boardMainPage != null) {
            boardMainPage?.loadTheSameTitleBottom()
        } else {
            showConnectionClosedToast()
        }
    }

    fun showConnectionClosedToast() {
        showShortToast("連線已中斷")
    }

    /** 推薦  */
    fun onGYButtonClicked() {
        if (boardMainPage != null) {
            boardMainPage?.goodLoadingArticle()
        }
    }

    /** 推文  */
    fun onPushArticleButtonClicked() {
        if (boardMainPage != null) {
            boardMainPage?.pushArticle()
        }
    }

    /** 刪除文章  */
    fun onDeleteButtonClicked() {
        if (telnetArticle != null && boardMainPage != null) {
            val itemNumber = telnetArticle!!.articleNumber
            ASAlertDialog.createDialog()
                .setTitle(getContextString(R.string.delete))
                .setMessage(getContextString(R.string.del_this_article))
                .addButton(getContextString(R.string.cancel))
                .addButton(getContextString(R.string.delete))
                .setListener { aDialog: ASAlertDialog?, index: Int ->
                    if (index == 1) {
                        val command: TelnetCommand = BahamutCommandDeleteArticle(itemNumber)
                        boardMainPage?.pushCommand(command)
                        onBackPressed()
                    }
                }.scheduleDismissOnPageDisappear(this).show()
        }
    }

    /** 回覆文章  */
    var replyListener: View.OnClickListener = View.OnClickListener { v: View? ->
        if (TelnetClient.myInstance!!.telnetConnector!!.isConnecting) {
            if (telnetArticle != null) {
                val page = PageContainer.instance!!.postArticlePage
                val replyTitle = telnetArticle!!.generateReplyTitle()
                val replyContent = telnetArticle!!.generateReplyContent()
                page.setBoardPage(boardMainPage)
                page.setOperationMode(PostArticlePage.OperationMode.Reply)
                page.setArticleNumber(telnetArticle!!.articleNumber.toString())
                page.setPostTitle(replyTitle)
                page.setPostContent(replyContent + "\n\n\n")
                page.setListener(boardMainPage)
                page.setHeaderHidden(true)
                page.setTelnetArticle(telnetArticle)
                navigationController.pushViewController(page)
                return@OnClickListener
            }
            return@OnClickListener
        }
        showConnectionClosedToast()
    }

    /** 修改文章  */
    fun onEditButtonClicked() {
        val isBoard = boardMainPage?.pageType == BahamutPage.BAHAMUT_BOARD // 是否為看板內文章

        // 只有在看板內文章才能直接修改
        if (isBoard && telnetArticle != null) {
            val page = PageContainer.instance!!.postArticlePage
            val editTitle = telnetArticle!!.generateEditTitle()
            val editContent = telnetArticle!!.generateEditContent()
            val editFormat = telnetArticle!!.generateEditFormat()
            page.setBoardPage(boardMainPage)
            page.setArticleNumber(telnetArticle!!.articleNumber.toString())
            page.setOperationMode(PostArticlePage.OperationMode.Edit)
            page.setPostTitle(editTitle)
            page.setPostContent(editContent)
            page.setEditFormat(editFormat)
            page.setListener(boardMainPage)
            page.setHeaderHidden(true)
            page.setTelnetArticle(telnetArticle)
            navigationController.pushViewController(page)
        } else {
            // 透過 t 取得文章編號
            // 從 boardMainPage 判斷是否為最後一篇文章
            val selectedIndex = boardMainPage?.selectedIndex ?: 0
            var isFirstInPage = selectedIndex%20 == 1
            // 如果串接只有一行, 就不適用例外1
            val totalLength = boardMainPage?.getItemSize() ?: 0
            if (totalLength == 1) isFirstInPage = false
            boardMainPage?.pushCommand(BahamutCommandLocateArticle(telnetArticle, isFirstInPage))
        }
    }

    /** 切換 text <-> telnet  */
    fun changeViewMode() {
        exchangeArticleViewMode()
        reloadViewMode()
    }

    fun reloadViewMode() {
        val textContentView = mainLayout.findViewById<ViewGroup?>(R.id.Article_TextContentView)
        val telnetViewBlock =
            mainLayout.findViewById<ASScrollView?>(R.id.Article_contentTelnetViewBlock)
        // 文字模式
        if (propertiesArticleViewMode == ArticleViewMode.Companion.MODE_TEXT) {
            if (textContentView != null) {
                textContentView.visibility = View.VISIBLE
            }
            if (telnetViewBlock != null) {
                telnetViewBlock.visibility = View.GONE
                return
            }
            return
        }

        // telnet模式
        if (textContentView != null) {
            textContentView.visibility = View.GONE
        }
        if (telnetViewBlock != null) {
            telnetViewBlock.visibility = View.VISIBLE
            telnetViewBlock.invalidate()
        }
    }

    // com.kota.asFramework.pageController.ASViewController
    override fun onReceivedGestureRight(): Boolean {
        if (propertiesArticleViewMode == ArticleViewMode.Companion.MODE_TEXT || isFullScreen) {
            if (propertiesGestureOnBoardEnable) onBackPressed()
            return true
        }
        return true
    }

    override val isKeepOnOffline: Boolean
        get() = true

    fun onExternalToolbarClicked() {
        val enable = propertiesExternalToolbarEnable
        propertiesExternalToolbarEnable = !enable
        refreshExternalToolbar()
    }

    fun refreshExternalToolbar() {
        var enable = propertiesExternalToolbarEnable
        val articleMode = propertiesArticleViewMode
        if (articleMode == ArticleViewMode.Companion.MODE_TELNET) {
            enable = true
        }

        val toolbarView = mainLayout.findViewById<View>(R.id.ext_toolbar)
        if (toolbarView != null) {
            toolbarView.visibility = if (enable) View.VISIBLE else View.GONE
        }
    }

    fun onOpenLinkClicked() {
        if (telnetArticle != null) {
            // 擷取文章內的所有連結
            val textView = TextView(context)
            textView.text = telnetArticle!!.fullText
            Linkify.addLinks(textView, Linkify.WEB_URLS)

            val urls = textView.urls
            if (urls.size == 0) {
                showShortToast(getContextString(R.string.no_url))
                return
            }
            val listDialog = ASListDialog.createDialog()
            for (url in urls) {
                listDialog.addItem(url.url)
            }
            listDialog.setListener(object : ASListDialogItemClickListener {
                // com.kota.asFramework.dialog.ASListDialogItemClickListener
                override fun onListDialogItemLongClicked(
                    paramASListDialog: ASListDialog?,
                    index: Int,
                    title: String?
                ): Boolean {
                    return true
                }

                // com.kota.asFramework.dialog.ASListDialogItemClickListener
                override fun onListDialogItemClicked(
                    paramASListDialog: ASListDialog?,
                    index: Int,
                    title: String?
                ) {
                    val url2 = urls[index].url
                    val intent = Intent(Intent.ACTION_VIEW, url2.toUri())
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    startActivity(intent)
                }
            })
            listDialog.show()
        }
    }

    /** 加入黑名單  */
    fun onAddBlockListClicked() {
        val article = telnetArticle
        if (article != null) {
            val buffer: MutableSet<String> = HashSet()
            // 作者黑名單
            buffer.add(article.author)
            // 內文黑名單
            val len = article.itemSize
            for (i in 0..<len) {
                val item = article.getItem(i)
                val author = item?.author
                if (author != null && !isBlockListContains(author)) {
                    buffer.add(author)
                }
            }
            if (buffer.isEmpty()) {
                showShortToast("無可加入黑名單的ID")
                return
            }
            val names = buffer.toTypedArray<String>()
            ASListDialog.createDialog().addItems(names)
                .setListener(object : ASListDialogItemClickListener {
                    // com.kota.asFramework.dialog.ASListDialogItemClickListener
                    override fun onListDialogItemLongClicked(
                        paramASListDialog: ASListDialog?,
                        index: Int,
                        title: String?
                    ): Boolean {
                        return true
                    }

                    // com.kota.asFramework.dialog.ASListDialogItemClickListener
                    override fun onListDialogItemClicked(
                        paramASListDialog: ASListDialog?,
                        index: Int,
                        title: String?
                    ) {
                        onBlockButtonClicked(names[index])
                    }
                }).show()
        }
    }

    fun onBlockButtonClicked(aBlockName: String) {
        ASAlertDialog.createDialog()
            .setTitle("加入黑名單")
            .setMessage("是否要將\"$aBlockName\"加入黑名單?")
            .addButton("取消")
            .addButton("加入")
            .setListener { aDialog: ASAlertDialog?, index: Int ->
                if (index == 1) {
                    val newList: MutableList<String> = blockList
                    if (newList.contains(aBlockName)) {
                        showShortToast(getContextString(R.string.already_have_item))
                    } else {
                        newList.add(aBlockName)
                    }

                    blockList = newList

                    if (propertiesBlockListEnable) {
                        if (aBlockName == telnetArticle!!.author) {
                            onBackPressed()
                        } else {
                            listAdapter.notifyDataSetChanged()
                        }
                    }
                }
            }.scheduleDismissOnPageDisappear(this).show()
    }

    /** 給其他頁面託付使用  */
    fun setBoardPage(aBoardMainPage: BoardMainPage) {
        boardMainPage = aBoardMainPage
    }

    /** PC 模式：由看板列表直接按 E/T 觸發，文章載入完成後自動開啟編輯頁 */
    var pendingEditOnLoad: Boolean = false

    override fun clear() {
        pendingEditOnLoad = false
        ASCoroutine.ensureMainThread {
            ThumbnailItemView.clearManualLoadedUrls()
            telnetArticle?.clear()
            telnetArticle = null
            listAdapter.notifyDataSetChanged()
        }
        super.clear()
    }

    /** 給其他網頁顯示文章使用  */
    fun setArticle(aArticle: TelnetArticle): Boolean {
        ThumbnailItemView.clearManualLoadedUrls()
        var isSuccess = true
        telnetArticle = aArticle

        if (telnetArticle != null) {
            val boardName = boardMainPage?.listName!!
            // 加入歷史紀錄
            val store = TempSettings.bookmarkStore
            if (store != null) {
                val bookmarkList = store.getBookmarkList(boardName)
                bookmarkList.addHistoryBookmark(telnetArticle!!.title)
                store.store(triggerDebounce = false)
            }

            // 關係到 telnetView
            telnetView!!.frame = telnetArticle!!.frame!!

            reloadTelnetLayout()
            val telnetContentView =
                mainLayout.findViewById<ASScrollView?>(R.id.Article_contentTelnetViewBlock)
            telnetContentView?.scrollTo(0, 0)
            listAdapter.notifyDataSetChanged()
        }
        dismissProcessingDialog()

        if (pendingEditOnLoad) {
            pendingEditOnLoad = false
            onEditButtonClicked()
            return true
        }

        // 檢查是否有從串接頁編輯文章的任務
        isSuccess = verifyAndEditFromLinked(aArticle)
        return isSuccess
    }

    /**
     * 驗證從串接頁編輯文章的任務
     *
     * 當從 LinkPage/SearchPage 觸發編輯時，驗證文章特徵是否一致。
     * 若一致則進入編輯模式，否則根據狀態嘗試搜尋或提示失敗。
     *
     * @param article 當前文章
     */
    private fun verifyAndEditFromLinked(article: TelnetArticle): Boolean {
        val state = TempSettings.editFromLinkedState ?: return true
        if (state.step != EditFromLinkedStep.READING_ARTICLE &&
            state.step != EditFromLinkedStep.SEARCH_NEXT &&
            state.step != EditFromLinkedStep.SEARCH_PREV) {
            return true
        }

        if (state.matchesTarget(article)) {
            // 特徵一致，進入編輯
            state.step = EditFromLinkedStep.DONE
            TempSettings.editFromLinkedState = null
            onEditButtonClicked()
        } else {
            // 特徵不一致
            state.retryCount++
            state.step = EditFromLinkedStep.FAILED
            TempSettings.editFromLinkedState = null
            showShortToast("找不到文章")
            onBackPressed()
            return false
        }
        return true
    }

    /** 給 state handler 更改讀取進度  */
    @SuppressLint("SetTextI18n")
    fun changeLoadingPercentage(percentage: String?) {
        showProcessingDialog(getContextString(R.string.loading_) + "\n" + percentage)
    }

    /** 查詢勇者  */
    fun ctrlQUser(fromStrings: Vector<String>) {
        try {
            ASCoroutine.ensureMainThread {
                val dialogQueryHero = DialogQueryHero()
                dialogQueryHero.show()
                dialogQueryHero.getData(fromStrings)
            }
        } catch (e: Exception) {
            Log.e(javaClass.simpleName, (if (e.message != null) e.message else "")!!)
        }
    }
}
