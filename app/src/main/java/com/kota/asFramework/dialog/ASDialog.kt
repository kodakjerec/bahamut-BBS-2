package com.kota.asFramework.dialog

import android.app.Dialog
import android.content.DialogInterface
import android.view.View
import android.view.ViewGroup
import com.kota.asFramework.pageController.ASNavigationController
import com.kota.asFramework.pageController.ASViewController
import com.kota.asFramework.pageController.ASViewControllerDisappearListener
import java.lang.ref.WeakReference

/**
 * [ASDialog] - 對話框基類 (抽象化 Dialog)。
 *
 * 職責：
 * 1. 繼承 Android 原生 [Dialog]，為所有自訂對話框 (如 [ASAlertDialog], [ASListDialog]) 提供基底。
 * 2. 實作 [ASViewControllerDisappearListener]，當關聯的 [ASViewController] 離開畫面時自動排程關閉對話框 ([scheduleDismissOnPageDisappear])。
 * 3. 追蹤全域對話框實例，提供 [dismissAllDialogs] 一鍵清理所有排隊中的對話框。
 */
open class ASDialog : Dialog, ASViewControllerDisappearListener {
    private var aSViewController: ASViewController? = null
    private var isShowing: Boolean = false

    constructor(theme: Int) : super(ASNavigationController.currentController!!, theme) {
        trackDialog(this)
    }

    protected constructor(
        cancelable: Boolean,
        cancelListener: DialogInterface.OnCancelListener?
    ) : super(ASNavigationController.currentController!!, cancelable, cancelListener) {
        trackDialog(this)
    }

    constructor() : super(ASNavigationController.currentController!!) {
        trackDialog(this)
    }

    override fun dismiss() {
        try {
            if (this.aSViewController != null) {
                this.aSViewController?.unregisterDisappearListener(this)
                this.aSViewController = null
            }
            this.isShowing = false
            super.dismiss()
        } catch (_: Exception) {
        }
    }

    override fun show() {
        try {
            super.show()
            this.isShowing = true
            if (com.kota.Bahamut.PcModeDetector.isPcMode) {
                attachPcDialogSupport(window)
            }
        } catch (_: Exception) {
        }
    }

    /** PC 模式：彈出式視窗通用熱鍵 (Alt+1~0 觸發按鈕、Esc 取消關閉) */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (handlePcDialogKeyEvent(window, event) { cancel() }) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun hide() {
        try {
            super.hide()
            this.isShowing = false
        } catch (_: Exception) {
        }
    }

    override fun isShowing(): Boolean {
        return this.isShowing
    }

    /** 取得當前螢幕方向 (1: 豎屏, 2: 橫屏) */
    val currentOrientation: Int
        get() {
            val currentController: ASNavigationController? =
                ASNavigationController.currentController
            if (currentController == null) {
                return 1
            }
            return currentController.currentOrientation
        }

    open val name: String?
        get() = "ASDialog"

    /** 設定是否可透過點擊外部或返回鍵取消對話框 */
    fun setIsCancelable(cancelable: Boolean): ASDialog {
        setCancelable(cancelable)
        return this
    }

    /**
     * 排程：當指定的 [ASViewController] 頁面離開/消失時自動關閉此對話框
     *
     * @param aController 關聯的頁面控制器
     */
    fun scheduleDismissOnPageDisappear(aController: ASViewController?): ASDialog {
        if (this.aSViewController != null) {
            this.aSViewController?.unregisterDisappearListener(this)
        }
        this.aSViewController = aController
        if (this.aSViewController != null) {
            this.aSViewController?.registerDisappearListener(this)
        }
        return this
    }

    override fun onASViewControllerWillDisappear(paramASViewController: ASViewController?) {
        if (this@ASDialog.isShowing) {
            dismiss()
        }
    }

    override fun onASViewControllerDidDisappear(paramASViewController: ASViewController?) {
    }

    /** 變更對話框寬度 (依據螢幕比例適應) */
    fun setDialogWidth() {
        val screenWidth = context.resources.displayMetrics.widthPixels
        val screenHeight = context.resources.displayMetrics.heightPixels

        val dialogWidth: Int = if (currentOrientation == 2) {
            (screenHeight * 0.7).toInt()
        } else {
            (screenWidth * 0.8).toInt()
        }

        window?.setLayout(dialogWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    /** 變更對話框寬度與高度 (依據螢幕方向適應) */
    fun setDialogWidthHeight() {
        val screenWidth = context.resources.displayMetrics.widthPixels
        val screenHeight = context.resources.displayMetrics.heightPixels

        val dialogWidth: Int
        val dialogHeight: Int

        if (currentOrientation == 2) {
            dialogWidth = (screenWidth * 0.7).toInt()
            dialogHeight = (screenHeight * 0.8).toInt()
        } else {
            dialogWidth = (screenWidth * 0.8).toInt()
            dialogHeight = (screenHeight * 0.7).toInt()
        }

        window?.setLayout(dialogWidth, dialogHeight)
    }

    companion object {
        private val _allDialogs = ArrayList<WeakReference<ASDialog>>()

        /**
         * PC 模式共用：為任意彈出式視窗 (ASDialog 或 Dialog 樣式 Activity)
         * 掛載焦點外框疊層，並於尚未聚焦時自動聚焦第一個輸入框或按鈕。
         */
        fun attachPcDialogSupport(window: android.view.Window?) {
            if (!com.kota.Bahamut.PcModeDetector.isPcMode || window == null) return
            ASNavigationController.attachPcFocusOutline(window)
            val decor = window.decorView
            decor.post {
                if (decor.isAttachedToWindow && window.currentFocus == null) {
                    val target = findFirstDialogFocusTarget(decor)
                    if (target != null) {
                        ASNavigationController.requestPcFocus(target)
                    }
                }
            }
        }

        private fun findFirstDialogFocusTarget(root: View): View? {
            var firstEdit: View? = null
            var firstButton: View? = null
            fun walk(v: View) {
                if (!v.isShown) return
                if (firstEdit == null && v is android.widget.EditText && v.isEnabled) {
                    firstEdit = v
                    return
                }
                if (firstButton == null && v is android.widget.Button && v.isEnabled) {
                    firstButton = v
                }
                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        walk(v.getChildAt(i))
                        if (firstEdit != null) return
                    }
                }
            }
            walk(root)
            return firstEdit ?: firstButton
        }

        private fun collectDialogActionButtons(window: android.view.Window): List<View> {
            val result = mutableListOf<View>()
            val decor = window.decorView
            val toolbar = decor.findViewById<View?>(com.kota.Bahamut.R.id.toolbar) as? ViewGroup
            if (toolbar != null && toolbar.visibility == View.VISIBLE) {
                for (i in 0 until toolbar.childCount) {
                    val child = toolbar.getChildAt(i)
                    if (child.visibility == View.VISIBLE &&
                        (child is android.widget.Button || child.isClickable)
                    ) {
                        result.add(child)
                    }
                }
                if (result.isNotEmpty()) return result
            }
            fun walk(v: View) {
                if (!v.isShown) return
                if (v is android.widget.Button && v.isEnabled) {
                    result.add(v)
                    return
                }
                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) walk(v.getChildAt(i))
                }
            }
            walk(decor)
            return result
        }

        /**
         * PC 模式共用：處理彈出式視窗的 Alt+1~0 按鈕熱鍵與 Esc 關閉。
         */
        fun handlePcDialogKeyEvent(
            window: android.view.Window?,
            event: android.view.KeyEvent,
            onEscape: () -> Unit
        ): Boolean {
            if (!com.kota.Bahamut.PcModeDetector.isPcMode || window == null) {
                return false
            }
            if (event.action == android.view.KeyEvent.ACTION_UP &&
                ASNavigationController.consumePendingPcKeyUp(event.keyCode)
            ) {
                return true
            }
            if (event.action != android.view.KeyEvent.ACTION_DOWN ||
                event.repeatCount != 0 ||
                event.isCtrlPressed || event.isMetaPressed
            ) {
                return false
            }
            if (event.isAltPressed && !event.isShiftPressed) {
                val slotIndex = when (event.keyCode) {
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
                    val target = collectDialogActionButtons(window).getOrNull(slotIndex)
                    if (target != null) {
                        ASNavigationController.markPcKeyDownConsumed(event.keyCode)
                        target.performClick()
                        return true
                    }
                }
            }
            if (!event.isAltPressed && !event.isShiftPressed &&
                event.keyCode == android.view.KeyEvent.KEYCODE_ESCAPE
            ) {
                ASNavigationController.markPcKeyDownConsumed(event.keyCode)
                onEscape()
                return true
            }
            return false
        }

        private fun trackDialog(dialog: ASDialog) {
            synchronized(_allDialogs) {
                _allDialogs.add(WeakReference(dialog))
            }
        }

        /**
         * 關閉並銷毀所有追蹤中的對話框
         */
        @JvmStatic
        fun dismissAllDialogs() {
            synchronized(_allDialogs) {
                val iterator = _allDialogs.iterator()
                while (iterator.hasNext()) {
                    val ref = iterator.next()
                    val dialog = ref.get()
                    if (dialog != null) {
                        try {
                            if (dialog.isShowing) {
                                dialog.dismiss()
                            }
                        } catch (_: Exception) {
                        }
                    }
                    iterator.remove()
                }
            }
        }
    }
}
