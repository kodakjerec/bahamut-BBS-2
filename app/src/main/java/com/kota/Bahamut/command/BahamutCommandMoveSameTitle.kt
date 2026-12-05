package com.kota.Bahamut.command

import com.kota.Bahamut.listPage.TelnetListPage
import com.kota.Bahamut.listPage.TelnetListPageBlock
import com.kota.Bahamut.pages.boardPage.BoardMainPage
import com.kota.asFramework.thread.ASCoroutine
import com.kota.asFramework.ui.ASToast.showShortToast
import com.kota.telnet.TelnetOutputBuilder.Companion.create
import com.kota.telnet.reference.TelnetKeyboard

/**
 * [BahamutCommandMoveSameTitle] - 在看板列表頁以 [ / ] / =(\) 移動至同標題上一篇、下一篇或首篇，
 * 不直接開啟文章，而是將列表捲動並聚焦至該篇文章。
 */
class BahamutCommandMoveSameTitle(
    var articleIndex: Int,
    val mode: Mode
) : TelnetCommand() {

    enum class Mode { UP, DOWN, TOP }

    init {
        action = when (mode) {
            Mode.UP, Mode.TOP -> BahamutCommandDef.Companion.LOAD_FORWARD_SAME_ARTICLE
            Mode.DOWN -> BahamutCommandDef.Companion.THE_SAME_TITLE_DOWN
        }
    }

    private fun emptyToastMessage(): String = when (mode) {
        Mode.UP -> "無上一篇同主題文章"
        Mode.DOWN -> "無下一篇同主題文章"
        Mode.TOP -> "已經是首篇同主題文章"
    }

    override fun execute(telnetListPage: TelnetListPage) {
        if (articleIndex <= 0) {
            isDone = true
            return
        }
        if (telnetListPage.listType > 0) {
            when (mode) {
                Mode.UP -> {
                    if (articleIndex <= 1) {
                        ASCoroutine.ensureMainThread { showShortToast(emptyToastMessage()) }
                        isDone = true
                    } else {
                        create().pushString("$articleIndex\n").pushKey(TelnetKeyboard.UP_ARROW).sendToServer()
                    }
                }
                Mode.DOWN -> {
                    if (articleIndex >= telnetListPage.getItemSize()) {
                        ASCoroutine.ensureMainThread { showShortToast(emptyToastMessage()) }
                        isDone = true
                    } else {
                        create().pushString("$articleIndex\n").pushKey(TelnetKeyboard.DOWN_ARROW).sendToServer()
                    }
                }
                Mode.TOP -> {
                    if (articleIndex <= 1) {
                        ASCoroutine.ensureMainThread { showShortToast(emptyToastMessage()) }
                        isDone = true
                    } else {
                        create().pushString("1\n").sendToServer()
                    }
                }
            }
        } else {
            val key = when (mode) {
                Mode.UP -> "["
                Mode.DOWN -> "]"
                Mode.TOP -> "\\"
            }
            create().pushString("$articleIndex\n$key").sendToServer()
        }
    }

    override fun executeFinished(
        telnetListPage: TelnetListPage,
        telnetListPageBlock: TelnetListPageBlock?
    ) {
        val selectedNumber = telnetListPageBlock?.selectedItemNumber ?: 0
        if (selectedNumber <= 0 || selectedNumber == articleIndex) {
            ASCoroutine.ensureMainThread { showShortToast(emptyToastMessage()) }
            isDone = true
            return
        }
        if (telnetListPageBlock?.selectedItem?.isDeleted == true ||
            telnetListPage.isItemBlocked(telnetListPageBlock?.selectedItem)
        ) {
            if (mode == Mode.TOP) {
                create().pushKey(TelnetKeyboard.DOWN_ARROW).sendToServer()
                isDone = false
            } else {
                articleIndex = selectedNumber
                isDone = false
            }
            return
        }
        isDone = true
        ASCoroutine.ensureMainThread {
            (telnetListPage as? BoardMainPage)?.focusMovedArticle(selectedNumber)
        }
    }

    override fun toString(): String {
        return "[MoveSameTitle][mode=$mode, articleIndex=$articleIndex]"
    }
}
