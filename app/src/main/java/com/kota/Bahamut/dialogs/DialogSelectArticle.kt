package com.kota.Bahamut.dialogs

import android.view.View
import android.widget.Button
import android.widget.TextView
import com.kota.Bahamut.R
import com.kota.Bahamut.service.CommonFunctions.getContextString
import com.kota.asFramework.dialog.ASDialog
import com.kota.asFramework.ui.ASToast.showShortToast

class DialogSelectArticle : ASDialog(), View.OnClickListener {
    var button0p: Button
    var button1p: Button
    var button2p: Button
    var button3p: Button
    var button4p: Button
    var button5p: Button
    var button6p: Button
    var button7p: Button
    var button8p: Button
    var button9p: Button
    var buttonBackSpaceP: Button
    var cancelButton: Button
    var content: TextView
    var contentString: String = ""
    var dialogSelectArticleListener: DialogSelectArticleListener? = null
    var searchButton: Button

    override val name: String?
        get() = "BahamutBoardSelectDialog"

    init {
        requestWindowFeature(1)
        setContentView(R.layout.dialog_select_article)
        if (window != null) window?.setBackgroundDrawable(null)
        this.content = findViewById<TextView>(R.id.Bahamut_Dialog_Select_content_Label)
        this.button0p = findViewById<Button>(R.id.Bahamut_Dialog_Select_Button_0_p)
        this.button1p = findViewById<Button>(R.id.Bahamut_Dialog_Select_Button_1_p)
        this.button2p = findViewById<Button>(R.id.Bahamut_Dialog_Select_Button_2_p)
        this.button3p = findViewById<Button>(R.id.Bahamut_Dialog_Select_Button_3_p)
        this.button4p = findViewById<Button>(R.id.Bahamut_Dialog_Select_Button_4_p)
        this.button5p = findViewById<Button>(R.id.Bahamut_Dialog_Select_Button_5_p)
        this.button6p = findViewById<Button>(R.id.Bahamut_Dialog_Select_Button_6_p)
        this.button7p = findViewById<Button>(R.id.Bahamut_Dialog_Select_Button_7_p)
        this.button8p = findViewById<Button>(R.id.Bahamut_Dialog_Select_Button_8_p)
        this.button9p = findViewById<Button>(R.id.Bahamut_Dialog_Select_Button_9_p)
        this.buttonBackSpaceP =
            findViewById<Button>(R.id.Bahamut_Dialog_Select_Button_backSpace_p)
        this.searchButton = findViewById<Button>(R.id.Bahamut_Dialog_Select_Button_Search)
        this.cancelButton = findViewById<Button>(R.id.Bahamut_Dialog_Select_Button_Cancel)
        this.button0p.setOnClickListener(this)
        this.button1p.setOnClickListener(this)
        this.button2p.setOnClickListener(this)
        this.button3p.setOnClickListener(this)
        this.button4p.setOnClickListener(this)
        this.button5p.setOnClickListener(this)
        this.button6p.setOnClickListener(this)
        this.button7p.setOnClickListener(this)
        this.button8p.setOnClickListener(this)
        this.button9p.setOnClickListener(this)
        this.buttonBackSpaceP.setOnClickListener(this)
        this.searchButton.setOnClickListener(this)
        this.cancelButton.setOnClickListener(this)
    }

    override fun onClick(view: View?) {
        if (view === this.button0p) {
            this.contentString += 0
        } else if (view === this.button1p) {
            this.contentString += 1
        } else if (view === this.button2p) {
            this.contentString += 2
        } else if (view === this.button3p) {
            this.contentString += 3
        } else if (view === this.button4p) {
            this.contentString += 4
        } else if (view === this.button5p) {
            this.contentString += 5
        } else if (view === this.button6p) {
            this.contentString += 6
        } else if (view === this.button7p) {
            this.contentString += 7
        } else if (view === this.button8p) {
            this.contentString += 8
        } else if (view === this.button9p) {
            this.contentString += 9
        } else if (view === this.buttonBackSpaceP) {
            if (this.contentString.length > 0) {
                this.contentString =
                    this.contentString.substring(0, this.contentString.length - 1)
            }
        } else if (view === this.searchButton) {
            if (this.contentString.isEmpty()) {
                showShortToast(getContextString(R.string.please_input_article_number))
                return
            }
            if (this.dialogSelectArticleListener != null) {
                this.dialogSelectArticleListener?.onSelectDialogDismissWIthIndex(this.contentString)
            }
            dismiss()
        } else if (view === this.cancelButton) {
            dismiss()
        }
        if (this.contentString.length > 5) {
            this.contentString = this.contentString.substring(0, 5)
        }
        this.content.text = this.contentString
    }

    fun setListener(listener: DialogSelectArticleListener?) {
        this.dialogSelectArticleListener = listener
    }

    /** 預填初始數字（供 PC 鍵盤直接按數字鍵開啟時使用） */
    fun setInitialInput(digits: String) {
        this.contentString = digits.take(5)
        this.content.text = this.contentString
    }

    /** PC 模式：支援實體鍵盤直接輸入數字、Backspace、Enter 確認、Esc 取消 */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (com.kota.Bahamut.PcModeDetector.isPcMode &&
            event.action == android.view.KeyEvent.ACTION_DOWN &&
            !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
        ) {
            val digit: String? = when (event.keyCode) {
                android.view.KeyEvent.KEYCODE_0, android.view.KeyEvent.KEYCODE_NUMPAD_0 -> if (!event.isShiftPressed) "0" else null
                android.view.KeyEvent.KEYCODE_1, android.view.KeyEvent.KEYCODE_NUMPAD_1 -> if (!event.isShiftPressed) "1" else null
                android.view.KeyEvent.KEYCODE_2, android.view.KeyEvent.KEYCODE_NUMPAD_2 -> if (!event.isShiftPressed) "2" else null
                android.view.KeyEvent.KEYCODE_3, android.view.KeyEvent.KEYCODE_NUMPAD_3 -> if (!event.isShiftPressed) "3" else null
                android.view.KeyEvent.KEYCODE_4, android.view.KeyEvent.KEYCODE_NUMPAD_4 -> if (!event.isShiftPressed) "4" else null
                android.view.KeyEvent.KEYCODE_5, android.view.KeyEvent.KEYCODE_NUMPAD_5 -> if (!event.isShiftPressed) "5" else null
                android.view.KeyEvent.KEYCODE_6, android.view.KeyEvent.KEYCODE_NUMPAD_6 -> if (!event.isShiftPressed) "6" else null
                android.view.KeyEvent.KEYCODE_7, android.view.KeyEvent.KEYCODE_NUMPAD_7 -> if (!event.isShiftPressed) "7" else null
                android.view.KeyEvent.KEYCODE_8, android.view.KeyEvent.KEYCODE_NUMPAD_8 -> if (!event.isShiftPressed) "8" else null
                android.view.KeyEvent.KEYCODE_9, android.view.KeyEvent.KEYCODE_NUMPAD_9 -> if (!event.isShiftPressed) "9" else null
                else -> null
            }
            if (digit != null) {
                if (this.contentString.length < 5) {
                    this.contentString += digit
                    this.content.text = this.contentString
                }
                return true
            }
            when (event.keyCode) {
                android.view.KeyEvent.KEYCODE_DEL -> {
                    onClick(this.buttonBackSpaceP)
                    return true
                }
                android.view.KeyEvent.KEYCODE_ENTER,
                android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    if (event.repeatCount == 0) onClick(this.searchButton)
                    return true
                }
                android.view.KeyEvent.KEYCODE_ESCAPE -> {
                    if (event.repeatCount == 0) dismiss()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    public override fun show() {
        super.show()
    }
}
