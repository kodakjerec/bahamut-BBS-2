# Agent Instructions - Bahamut-BBS-2 (Android)

本專案為使用 Telnet 協定連線至 `bbs.gamer.com.tw` 的巴哈姆特 BBS Android 用戶端（Kotlin / Java 混合程式碼庫，Gradle 建置；另於 `cloud/cloudflare/` 包含輔助用的 Cloudflare Workers）。

## 核心行為原則 (Core Behavioral Principles)

### 1. 回答語言
- 一律使用**繁體中文**回答。
- 任何自動產生或建議的 Git Commit Message，**強制一律使用繁體中文**。

### 2. Git 操作規範 (CRITICAL)
- **切勿主動替使用者建構或執行 Git 指令**（包括但不限於 `git add`、`git commit`、`git push`、`git checkout`、`git merge`、`git branch` 等）。
- **版本控制與程式碼提交完全交由使用者自行決定與操作**。
- 完成任務後，只需清楚說明**修改原因、變更內容與測試/驗證結果**即可，**嚴禁在回覆結尾主動提供任何 Git 提交指令範例**（除非使用者主動要求詢問 Git 操作）。
- **Commit Message 語言規範**：若使用者要求提供或在任何情境下自動產生 Commit Message，**強制一律使用繁體中文**撰寫，嚴禁使用英文或簡體中文。

### 3. 建置與發布操作規範 (CRITICAL)
- **切勿主動執行任何建置、編譯、打包或雲端部署指令**（包括但不限於 `gradlew build`、`assembleDebug`、`assembleRelease`、`bundleRelease`、`compileDebugKotlin`、`wrangler deploy` 等），避免耗時並浪費 token。
- **建置、編譯測試、簽章打包與 Cloudflare Worker 部署完全交由使用者自行決定與操作**（除非使用者明確要求執行特定指令）。
- 修改程式碼後，請透過仔細閱讀與靜態檢視確認語法、型別、匯入與邏輯正確性即可。

### 4. 程式碼維護與最小修改原則
- 保留既有程式碼的所有註解與說明，嚴禁無故刪除或重構無關邏輯。
- 遵循最小修改原則，專注解決使用者提出的需求，不隨意更動未受影響的檔案。
- 務必遵守本專案核心防雷規範（詳見 `.github/copilot-instructions.md`）：
  - UI 更新必須在主執行緒進行，背景作業使用 `ASCoroutine.runInNewCoroutine`，切回主執行緒使用 `ASCoroutine.ensureMainThread`，勿直接使用 `Handler` 或 `runOnUiThread`。
  - `ListView` Adapter 更新僅呼叫單次 `safeNotifyDataSetChanged()`，避免重複通知導致崩潰。
  - 移除列表區塊或項目時必須正確回收物件池（`recycleItem` / `recycleBlock`），避免記憶體流失。
  - 顏色與主題樣式一律透過 `?attr/bahamut_*` 或主題工具取得，勿硬編碼色碼，以維持深色模式與電子墨水螢幕相容性。

---

## 模組指引與文件路由 (Documentation Routing - Single Source of Truth)

專案的架構模式、防雷守則與各模組規格皆已收錄於 `.github/` 目錄。**涉及具體業務邏輯、UI 元件或底層協定時，實作前務必先按表查閱對應文件，勿仰賴臆測：**

| 領域 / 任務 | 參考文件路徑 | 查閱時機 |
|---|---|---|
| **專案總覽與核心防雷守則** | `.github/copilot-instructions.md` ⭐ **必讀** | 了解執行緒模型、區塊分頁、物件池、狀態機與常見陷阱時 |
| **所有模組文件總目錄** | `.github/instructions/README.md` | 快速查找 `com.kota` 全模組說明與常見問題速查時 |
| **整體架構與套件結構** | `.github/instructions/ARCHITECTURE.md`、`.github/instructions/com.kota-structure.md` | 了解整體分層架構與 `com.kota` 套件佈局時 |
| **執行緒與 Coroutines** | `.github/instructions/asFramework-thread.md` | 處理非同步作業、`ASCoroutine` / `ASRunner` 與主執行緒切換時 |
| **頁面導航與生命週期** | `.github/instructions/asFramework-pageController.md` | 修改 `ASNavigationController`、`PageContainer` 或頁面切換邏輯時 |
| **對話框與 UI 元件** | `.github/instructions/asFramework-dialog.md`、`.github/instructions/asFramework-ui.md`、`.github/instructions/Bahamut-dialogs.md` | 修改共用對話框、自訂 UI 元件或業務對話框時 |
| **列表頁面與區塊載入** | `.github/instructions/Bahamut-listPage.md` | 修改 `TelnetListPage`、20 項/區塊分頁、Adapter 更新或物件池時 |
| **BBS 命令與業務頁面** | `.github/instructions/Bahamut-command.md`、`.github/instructions/Bahamut-pages.md` | 新增/修改 Telnet 命令、看板/文章/精華區等頁面邏輯時 |
| **主題系統與深色模式** | `.github/instructions/Bahamut-theme.md` | 調整配色、深色模式、電子墨水模式或 `ThemeStore` 時 |
| **資料模型與本地儲存** | `.github/instructions/Bahamut-dataModels.md`、`.github/instructions/Bahamut-service.md` | 調整本地設定、書籤、歷史紀錄或背景服務時 |
| **Telnet 協定與 ANSI 解析** | `.github/instructions/telnet.md`、`.github/instructions/telnet-model.md`、`.github/instructions/telnet-reference.md`、`.github/instructions/telnet-logic.md` | 修改連線管理、`TelnetFrame`、ANSI 色碼/按鍵解析或狀態處理時 |
| **終端機文字顯示與編碼** | `.github/instructions/telnetUI-textView.md`、`.github/instructions/textEncoder.md`、`.github/instructions/dataPool.md` | 修改終端機字體渲染、Big5/UTF-8 編碼轉換或緩衝池時 |
| **浮動工具列** | `.github/instructions/toolBarFloating.md` | 修改浮動工具列互動或排版時 |
| **PC 模式與鍵盤熱鍵** | `.github/instructions/pc-mode-shortcuts.md` | 調整 PC 模式偵測、焦點外框、`F1`/`F2`/`Alt` 熱鍵或對話框鍵盤操作時 |
| **Gradle 建置設定** | `build.gradle`、`app/build.gradle`、`settings.gradle` | 確認 Android SDK、Kotlin 版本、依賴套件或 R8 設定時 |

---

## 任務執行與交付工作流程 (Workflow)

1. **查閱路由**：根據任務領域，先讀取上方路由表對應的 `.github/copilot-instructions.md` 與 `.github/instructions/**` 文件。
2. **精準實作**：嚴格遵循專案架構守則與最小修改原則撰寫程式碼，保留原有註解。
3. **靜態檢查**：
   - 透過程式碼審閱確認語法、型別、import 與邏輯正確性；**嚴禁主動執行任何 Gradle build / 編譯指令或 Cloudflare Worker 部署指令**（除非使用者明確要求），避免浪費 token。
4. **交付回報**：清晰列出修改原因、變更檔案與驗證成果；**由使用者自行決定與執行後續的 Git 提交**。
