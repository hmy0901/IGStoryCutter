# IGStoryCutter

專為 **Instagram 限時動態（1 分鐘上限）** 打造的 Android 原生無損影片切分工具。  
純本機離線處理、零外部伺服器依賴，利用關鍵影格對齊技術實現**不重編碼、畫質 100% 無損、極速秒切**。

---

## 功能特色

- **無損關鍵影格切割 (`MediaExtractor` + `MediaMuxer`)**
  - 預設單段上限鎖定 **`59.80` 秒**（可於 `50.00` ～ `59.90` 秒微調），避免 Instagram 因四捨五入進位導致超過 60 秒而被截斷或拒傳。
  - 自動掃描視訊軌道的 Sync Sample（I-frame 關鍵影格），在接近上限時**往前尋找最近一個關鍵影格**作為切點，確保 100% 無損直出、無需等待轉碼。
  - 音訊軌道依視訊切點時間戳（PTS）同步裁切對齊，確保影音完全同步且尾端不會超標。
  - 每段輸出前皆通過 `MediaMetadataRetriever` 驗證實際長度 `< 60000 ms`。
- **相簿寫入與順序保護 (`MediaStore`)**
  - 自動輸出至 `Movies/IGStoryCutter/<原檔名_時間戳>/`，依序命名為 `001.mp4`、`002.mp4`...
  - 寫入時遞增設定 `DATE_ADDED` 與 `DATE_MODIFIED`（每段間隔 +1 秒），確保在 Instagram 限時動態多選上傳時，相簿排序與實際播放順序完全一致。
- **順暢的操作體驗**
  - 支援 App 內挑選影片，或直接從系統相簿「分享」影片至 `IGStoryCutter`。
  - 載入後自動掃描關鍵影格，即時預覽原片總長、預計段數與每段預估秒數。
  - 切分完成後顯示每段實際驗證秒數，並提供「開啟 Instagram」快捷按鈕。
- **Material 3 動態配色與 App 內自動更新**
  - 支援 Android 12+ 動態取色與深色／淺色模式。
  - 內建 GitHub Releases 檢查更新、APK 進度下載與一鍵觸發系統安裝。

---

## 無損關鍵影格切分原理

一般影片剪輯軟體為了切在任意時間點（例如剛好 `59.80` 秒），必須對畫面進行**重新編碼（Re-encoding）**，不僅耗時且會損失畫質。

`IGStoryCutter` 直接在容器與位元流層級操作：
1. 透過 `MediaExtractor` 掃描整部影片視訊軌道的 **I-frame（關鍵影格）時間戳記**。
2. 從目前起點 $t_{\text{start}}$ 出發，尋找滿足 $t_{\text{keyframe}} \le t_{\text{start}} + T_{\max}$ 的**最後一個關鍵影格**作為切點 $t_{\text{end}}$。
3. 使用 `MediaMuxer` 將 $[t_{\text{start}}, t_{\text{end}})$ 區間的視訊與音訊封包直接複製並重設 PTS 時間戳為從 `0` 開始。
4. 由於每個片段都從真正的關鍵影格開始，所有播放器與 Instagram 皆可完美解碼，且速度僅受限於磁碟 I/O，數百 MB 影片也能在幾秒內完成切分。

---

## 下載與安裝

1. 前往本專案的 [Releases 頁面](https://github.com/hmy0901/IGStoryCutter/releases/latest) 下載最新版本的 `IGStoryCutter-vX.X.X.apk`。
2. 在 Android 裝置上點擊 APK 進行安裝（若系統提示「安裝未知應用程式」，請允許權限）。
3. 後續若有新版本發布，App 啟動時會自動提示更新，亦可點擊右上角更新圖示手動檢查。

---

## 系統需求與開發環境

- **Min SDK**：Android 8.0 (API 26)
- **Target SDK**：Android 15 (API 35)
- **技術棧**：Kotlin、Jetpack Compose (Material 3)、Kotlin Coroutines、OkHttp、`MediaExtractor` / `MediaMuxer` / `MediaStore`
