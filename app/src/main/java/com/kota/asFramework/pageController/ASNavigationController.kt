package com.kota.asFramework.pageController

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.Animation
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.kota.Bahamut.R
import com.kota.Bahamut.pages.messages.MessageSmall
import com.kota.Bahamut.pages.theme.ThemeStore
import com.kota.Bahamut.service.NotificationSettings.getShowMessageFloating
import com.kota.Bahamut.service.NotificationSettings.upgrade
import com.kota.Bahamut.service.TempSettings
import com.kota.Bahamut.service.TempSettings.getMessageSmall
import com.kota.Bahamut.service.UserSettings
import com.kota.asFramework.dialog.ASAlertDialog
import com.kota.asFramework.dialog.ASDialog.Companion.dismissAllDialogs
import com.kota.asFramework.dialog.ASProcessingDialog
import com.kota.asFramework.thread.ASCoroutine
import com.kota.asFramework.ui.ASToast
import com.kota.telnetUI.TelnetPage
import java.util.Vector
import kotlin.math.max

open class ASNavigationController : Activity() {
    var deviceController: ASDeviceController? = null
        private set
    private val displayMetrics = DisplayMetrics()
    private var rootView: ASNavigationControllerView? = null
    private val controllers = Vector<ASViewController>()
    private val tempControllers = Vector<ASViewController>()
    private val removeList = Vector<ASViewController>()
    private val addList = Vector<ASViewController>()
    open var isAnimationEnable: Boolean = true
    var isInBackground: Boolean = false
        private set
    private val pageCommands: Vector<PageCommand?> = Vector<PageCommand?>()
    private var isAnimating = false

    abstract class PageCommand {
        var animated: Boolean = true

        abstract fun run()
    }

    protected open fun onControllerWillLoad() {
    }

    protected open fun onControllerDidLoad() {
    }

    protected fun onControllerWillFinish() {
    }

    /** 設定導覽列標題 */
    fun setNavigationTitle(title: String?) {
        super.setTitle(title)
    }

    /** 取得APP標題 */
    protected open val controllerName: String?
        get() = R.string.app_name.toString()

    private fun onMenuPressed(): Boolean {
        val page = this.topController
        return !(page == null || !page.onMenuButtonClicked())
    }

    private fun onSearchPressed(): Boolean {
        val page = this.topController
        return !(page == null || !page.onSearchButtonClicked())
    }

    // android.app.Activity
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        var handleBackButton = false
        val page = this.topController
        if (page != null && page.onBackPressed()) {
            handleBackButton = true
        }
        if (!handleBackButton) {
            finish()
        }
    }

    open fun onBackLongPressed(): Boolean {
        return false
    }

    override fun attachBaseContext(newBase: Context) {
        UserSettings(newBase)
        if (!UserSettings.propertiesFollowSystemDarkMode) {
            val config = Configuration(newBase.resources.configuration)
            config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
            val context = newBase.createConfigurationContext(config)
            super.attachBaseContext(context)
        } else {
            super.attachBaseContext(newBase)
        }
    }

    // android.app.Activity
    public override fun onCreate(savedInstanceState: Bundle?) {
        // 不依賴 Application 啟動：Activity 建立時一定先初始化 PC 模式偵測
        com.kota.Bahamut.PcModeDetector.init(this)
        // 初始化基本設定，供 ThemeStore 與 AppCompatDelegate 使用
        UserSettings(this)
        upgrade(this)
        TempSettings.myContext = this
        setNavigationController(this)

        // 同步設定 AppCompatDelegate 的深色模式
        val nightMode = if (UserSettings.propertiesFollowSystemDarkMode) {
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        } else {
            AppCompatDelegate.MODE_NIGHT_NO
        }
        AppCompatDelegate.setDefaultNightMode(nightMode)

        // 0. 初始化 ThemeStore
        ThemeStore.upgrade(this)

        // 1. 從 ThemeStore 取得目前應該套用的原生主題資源 ID
        val themeResId = ThemeStore.getThemeResId()

        // 3. 在 super.onCreate 之前套用
        setTheme(themeResId)

        super.onCreate(savedInstanceState)


        // 啟用 edge-to-edge 支援
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            @Suppress("DEPRECATION")
            window.setDecorFitsSystemWindows(false)
        }
        // 對於 API 35+ (VANILLA_ICE_CREAM)，行為預設為 false 且無法更改

        // 獲取顯示器指標
        initializeDisplayMetrics()

        this.deviceController = ASDeviceController(this)
        onControllerWillLoad()

        this.rootView = ASNavigationControllerView(this)
        this.rootView?.setPageController(this)
        setContentView(this.rootView)
        if (com.kota.Bahamut.PcModeDetector.isPcMode) {
            setupPcFocusOutline()
        }


        // 設定 WindowInsets 處理
        setupWindowInsets()

        onControllerDidLoad()
    }

    /** PC 模式：在視窗最頂層疊加繪製焦點外框，適用於所有按鈕與底部工具列元件 */
    private fun setupPcFocusOutline() {
        attachPcFocusOutline(window)
    }

    private fun isSelfDrawnFocusList(view: View): Boolean {
        return view is android.widget.AbsListView || view is androidx.recyclerview.widget.RecyclerView
    }

    /** 取得目前畫面上第一個可見的清單 */
    private fun findVisibleListView(view: View): View? {
        if (isSelfDrawnFocusList(view) && view.isShown && view.width > 0) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findVisibleListView(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    /** PC 模式：在 View 消費事件前，先讓最上層頁面處理鍵盤對應 */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (com.kota.Bahamut.PcModeDetector.isPcMode) {
            // 若該鍵於 ACTION_DOWN 已被 PC 熱鍵消費，連同 ACTION_UP 一併消費，避免系統發出無效組合鍵提示音
            if (event.action == KeyEvent.ACTION_UP && consumePendingPcKeyUp(event.keyCode)) {
                return true
            }
            if (event.action == KeyEvent.ACTION_DOWN) {
                // F1 或 Alt+/：開啟目前頁面的 PC 鍵盤操作說明小視窗
                if (event.repeatCount == 0 &&
                    (event.keyCode == KeyEvent.KEYCODE_F1 ||
                        (event.isAltPressed && event.keyCode == KeyEvent.KEYCODE_SLASH))
                ) {
                    val page = this.topController
                    if (page != null) {
                        markPcKeyDownConsumed(event.keyCode)
                        com.kota.Bahamut.dialogs.DialogPcShortcutHelp(
                            page.getPcShortcutHelpTitle(),
                            page.getPcShortcutHelp()
                        ).scheduleDismissOnPageDisappear(page).show()
                        return true
                    }
                }
                // 上下鍵但目前沒有 focus：先把 focus 交給畫面上的清單
                if ((event.keyCode == KeyEvent.KEYCODE_DPAD_UP || event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) &&
                    currentFocus == null
                ) {
                    findVisibleListView(window.decorView)?.requestFocus()
                }
                val isRepeatableNavKey = event.keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                    event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                    event.keyCode == KeyEvent.KEYCODE_PAGE_UP ||
                    event.keyCode == KeyEvent.KEYCODE_PAGE_DOWN
                if (event.repeatCount == 0 || isRepeatableNavKey) {
                    val page = this.topController
                    if (page != null && page.onPcKeyDown(event.keyCode, event)) {
                        markPcKeyDownConsumed(event.keyCode)
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    // android.app.Activity, android.view.KeyEvent.Callback
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && event != null) {
            event.startTracking()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    // android.app.Activity, android.view.KeyEvent.Callback
    override fun onKeyLongPress(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            return onBackLongPressed()
        }
        return super.onKeyLongPress(keyCode, event)
    }

    // android.app.Activity, android.view.KeyEvent.Callback
    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            82 -> onMenuPressed()
            83 -> super.onKeyUp(keyCode, event)
            84 -> onSearchPressed()
            else -> super.onKeyUp(keyCode, event)
        }
    }

    /** 最上層Controller */
    val topController: ASViewController?
        get() {
            var controller: ASViewController? = null
            synchronized(this.controllers) {
                if (this.controllers.isNotEmpty()) {
                    controller = this.controllers.lastElement()
                }
            }
            return controller
        }

    /** 最後離開前的Controller */
    var lastViewController: ASViewController? = null

    private fun buildPageView(controller: ASViewController) {
        val pageView = ASPageView(this)
        pageView.layoutParams = FrameLayout.LayoutParams(-1, -1)
        val typedValue = TypedValue()
        if (theme.resolveAttribute(R.attr.bahamut_pageBackground, typedValue, true)) {
            if (typedValue.resourceId != 0) {
                pageView.setBackgroundResource(typedValue.resourceId)
            } else {
                pageView.setBackgroundColor(typedValue.data)
            }
        } else {
            pageView.setBackgroundResource(R.color.page_background)
        }
        layoutInflater.inflate(controller.pageLayout, pageView)
        controller.pageView = pageView
        this.rootView?.contentView?.addView(pageView)
    }

    private fun cleanPageView(controller: ASViewController) {
        controller.pageView = null
    }

    fun removePageView(aPage: ASViewController) {
        val pageView: ASPageView? = aPage.pageView
        this.rootView?.post {
            aPage.onPageDidDisappear()
            this@ASNavigationController.rootView?.removeView(pageView)
        }
    }

    fun removePageView(aPage: ASViewController, aAnimation: Animation) {
        aAnimation.setAnimationListener(object : Animation.AnimationListener {
            override fun onAnimationStart(animation: Animation?) {
            }

            override fun onAnimationRepeat(animation: Animation?) {
            }

            override fun onAnimationEnd(animation: Animation?) {
                this@ASNavigationController.removePageView(aPage)
            }
        })
        val pageView: ASPageView? = aPage.pageView
        pageView?.startAnimation(aAnimation)
    }

    private fun animatePopViewController(
        aRemovePage: ASViewController?,
        aAddPage: ASViewController?,
        animated: Boolean
    ) {
        if (aRemovePage != null) {
            aRemovePage.notifyPageWillDisappear()
            if (animated) {
                removePageView(aRemovePage, ASPageAnimation.fadeOutTtRightAnimation!!)
            } else {
                removePageView(aRemovePage)
            }
        }
        if (aAddPage != null) {
            buildPageView(aAddPage)
            aAddPage.onPageDidLoad()
            aAddPage.onPageRefresh()
            aAddPage.notifyPageWillAppear()
        }
        object : ASNavigationControllerPopAnimation(aRemovePage, aAddPage) {
            // from class: com.kota.asFramework.pageController.ASNavigationController.4
            // com.kota.asFramework.pageController.ASNavigationControllerPopAnimation
            override fun onAnimationFinished() {
                aRemovePage?.onPageDidDisappear()
                val removeList = Vector<View?>()
                val childCount = this@ASNavigationController.rootView?.contentView?.childCount ?: 0
                for (i in 0..<childCount) {
                    val pageView =
                        this@ASNavigationController.rootView?.contentView?.getChildAt(i)
                    if (pageView !== aAddPage?.pageView) {
                        removeList.add(pageView)
                    }
                }
                for (view in removeList) {
                    this@ASNavigationController.rootView?.contentView?.removeView(view)
                }
                this@ASNavigationController.cleanPageView(aRemovePage!!)
                for (controller in this@ASNavigationController.controllers) {
                    if (controller !== aAddPage && controller.pageView != null) {
                        this@ASNavigationController.cleanPageView(controller)
                    }
                }
                aAddPage?.notifyPageDidAppear()
                this@ASNavigationController.onPageCommandExecuteFinished()
            }
        }.start(animated)
    }

    private fun animatedPushViewController(
        sourceController: ASViewController?,
        targetController: ASViewController?,
        animated: Boolean
    ) {
        if (targetController != null) {
            buildPageView(targetController)
            targetController.onPageDidLoad()
            targetController.onPageRefresh()
        }
        sourceController?.notifyPageWillDisappear()
        targetController?.notifyPageWillAppear()
        object : ASNavigationControllerPushAnimation(sourceController, targetController) {
            override fun onAnimationFinished() {
                sourceController?.onPageDidDisappear()
                if (targetController != null) {
                    val removeList = Vector<View?>()
                    val childCount = this@ASNavigationController.rootView?.contentView?.childCount ?: 0
                    for (i in 0..<childCount) {
                        val pageView =
                            this@ASNavigationController.rootView?.contentView?.getChildAt(i)
                        if (pageView !== targetController.pageView) {
                            removeList.add(pageView)
                        }
                    }
                    for (view in removeList) {
                        this@ASNavigationController.rootView?.contentView?.removeView(view)
                    }
                }
                for (controller in this@ASNavigationController.controllers) {
                    if (controller !== targetController && controller.pageView != null) {
                        this@ASNavigationController.cleanPageView(controller)
                    }
                }
                targetController?.notifyPageDidAppear()
                this@ASNavigationController.onPageCommandExecuteFinished()
            }
        }.start(animated)
    }

    @JvmOverloads
    fun pushViewController(
        aController: ASViewController?,
        animated: Boolean = this.isAnimationEnable
    ) {
        lastViewController = this.topController
        val command: PageCommand = object : PageCommand() {
            override fun run() {
                if (aController != null) {
                    if (this@ASNavigationController.tempControllers.isEmpty() || aController !== this@ASNavigationController.tempControllers.lastElement()) {
                        this@ASNavigationController.tempControllers.add(aController)
                    }
                }
            }
        }
        command.animated = animated
        pushPageCommand(command)
    }

    @JvmOverloads
    fun popViewController(animated: Boolean = this.isAnimationEnable) {
        val command: PageCommand = object : PageCommand() {
            override fun run() {
                if (this@ASNavigationController.tempControllers.isNotEmpty()) {
                    this@ASNavigationController.tempControllers.removeAt(this@ASNavigationController.tempControllers.size - 1)
                }
            }
        }
        command.animated = animated
        pushPageCommand(command)
    }

    @JvmOverloads
    fun popToViewController(
        aController: ASViewController?,
        animated: Boolean = this.isAnimationEnable
    ) {
        val command: PageCommand = object : PageCommand() {
            override fun run() {
                if (aController != null) {
                    if (this@ASNavigationController.tempControllers.isEmpty() || aController !== this@ASNavigationController.tempControllers.lastElement()) {
                        while (this@ASNavigationController.tempControllers.isNotEmpty() && this@ASNavigationController.tempControllers.lastElement() !== aController) {
                            this@ASNavigationController.tempControllers.removeAt(this@ASNavigationController.tempControllers.size - 1)
                        }
                    }
                }
            }
        }
        command.animated = animated
        pushPageCommand(command)
    }

    fun setViewControllers(aControllerList: Vector<ASViewController>?) {
        setViewControllers(aControllerList, this.isAnimationEnable)
    }

    fun setViewControllers(aControllerList: Vector<ASViewController>?, animated: Boolean) {
        val command: PageCommand = object : PageCommand() {
            override fun run() {
                if (aControllerList != null) {
                    this@ASNavigationController.tempControllers.removeAllElements()
                    this@ASNavigationController.tempControllers.addAll(aControllerList)
                }
            }
        }
        command.animated = animated
        pushPageCommand(command)
    }

    fun exchangeViewControllers(animated: Boolean) {
        ASCoroutine.ensureMainThread {
            val sourceController =
                if (this@ASNavigationController.controllers.isNotEmpty()) this@ASNavigationController.controllers.lastElement() else null
            val targetController =
                if (this@ASNavigationController.tempControllers.isNotEmpty()) this@ASNavigationController.tempControllers.lastElement() else null
            val pop = this@ASNavigationController.controllers.contains(targetController)
            for (controller in this@ASNavigationController.controllers) {
                controller.prepareForRemove()
            }
            for (controller2 in this@ASNavigationController.tempControllers) {
                controller2.prepareForAdd()
            }
            for (controller3 in this@ASNavigationController.controllers) {
                if (controller3.isMarkedRemoved) {
                    this@ASNavigationController.removeList.add(controller3)
                }
                controller3.cleanMark()
            }
            for (controller4 in this@ASNavigationController.tempControllers) {
                if (controller4.isMarkedAdded) {
                    controller4.navigationController = this@ASNavigationController
                    this@ASNavigationController.addList.add(controller4)
                }
                controller4.cleanMark()
            }
            this@ASNavigationController.controllers.removeAllElements()
            this@ASNavigationController.controllers.addAll(this@ASNavigationController.tempControllers)
            for (controller5 in this@ASNavigationController.addList) {
                controller5.notifyPageDidAddToNavigationController()
            }
            for (controller6 in this@ASNavigationController.removeList) {
                controller6.notifyPageDidRemoveFromNavigationController()
            }
            this@ASNavigationController.addList.clear()
            this@ASNavigationController.removeList.clear()
            if (sourceController === targetController) {
                this@ASNavigationController.onPageCommandExecuteFinished()
            } else if (pop) {
                this@ASNavigationController.animatePopViewController(
                    sourceController,
                    targetController,
                    animated
                )
            } else {
                this@ASNavigationController.animatedPushViewController(
                    sourceController,
                    targetController,
                    animated
                )
            }
            // 檢查顯示訊息小視窗
            checkMessageFloatingShow()
        }
    }

    val viewControllers: Vector<ASViewController>
        get() = Vector<ASViewController>(this.controllers)

    fun containsViewController(aController: ASViewController?): Boolean {
        return this.controllers.contains(aController)
    }

    fun onSizeChanged(newWidth: Int, newHeight: Int, oldWidth: Int, oldHeight: Int) {
        initializeDisplayMetrics()
        val page = this.topController
        page?.onSizeChanged(newWidth, newHeight, oldWidth, oldHeight)
    }

    fun reloadLayout() {
        if (this.rootView != null) {
            this.rootView?.requestLayout()
        }
    }

    fun onReceivedGestureUp(): Boolean {
        val page = this.topController
        if (page != null) {
            return page.onReceivedGestureUp()
        }
        return false
    }

    fun onReceivedGestureDown(): Boolean {
        val page = this.topController
        if (page != null) {
            return page.onReceivedGestureDown()
        }
        return false
    }

    fun onReceivedGestureLeft(): Boolean {
        val page = this.topController
        if (page != null) {
            return page.onReceivedGestureLeft()
        }
        return false
    }

    fun onReceivedGestureRight(): Boolean {
        val page = this.topController
        if (page != null) {
            return page.onReceivedGestureRight()
        }
        return false
    }

    val currentOrientation: Int
        get() {
            val rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display?.rotation ?: 0
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay.rotation
            }
            if (rotation != 1 && rotation != 3) {
                return 1
            }
            return 2
        }

    val screenWidth: Int
        get() = this.displayMetrics.widthPixels

    val screenHeight: Int
        get() = this.displayMetrics.heightPixels

    // android.app.Activity
    override fun finish() {
        onControllerWillFinish()
        // 改善設備控制器的清理
        if (this.deviceController != null) {
            deviceController?.cleanup()
        }
        super.finish()
    }

    // android.app.Activity
    override fun onPause() {
        super.onPause()
        this.isInBackground = true
        // 當應用進入背景時，確保連線保持
        // 這裡不釋放 WiFi 和 CPU lock，讓 telnet 連線保持
    }

    // android.app.Activity
    override fun onResume() {
        super.onResume()
        this.isInBackground = false
        // 當應用恢復前景時，檢查網路狀態
        if (this.deviceController != null) {
            val networkType = deviceController?.isNetworkAvailable
            if (networkType == -1) {
                // 網路已斷開，可能需要重連
                println("Network disconnected while in background")
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)

        initializeDisplayMetrics()

        if (UserSettings.propertiesFollowSystemDarkMode) {
            val newThemeResId = ThemeStore.getThemeResId()
            setTheme(newThemeResId)
            theme.applyStyle(newThemeResId, true)

            updatePageViewsBackground()
        }

        synchronized(this.controllers) {
            for (controller in this.controllers) {
                controller.onConfigurationChanged(newConfig)
            }
        }
    }

    private fun updatePageViewsBackground() {
        val typedValue = TypedValue()
        val hasAttr = theme.resolveAttribute(R.attr.bahamut_pageBackground, typedValue, true)
        synchronized(this.controllers) {
            for (controller in this.controllers) {
                val pageView = controller.pageView ?: continue
                if (hasAttr) {
                    if (typedValue.resourceId != 0) {
                        pageView.setBackgroundResource(typedValue.resourceId)
                    } else {
                        pageView.setBackgroundColor(typedValue.data)
                    }
                } else {
                    pageView.setBackgroundResource(R.color.page_background)
                }
            }
        }
    }

    override fun onDestroy() {
        // 關閉正在顯示的對話框以防止 WindowLeaked
        dismissAllDialogs()

        // 關閉所有彈出對話框和 Toast
        ASAlertDialog.dismissAllAlerts()
        ASProcessingDialog.dismissProcessingDialog()
        ASToast.clearAll()

        if (currentController === this) {
            setNavigationController(null)
        }
        super.onDestroy()
    }

    override fun onLowMemory() {
        println("on low memory")
        super.onLowMemory()
    }

    fun pushPageCommand(aCommand: PageCommand?) {
        synchronized(this.pageCommands) {
            this.pageCommands.add(aCommand)
        }
        executePageCommand()
    }

    fun executePageCommand() {
        synchronized(this) {
            if (!this.isAnimating) {
                synchronized(this.pageCommands) {
                    if (this.pageCommands.isNotEmpty()) {
                        synchronized(this) {
                            this.isAnimating = true
                        }
                        this.tempControllers.addAll(this.controllers)
                        val animated = this.pageCommands.firstElement()?.animated
                        while (this.pageCommands.isNotEmpty() && this.pageCommands.firstElement()?.animated == animated) {
                            this.pageCommands.removeAt(0)?.run()
                        }
                        exchangeViewControllers(animated == true)
                    }
                }
            }
        }
    }

    private fun onPageCommandExecuteFinished() {
        synchronized(this) {
            this.isAnimating = false
        }
        this.tempControllers.clear()
        executePageCommand()
    }

    /** 加入畫面上永遠存在的View  */
    fun addForeverView(view: View?) {
        val layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        layoutParams.setMargins(60, 120, 0, 0)
        addContentView(view, layoutParams)
    }

    /** 移除畫面上永遠存在的View  */
    fun removeForeverView(messageSmall: MessageSmall?) {
        val parentViewGroup = messageSmall?.parent as ViewGroup?
        parentViewGroup?.removeView(messageSmall)
    }

    /** 根據最上層頁面決定是否顯示訊息小視窗  */
    private fun checkMessageFloatingShow() {
        // 如果是PopupPage, 隱藏訊息
        val topPage = this.topController as TelnetPage?
        if (topPage != null) if (topPage.isPopupPage) {
            // 已經顯示就隱藏
            if (getMessageSmall() != null) {
                val messageSmall = getMessageSmall()
                if (messageSmall?.isVisible == true) {
                    messageSmall.hide()
                }
            }
        } else {
            // 已經隱藏則看設定決定顯示
            if (getShowMessageFloating()) {
                if (getMessageSmall() != null) {
                    val messageSmall = getMessageSmall()
                    messageSmall?.show()
                }
            }
        }
    }

    /**
     * 初始化顯示器指標，支援新舊 API
     */
    private fun initializeDisplayMetrics() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // API 30+ 使用 WindowMetrics
            val windowMetrics = windowManager.currentWindowMetrics
            val bounds = windowMetrics.bounds
            displayMetrics.apply {
                widthPixels = bounds.width()
                heightPixels = bounds.height()
                density = resources.displayMetrics.density
                densityDpi = resources.displayMetrics.densityDpi
            }
        } else {
            // API 29 及以下使用傳統方法
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getMetrics(displayMetrics)
        }
    }

    /**
     * 設定 WindowInsets 處理以支援 edge-to-edge
     */
    private fun setupWindowInsets() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            this.rootView?.setOnApplyWindowInsetsListener { v: View?, windowInsets: WindowInsets? ->
                val windowInsetsCompat =
                    WindowInsetsCompat.toWindowInsetsCompat(windowInsets!!, v)
                // 獲取系統欄的insets
                val systemBars = windowInsetsCompat
                    .getInsets(WindowInsetsCompat.Type.systemBars())


                // 獲取軟鍵盤的insets
                val imeInsets = windowInsetsCompat
                    .getInsets(WindowInsetsCompat.Type.ime())


                // 計算總的底部間距（系統欄 + 軟鍵盤）
                val bottomPadding = max(systemBars.bottom, imeInsets.bottom)

                // 設定內容區域的 padding 以避免與系統欄和軟鍵盤重疊
                v?.setPadding(systemBars.left, systemBars.top, systemBars.right, bottomPadding)
                windowInsets
            }
        }
    }

    companion object {
        private val PC_FOCUS_MARK = Any()
        private val PC_OVERLAY_ATTACHED = Any()
        private val consumedPcKeyCodes = HashSet<Int>()

        /** 標記某按鍵的 ACTION_DOWN 已被 PC 熱鍵消費，讓對應 ACTION_UP 一併被吸收 */
        fun markPcKeyDownConsumed(keyCode: Int) {
            consumedPcKeyCodes.add(keyCode)
        }

        /** 若該按鍵先前於 ACTION_DOWN 被 PC 熱鍵消費，回傳 true 並移除紀錄 */
        fun consumePendingPcKeyUp(keyCode: Int): Boolean {
            return consumedPcKeyCodes.remove(keyCode)
        }

        /**
         * PC 模式：為指定 Window (Activity 或 ASDialog) 掛載共用焦點外框疊層。
         * 使用 ViewOverlay 繪製，不新增子 View、不會撐大 WRAP_CONTENT 對話框尺寸。
         */
        fun attachPcFocusOutline(window: android.view.Window?) {
            if (!com.kota.Bahamut.PcModeDetector.isPcMode) return
            val decor = window?.decorView as? ViewGroup ?: return
            if (decor.getTag(R.id.pc_focus_prev_foreground) === PC_OVERLAY_ATTACHED) return
            decor.setTag(R.id.pc_focus_prev_foreground, PC_OVERLAY_ATTACHED)

            val outline = androidx.core.content.ContextCompat
                .getDrawable(decor.context, R.drawable.pc_focus_outline)
                ?.mutate() ?: return
            outline.setBounds(0, 0, 0, 0)
            decor.overlay.add(outline)

            var targetView: View? = null
            val targetLoc = IntArray(2)
            val decorLoc = IntArray(2)

            fun updateBounds() {
                val t = targetView
                if (t == null || !t.isAttachedToWindow || !t.isShown || t.width <= 0 || t.height <= 0) {
                    outline.setBounds(0, 0, 0, 0)
                } else {
                    t.getLocationInWindow(targetLoc)
                    decor.getLocationInWindow(decorLoc)
                    val left = targetLoc[0] - decorLoc[0]
                    val top = targetLoc[1] - decorLoc[1]
                    outline.setBounds(left, top, left + t.width, top + t.height)
                }
                decor.invalidate()
            }

            // 若視窗開啟當下已有焦點元件，立即繪製外框
            val initialFocus = decor.findFocus()
            if (initialFocus != null &&
                initialFocus !is android.widget.AbsListView &&
                initialFocus !is androidx.recyclerview.widget.RecyclerView
            ) {
                targetView = initialFocus
                updateBounds()
            }

            val vto = decor.viewTreeObserver
            vto.addOnGlobalFocusChangeListener { oldFocus, newFocus ->
                if (oldFocus != null && oldFocus.getTag(R.id.pc_focus_prev_foreground) === PC_FOCUS_MARK) {
                    oldFocus.isFocusableInTouchMode = false
                    oldFocus.setTag(R.id.pc_focus_prev_foreground, null)
                }
                val isList = newFocus is android.widget.AbsListView || newFocus is androidx.recyclerview.widget.RecyclerView
                targetView = if (newFocus != null && !isList) newFocus else null
                updateBounds()
            }
            vto.addOnGlobalLayoutListener {
                if (targetView != null) updateBounds()
            }
            vto.addOnScrollChangedListener {
                if (targetView != null) updateBounds()
            }
        }

        /**
         * PC 模式：確保指定按鈕或元件能成功取得鍵盤焦點（即使目前處於 touch mode）。
         * 若原本 isFocusableInTouchMode 為 false，會暫時開啟並在失去焦點時自動還原，不影響滑鼠單擊。
         */
        fun requestPcFocus(view: View?) {
            if (view == null || !com.kota.Bahamut.PcModeDetector.isPcMode) return
            if (!view.isFocusable) view.isFocusable = true
            if (view.requestFocusFromTouch()) return
            if (!view.isFocusableInTouchMode) {
                view.isFocusableInTouchMode = true
                view.setTag(R.id.pc_focus_prev_foreground, PC_FOCUS_MARK)
            }
            view.requestFocus()
        }
        var currentController: ASNavigationController? = null
            private set

        private fun setNavigationController(aController: ASNavigationController?) {
            currentController = aController
        }
    }
}
