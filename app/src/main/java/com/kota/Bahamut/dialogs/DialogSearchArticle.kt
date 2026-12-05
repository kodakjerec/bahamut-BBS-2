package com.kota.Bahamut.dialogs

import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioGroup
import com.kota.Bahamut.R
import com.kota.Bahamut.service.CommonFunctions
import com.kota.asFramework.dialog.ASDialog
import com.kota.asFramework.ui.ASToast
import java.util.Vector

class DialogSearchArticle : ASDialog(), View.OnClickListener {
    private var mainLayout: LinearLayout
    private var authorBlock: LinearLayout
    private var authorLabel: EditText
    private var cancelButton: Button
    private var searchButton: Button
    private var gyField: EditText
    private var headerBlock: LinearLayout
    private var keywordBlock: LinearLayout
    private var markBlock: LinearLayout
    private var keywordLabel: EditText
    private var markRadio: RadioGroup
    private lateinit var listener: DialogSearchArticleListener
    override val name: String?
        get() = "BahamutBoardSearchDialog"

    init {
        requestWindowFeature(1)
        setContentView(R.layout.dialog_search_article)
        window?.setBackgroundDrawable(null)
        setTitle("搜尋文章")

        mainLayout = findViewById(R.id.dialog_search_article_layout)
        keywordLabel = mainLayout.findViewById(R.id.Bahamut_Dialog_Search_keyword)
        authorLabel = mainLayout.findViewById(R.id.Bahamut_Dialog_Search_Author)
        markRadio = mainLayout.findViewById(R.id.Bahamut_Dialog_Search_mark)
        gyField = mainLayout.findViewById(R.id.gy_number_field)
        searchButton = mainLayout.findViewById(R.id.Bahamut_Dialog_Search_Search_Button)
        cancelButton = mainLayout.findViewById(R.id.Bahamut_Dialog_Search_Cancel_Button)
        headerBlock = mainLayout.findViewById(R.id.SearchArticleDialog_headerBlock)
        keywordBlock = mainLayout.findViewById(R.id.SearchArticleDialog_keywordBlock)
        authorBlock = mainLayout.findViewById(R.id.SearchArticleDialog_AuthorBlock)
        markBlock = mainLayout.findViewById(R.id.SearchArticleDialog_markBlock)
        searchButton.setOnClickListener(this)
        cancelButton.setOnClickListener(this)

        setDialogWidth()
    }

    override fun onClick(view: View) {
        if (view === searchButton) {
            val searchOptions = Vector<String>()
            val keyword = keywordLabel.text.toString().replace("\n", "")
            val author = authorLabel.text.toString().replace("\n", "")
            var mark = "NO"
            if (markRadio.checkedRadioButtonId == R.id.Bahamut_Dialog_Search_mark_YES) {
                mark = "YES"
            }
            val gy = gyField.text.toString()
            searchOptions.add(keyword)
            searchOptions.add(author)
            searchOptions.add(mark)
            searchOptions.add(gy)
            if (keyword.isEmpty() && author.isEmpty() && gy.isEmpty()) {
                ASToast.showShortToast(CommonFunctions.getContextString(R.string.input_search_article))
                return
            }
            listener.onSearchDialogSearchButtonClickedWithValues(searchOptions)
        }
        dismiss()
        listener.onSearchDialogCancelButtonClicked()
    }

    fun setListener(listener: DialogSearchArticleListener) {
        this.listener = listener
    }

    fun editContent(searchOptions: Vector<String?>) {
        setTitle("修改搜尋內容")
        searchButton.text = "確定"
        keywordLabel.setText(searchOptions[0])
        authorLabel.setText(searchOptions[1])
        if (searchOptions[2] == "y") markRadio.check(R.id.Bahamut_Dialog_Search_mark_YES)
        gyField.setText(searchOptions[3])
    }

    private var initialFocusAuthor: Boolean = false

    /** PC 模式：開啟時預設聚焦在作者欄 */
    fun focusAuthorOnShow() {
        initialFocusAuthor = true
    }

    override fun show() {
        super.show()
        if (com.kota.Bahamut.PcModeDetector.isPcMode) {
            if (initialFocusAuthor) {
                authorLabel.requestFocus()
            } else {
                keywordLabel.requestFocus()
            }
        }
    }

    /** PC 模式：Alt+K/A/M/G 切換欄位、Alt+1 取消、Alt+2 搜尋、Enter 直接送出、Esc 取消 */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (com.kota.Bahamut.PcModeDetector.isPcMode &&
            event.action == android.view.KeyEvent.ACTION_DOWN &&
            event.repeatCount == 0 &&
            !event.isCtrlPressed && !event.isMetaPressed
        ) {
            if (event.isAltPressed && !event.isShiftPressed) {
                when (event.keyCode) {
                    android.view.KeyEvent.KEYCODE_K -> {
                        keywordLabel.requestFocus()
                        keywordLabel.setSelection(keywordLabel.text?.length ?: 0)
                        return true
                    }
                    android.view.KeyEvent.KEYCODE_A -> {
                        authorLabel.requestFocus()
                        authorLabel.setSelection(authorLabel.text?.length ?: 0)
                        return true
                    }
                    android.view.KeyEvent.KEYCODE_M -> {
                        val nextId = if (markRadio.checkedRadioButtonId == R.id.Bahamut_Dialog_Search_mark_YES) {
                            R.id.Bahamut_Dialog_Search_mark_NO
                        } else {
                            R.id.Bahamut_Dialog_Search_mark_YES
                        }
                        markRadio.check(nextId)
                        findViewById<View>(nextId)?.let {
                            com.kota.asFramework.pageController.ASNavigationController.requestPcFocus(it)
                        }
                        return true
                    }
                    android.view.KeyEvent.KEYCODE_G -> {
                        gyField.requestFocus()
                        gyField.setSelection(gyField.text?.length ?: 0)
                        return true
                    }
                }
            }
            if (!event.isAltPressed && !event.isShiftPressed) {
                when (event.keyCode) {
                    android.view.KeyEvent.KEYCODE_ENTER,
                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        onClick(searchButton)
                        return true
                    }
                    android.view.KeyEvent.KEYCODE_ESCAPE -> {
                        onClick(cancelButton)
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
