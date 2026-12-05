package com.kota.Bahamut.pages.essencePage

import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.RelativeLayout
import com.kota.Bahamut.BahamutPage
import com.kota.Bahamut.PageContainer
import com.kota.Bahamut.R
import com.kota.Bahamut.listPage.TelnetListPage
import com.kota.Bahamut.listPage.TelnetListPageBlock
import com.kota.Bahamut.listPage.TelnetListPageItem
import com.kota.Bahamut.pages.boardPage.BoardHeaderView
import com.kota.Bahamut.pages.boardPage.BoardPageAction
import com.kota.Bahamut.pages.model.BoardEssencePageItem
import com.kota.Bahamut.pages.model.BoardEssencePageItemView
import com.kota.Bahamut.pages.model.BoardPageBlock
import com.kota.Bahamut.service.CommonFunctions
import com.kota.asFramework.pageController.ASNavigationController
import com.kota.asFramework.ui.ASListView
import com.kota.asFramework.ui.ASToast
import com.kota.telnet.TelnetClient
import com.kota.telnet.logic.ItemUtils
import com.kota.telnet.reference.TelnetKeyboard

class BoardEssencePage : TelnetListPage() {
    private lateinit var mainLayout:RelativeLayout
    private var myTitle: String = ""

    override val pageType: Int
        get() = BahamutPage.BAHAMUT_BOARD_ESSENCE

    override val pageLayout: Int
        get() =  R.layout.board_essence_page

    @Synchronized
    override fun onPageRefresh() {
        super.onPageRefresh()
        val headerView = findViewById(R.id.BoardPage_HeaderView) as BoardHeaderView
        headerView.setData("精華文章", myTitle, listName)
    }

    override val listType: Int
        get() = BoardPageAction.ESSENCE

    override fun getListIdFromListName(aName: String?): String {
        return "[Board][Essence]"
    }

    // 搜尋, 現在為不做事
    override fun onSearchButtonClicked(): Boolean {
        return true
    }
    override fun onBackPressed(): Boolean {
        clear()
        PageContainer.instance!!.popBoardEssencePage()
        navigationController.popViewController()
        TelnetClient.myInstance!!.sendKeyboardInputToServer(TelnetKeyboard.LEFT_ARROW, 1)
        return true
    }

    override fun getPcShortcutHelpTitle(): String = "鍵盤操作說明 - 精華區列表"

    override fun getPcShortcutHelp(): List<Pair<String, String>> = listOf(
        "p / ↑" to "上一個項目",
        "n / ↓" to "下一個項目",
        "P / PgUp" to "上一頁",
        "N / PgDn" to "下一頁",
        "Home" to "跳至最前頁",
        "End / $" to "跳至最後頁",
        "r / → / Enter" to "進入目錄／閱讀文章",
        "q / ← / Esc" to "返回上層"
    )

    /** PC 鍵盤：精華區列表熱鍵對應 */
    override fun onPcKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) {
            return super.onPcKeyDown(keyCode, event)
        }
        val asListView = listView as? ASListView

        if (event.isShiftPressed) {
            return when (keyCode) {
                android.view.KeyEvent.KEYCODE_P -> asListView?.movePcFocusPage(-1) ?: false
                android.view.KeyEvent.KEYCODE_N -> asListView?.movePcFocusPage(1) ?: false
                android.view.KeyEvent.KEYCODE_4 -> {
                    if (count > 0) {
                        setPcFocusTarget(count - 1)
                        moveToLastPosition()
                        true
                    } else false
                }
                else -> false
            }
        }

        return when (keyCode) {
            android.view.KeyEvent.KEYCODE_P,
            android.view.KeyEvent.KEYCODE_DPAD_UP -> asListView?.movePcFocusBy(-1) ?: false

            android.view.KeyEvent.KEYCODE_N,
            android.view.KeyEvent.KEYCODE_DPAD_DOWN -> asListView?.movePcFocusBy(1) ?: false

            android.view.KeyEvent.KEYCODE_PAGE_UP -> asListView?.movePcFocusPage(-1) ?: false
            android.view.KeyEvent.KEYCODE_PAGE_DOWN -> asListView?.movePcFocusPage(1) ?: false

            android.view.KeyEvent.KEYCODE_MOVE_HOME -> {
                if (count > 0) {
                    setPcFocusTarget(0)
                    moveToFirstPosition()
                    true
                } else false
            }

            android.view.KeyEvent.KEYCODE_MOVE_END -> {
                if (count > 0) {
                    setPcFocusTarget(count - 1)
                    moveToLastPosition()
                    true
                } else false
            }

            android.view.KeyEvent.KEYCODE_R,
            android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
            android.view.KeyEvent.KEYCODE_ENTER,
            android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
            android.view.KeyEvent.KEYCODE_DPAD_CENTER -> asListView?.activatePcFocusItem() ?: false

            android.view.KeyEvent.KEYCODE_Q,
            android.view.KeyEvent.KEYCODE_DPAD_LEFT,
            android.view.KeyEvent.KEYCODE_ESCAPE -> onBackPressed()

            else -> super.onPcKeyDown(keyCode, event)
        }
    }

    override val isAutoLoadEnable: Boolean
        get() = false

    override fun loadPage(): TelnetListPageBlock {
        return BoardEssencePageHandler.instance!!.load()
    }

    override fun recycleBlock(telnetListPageBlock: TelnetListPageBlock) {
        BoardPageBlock.recycle(telnetListPageBlock as BoardPageBlock)
    }

    // com.kota.Bahamut.ListPage.TelnetListPage
    override fun recycleItem(telnetListPageItem: TelnetListPageItem) {
        BoardEssencePageItem.recycle(telnetListPageItem as BoardEssencePageItem)
    }

    // com.kota.Bahamut.ListPage.TelnetListPage, android.widget.Adapter
    override fun getView(i: Int, view: View?, viewGroup: ViewGroup?): View {
        var view1 = view
        val itemIndex = i + 1
        val block = ItemUtils.getBlock(itemIndex)
        val boardEssencePageItem = getItem(i) as BoardEssencePageItem?
        if (boardEssencePageItem == null && currentBlock != block && !isLoadingBlock(itemIndex)) {
            loadBoardBlock(block)
        }
        if (view1 == null) {
            view1 = BoardEssencePageItemView(context)
            view1.layoutParams = AbsListView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val boardEssencePageItemView = view1 as BoardEssencePageItemView
        boardEssencePageItemView.setItem(boardEssencePageItem)
        boardEssencePageItemView.setNumber(itemIndex)
        return boardEssencePageItemView
    }

    override fun onPageDidLoad() {
        super.onPageDidLoad()

        mainLayout = findViewById(R.id.content_view) as RelativeLayout

        val aSListView = mainLayout.findViewById<ASListView>(R.id.BoardPageListView)
        aSListView.emptyView = mainLayout.findViewById(R.id.BoardPageListEmptyView)
        bindListView(aSListView)
        aSListView.onItemClickListener

        // 上一篇
        mainLayout.findViewById<View>(R.id.BoardPageFirstPageButton).setOnClickListener{
            moveToFirstPosition()
        }
        // 下一篇
        mainLayout.findViewById<View>(R.id.BoardPageLatestPageButton).setOnClickListener{
            moveToLastPosition()
        }
    }

    override fun isItemCanLoadAtIndex(index: Int): Boolean {
        val boardEssencePageItem = getItem(index) as BoardEssencePageItem
        return !boardEssencePageItem.isDeleted && boardEssencePageItem.isBBSClickable
    }

    // 點下文章
    override fun loadItemAtIndex(index: Int) {
        val item = getItem(index) as BoardEssencePageItem? ?: return
        if (!item.isBBSClickable) {
            ASToast.showShortToast("找沒有了耶...:(")
            return
        }

        if (item.isDirectory) {
            // 目錄

            // 如果現在最上層是article essence page, 表示是在內文按上一篇/下一篇
            val lastPage = ASNavigationController.currentController!!.viewControllers.lastElement()!!
            if (lastPage.pageType == BahamutPage.BAHAMUT_ARTICLE_ESSENCE) {
                ASToast.showShortToast("找沒有了耶...:(")
            } else {
                // 進入目錄
                PageContainer.instance!!.pushBoardEssencePage(listName, myTitle)
                navigationController.pushViewController(PageContainer.instance!!.boardEssencePage)
                super.loadItemAtIndex(index)
            }
        } else {
            // 文章
            val articleEssencePage = PageContainer.instance!!.getArticleEssencePage()
            articleEssencePage.setBoardEssencePage(this)
            articleEssencePage.clear()
            navigationController.pushViewController(articleEssencePage)
            super.loadItemAtIndex(index)
        }
    }

    //
    // com.kota.Bahamut.ListPage.TelnetListPage
    override fun isItemBlocked(aItem: TelnetListPageItem?): Boolean {
        return if (aItem != null) {
            val boardEssencePageItem = aItem as BoardEssencePageItem
            return !boardEssencePageItem.isBBSClickable
        } else
            false
    }

    override fun onReceivedGestureRight(): Boolean {
        onBackPressed()
        ASToast.showShortToast("返回")
        return true
    }

    fun setClassTitle(aTitle: String) {
        myTitle = aTitle
    }

    fun loadPreviousArticle() {
        val targetNumber = loadingItemNumber - 1
        if (targetNumber < 1) {
            ASToast.showShortToast(CommonFunctions.getContextString(R.string.already_to_top))
        } else {
            loadItemAtNumber(targetNumber)
        }
    }

    fun loadNextArticle() {
        val targetIndex = loadingItemNumber + 1
        if (targetIndex > getItemSize()) {
            ASToast.showShortToast(CommonFunctions.getContextString(R.string.already_to_bottom))
        } else {
            loadItemAtNumber(targetIndex)
        }
    }
}
