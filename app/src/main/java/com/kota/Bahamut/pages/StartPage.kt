package com.kota.Bahamut.pages

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.RadioButton
import android.widget.RadioGroup
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import com.kota.Bahamut.BahamutPage
import com.kota.Bahamut.PageContainer
import com.kota.Bahamut.R
import com.kota.Bahamut.service.CommonFunctions.getContextString
import com.kota.Bahamut.service.NotificationSettings.getConnectIpAddress
import com.kota.Bahamut.service.NotificationSettings.getConnectMethod
import com.kota.Bahamut.service.NotificationSettings.getShowNotificationPermissionDialog
import com.kota.Bahamut.service.NotificationSettings.setConnectIpAddress
import com.kota.Bahamut.service.NotificationSettings.setConnectMethod
import com.kota.Bahamut.service.NotificationSettings.setShowNotificationPermissionDialog
import com.kota.Bahamut.service.SyncManager
import com.kota.Bahamut.service.TempSettings
import com.kota.asFramework.dialog.ASAlertDialog
import com.kota.asFramework.dialog.ASProcessingDialog
import com.kota.asFramework.pageController.ASNavigationController
import com.kota.asFramework.thread.ASCoroutine
import com.kota.asFramework.ui.ASToast
import com.kota.telnet.TelnetClient
import com.kota.telnetUI.TelnetPage
import com.kota.telnetUI.textView.TelnetTextViewSmall

class StartPage : TelnetPage() {
    /** 連線  */
    private val connectListener = View.OnClickListener {
        onConnectButtonClicked()
    }

    /** 離開  */
    private val exitListener = View.OnClickListener {
        onExitButtonClicked()
    }

    /** 按下教學  */
    private val urlClickListener = View.OnClickListener { v ->
        val url = when (v.id) {
            R.id.Start_instructions -> "https://kodaks-organization-1.gitbook.io/bahabbs-zhan-ba-ha-shi-yong-shou-ce/"
            R.id.Start_Icon_Discord -> "https://discord.gg/YP8dthZ"
            R.id.Start_Icon_Facebook -> "https://www.facebook.com/groups/264144897071532"
            R.id.Start_Icon_Reddit -> "https://www.reddit.com/r/bahachat"
            R.id.Start_Icon_Steam -> "https://steamcommunity.com/groups/BAHACHAT"
            R.id.Start_Icon_Telegram -> "https://t.me/joinchat/MF5hqkuZN3B0NFqSyiz30A"
            else -> null
        }

        url?.let {
            val intent = Intent(Intent.ACTION_VIEW, it.toUri())
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            startActivity(intent)
        }
    }

    /** 避難所  */
    override val pageLayout: Int
        get() = R.layout.start_page

    override val pageType: Int
        get() = BahamutPage.START

    @SuppressLint("SetTextI18n")
    override fun onPageDidLoad() {
        navigationController.setNavigationTitle("勇者入口")
        findViewById(R.id.Start_exitButton)!!.setOnClickListener(exitListener)
        findViewById(R.id.Start_connectButton)!!.setOnClickListener(connectListener)
        findViewById(R.id.Start_instructions)!!.setOnClickListener(urlClickListener)
        // url
        findViewById(R.id.Start_Icon_Discord)!!.setOnClickListener(urlClickListener)
        findViewById(R.id.Start_Icon_Facebook)!!.setOnClickListener(urlClickListener)
        findViewById(R.id.Start_Icon_Reddit)!!.setOnClickListener(urlClickListener)
        findViewById(R.id.Start_Icon_Steam)!!.setOnClickListener(urlClickListener)
        findViewById(R.id.Start_Icon_Telegram)!!.setOnClickListener(urlClickListener)
        // ip位置
        val radioGroup = findViewById(R.id.radioButtonIP) as RadioGroup
        val radioButton1 = findViewById(R.id.radioButtonIP1) as RadioButton
        val radioButton2 = findViewById(R.id.radioButtonIP2) as RadioButton

        // 連線位址
        val connectIp = getConnectIpAddress()
        when (connectIp) {
            radioButton1.text.toString() -> radioButton1.isChecked = true
            else -> radioButton2.isChecked = true
        }
        radioGroup.setOnCheckedChangeListener { _, checkedId ->
            val rb = findViewById(checkedId) as RadioButton
            setConnectIpAddress(rb.text.toString())
        }

        // 連線方式
        val connectMethodGroup = findViewById(R.id.radioButtonConnectMethod) as RadioGroup
        val connectMethodButton1 = findViewById(R.id.radioButtonConnectMethod1) as RadioButton
        val connectMethodButton2 = findViewById(R.id.radioButtonConnectMethod2) as RadioButton

        val connectMethod = getConnectMethod()
        when (connectMethod) {
            connectMethodButton1.text.toString() -> connectMethodButton1.isChecked = true
            else -> connectMethodButton2.isChecked = true
        }
        connectMethodGroup.setOnCheckedChangeListener { _, checkedId ->
            val rb = findViewById(checkedId) as RadioButton
            setConnectMethod(rb.text.toString())
            updateIPSelectionState(
                checkedId == R.id.radioButtonConnectMethod2,
                radioGroup,
                radioButton1,
                radioButton2
            )
        }

        // 初始化時設置狀態
        updateIPSelectionState(
            connectMethodButton2.isChecked,
            radioGroup,
            radioButton1,
            radioButton2
        )

        val packageInfo: PackageInfo
        try {
            packageInfo =
                context!!.packageManager.getPackageInfo(context!!.packageName, 0)
            val versionCode = PackageInfoCompat.getLongVersionCode(packageInfo).toInt()
            val versionName = packageInfo.versionName
            val pcSuffix = if (com.kota.Bahamut.PcModeDetector.isPcMode) "\nPC mode" else ""
            (findViewById(R.id.version) as TelnetTextViewSmall).text = "$versionCode - $versionName$pcSuffix"
        } catch (e: PackageManager.NameNotFoundException) {
            throw RuntimeException(e)
        }
    }

    override fun onPageWillAppear() {
        val pageContainer = PageContainer.instance!!
        pageContainer.cleanStartPage()
        // PC 模式：預設焦點放在「連線」按鈕
        if (com.kota.Bahamut.PcModeDetector.isPcMode) {
            ASNavigationController.requestPcFocus(findViewById(R.id.Start_connectButton))
        }
    }

    override fun onPageDidDisappear() {
        clear()
        super.onPageDidDisappear()
    }

    override fun clear() {
        ASProcessingDialog.dismissProcessingDialog()
        super.clear()
    }

    /** 按下離開  */
    fun onExitButtonClicked() {
        ASProcessingDialog.dismissProcessingDialog()
        SyncManager.uploadBeforeExit {
            navigationController.finish()
        }
    }

    /** 手機: 上一步  */
    override fun onBackPressed(): Boolean {
        onExitButtonClicked()
        return true
    }

    override fun getPcShortcutHelpTitle(): String = "鍵盤操作說明 - 勇者入口"

    override fun getPcShortcutHelp(): List<Pair<String, String>> = listOf(
        "Enter" to "連線",
        "Esc" to "離開"
    )

    /** PC 鍵盤: Enter 連線, Esc 離開  */
    override fun onPcKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        return when (keyCode) {
            android.view.KeyEvent.KEYCODE_ENTER,
            android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                onConnectButtonClicked()
                true
            }
            android.view.KeyEvent.KEYCODE_ESCAPE -> {
                onExitButtonClicked()
                true
            }
            else -> false
        }
    }

    /** 按下連線按鈕  */
    fun onConnectButtonClicked() {
        // PC 模式不需要通知權限流程，直接連線 (Enter 一次即可連線)
        if (com.kota.Bahamut.PcModeDetector.isPcMode) {
            connect()
            return
        }
        // 顯示權限對話框
        if (getShowNotificationPermissionDialog()) {
            connect()
        } else {
            setShowNotificationPermissionDialog(true)
            checkAndRequestNotificationPermission()
        }
    }

    /** 連線  */
    fun connect() {
        val transportType = navigationController.deviceController!!.isNetworkAvailable
        TempSettings.transportType = transportType
        when {
            transportType > -1 -> {
                ASProcessingDialog.showProcessingDialog("連線中")
                val connectIpAddress = getConnectIpAddress()
                ASCoroutine.runInNewCoroutine {
                    TelnetClient.myInstance!!.connect(connectIpAddress, 23)
                }
            }
            else -> ASToast.showShortToast("您未連接網路")
        }
    }

    // 添加輔助方法
    private fun updateIPSelectionState(
        isWebSocket: Boolean,
        ipGroup: RadioGroup,
        ip1: RadioButton,
        ip2: RadioButton
    ) {
        when (isWebSocket) {
            true -> {
                // WebSocket 模式：禁用 IP 選擇
                ipGroup.isEnabled = false
                ip1.isEnabled = false
                ip2.isEnabled = false
                ipGroup.alpha = 0.5f
            }
            false -> {
                // Telnet 模式：啟用 IP 選擇
                ipGroup.isEnabled = true
                ip1.isEnabled = true
                ip2.isEnabled = true
                ipGroup.alpha = 1.0f
            }
        }
    }

    companion object {
        /**
         * 檢查並要求通知權限 (Android 13+)
         */
        fun checkAndRequestNotificationPermission() {
            val controller = ASNavigationController.currentController
            if (controller == null) return

            // 只在 Android 13+ 需要通知權限
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (controller.checkSelfPermission(
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    // 顯示對話框詢問使用者

                    ASAlertDialog.createDialog()
                        .setTitle(getContextString(R.string.notification_permission_title))
                        .setMessage(getContextString(R.string.notification_permission_message))
                        .addButton(getContextString(R.string.notification_permission_later))
                        .addButton(getContextString(R.string.notification_permission_goto_settings))
                        .setDefaultButtonIndex(0)
                        .setListener { _, index ->
                            if (index == 1) {
                                // 前往設定頁面
                                try {
                                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    intent.putExtra(
                                        Settings.EXTRA_APP_PACKAGE,
                                        controller.packageName
                                    )
                                    controller.startActivity(intent)
                                } catch (_: Exception) {
                                    // 如果上面的方法失敗，使用應用設定頁面
                                    try {
                                        val intent =
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                        intent.data = ("package:" + controller.packageName).toUri()
                                        controller.startActivity(intent)
                                    } catch (_: Exception) {
                                        ASToast.showShortToast("無法開啟設定頁面")
                                    }
                                }
                            }
                        }
                        .show()
                }
            }
        }
    }
}
