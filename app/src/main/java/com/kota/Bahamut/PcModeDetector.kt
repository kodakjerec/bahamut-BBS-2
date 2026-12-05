package com.kota.Bahamut

import android.content.Context
import android.content.pm.PackageManager

/**
 * [PcModeDetector] - 偵測是否在電腦環境 (Google Play Games on PC、ChromeOS 等) 執行。
 *
 * 使用 `android.hardware.type.pc` 系統功能判斷，結果會快取。
 * 使用方式：`PcModeDetector.isPcMode`（需先於 Application.onCreate 呼叫 [init]）。
 */
object PcModeDetector {

    private const val FEATURE_PC = "android.hardware.type.pc"
    private const val FEATURE_PLAY_GAMES_PC = "com.google.android.play.feature.HPE_EXPERIENCE"
    private const val FEATURE_CHROMEOS = "org.chromium.arc"

    @Volatile
    private var cached: Boolean? = null

    /** 初始化並快取偵測結果 */
    fun init(context: Context) {
        cached = detect(context.applicationContext)
    }

    /** 是否為 PC 模式。未初始化時回傳 false。 */
    val isPcMode: Boolean
        get() = cached ?: false

    private fun detect(context: Context): Boolean {
        val pm = context.packageManager
        return pm.hasSystemFeature(FEATURE_PC) ||
            // Google Play Games on PC 官方建議的偵測方式
            pm.hasSystemFeature(FEATURE_PLAY_GAMES_PC) ||
            // ChromeOS (ARC)
            pm.hasSystemFeature(FEATURE_CHROMEOS) ||
            // 後備：Play Games on PC 模擬環境的裝置資訊
            (android.os.Build.MANUFACTURER.equals("HPE", ignoreCase = true) &&
                android.os.Build.MODEL.contains("HP Engage", ignoreCase = true))
    }
}
