# PC 模式偵測與鍵盤操作規範 (Google Play Games on PC / ChromeOS)

本文件整理 `Bahamut-BBS-2` 專為電腦版環境（Google Play Games on PC、ChromeOS 等）實作的 PC 模式偵測、焦點視覺提示、彈出式視窗整合、鍵盤熱鍵設計原則與完整按鍵對照表，供後續擴充新頁面或維護使用。

---

## 一、PC 模式偵測 (`PcModeDetector`)

- 檔案：[PcModeDetector.kt](../../app/src/main/java/com/kota/Bahamut/PcModeDetector.kt)
- 初始化位置：[ASNavigationController.kt](../../app/src/main/java/com/kota/asFramework/pageController/ASNavigationController.kt) 的 `onCreate()`（以及 `MyApplication.onCreate()`），不依賴 `AndroidManifest.xml` 是否宣告 `android:name=".MyApplication"`，確保啟動 Activity 時一定會完成偵測並快取結果。
- 偵測條件（任一成立即為 PC 模式）：
  1. `PackageManager.hasSystemFeature("android.hardware.type.pc")`
  2. `PackageManager.hasSystemFeature("com.google.android.play.feature.HPE_EXPERIENCE")`（Google Play Games on PC）
  3. `PackageManager.hasSystemFeature("org.chromium.arc")`（ChromeOS）
  4. 後備判斷：`Build.MANUFACTURER == "HPE"` 且 `Build.MODEL` 包含 `"HP Engage"`
- 使用方式：
  ```kotlin
  if (PcModeDetector.isPcMode) {
      // 僅在電腦版執行的功能
  }
  ```
- 首頁（`StartPage`）右上角版本文字在 PC 模式下會附加 `\nPC mode` 以利辨識。

---

## 二、通用按鍵分層設計規範

為避免 BBS 傳統操作、文字輸入與 App 專屬 UI 操作互相衝突，全專案統一遵守以下按鍵分層原則：

| 分層 | 推薦按鍵 | 用途與原則 |
|---|---|---|
| **全域說明** | **`F1`**（備案 `Alt+/`） | 開啟目前頁面的鍵盤操作說明小視窗（`DialogPcShortcutHelp`），再按 `F1` / `Alt+/` / `Esc` / `Enter` 關閉 |
| **頁面選單** | **`F2`** | 開啟目前頁面的右上角選單或右側滑出選單（取代 `Alt+M`，避免 Windows 系統對 `Alt+字母` 發出提示音） |
| **BBS 原生操作** | 單鍵、`Shift`、`Ctrl` | 完全沿用巴哈姆特 BBS Telnet 熱鍵（如 `p/n/P/N/r/q/d/g/y/s/[/]/=/Ctrl+P/Ctrl+Q/Tab/$/1~9`） |
| **App 專屬功能** | **`Alt` 組合鍵** | 跳轉輸入區塊（`Alt+H/C/Q/R/S/K/A/M/G`）、觸發底部工具列或選項按鈕（`Alt+1` ~ `Alt+0`） |
| **返回／取消** | **`Esc`**（列表／閱讀頁含 `q`、`←`） | 返回上一頁、關閉側邊選單或取消對話框 |

> **避開 Windows／模擬器系統保留鍵**：切勿使用 `Alt+Tab`、`Alt+F4`、`Alt+Space`、`Alt+Enter`。

---

## 三、焦點外框與列表焦點架構

### 1. 一般元件與所有彈出式視窗焦點外框
- 樣式檔：[pc_focus_outline.xml](../../app/src/main/res/drawable/pc_focus_outline.xml)（2dp 淡藍外框 `#A64FC3F7` + 極淡底色 `#1A4FC3F7`）。
- 繪製機制：[ASNavigationController.attachPcFocusOutline(window)](../../app/src/main/java/com/kota/asFramework/pageController/ASNavigationController.kt)
  - 使用 Android 原生 `decorView.overlay.add(outline)`（`ViewOverlay`）在視窗最頂層依 `getLocationInWindow` 即時對齊焦點元件。
  - **優點**：不修改元件本身的 `foreground` / `background`（不會被 `MaterialButton` 吃掉），也不新增子 View（不會撐大 `WRAP_CONTENT` 對話框造成灰底）。
  - 程式主動聚焦按鈕時一律呼叫 `ASNavigationController.requestPcFocus(view)`，確保在 touch mode 下也能取得焦點，並在失去焦點時自動還原 `isFocusableInTouchMode = false`，不影響滑鼠單擊。
- 按鈕配色防雷：各主題的 `state_focused` 背景與字色一律維持與正常狀態一致（不可設 `@color/transparent` 導致深底配黑字消失，也不可留刺眼亮綠／亮橘底色），統一由淡藍外框標示焦點。

### 2. 列表焦點管理（`ASListView` / `TelnetListPage` / `TelnetListPage2`）
- 列表本身自行繪製焦點項目外框（不受 touch mode 隱藏系統 selector 影響）：
  - `ListView` 頁面（`BoardMainPage`、`MailBoxPage`、`BoardEssencePage` 及側邊選單）：使用 [ASListView.kt](../../app/src/main/java/com/kota/asFramework/ui/ASListView.kt)（`pcFocusEnabled = true`、`movePcFocusBy`、`movePcFocusPage`、`activatePcFocusItem`）。
  - `RecyclerView` 頁面（`ClassPage`、`BookmarkManagePage`）：使用 [TelnetListPage2.kt](../../app/src/main/java/com/kota/Bahamut/listPage/TelnetListPage2.kt)（`FOCUS_BLOCK_DESCENDANTS` + `ItemDecoration` 疊畫外框）。
- **回到畫面時的統一聚焦規則**（`TelnetListPage.applyPcFocus`）：
  1. 若有紀錄上次瀏覽項目（`pcFocusPosition`）且該項目目前仍在畫面上 → 聚焦該項目。
  2. 若無紀錄或該項目已不在畫面上 → 聚焦於目前畫面可見列表的**正中間**。
  3. 若透過搜尋／輸入編號指定項目 → 捲動並直接聚焦該指定項目。

### 3. 全域按鍵分派與殘留 `ACTION_UP` 吸收
- [ASNavigationController.dispatchKeyEvent](../../app/src/main/java/com/kota/asFramework/pageController/ASNavigationController.kt) 在 View 消費前優先分派給最上層 `ASViewController.onPcKeyDown(keyCode, event)`。
- 允許長按連發的導覽鍵：`DPAD_UP`、`DPAD_DOWN`、`PAGE_UP`、`PAGE_DOWN`（切文章頁面須自行擋 `event.repeatCount > 0`）。
- 凡於 `ACTION_DOWN` 被 PC 熱鍵消費的按鍵，皆透過 `markPcKeyDownConsumed` / `consumePendingPcKeyUp` 跨 Activity 與 Dialog 吸收對應的 `ACTION_UP`，避免殘留事件觸發系統提示音。

---

## 四、所有彈出式視窗通用邏輯 (`ASDialog` & `DialogShortenImage`)

- 共用實作：[ASDialog.kt](../../app/src/main/java/com/kota/asFramework/dialog/ASDialog.kt)（`attachPcDialogSupport`、`handlePcDialogKeyEvent`）。
- 全專案 19 個 `ASDialog` 子類與 1 個 `AppCompatActivity` 對話框（[DialogShortenImage.kt](../../app/src/main/java/com/kota/Bahamut/dialogs/DialogShortenImage.kt)）皆使用完全相同的邏輯：
  1. 顯示時自動掛載 `ViewOverlay` 淡藍焦點外框。
  2. 若開啟當下無焦點，自動聚焦第一個可見 `EditText` 或 `Button`。
  3. `Alt+1` ~ `Alt+0`：依序觸發底部 `R.id.toolbar`（或所有可見 `Button`）由左至右對應的項目。
  4. `Esc`：取消關閉。
- 特殊對話框擴充：
  - [DialogSelectArticle.kt](../../app/src/main/java/com/kota/Bahamut/dialogs/DialogSelectArticle.kt)：支援 `setInitialInput(digit)` 預填第一位數、實體鍵盤 `0`~`9`、`Backspace`、`Enter` 確認、`Esc` 取消。
  - [DialogSearchBoard.kt](../../app/src/main/java/com/kota/Bahamut/dialogs/DialogSearchBoard.kt)：開啟自動聚焦關鍵字欄、`Enter` 搜尋、`Esc` 取消。
  - [DialogSearchArticle.kt](../../app/src/main/java/com/kota/Bahamut/dialogs/DialogSearchArticle.kt)：支援 `focusAuthorOnShow()`、`Alt+K`（關鍵字）、`Alt+A`（作者）、`Alt+M`（切換 m 標記）、`Alt+G`（GY 下限）、`Alt+1`/`Esc` 取消、`Alt+2`/`Enter` 搜尋。
  - [DialogPcShortcutHelp.kt](../../app/src/main/java/com/kota/Bahamut/dialogs/DialogPcShortcutHelp.kt)：兩欄排版（左欄列完再列右欄）、`22sp` 字體、寬度 92%，按 `F1`/`Alt+/`/`Esc`/`Enter` 關閉。

---

## 五、各頁面鍵盤熱鍵總覽

| 頁面 | 檔案 | 熱鍵摘要 |
|---|---|---|
| **勇者入口** | `StartPage.kt` | `Enter` 直接連線（PC 跳過通知權限流程）、`Esc` 離開 |
| **勇者登入** | `LoginPage.kt` | `Enter` 登入、`Esc` 斷線返回 |
| **主功能表** | `MainPage.kt` | `B` 佈告、`C` 分組、`F` 最愛、`M` 信箱、`U` 設定、`G` 登出（立即聚焦，按 `Enter`/空白進入） |
| **看板列表／我的最愛** | `ClassPage.kt` | `r/→/Enter` 進入、`q/←/Esc` 返回、`p/↑`、`n/↓`、`P/Ctrl+B/PgUp`、`N/Ctrl+F/PgDn`、`End/$`、`1~9` 編號跳轉、`s//` 搜尋看板；我的最愛專屬：`d` 移出、`F2` 選單 |
| **看板文章列表** | `BoardMainPage.kt` | `p/↑`、`n/↓`、`P/PgUp`、`N/PgDn`、`r/→/Enter` 閱讀、`q/←/Esc` 返回、`Ctrl+P` 發文、`d` 刪文、`1~9` 跳號、`End/$` 最末篇、`g` 推薦、`Tab` 精華區、`E/T` 載入並自動編輯、`F` 寄回信箱、`[/]`/`=/\` 同標題列表移動並聚焦（`BahamutCommandMoveSameTitle`）、`Ctrl+Q` 查作者、`S` 串接、`~` 搜尋；App 專屬：`F2` 右側選單（開啟時方向鍵直操書籤／紀錄）、`Alt+B` 書籤管理、`Alt+1/2` 書籤／紀錄、`Alt+3/4` 搜尋／選號、`Alt+5/6` 黑名單開關／編輯 |
| **文章閱讀** | `ArticlePage.kt` | `[/↑/-/<` 上一篇、`]/↓/+/>` 下一篇、`=/\` 最前篇、`;` 最後篇、`PgUp`/`PgDn`/`Space` 捲動（文字／Telnet 雙模式）、`g` 推薦、`y` 回應、`//?` 搜標題、`a/A` 搜作者、`q/←/Esc` 返回；App 專屬：`F2` 選項選單、`Alt+1~7`（推文/模式/工具列/黑名單/連結/寄信/全圖）、`Alt+E/D` 修改／刪除（限本人） |
| **書籤管理** | `BookmarkManagePage.kt` | `p/↑`、`n/↓`、`PgUp/PgDn`、`r/→/Enter` 套用搜尋、`e/Alt+E` 修改、`d/Del` 刪除、`F2` 右上選單、`Alt+1/2` 書籤／紀錄、`q/←/Esc` 返回 |
| **我的信箱** | `MailBoxPage.kt` | `p/↑`、`n/↓`、`P/PgUp`、`N/PgDn`、`1~9` 跳號、`End/$` 最末筆、`r/→/Enter` 讀信、`y/R` 回信、`d` 刪信、`q/←/Esc` 返回 |
| **信件閱讀** | `MailPage.kt` | `[/↑/p` 前一封、`]/↓/n` 下一封、`PgUp`/`PgDn`/`Space` 捲動、`y/R` 回信、`q/←/Esc` 返回 |
| **發表／編輯文章** | `PostArticlePage.kt` | `Alt+Q` 分類前綴、`Alt+H` 標題、`Alt+C` 內文、`Alt+1~0` 依目前動態顯示順序觸發底部工具列、`Esc` 取消 |
| **撰寫／回覆信件** | `SendMailPage.kt` | `Alt+H` 標題、`Alt+R` 收件人、`Alt+C` 內文、`Alt+1~5` 工具列按鈕、`Esc` 取消 |
| **精華區列表** | `BoardEssencePage.kt` | `p/↑`、`n/↓`、`P/PgUp`、`N/PgDn`、`Home`、`End/$`、`r/→/Enter`、`q/←/Esc` |
| **精華文章閱讀** | `ArticleEssencePage.kt` | `[/↑/p`、`]/↓/n`、`PgUp`/`PgDn`/`Space`、`Alt+1` 切模式、`F2` 選單、`q/←/Esc` |
| **即時訊息主頁** | `MessageMain.kt` | `Alt+S` 搜尋、`Alt+1/2/3`（聊天/名單/設定）、`PgUp/PgDn`、`Esc` |
| **即時訊息對話** | `MessageSub.kt` | `Alt+C` 輸入欄、`Alt+1~5`（符號/表情/短網址/縮圖/送出）、`Alt+0`/`Enter` 送出、`Esc` |

---

## 六、為新頁面擴充 PC 熱鍵的標準步驟

1. 在目標 `ASViewController` 子類覆寫 `onPcKeyDown(keyCode: Int, event: KeyEvent): Boolean`。
2. 覆寫 `getPcShortcutHelpTitle(): String` 與 `getPcShortcutHelp(): List<Pair<String, String>>`，即自動接入全域 `F1` / `Alt+/` 說明小視窗。
3. 若頁面有右上角或側邊選單，統一綁定 `KeyEvent.KEYCODE_F2`；若有自訂底部工具列，統一綁定 `Alt+1`~`Alt+0`。
4. 若頁面有捲動容器 `ASScrollView`（繼承 `LinearLayout`），請使用 `scrollByClamped(dx, dy)`，勿呼叫 `smoothScrollBy`。
