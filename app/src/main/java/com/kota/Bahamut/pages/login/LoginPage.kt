package com.kota.Bahamut.pages.login

import android.util.Log
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import com.kota.Bahamut.BahamutPage
import com.kota.Bahamut.R
import com.kota.Bahamut.dataModels.UrlDatabase
import com.kota.Bahamut.dialogs.DialogWebLoginSettings
import com.kota.Bahamut.service.MyBillingClient
import com.kota.Bahamut.service.SyncManager
import com.kota.Bahamut.service.TempSettings
import com.kota.Bahamut.service.TempSettings.clearTempSettings
import com.kota.Bahamut.service.UserSettings
import com.kota.asFramework.dialog.ASAlertDialog
import com.kota.asFramework.dialog.ASDialog
import com.kota.asFramework.dialog.ASProcessingDialog
import com.kota.asFramework.thread.ASCoroutine
import com.kota.telnet.TelnetClient
import com.kota.telnetUI.TelnetPage
import com.kota.telnetUI.TelnetView

class LoginPage : TelnetPage() {
    var cacheTelnetView: Boolean = false
    var errorCount: Int = 0
    var loginListener: View.OnClickListener = View.OnClickListener { v: View? ->
        username = (findViewById(R.id.Login_UsernameEdit) as EditText).text.toString().trim()
        password = (findViewById(R.id.Login_passwordEdit) as EditText).text.toString().trim()
        checkWebSignIn = (findViewById(R.id.LoginWebSignInCheckBox) as CheckBox).isChecked

        val errMessage = if (username.isEmpty() && password.isEmpty()) {
            "帳號、密碼不可為空，請重新輸入。"
        } else if (username.isEmpty()) {
            "帳號不可為空，請重新輸入。"
        } else if (password.isEmpty()) {
            "密碼不可為空，請重新輸入。"
        } else {
            null
        }
        if (errMessage != null) {
            ASAlertDialog.showErrorDialog(errMessage, this@LoginPage)
        } else {
            login()
        }
    }
    var username: String = "" // 使用者名稱
    var password: String = "" // 密碼
    var checkWebSignIn: Boolean = false // 是否勾選Web登入
    var dialogRemoveLoginUser: ASAlertDialog? = null // 刪除重複登入對話框
    var dialogSaveUnfinishedArticle: ASDialog? = null // 儲存未完成文章對話框
    var telnetView: TelnetView? = null // Telnet視圖

    override val pageLayout: Int
        get() = R.layout.login_page

    override val pageType: Int
        get() = BahamutPage.BAHAMUT_LOGIN

    override fun onPageDidLoad() {
        // 清空暫存和執行中變數
        clearTempSettings() // 清除暫存資料
        try {
            UrlDatabase(context).use { urlDatabase ->  // 清除URL資料庫
                urlDatabase.clearDb()
            }
        } catch (_: Exception) {
            Log.e(javaClass.simpleName, "initial fail")
        }

        // 登入
        navigationController.setNavigationTitle("勇者登入")
        findViewById(R.id.Login_loginButton)!!.setOnClickListener(loginListener)
        // checkbox區塊點擊
        val checkBox = findViewById(R.id.Login_loginRememberCheckBox) as CheckBox
        checkBox.setOnCheckedChangeListener { _, isChecked ->
            UserSettings.propertiesSaveLogonUser = isChecked
        }
        findViewById(R.id.loginRememberLabel)?.setOnClickListener {
            checkBox.isChecked = !checkBox.isChecked
        }
        // web登入
        val webLoginCheckBox = findViewById(R.id.LoginWebSignInCheckBox) as CheckBox
        webLoginCheckBox.setOnCheckedChangeListener { _, isChecked ->
            UserSettings.propertiesWebSignIn = isChecked
        }
        findViewById(R.id.LoginWebSignInLabel)?.setOnClickListener {
            webLoginCheckBox.isChecked = !webLoginCheckBox.isChecked
            if (webLoginCheckBox.isChecked) {
                if (UserSettings.propertiesWebUsername.isEmpty() || UserSettings.propertiesWebPassword.isEmpty()) {
                    DialogWebLoginSettings().show()
                }
            }
        }
        // web登入設定按鈕
        findViewById(R.id.LoginWebSignInSettings)?.setOnClickListener {
            DialogWebLoginSettings().show()
        }
        // TelnetView
        telnetView = findViewById(R.id.Login_TelnetView) as TelnetView?

        // 讀取預設勇者設定
        loadLogonUser()

        // VIP 區塊顯示狀態
        val blockWebSignIn = findViewById(R.id.BlockWebSignIn)
        if (UserSettings.propertiesVIP) {
            blockWebSignIn?.visibility = View.VISIBLE
        } else if (UserSettings.propertiesUsername.isNotEmpty()) {
            // 若當前不是 VIP 且已載入帳號，才非同步確認雲端購買紀錄並即時更新 VIP 介面
            MyBillingClient.checkPurchaseHistoryCloud { _ ->
                ASCoroutine.ensureMainThread {
                    blockWebSignIn?.visibility = if (UserSettings.propertiesVIP) View.VISIBLE else View.GONE
                }
            }
        }
    }

    @Synchronized
    override fun onPagePreload(): Boolean {
        return handleNormalState()
    }

    /** 按下返回 */
    override fun onBackPressed(): Boolean {
        TelnetClient.myInstance!!.close()
        return true
    }

    override fun getPcShortcutHelpTitle(): String = "鍵盤操作說明 - 勇者登入"

    override fun getPcShortcutHelp(): List<Pair<String, String>> = listOf(
        "Enter" to "登入",
        "Esc" to "斷線返回"
    )

    /** PC 鍵盤: Enter 登入 */
    override fun onPcKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        return when (keyCode) {
            android.view.KeyEvent.KEYCODE_ENTER,
            android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                loginListener.onClick(findViewById(R.id.Login_loginButton))
                true
            }
            else -> false
        }
    }

    override fun onPageDidDisappear() {
        clear()
    }

    override fun onPageDidUnload() {
        telnetView = null
        dialogRemoveLoginUser = null
        dialogSaveUnfinishedArticle = null

        super.onPageDidUnload()
    }

    override fun onPageRefresh() {
        if (telnetView != null) {
            setFrameToTelnetView()
        }
    }

    override fun onPageWillDisappear() {
        ASProcessingDialog.dismissProcessingDialog()
    }

    override fun clear() {
        errorCount = 0
        cacheTelnetView = false
    }

    fun handleNormalState(): Boolean {
        val row23 = TelnetClient.model.getRowString(23)
        val cursor = TelnetClient.model.cursor
        if (row23.endsWith("再見 ...")) {
            onLoginAccountOverLimit()
            return false
        } else if (row23.startsWith("您想刪除其他重複的 login")) {
            onCheckRemoveLogonUser()
            return false
        } else if (row23.startsWith("★ 密碼輸入錯誤") && cursor.row == 23) {
            errorCount++
            onPasswordError()
            TelnetClient.myInstance!!.sendStringToServer("")
            return false
        } else if (row23.startsWith("★ 錯誤的使用者代號") && cursor.row == 23) {
            errorCount++
            onUsernameError()
            TelnetClient.myInstance!!.sendStringToServer("")
            return false
        } else if (cursor.equals(23, 16)) {
            // 開啟"自動登入中"
            if (UserSettings.propertiesAutoToChat) {
                TempSettings.isUnderAutoToChat = true
            }
            sendPassword()
            return false
        } else {
            return true
        }
    }

    /**
     * 讀取預設勇者設定
     */
    fun loadLogonUser() {
        val loginUsernameField = findViewById(R.id.Login_UsernameEdit) as EditText
        val loginPasswordField = findViewById(R.id.Login_passwordEdit) as EditText
        val loginRemember = findViewById(R.id.Login_loginRememberCheckBox) as CheckBox
        val loginWebSignIn = findViewById(R.id.LoginWebSignInCheckBox) as CheckBox
        // 只有propertiesSaveLogonUser: true的登入才需要從Properties拿, 否則直接用預設值
        if (UserSettings.propertiesSaveLogonUser) {
            loginUsernameField.setText(UserSettings.propertiesUsername)
            loginPasswordField.setText(UserSettings.propertiesPassword)
            loginRemember.isChecked = true
            loginWebSignIn.isChecked = UserSettings.propertiesWebSignIn
        }
    }

    /**
     * 儲存勇者設定到屬性
     */
    fun saveLogonUserToProperties() {
        val isLoginRemember = findViewById(R.id.Login_loginRememberCheckBox) as CheckBox
        val username =
            (findViewById(R.id.Login_UsernameEdit) as EditText).text.toString().trim()
        val password =
            (findViewById(R.id.Login_passwordEdit) as EditText).text.toString().trim()

        if (isLoginRemember.isChecked) {
            UserSettings.propertiesUsername = username
            UserSettings.propertiesPassword = password
            UserSettings.propertiesSaveLogonUser = true
            UserSettings.propertiesWebSignIn = (findViewById(R.id.LoginWebSignInCheckBox) as CheckBox).isChecked
        } else {
            UserSettings.propertiesUsername = ""
            UserSettings.propertiesPassword = ""
            UserSettings.propertiesSaveLogonUser = false
        }
    }

    /**
     * 設定TelnetView的畫面
     */
    fun setFrameToTelnetView() {
        val frame = TelnetClient.model.frame!!.clone()
        frame.removeRow(23)
        frame.removeRow(22)
        telnetView!!.frame = frame
    }

    /**
     * 登入
     */
    fun login() {
        ASProcessingDialog.showProcessingDialog("登入中")
        ASCoroutine.runInNewCoroutine {
            TelnetClient.myInstance!!.sendStringToServer(username)
        }
    }

    /**
     * 檢查是否刪除重複登入
     */
    fun onCheckRemoveLogonUser() {
        ASCoroutine.ensureMainThread {
            ASProcessingDialog.dismissProcessingDialog()
            if (dialogRemoveLoginUser == null) {
                dialogRemoveLoginUser = ASAlertDialog.createDialog().setTitle("提示")
                    .setMessage("您想刪除其他重複的登入嗎？").addButton("否").addButton("是")
                    .setListener { aDialog: ASAlertDialog?, index: Int ->
                        if (index == 0) {
                            TelnetClient.myInstance!!.sendStringToServer("n")
                        } else {
                            TelnetClient.myInstance!!.sendStringToServer("y")
                        }
                        dialogRemoveLoginUser = null
                        ASProcessingDialog.showProcessingDialog("登入中")
                    } as ASAlertDialog?
            }
            dialogRemoveLoginUser!!.show()
        }
    }

    /**
     * 密碼錯誤
     */
    fun onPasswordError() {
        if (errorCount < 3) {
            ASCoroutine.ensureMainThread {
                ASProcessingDialog.dismissProcessingDialog()
                ASAlertDialog.createDialog().setTitle("勇者密碼錯誤")
                    .setMessage("勇者密碼錯誤，請重新輸入勇者密碼").addButton("確定")
                    .scheduleDismissOnPageDisappear(this@LoginPage).show()
            }
        } else {
            onLoginErrorAndDisconnected()
        }
    }

    /**
     * 使用者名稱錯誤
     */
    fun onUsernameError() {
        if (errorCount < 3) {
            ASCoroutine.ensureMainThread {
                ASProcessingDialog.dismissProcessingDialog()
                ASAlertDialog.createDialog().setTitle("勇者代號錯誤")
                    .setMessage("勇者代號錯誤，請重新輸入勇者代號").addButton("確定")
                    .scheduleDismissOnPageDisappear(this@LoginPage).show()
            }
        } else {
            onLoginErrorAndDisconnected()
        }
    }

    /**
     * 登入錯誤並斷線
     */
    fun onLoginErrorAndDisconnected() {
        ASCoroutine.ensureMainThread {
            ASProcessingDialog.dismissProcessingDialog()
            ASAlertDialog.createDialog().setTitle("斷線")
                .setMessage("帳號密碼輸入錯誤次數過多，請重新連線。").addButton("確定").show()
        }
    }

    /**
     * 傳送密碼
     */
    fun sendPassword() {
        TelnetClient.myInstance!!.sendStringToServer(password)
    }

    /**
     * 登入成功
     */
    fun onLoginSuccess() {
        // 存檔客戶資料
        TelnetClient.myInstance!!.username = username
        saveLogonUserToProperties()

        // 登入時重試本機待送達佇列；唯有當不是 VIP 才做購買狀態檢查
        MyBillingClient.processPendingPurchases()
        if (!UserSettings.propertiesVIP) {
            MyBillingClient.checkPurchaseHistoryQuery()
        }

        // 雲端同步
        SyncManager.performLoginSync()

        // 背景檢查並更新「還原網址」主機清單設定
        UserSettings.syncRestoreUrlsConfig()

        // 調用 Web 登入與自動簽到
        if (checkWebSignIn || UserSettings.propertiesWebSignIn) {
            WebAutoSignInManager.onLoginSuccess(context)
        }
    }

    /**
     * 儲存未完成文章
     */
    fun onSaveArticle() {
        if (dialogSaveUnfinishedArticle == null) {
            dialogSaveUnfinishedArticle =
                ASAlertDialog.createDialog().setTitle("提示").setMessage("您有一篇文章尚未完成")
                    .addButton("放棄").addButton("寫入暫存檔")
                    .setListener { aDialog: ASAlertDialog?, index: Int ->
                        when (index) {
                            0 -> TelnetClient.myInstance!!.sendStringToServer("Q")
                            1 -> TelnetClient.myInstance!!.sendStringToServer("S")
                        }
                        dialogSaveUnfinishedArticle = null
                    }.scheduleDismissOnPageDisappear(this)
            dialogSaveUnfinishedArticle!!.show()
        }
    }

    /**
     * 帳號重覆登入超過上限
     */
    fun onLoginAccountOverLimit() {
        ASCoroutine.ensureMainThread {
            ASProcessingDialog.dismissProcessingDialog()
            ASAlertDialog.createDialog().setTitle("警告")
                .setMessage("您的帳號重覆登入超過上限，請選擇刪除其他重複的登入或將其它帳號登出。")
                .addButton("確定").show()
        }
    }
}
