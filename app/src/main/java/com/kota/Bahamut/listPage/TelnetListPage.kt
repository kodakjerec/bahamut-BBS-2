package com.kota.Bahamut.listPage

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.database.DataSetObservable
import android.database.DataSetObserver
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.AdapterView.OnItemClickListener
import android.widget.AdapterView.OnItemLongClickListener
import android.widget.ListAdapter
import android.widget.ListView
import com.kota.Bahamut.R
import com.kota.Bahamut.command.BahamutCommandLoadArticle
import com.kota.Bahamut.command.BahamutCommandLoadBlock
import com.kota.Bahamut.command.BahamutCommandLoadLastBlock
import com.kota.Bahamut.command.BahamutCommandMoveToLastBlock
import com.kota.Bahamut.command.TelnetCommand
import com.kota.Bahamut.pages.boardPage.BoardMainPage
import com.kota.Bahamut.pages.boardPage.BoardPageAction
import com.kota.Bahamut.service.CommonFunctions.getContextString
import com.kota.Bahamut.service.TempSettings
import com.kota.asFramework.dialog.ASProcessingDialog.Companion.dismissProcessingDialog
import com.kota.asFramework.dialog.ASProcessingDialog.Companion.showProcessingDialog
import com.kota.asFramework.thread.ASCoroutine
import com.kota.telnet.logic.ItemUtils
import com.kota.telnetUI.TelnetPage
import java.util.Arrays
import java.util.Stack
import java.util.Vector

abstract class TelnetListPage : TelnetPage(), ListAdapter, OnItemClickListener,
    OnItemLongClickListener {

    private val operationCommandStack = Vector<TelnetCommand>()
    private val loadCommandStack = Stack<TelnetCommand?>()
    private var executingCommand: TelnetCommand? = null
    private val pagePreloadCommand = BooleanArray(1)
    private val pageRefreshCommand = BooleanArray(2)
    open var listName: String = ""
    var listView: ListView? = null
    fun bindListView(aListView: ListView) {
        listView = aListView
        if (listView != null) {
            listView!!.onItemClickListener = this
            listView!!.onItemLongClickListener = this
            listView!!.adapter = this
            (listView as? com.kota.asFramework.ui.ASListView)?.let {
                it.pcFocusEnabled = true
                it.pcFocusListener = { position -> pcFocusPosition = position }
            }
        }
    }

    /** PC 模式：最後焦點 (上次瀏覽) 的項目位置，-1 代表無紀錄 */
    var pcFocusPosition: Int = -1
        private set

    /** 指定下次要聚焦的項目 (例如以搜尋/選擇文章編號指定) */
    fun setPcFocusTarget(position: Int) {
        pcFocusPosition = position
    }

    private val pcFocusRunnable = Runnable { applyPcFocus() }

    /** PC 模式：稍後 (等列表捲動/載入穩定) 將焦點放到列表上 */
    fun schedulePcFocus() {
        if (!com.kota.Bahamut.PcModeDetector.isPcMode) return
        val anchor = pcFocusAnchor() ?: return
        anchor.removeCallbacks(pcFocusRunnable)
        anchor.postDelayed(pcFocusRunnable, 250L)
    }

    /** PC 模式：用來排程焦點工作的 View (ListView 或 RecyclerView) */
    protected open fun pcFocusAnchor(): View? = listView

    /**
     * 有紀錄且在畫面上 -> 聚焦該項目；否則聚焦畫面列表中間。
     */
    protected open fun applyPcFocus() {
        val lv = listView as? com.kota.asFramework.ui.ASListView ?: return
        if (!lv.isShown || lv.count == 0 || lv.childCount == 0) return
        val first = lv.firstVisiblePosition
        val last = lv.lastVisiblePosition
        val target = pcFocusPosition
        val position = if (target in first..last) target else lv.visibleCenterPosition()
        if (position < 0) return
        lv.setPcFocus(position)
        lv.requestFocus()
    }

    override fun onPageDidAppear() {
        super.onPageDidAppear()
        schedulePcFocus()
    }
    private var isListLoaded = false // 是否已經載入過列表
    private var lastLoadTime: Long = 0
    private var lastSendTime: Long = 0
    private var listCount: Int = 0 // UI 執行緒讀取用（有同步保護）
    private var itemSize: Int = 0 // 背景執行緒更新用
    private val countLock = Any() // 在類別最上方加入同步鎖物件
    var selectedIndex: Int = 0
        private set
    var currentBlock: Int = 0
        private set
    var lastLoadItemIndex: Int = 0
        private set
    var isInitialed = false
    private var isManualLoadPending = false

    @SuppressLint("UseSparseArrays")
    private val blockList: MutableMap<Int?, TelnetListPageBlock?> =
        HashMap()
    private val mDataSetObservable = DataSetObservable()

    // android.widget.Adapter
    abstract override fun getView(i: Int, view: View?, viewGroup: ViewGroup?): View?

    abstract val isAutoLoadEnable: Boolean

    abstract fun loadPage(): TelnetListPageBlock?

    /** 回收block */
    abstract fun recycleBlock(telnetListPageBlock: TelnetListPageBlock)

    /** 回收item */
    abstract fun recycleItem(telnetListPageItem: TelnetListPageItem)

    // android.widget.Adapter
    override fun registerDataSetObserver(observer: DataSetObserver?) {
        mDataSetObservable.registerObserver(observer)
    }

    // android.widget.Adapter
    override fun unregisterDataSetObserver(observer: DataSetObserver?) {
        mDataSetObservable.unregisterObserver(observer)
    }

    /** 自動加載執行緒 */
    private var autoLoadJob: ASCoroutine? = null

    fun setManualLoadPage() {
        isManualLoadPending = true
    }

    // com.kota.telnetUI.TelnetPage, com.kota.asFramework.pageController.ASViewController
    override fun onPageDidUnload() {
        stopAutoLoad()
        autoLoadJob?.cancel() // 清理协程作用域
        super.onPageDidUnload()
    }

    override fun onPageDidRemoveFromNavigationController() {
        isInitialed = false
        cleanAllItem()
        stopAutoLoad()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        listView?.invalidateViews()
        safeNotifyDataSetChanged()
    }

    /** android.widget.Adapter
     * 安全的在主執行緒中更新列表
     */
    open fun safeNotifyDataSetChanged() {
        ASCoroutine.ensureMainThread {
            mDataSetObservable.notifyChanged()

            // 如果 ListView 還沒設定 adapter，則手動刷新視圖
            if (listView?.adapter == null) {
                listView?.invalidateViews()
            }
        }
    }

    val loadingItemNumber: Int
        get() = this.lastLoadItemIndex + 1

    fun isItemLoadingByNumber(number: Int): Boolean {
        return number == this.loadingItemNumber
    }

    open fun isItemCanLoadAtIndex(index: Int): Boolean {
        return true
    }

    fun loadItemAtNumber(number: Int) {
        loadItemAtIndex(number - 1)
    }

    open fun loadItemAtIndex(index: Int) {
        if (isItemCanLoadAtIndex(index)) {
            this.lastLoadItemIndex = index
            val command: TelnetCommand = BahamutCommandLoadArticle(index + 1)
            pushCommand(command)
        }
    }

    override fun onPageWillAppear() {
        loadListState()
        startAutoLoad()
    }

    override fun onPageWillDisappear() {
        stopAutoLoad()
    }

    override fun onPageDidDisappear() {
        saveListState()
    }

    fun pushRefreshCommand(aCommand: Int) {
        pageRefreshCommand[aCommand] = true
    }

    fun pushPreloadCommand(aCommand: Int) {
        pagePreloadCommand[aCommand] = true
    }

    override val pageType: Int
        get() = 0

    override fun clear() {
        cleanCommand()
        cleanAllItem()
        isListLoaded = false
        this.selectedIndex = 0
        this.currentBlock = 0
        synchronized(countLock) {
            this.listCount = 0
            this.itemSize = 0
        }
        lastLoadTime = 0L
        lastSendTime = 0L
        listName = ""
        pcFocusPosition = -1
    }

    open fun setListViewSelection(selection: Int) {
        ASCoroutine.ensureMainThread {
            if (this@TelnetListPage.listView != null) {
                if (selection == -1) {
                    this@TelnetListPage.listView?.setSelection(this@TelnetListPage.count - 1)
                } else {
                    this@TelnetListPage.listView?.setSelection(selection)
                }
                schedulePcFocus()
            }
        }
    }

    open fun setListViewSelectionFromTop(selection: Int, top: Int) {
        if (listView != null) {
            if (selection == -1) {
                listView?.setSelection(count - 1)
            } else {
                listView?.setSelectionFromTop(selection, top)
            }
        }
    }

    override fun onPageDidLoad() {
        loadCommandStack.setSize(2)
        isLoaded = true
    }

    override val pageLayout: Int
        get() = 0

    override fun onPagePreload(): Boolean {
        val pageData = loadPage()
        if (!isInitialed) {
            pushPreloadCommand(0)
            isInitialed = true
        }
        if (pageData == null) return false
        executeCommandFinished(pageData)
        insertPageData(pageData)
        executePreloadCommand()
        executeCommand()
        return true
    }

    override fun onPageRefresh() {
        synchronized (countLock) {
            listCount = itemSize
            if (listView != null) {
                mDataSetObservable.notifyChanged()
                if (!isListLoaded) {
                    isListLoaded = true
                    setListViewSelection(count - 1)
                }
            }
        }
        executeRefreshCommand()
    }

    private fun executeRefreshCommand() {
        if (pageRefreshCommand[0]) {
            setListViewSelection(0)
        }
        if (pageRefreshCommand[1]) {
            setListViewSelection(this.listCount - 1)
        }
        cleanRefreshCommand()
    }

    private fun cleanRefreshCommand() {
        Arrays.fill(pageRefreshCommand, false)
    }

    private fun executePreloadCommand() {
        if (pagePreloadCommand[0]) {
            loadLastBlock()
        }
        cleanPreloadCommand()
    }

    private fun cleanPreloadCommand() {
        Arrays.fill(pagePreloadCommand, false)
    }

    private fun removeBlock(key: Int) {
        var item: TelnetListPageItem? = null
        val block = blockList.remove(key)
        if (block != null) {
            var i = 0
            while (i < 20 && (block.getItem(i).also { item = it }) != null) {
                item!!.clear()
                recycleItem(item)
                i++
            }
            block.clear()
            recycleBlock(block)
        }
    }

    /** 插入頁面資料並更新列表狀態 */
    private fun insertPageData(telnetListPageBlock: TelnetListPageBlock) {
        val blockIndex = getBlockIndex(telnetListPageBlock.minimumItemNumber - 1)
        synchronized(blockList) {
            setBlock(blockIndex, telnetListPageBlock)
            val firstBlockIndex = this.firstVisibleBlockIndex
            val lastBlockIndex = this.lastVisibleBlockIndex
            if (firstBlockIndex != 0 && lastBlockIndex != 0 && firstBlockIndex >= 0 && lastBlockIndex >= 0) {
                val keys: MutableSet<Int?> = HashSet(blockList.keys)
                for (key in keys) {
                    if (key != null && key != blockIndex && (key > lastBlockIndex + 3 || key < firstBlockIndex - 3)) {
                        removeBlock(key)
                    }
                }
            }
        }
        if (telnetListPageBlock.selectedItemNumber > 0) {
            this.selectedIndex = telnetListPageBlock.selectedItemNumber
            this.currentBlock = ItemUtils.getBlock(this.selectedIndex)
        }
        if (telnetListPageBlock.maximumItemNumber > 0) {
            if (this.itemSize == 0 || telnetListPageBlock.maximumItemNumber > this.itemSize || blockList.size <= 1) {
                this.itemSize = telnetListPageBlock.maximumItemNumber
            }
        }
    }

    open val firstVisibleBlockIndex: Int
        get() {
            if (listView == null) {
                return -1
            }
            return getBlockIndex(listView?.firstVisiblePosition!!)
        }

    open val lastVisibleBlockIndex: Int
        get() {
            if (listView == null) {
                return -1
            }
            return getBlockIndex(listView?.lastVisiblePosition!!)
        }

    /** 開始自動加載最後頁 */
    private fun startAutoLoad() {
        if (!isAutoLoadEnable) return

        autoLoadJob?.cancel() // 取消之前的任务
        autoLoadJob = object : ASCoroutine() {
            override suspend fun run() {
                postDelayed(10000L) // 初始延迟

                try {
                    val currentTime = System.currentTimeMillis()
                    val totalOffset = currentTime - lastLoadTime
                    val spanOffset = currentTime - lastSendTime

                    // 根據距離上次載入/送出時間決定是否要自動發送載入最後一個區塊的命令
                    // 規則：
                    // - 超過 15 分鐘 (900000ms)：若距離上次送出超過 1 分鐘則送出
                    // - 超過 3 分鐘 (180000ms)：若距離上次送出超過 30 秒則送出
                    // - 超過 10 秒，且自上次載入的時間大於自上次送出的時間，表示有可能需要更新（避免頻繁重複送出）
                    val shouldSend = when {
                        totalOffset > 900000 -> spanOffset > 60000
                        totalOffset > 180000 -> spanOffset > 30000
                        totalOffset > 10000 && totalOffset > spanOffset -> true
                        else -> false
                    }

                    if (shouldSend || isManualLoadPending) {
                        loadLastBlock()
                        lastSendTime = currentTime
                        isManualLoadPending = false
                    }
                } catch (_: Exception) {
                    // 忽略錯誤
                } finally {
                    postDelayed(1000L) // 1秒间隔
                }
            }
        }
    }

    /** 停止自動加載最後頁 */
    private fun stopAutoLoad() {
        autoLoadJob?.cancel()
        autoLoadJob = null
    }

    fun popCommand(): TelnetCommand? {
        var command: TelnetCommand?
        command = null
        if (operationCommandStack.isNotEmpty()) {
            command = operationCommandStack.removeAt(0)
        } else if (!loadCommandStack.isEmpty()) {
            command = loadCommandStack.pop()
        }
        return command
    }

    fun rePushCommand(aCommand: TelnetCommand?) {
        if (aCommand != null) {
            if (!aCommand.isOperationCommand) {
                loadCommandStack.push(aCommand)
            } else {
                operationCommandStack.insertElementAt(aCommand, 0)
            }
        }
    }

    fun pushCommand(aCommand: TelnetCommand?) {
        pushCommand(aCommand, true)
    }

    fun pushCommand(aCommand: TelnetCommand?, executeNow: Boolean) {
        if (aCommand != null) {
            if (!aCommand.isOperationCommand) {
                loadCommandStack.push(aCommand)
            } else {
                operationCommandStack.add(aCommand)
            }
        }
        if (executeNow) {
            executeCommand()
        }
    }

    fun cleanCommand() {
        operationCommandStack.clear()
        loadCommandStack.clear()
        executingCommand = null
        cleanRefreshCommand()
        cleanPreloadCommand()
    }

    fun executeCommand() {
        if (executingCommand == null) {
            executingCommand = popCommand()
            if (executingCommand != null) {
                if (executingCommand?.recordTime!!) {
                    lastLoadTime = System.currentTimeMillis()
                }
                executingCommand?.execute(this)
                if (executingCommand?.isDone!!) {
                    executingCommand = null
                    executeCommand()
                }
            }
        }
    }

    fun executeCommandFinished(telnetListPageBlock: TelnetListPageBlock) {
        if (executingCommand != null) {
            executingCommand?.executeFinished(this, telnetListPageBlock)
            if (!executingCommand?.isDone!!) {
                rePushCommand(executingCommand)
            }
            executingCommand = null
        }
    }

    /** 檢查指定的文章編號是否正在載入中，通常用於在 UI 上顯示載入狀態 */
    fun isLoadingBlock(itemIndex: Int): Boolean {
        var result = false
        val currentCommand = executingCommand
        if (currentCommand != null && currentCommand.action == 0) {
            val loadBlockCommand = currentCommand as? BahamutCommandLoadBlock
            if (loadBlockCommand != null) {
                result = loadBlockCommand.containsArticle(itemIndex)
            }
        }
        if (!result) {
            val commands = loadCommandStack.toTypedArray()
            for (command in commands) {
                if (command != null && command.action == 0) {
                    val loadBlockCommand2 = command as? BahamutCommandLoadBlock
                    if (loadBlockCommand2 != null && loadBlockCommand2.containsArticle(itemIndex)) {
                        result = true
                        break
                    }
                }
            }
        }
        return result
    }

    /** 載入指定區塊 */
    fun loadBoardBlock(block: Int) {
        val command: TelnetCommand = BahamutCommandLoadBlock(block)
        pushCommand(command)
    }

    /** 載入第一個區塊 */
    fun moveToFirstPosition() {
        setListViewSelection(0)
    }

    /** 載入最後一個區塊 */
    @JvmOverloads
    fun loadLastBlock(isRecordTime: Boolean = true) {
        if (!containsLoadLastBlock()) {
            val command = BahamutCommandLoadLastBlock()
            command.recordTime = isRecordTime
            pushCommand(command)
            executeCommand()
        }
    }

    /** 檢查是否已經有載入最後一個區塊的命令在執行或等待中，避免重複送出 */
    private fun containsLoadLastBlock(): Boolean {
        for (command in operationCommandStack) {
            if (command.action == 1) {
                return true
            }
        }
        return false
    }

    /** 移動到最後一個區塊 */
    fun moveToLastPosition() {
        val command: TelnetCommand = BahamutCommandMoveToLastBlock()
        pushCommand(command)
        // 記錄最後瀏覽文章編號
        if (this::class == BoardMainPage::class)
            TempSettings.lastVisitArticleNumber = listCount
    }

    /** 重新載入列表，通常在資料更新後呼叫 */
    fun reloadListView() {
        if (listView != null) {
            safeNotifyDataSetChanged()
            if (!isListLoaded) {
                isListLoaded = true
                setListViewSelection(count - 1)
            }
        }
    }

    // android.widget.Adapter
    override fun getCount(): Int {
        var intValue: Int
        synchronized(countLock) {
            intValue = listCount
        }
        return intValue
    }

    /** 給外部存取用 */
    fun getItemSize(): Int {
        return itemSize
    }

    fun getIndexInBlock(itemIndex: Int): Int {
        return itemIndex % 20
    }

    fun getBlockIndex(itemIndex: Int): Int {
        return itemIndex / 20
    }

    fun setBlock(blockIndex: Int, aBlock: TelnetListPageBlock) {
        blockList.put(blockIndex, aBlock)
    }

    fun getBlock(blockIndex: Int): TelnetListPageBlock? {
        return blockList[blockIndex]
    }

    override fun getItem(index: Int): TelnetListPageItem? {
        val item: TelnetListPageItem?
        val itemIndex = index + 1
        synchronized(blockList) {
            val block = getBlock(getBlockIndex(index))
            item = block?.getItem(getIndexInBlock(index))
        }
        if (item != null) {
            item.itemNumber = itemIndex
        }
        return item
    }

    override fun getItemId(index: Int): Long {
        return (index + 1).toLong()
    }

    override fun getItemViewType(index: Int): Int {
        return 0
    }

    override fun getViewTypeCount(): Int {
        return 1
    }

    override fun hasStableIds(): Boolean {
        return false
    }

    override fun isEmpty(): Boolean {
        return count == 0
    }

    override fun areAllItemsEnabled(): Boolean {
        return false
    }

    override fun isEnabled(index: Int): Boolean {
        return true
    }

    protected open fun onListViewItemLongClicked(itemView: View?, index: Int): Boolean {
        return false
    }

    override fun onItemLongClick(
        parentView: AdapterView<*>?,
        view: View?,
        index: Int,
        id: Long
    ): Boolean {
        return onListViewItemLongClicked(view, index)
    }

    override fun onItemClick(parentView: AdapterView<*>?, itemView: View?, index: Int, id: Long) {
        if (com.kota.Bahamut.PcModeDetector.isPcMode) pcFocusPosition = index
        loadItemAtIndex(index)
    }

    protected open fun saveListState() {
        if (listView != null) {
            val state: ListState = ListStateStore.instance.getState(this.listId)
            state.position = listView?.firstVisiblePosition!!
            val firstVisibleItemView = listView?.getChildAt(0)
            if (firstVisibleItemView != null) {
                state.top = firstVisibleItemView.top
            }
        }
    }

    protected open fun loadListState() {
        if (listView != null) {
            val state: ListState = ListStateStore.instance.getState(this.listId)
            setListViewSelectionFromTop(state.position, state.top)
        }
    }

    open val listType: Int
        get() = BoardPageAction.LIST

    fun cleanAllItem() {
        synchronized(blockList) {
            val keys: HashSet<Int?> = HashSet(blockList.keys)
            for (key in keys) {
                if (key != null)
                    removeBlock(key)
            }
            blockList.clear()
        }
        synchronized(countLock) {
            this.itemSize = 0
            this.listCount = 0
        }
    }

    open fun isItemBlocked(aItem: TelnetListPageItem?): Boolean {
        return false
    }

    open val isItemBlockEnable: Boolean
        get() = false

    val listId: String?
        get() = getListIdFromListName(this.listName)

    open fun getListIdFromListName(aName: String?): String? {
        return aName
    }

    fun onLoadItemStart() {
        showProcessingDialog(getContextString(R.string.loading))
    }

    fun onLoadItemFinished() {
        dismissProcessingDialog()
    }
}
