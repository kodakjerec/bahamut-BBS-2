package com.kota.asFramework.ui

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.widget.ListView
import androidx.core.view.isNotEmpty
import androidx.core.view.size
import com.kota.Bahamut.PcModeDetector
import com.kota.Bahamut.R
import com.kota.asFramework.pageController.ASGestureView
import kotlin.math.abs

/**
 * [ASListView] - 擴充型 ListView 元件。
 *
 * 職責：
 * 1. 結合 [GestureDetector] 支援橫向快速手勢偵測。
 * 2. 透過 [extendOptionalDelegate] 將橫向手勢轉發予 [ASListViewExtentOptionalDelegate]（例如左滑/右滑快捷操作）。
 */
class ASListView : ListView, GestureDetector.OnGestureListener {

    private var gestureDetector: GestureDetector? = null

    var isScrolledToBottom: Boolean = false
        private set

    var isScrolledToTop: Boolean = false
        private set

    @JvmField
    var extendOptionalDelegate: ASListViewExtentOptionalDelegate? = null

    constructor(context: Context?, attrs: AttributeSet?, defStyle: Int) : super(
        context,
        attrs,
        defStyle
    ) {
        init()
    }

    constructor(context: Context?, attrs: AttributeSet?) : super(context, attrs) {
        init()
    }

    constructor(context: Context?) : super(context) {
        init()
    }

    private fun init() {
        this.gestureDetector = GestureDetector(context, this)
        if (PcModeDetector.isPcMode) {
            isFocusable = true
            isFocusableInTouchMode = true
        }
    }

    // ---------------------------------------------------------------
    // PC 模式：自行管理的鍵盤焦點項目 (不受 touch mode 影響)
    // ---------------------------------------------------------------

    /** 是否啟用 PC 鍵盤焦點 (由 TelnetListPage 綁定時開啟；文章內文等清單維持原行為) */
    var pcFocusEnabled: Boolean = false

    /** 目前焦點項目位置 (-1 代表無) */
    var pcFocusPosition: Int = -1
        private set

    /** 焦點項目改變時通知 (頁面據此記錄上次瀏覽項目) */
    var pcFocusListener: ((Int) -> Unit)? = null

    private val pcFocusDrawable by lazy {
        androidx.core.content.ContextCompat.getDrawable(context, R.drawable.pc_focus_outline)?.mutate()
    }

    private val isPcFocusActive: Boolean
        get() = pcFocusEnabled && PcModeDetector.isPcMode

    /** 設定焦點項目 */
    fun setPcFocus(position: Int) {
        pcFocusPosition = position
        pcFocusListener?.invoke(position)
        invalidate()
    }

    /** 目前畫面上可見項目的中間位置 */
    fun visibleCenterPosition(): Int {
        val first = firstVisiblePosition
        val last = lastVisiblePosition
        return if (childCount == 0) -1 else first + (last - first) / 2
    }

    private fun movePcFocus(delta: Int) {
        if (childCount == 0 || count == 0) return
        val first = firstVisiblePosition
        val last = lastVisiblePosition
        val current = pcFocusPosition
        if (current < 0) {
            // 尚無焦點：先落在畫面中間
            setPcFocus(visibleCenterPosition())
            return
        }
        // 焦點項目已捲出畫面 (例如滾輪捲動)：從最近的可見項目開始移動
        val base = current.coerceIn(first, last)
        val next = (base + delta).coerceIn(0, count - 1)
        setPcFocus(next)
        ensurePcFocusVisible(next)
    }

    private fun ensurePcFocusVisible(position: Int) {
        val first = firstVisiblePosition
        val last = lastVisiblePosition
        if (position in first..last) {
            val child = getChildAt(position - first) ?: return
            val top = listPaddingTop
            val bottom = height - listPaddingBottom
            if (child.top < top) {
                smoothScrollBy(child.top - top, 80)
            } else if (child.bottom > bottom) {
                smoothScrollBy(child.bottom - bottom, 80)
            }
        } else {
            // 大幅跳動 (PageUp/PageDown)：置中顯示
            val itemHeight = getChildAt(0)?.height ?: 0
            setSelectionFromTop(position, (height - itemHeight) / 2)
        }
    }

    override fun performItemClick(view: android.view.View?, position: Int, id: Long): Boolean {
        if (isPcFocusActive) setPcFocus(position)
        return super.performItemClick(view, position, id)
    }

    /** PC 模式：相對移動焦點項目 */
    fun movePcFocusBy(delta: Int): Boolean {
        if (!isPcFocusActive || count == 0) return false
        if (!isFocused) requestFocus()
        movePcFocus(delta)
        return true
    }

    /** PC 模式：翻頁移動焦點項目 (direction: -1 上一頁, +1 下一頁) */
    fun movePcFocusPage(direction: Int): Boolean {
        if (!isPcFocusActive || count == 0) return false
        if (!isFocused) requestFocus()
        val page = (lastVisiblePosition - firstVisiblePosition).coerceAtLeast(1)
        movePcFocus(direction * page)
        return true
    }

    /** PC 模式：開啟目前焦點項目 */
    fun activatePcFocusItem(): Boolean {
        if (!isPcFocusActive || count == 0) return false
        val position = pcFocusPosition
        val child = getChildAt(position - firstVisiblePosition)
        if (position in 0 until count && child != null) {
            performItemClick(child, position, adapter?.getItemId(position) ?: position.toLong())
            return true
        }
        return false
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (isPcFocusActive && count > 0) {
            when (keyCode) {
                android.view.KeyEvent.KEYCODE_DPAD_UP -> return movePcFocusBy(-1)
                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> return movePcFocusBy(1)
                android.view.KeyEvent.KEYCODE_PAGE_UP -> return movePcFocusPage(-1)
                android.view.KeyEvent.KEYCODE_PAGE_DOWN -> return movePcFocusPage(1)
                android.view.KeyEvent.KEYCODE_ENTER,
                android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                android.view.KeyEvent.KEYCODE_DPAD_CENTER -> {
                    if (event.repeatCount == 0) {
                        activatePcFocusItem()
                    }
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        super.dispatchDraw(canvas)
        if (isPcFocusActive && hasFocus() && pcFocusPosition >= 0) {
            val child = getChildAt(pcFocusPosition - firstVisiblePosition) ?: return
            pcFocusDrawable?.let {
                it.setBounds(0, child.top, width, child.bottom)
                it.draw(canvas)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        this.gestureDetector?.onTouchEvent(event)
        if (event.action == MotionEvent.ACTION_DOWN) {
            detectScrollPosition(event)
        }
        return super.onTouchEvent(event)
    }

    override fun onDown(p0: MotionEvent): Boolean {
        return true
    }

    override fun onFling(e2: MotionEvent?, e1: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
        val distanceX = abs(velocityX)
        val distanceY = abs(velocityY)
        if (this.extendOptionalDelegate != null && distanceX > ASGestureView.filter && distanceX > ASGestureView.range * distanceY && isNotEmpty()) {
            synchronized(this) {
                val positionY = e1.y
                var i = 0
                while (i < size) {
                    val childView = getChildAt(i)
                    if (childView.height <= 0 || childView.top > positionY || childView.bottom < positionY) {
                        i++
                    } else {
                        val index = firstVisiblePosition + i
                        if (this.extendOptionalDelegate!!.onASListViewHandleExtentOptional(this, index)) {
                            val cancelEvent = MotionEvent.obtain(e2)
                            cancelEvent.action = MotionEvent.ACTION_CANCEL
                            super.onTouchEvent(cancelEvent)
                        }
                        return true
                    }
                }
            }
        }
        return true
    }

    override fun onLongPress(p0: MotionEvent) {}

    override fun onScroll(e2: MotionEvent?, p1: MotionEvent, distanceY: Float, p3: Float): Boolean {
        return false
    }

    override fun onShowPress(p0: MotionEvent) {}

    override fun onSingleTapUp(p0: MotionEvent): Boolean {
        return false
    }

    /**
     * 偵測清單當前捲動位置是否位於最頂端或最底端
     */
    private fun detectScrollPosition(event: MotionEvent?) {
        synchronized(this) {
            this.isScrolledToTop = false
            this.isScrolledToBottom = false
            if (isNotEmpty()) {
                if (firstVisiblePosition == 0) {
                    val firstChild = getChildAt(0)
                    if (firstChild.top >= 0) {
                        this.isScrolledToTop = true
                    }
                }
                if (lastVisiblePosition == count - 1) {
                    val lastChild = getChildAt(childCount - 1)
                    if (lastChild.bottom <= height) {
                        this.isScrolledToBottom = true
                    }
                }
            } else {
                this.isScrolledToTop = true
                this.isScrolledToBottom = true
            }
        }
    }
}
