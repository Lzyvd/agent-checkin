package com.agentcheckin.app;

import android.content.Context;

import java.util.HashMap;
import java.util.Locale;

/**
 * 三语文案：简体中文 / 繁體中文 / English。
 * 以简体原文作为 key，缺失的条目自动回落到简体，避免漏翻时出现空白。
 */
public final class Lang {

    public static final int SYSTEM = 0;
    public static final int ZH = 1;
    public static final int TW = 2;
    public static final int EN = 3;

    private static int cur = ZH;
    private static HashMap<String, String> twMap;
    private static HashMap<String, String> enMap;

    /** {简体, 繁體, English} */
    private static final String[][] T = {
            // ---- 导航 / 通用 ----
            {"首页", "首頁", "Home"},
            {"日历", "日曆", "Calendar"},
            {"记录", "紀錄", "History"},
            {"设置", "設定", "Settings"},
            {"好", "好", "OK"},
            {"取消", "取消", "Cancel"},
            {"完成", "完成", "Done"},
            {"知道了", "知道了", "Got it"},
            {"刷新", "重新整理", "Refresh"},
            {"保存", "儲存", "Save"},
            {"返回", "返回", "Back"},
            {"更多", "更多", "More"},
            {"清空", "清空", "Clear"},
            {"清除", "清除", "Clear"},
            {"签到", "簽到", "Check in"},
            {"登录", "登入", "Sign in"},
            {"今天", "今天", "Today"},
            {"昨天", "昨天", "Yesterday"},
            {"月", "月", ""},
            {"日", "日", ""},
            {"周", "週", ""},
            {"积分", "積分", "credits"},
            {"额度", "額度", "quota"},
            {"平台", "平台", "platform"},
            {"成功", "成功", "Success"},
            {"需登录", "需登入", "Sign in"},
            {"未完成", "未完成", "Failed"},

            // ---- 首页 ----
            {"签到中心", "簽到中心", "Check-in"},
            {"登录一次，之后一键领完当日免费额度", "登入一次，之後一鍵領完當日免費額度",
                    "Sign in once, then claim the daily free credits in one tap"},
            {"今日进度", "今日進度", "Today's progress"},
            {"今日已完成", "今日已完成", "All done"},
            {"进行中", "進行中", "In progress"},
            {"全部完成", "全部完成", "All done"},
            {"还需完成 %d 个", "還需完成 %d 個", "%d to go"},
            {"先登录一个平台", "先登入一個平台", "Sign in to a platform first"},
            {"还没有登录任何平台，点下面的卡片登录一次", "還沒有登入任何平台，點下面的卡片登入一次",
                    "No platform signed in yet — tap a card to sign in once"},
            {"今日到账 %s 积分", "今日到帳 %s 積分", "+%s credits today"},
            {"已是登录态的平台点「签到」直接调接口，几秒出结果",
                    "已是登入態的平台點「簽到」直接呼叫介面，幾秒出結果",
                    "Signed-in platforms are claimed through their own APIs in seconds"},
            {"全部平台", "全部平台", "Platforms"},
            {"已登录 %d/%d", "已登入 %d/%d", "Signed in %d/%d"},
            {"已签到", "已簽到", "Claimed"},
            {"今日已签", "今日已簽", "Claimed today"},
            {"未登录 · 先点「登录」保存一次", "未登入 · 先點「登入」儲存一次",
                    "Not signed in · tap Sign in once"},
            {"登录已过期 · 点「登录」重新保存", "登入已過期 · 點「登入」重新儲存",
                    "Session expired · sign in again"},
            {" · 可重试", " · 可重試", " · retry"},
            {"已登录，点「签到」领今日额度", "已登入，點「簽到」領今日額度",
                    "Signed in · tap Check in"},
            {"每日 100 积分，连签 7 天共 1000", "每日 100 積分，連簽 7 天共 1000",
                    "100 credits daily · 1000 for a 7-day streak"},
            {"每日 100 积分，月底清零", "每日 100 積分，月底歸零",
                    "100 credits daily · resets monthly"},
            {"每日 100 Credits", "每日 100 Credits", "100 credits daily"},
            {"每日 400 积分，第 4/7 天 1000", "每日 400 積分，第 4/7 天 1000",
                    "400 credits daily · 1000 on day 4 & 7"},
            {"签到请求直接发往各平台官方域名，Cookie 只保存在本机。",
                    "簽到請求直接發往各平台官方網域，Cookie 只保存在本機。",
                    "Requests go straight to each platform. Cookies stay on this device."},

            // ---- 日历 ----
            {"签到日历", "簽到日曆", "Calendar"},
            {"上一月", "上個月", "Previous month"},
            {"下一月", "下個月", "Next month"},
            {"今天到账 %s 积分", "今天到帳 %s 積分", "%s credits today"},
            {"本月签到 %d 天", "本月簽到 %d 天", "%d days claimed"},
            {"累计 %s 积分", "累計 %s 積分", "%s credits total"},
            {"长按日期查看当日明细", "長按日期查看當日明細", "Long-press a date for details"},
            {"今天还没有签到", "今天還沒有簽到", "Nothing claimed today"},
            {"本月还没有记录", "本月還沒有紀錄", "No records this month"},
            {"当日共 %s 积分", "當日共 %s 積分", "%s credits that day"},
            {"当天没有签到记录", "當天沒有簽到紀錄", "No check-ins on this day"},
            {"日", "日", "Sun"},
            {"一", "一", "Mon"},
            {"二", "二", "Tue"},
            {"三", "三", "Wed"},
            {"四", "四", "Thu"},
            {"五", "五", "Fri"},
            {"六", "六", "Sat"},

            // ---- 记录 ----
            {"签到记录", "簽到紀錄", "History"},
            {"清空全部记录？", "清空全部紀錄？", "Clear all history?"},
            {"只删除本机保存的签到日志，不影响各平台账号。",
                    "只刪除本機儲存的簽到日誌，不影響各平台帳號。",
                    "Only the local log is removed. Platform accounts are untouched."},
            {"还没有签到记录", "還沒有簽到紀錄", "No check-ins yet"},
            {"在首页点「签到」，结果会自动记在这里", "在首頁點「簽到」，結果會自動記在這裡",
                    "Tap Check in on Home and results land here"},
            {"最多保留最近 200 条", "最多保留最近 200 筆", "Keeps the latest 200 entries"},

            // ---- 设置 ----
            {"外观", "外觀", "Appearance"},
            {"配色方案", "配色方案", "Color theme"},
            {"深色模式", "深色模式", "Dark mode"},
            {"跟随系统", "跟隨系統", "System"},
            {"浅色", "淺色", "Light"},
            {"深色", "深色", "Dark"},
            {"纯黑（OLED）", "純黑（OLED）", "Pure black (OLED)"},
            {"语言", "語言", "Language"},
            {"界面动画", "介面動畫", "UI animations"},
            {"板块切换、翻月与弹层", "板塊切換、翻月與彈層", "Tabs, month switch, sheets"},
            {"已开启动画", "已開啟動畫", "Animations on"},
            {"已关闭动画", "已關閉動畫", "Animations off"},
            {"简体中文", "简体中文", "简体中文"},
            {"繁體中文", "繁體中文", "繁體中文"},
            {"English", "English", "English"},
            {"紫罗兰", "紫羅蘭", "Violet"},
            {"深海蓝", "深海藍", "Ocean blue"},
            {"竹青绿", "竹青綠", "Bamboo green"},
            {"暖砂橙", "暖砂橙", "Warm amber"},
            {"玫瑰红", "玫瑰紅", "Rose"},
            {"青碧", "青碧", "Teal"},
            {"琥珀金", "琥珀金", "Gold"},
            {"石墨灰", "石墨灰", "Graphite"},
            {"签到行为", "簽到行為", "Check-in behavior"},
            {"一键签到间隔", "一鍵簽到間隔", "Delay between platforms"},
            {"每个平台之间的间隔", "每個平台之間的間隔", "Delay between platforms"},
            {"%d 秒", "%d 秒", "%d s"},
            {"1 秒（最快）", "1 秒（最快）", "1 s (fastest)"},
            {"2 秒", "2 秒", "2 s"},
            {"3 秒", "3 秒", "3 s"},
            {"5 秒（更稳）", "5 秒（更穩）", "5 s (safest)"},
            {"打开时提示签到", "開啟時提示簽到", "Remind on launch"},
            {"启动后在首页显示今日未签数量", "啟動後在首頁顯示今日未簽數量",
                    "Shows the pending count on Home"},
            {"数据与隐私", "資料與隱私", "Data & privacy"},
            {"清除登录状态", "清除登入狀態", "Clear sign-in data"},
            {"退出全部平台的网页登录", "登出全部平台的網頁登入", "Sign out of every platform"},
            {"清空签到记录", "清空簽到紀錄", "Clear history"},
            {"只删除本机日志", "只刪除本機日誌", "Local log only"},
            {"关于", "關於", "About"},
            {"GitHub 仓库", "GitHub 儲存庫", "GitHub repo"},
            {"检查更新", "檢查更新", "Check for updates"},
            {"关于 Agent 签到", "關於 Agent 簽到", "About Agent Check-in"},
            {"Agent 签到", "Agent 簽到", "Agent Check-in"},
            {"v%s · 纯本地 · 无第三方库", "v%s · 純本機 · 無第三方函式庫",
                    "v%s · local only · no third-party libs"},
            {"为什么能免登录签到", "為什麼能免登入簽到", "How it works"},
            {"明白了", "明白了", "Got it"},
            {"把各家 Agent 平台的每日签到收进一个入口：登录一次并保存登录状态，之后点「签到」直接调用各平台官方接口。",
                    "把各家 Agent 平台的每日簽到收進一個入口：登入一次並儲存登入狀態，之後點「簽到」直接呼叫各平台官方介面。",
                    "Every platform's daily check-in in one place: sign in once, then claim "
                            + "through each platform's own API."},
            {"本应用不含任何服务端，签到请求由手机直接发往各平台官方域名。\n"
                    + "Cookie 与令牌只保存在本机，不上传第三方；卸载应用即清除。",
                    "本應用不含任何伺服器，簽到請求由手機直接發往各平台官方網域。\n"
                            + "Cookie 與權杖只保存在本機，不上傳第三方；解除安裝即清除。",
                    "No server involved: the phone talks to each platform directly.\n"
                            + "Cookies and tokens stay on this device and are wiped on uninstall."},

            // ---- 弹窗 / 提示 ----
            {"先登录一次，之后只点签到", "先登入一次，之後只點簽到", "Sign in once, then just check in"},
            {"每个平台第一次使用：点卡片进入登录页，用账号登录后按右上角「保存」。\n\n"
                    + "保存的是系统 WebView 里的 Cookie 和页面令牌，只留在本机。"
                    + "之后点「签到」就会直接调用该平台的签到接口，不需要再打开页面。",
                    "每個平台第一次使用：點卡片進入登入頁，用帳號登入後按右上角「儲存」。\n\n"
                            + "儲存的是系統 WebView 裡的 Cookie 和頁面權杖，只留在本機。"
                            + "之後點「簽到」就會直接呼叫該平台的簽到介面，不需要再開啟頁面。",
                    "First time on a platform: tap the card, sign in, then tap Save.\n\n"
                            + "The app keeps the WebView cookies and page token on this device only. "
                            + "After that, Check in calls the platform's own API without opening a page."},
            {"登录状态留在本机", "登入狀態留在本機", "Sign-in stays on this device"},
            {"第一次使用某个平台时，点卡片进入登录页正常登录，然后按右上角「保存」。"
                    + "保存下来的是系统 WebView 的 Cookie 与页面里的登录令牌，只写在本机。\n\n"
                    + "点「签到」时，这些凭据只发回该平台自己的域名，不经过任何第三方服务器。",
                    "第一次使用某個平台時，點卡片進入登入頁正常登入，然後按右上角「儲存」。"
                            + "儲存下來的是系統 WebView 的 Cookie 與頁面裡的登入權杖，只寫在本機。\n\n"
                            + "點「簽到」時，這些憑證只發回該平台自己的網域，不經過任何第三方伺服器。",
                    "Tap a card, sign in normally, then tap Save. The app stores the WebView cookies "
                            + "and page token on this device only.\n\nCheck-in sends them back to that "
                            + "platform's own domain — never to a third-party server."},
            {"清除登录状态？", "清除登入狀態？", "Clear sign-in data?"},
            {"所有平台都需要重新登录。签到记录会保留。", "所有平台都需要重新登入。簽到紀錄會保留。",
                    "Every platform will need a new sign-in. History is kept."},
            {"清空签到记录？", "清空簽到紀錄？", "Clear history?"},
            {"只删除本机保存的日志。", "只刪除本機儲存的日誌。", "Only the local log is removed."},
            {"已清除登录状态", "已清除登入狀態", "Sign-in data cleared"},
            {"记录已清空", "紀錄已清空", "History cleared"},
            {"没有可用的浏览器", "沒有可用的瀏覽器", "No browser available"},
            {"检查失败", "檢查失敗", "Check failed"},
            {"已是最新版本", "已是最新版本", "Already up to date"},
            {"发现新版本 %s", "發現新版本 %s", "New version %s"},
            {"当前 v%s，没有找到更新的发布版本。", "目前 v%s，沒有找到更新的發布版本。",
                    "You are on v%s — no newer release found."},
            {"有新版本可用。", "有新版本可用。", "A new version is available."},
            {"前往下载", "前往下載", "Download"},
            {"稍后", "稍後", "Later"},
            {"打开 GitHub", "開啟 GitHub", "Open GitHub"},
            {"正在检查更新…", "正在檢查更新…", "Checking for updates…"},
            {"仓库还没有发布版本", "儲存庫還沒有發布版本", "This repo has no releases yet"},
            {"GitHub 返回 HTTP ", "GitHub 回傳 HTTP ", "GitHub returned HTTP "},
            {"\n\n可以直接打开仓库查看最新版本。", "\n\n可以直接開啟儲存庫查看最新版本。",
                    "\n\nYou can open the repo to check the latest release."},
            {"\n\n当前版本 v", "\n\n目前版本 v", "\n\nCurrent version v"},
            {"缺少平台配置", "缺少平台設定", "Platform config missing"},

            // ---- 登录页 ----
            {"在下方页面完成登录 → 点右上角「保存」→ 自动签到",
                    "在下方頁面完成登入 → 點右上角「儲存」→ 自動簽到",
                    "Sign in below → tap Save → check-in runs automatically"},
            {"还没保存过。登录成功后点右上角「保存」，之后就能一键签到。",
                    "還沒儲存過。登入成功後點右上角「儲存」，之後就能一鍵簽到。",
                    "Not saved yet. After signing in, tap Save in the top bar."},
            {"已保存过登录状态（%s）。重新登录后点「保存登录状态」即可覆盖。",
                    "已儲存過登入狀態（%s）。重新登入後點「儲存」即可覆蓋。",
                    "Saved %s. Sign in again and tap Save to replace it."},
            {"正在读取 Cookie 与页面存储…", "正在讀取 Cookie 與頁面儲存…",
                    "Reading cookies and page storage…"},
            {"请先在页面里完成登录（扫码或手机号），登录成功后再点「保存」。",
                    "請先在頁面裡完成登入（掃碼或手機號），登入成功後再點「儲存」。",
                    "Finish signing in on the page (QR code or phone), then tap Save."},
            {"已自动读取登录状态，正在签到…", "已自動讀取登入狀態，正在簽到…",
                    "Session captured automatically. Checking in…"},
            {"登录状态已更新", "登入狀態已更新", "Session updated"},
            {"还没读到登录状态：请先在页面里完成登录（扫码或手机号），再点保存。",
                    "還沒讀到登入狀態：請先在頁面裡完成登入（掃碼或手機號），再點儲存。",
                    "No session found yet — finish signing in on the page, then tap Save."},
            {"已保存，正在核对登录状态…", "已儲存，正在核對登入狀態…",
                    "Saved. Verifying the session…"},
            {"页面没能加载出来，请检查网络后重新打开这个平台。",
                    "頁面沒能載入出來，請檢查網路後重新開啟這個平台。",
                    "The page did not load. Check your network and reopen this platform."},
            {"已保存，正在签到…", "已儲存，正在簽到…", "Saved. Checking in…"},
            {"已保存。回到首页点「签到」即可打开页面领取。",
                    "已儲存。回到首頁點「簽到」即可開啟頁面領取。",
                    "Saved. Tap Check in on Home to open the page and claim."},
            {"正在签到…", "正在簽到…", "Checking in…"},
            {"已保存 · %s", "已儲存 · %s", "Saved · %s"},
            {"重新加载页面", "重新載入頁面", "Reload page"},
            {"清除这个平台的登录状态", "清除這個平台的登入狀態", "Clear this platform's sign-in"},
            {"清除全部登录状态", "清除全部登入狀態", "Clear all sign-in data"},
            {"清除全部登录状态？", "清除全部登入狀態？", "Clear all sign-in data?"},
            {"会删除已保存的 Cookie 快照，下次需要重新登录。",
                    "會刪除已儲存的 Cookie 快照，下次需要重新登入。",
                    "The saved cookie snapshot is deleted; you will need to sign in again."},
            {"所有平台都需要重新登录一次。", "所有平台都需要重新登入一次。",
                    "Every platform will need a new sign-in."},
            {"已清除该平台的登录状态", "已清除該平台的登入狀態", "Sign-in cleared for this platform"},
            {"已清除全部登录状态", "已清除全部登入狀態", "All sign-in data cleared"},

            // ---- 主界面提示 ----
            {"一键签到", "一鍵簽到", "Check in all"},
            {"正在签到中，请稍候", "正在簽到中，請稍候", "Working — please wait"},
            {"还有 %d 个平台没登录，点卡片登录一次", "還有 %d 個平台沒登入，點卡片登入一次",
                    "%d platform(s) not signed in yet"},
            {"今天已经全部签完", "今天已經全部簽完", "Everything is already claimed today"},
            {"完成：%d/%d 个平台已签到", "完成：%d/%d 個平台已簽到", "Done: %d/%d claimed"},
            {"（%d 个未登录已跳过）", "（%d 個未登入已跳過）", " (%d skipped, not signed in)"},
            {"正在签到 %d/%d · %s", "正在簽到 %d/%d · %s", "Checking in %d/%d · %s"},
            {"正在签到 · %s", "正在簽到 · %s", "Checking in · %s"},

            // ---- Service 状态 ----
            {"签到成功", "簽到成功", "Claimed"},
            {"签到失败", "簽到失敗", "Check-in failed"},
            {"今日未签", "今日未簽", "Not claimed yet"},
            {"需要登录", "需要登入", "Sign in required"},
            {"未登录", "未登入", "Not signed in"},
            {"已签", "已簽", "Claimed"},

            // ---- Api 结果 ----
            {"未保存登录状态", "未儲存登入狀態", "No saved session"},
            {"该平台没有直连接口", "該平台沒有直連介面", "This platform has no direct API"},
            {"网络不通：", "網路不通：", "Network unreachable: "},
            {"接口返回异常（HTTP ", "介面回應異常（HTTP ", "Unexpected response (HTTP "},
            {"接口返回异常（HTTP ", "介面回應異常（HTTP ", "Unexpected response (HTTP "},
            {"登录已失效，请重新登录", "登入已失效，請重新登入", "Session expired — sign in again"},
            {"没读到 Trae 登录令牌，请回登录页重新登录并保存",
                    "沒讀到 Trae 登入權杖，請回登入頁重新登入並儲存",
                    "No Trae token found — sign in again and save"},
            {"登录已失效，请重新登录 Trae", "登入已失效，請重新登入 Trae",
                    "Trae session expired — sign in again"},
            {"Trae 当前没有开放签到活动", "Trae 目前沒有開放簽到活動",
                    "Trae has no active check-in campaign"},
            {"今日已签到", "今日已簽到", "Already claimed today"},
            {"今日未签", "今日未簽", "Not claimed yet"},
            {"签到成功，到账 %d 积分", "簽到成功，到帳 %d 積分", "Claimed, +%d credits"},
            {"领取返回异常（HTTP ", "領取回應異常（HTTP ", "Claim response error (HTTP "},
            {"领取失败", "領取失敗", "Claim failed"},
            {"Qoder 登录已失效，请回登录页重新登录并保存",
                    "Qoder 登入已失效，請回登入頁重新登入並儲存",
                    "Qoder session expired — sign in again and save"},
            {"Qoder 未返回活动列表", "Qoder 未回傳活動列表", "Qoder returned no campaigns"},
            {"当前没有可领取的活动", "目前沒有可領取的活動", "No claimable campaign"},
            {"今日已领取", "今日已領取", "Already claimed today"},
            {"有 %d 项可领取", "有 %d 項可領取", "%d claimable items"},
            {"WorkBuddy 登录已失效，请回登录页重新登录并保存",
                    "WorkBuddy 登入已失效，請回登入頁重新登入並儲存",
                    "WorkBuddy session expired — sign in again and save"},
            {"WorkBuddy 签到活动未开启", "WorkBuddy 簽到活動未開啟",
                    "WorkBuddy check-in is not active"},
            {"没读到 MiniMax 登录令牌，请回登录页重新登录并保存",
                    "沒讀到 MiniMax 登入權杖，請回登入頁重新登入並儲存",
                    "No MiniMax token found — sign in again and save"},
            {"登录已失效，请重新登录 MiniMax", "登入已失效，請重新登入 MiniMax",
                    "MiniMax session expired — sign in again"},
            {"签名未被接受，请回登录页重新登录一次", "簽章未被接受，請回登入頁重新登入一次",
                    "Signature rejected — sign in again"},
            {"MiniMax 签到面板没有今日项（活动可能未开启）",
                    "MiniMax 簽到面板沒有今日項（活動可能未開啟）",
                    "MiniMax has no entry for today (campaign may be off)"},
            {"今日不可领取", "今日不可領取", "Not claimable today"},
            {"今日可领", "今日可領", "Claimable today"},
            {"接口无数据", "介面無資料", "Empty response"},
            {"无限", "無限", "Unlimited"},
            {"没有配置页面地址", "沒有設定頁面位址", "No page URL configured"},
            {"页面打不开", "頁面打不開", "Cannot open the page"},
            {"页面加载超时，请检查网络", "頁面載入逾時，請檢查網路",
                    "Page timed out — check your network"},
            {"页面已确认签到", "頁面已確認簽到", "Page confirmed the claim"},
            {"页面确认：", "頁面確認：", "Page confirmed: "},
            {"已在页面触发签到", "已在頁面觸發簽到", "Claim triggered on the page"},
            {"已打开页面，每日额度由服务端自动发放", "已開啟頁面，每日額度由伺服器自動發放",
                    "Page opened — credits are granted by the server"},
            {"网页端没有签到入口，需在桌面端签到", "網頁端沒有簽到入口，需在桌面端簽到",
                    "No check-in entry on the web — use the desktop app"},
            {"页面脚本执行失败", "頁面腳本執行失敗", "Page script failed"},
            {"页面没有响应，请检查网络后重试", "頁面沒有回應，請檢查網路後重試",
                    "Page not responding — check your network"},
            {"页面已关闭", "頁面已關閉", "Page closed"},
            {"没读到 WorkBuddy 的登录凭据，请在网页里确认已登录后重新保存",
                    "沒讀到 WorkBuddy 的登入憑證，請在網頁裡確認已登入後重新儲存",
                    "No WorkBuddy credential found — confirm you are signed in, then save again"},
            {"签到接口不存在（HTTP 404）", "簽到介面不存在（HTTP 404）",
                    "Check-in endpoint not found (HTTP 404)"},
            {"登录正常，今日未签", "登入正常，今日未簽", "Signed in · not claimed yet"},
            {"登录已失效，请重新登录 WorkBuddy", "登入已失效，請重新登入 WorkBuddy",
                    "Session expired — sign in to WorkBuddy again"},
            {"领取接口返回异常（HTTP ", "領取介面回應異常（HTTP ",
                    "Claim endpoint error (HTTP "},
            {"领取失败 code=", "領取失敗 code=", "Claim failed code="},
            {"领取请求失败，请检查网络", "領取請求失敗，請檢查網路",
                    "Claim request failed — check your network"},
            {"脚本异常：", "腳本異常：", "Script error: "},
            {"接口返回异常（HTTP %s）", "介面回應異常（HTTP %s）", "Unexpected response (HTTP %s)"},
            {"领取返回异常（HTTP %s）", "領取回應異常（HTTP %s）", "Claim response error (HTTP %s)"},
            {"领取接口返回异常（HTTP %s）", "領取介面回應異常（HTTP %s）",
                    "Claim endpoint error (HTTP %s)"},
            {"网络不通：%s", "網路不通：%s", "Network unreachable: %s"},
            {"领取失败 code=%d", "領取失敗 code=%d", "Claim failed (code %d)"},
            {"接口返回 code=%d", "介面回應 code=%d", "Response code %d"},
            {"（当前 %d 积分）", "（目前 %d 積分）", " (%d credits left)"},
            {"（今日 %d 积分）", "（今日 %d 積分）", " (%d today)"},
            {"（今日 %d 积分，连签 %d 天）", "（今日 %d 積分，連簽 %d 天）",
                    " (%d today, %d-day streak)"},
            {"（连签 %d 天）", "（連簽 %d 天）", " (%d-day streak)"},
            {"（第 %d 天 · %d 积分）", "（第 %d 天 · %d 積分）", " (day %d · %d credits)"},
            {"（%d Credits）", "（%d Credits）", " (%d credits)"},
            {"签到成功，到账 %d Credits", "簽到成功，到帳 %d Credits", "Claimed, +%d credits"},
            {"今日已领取（%d Credits）", "今日已領取（%d Credits）", "Already claimed (%d credits)"},
            {"有 %d 项可领取", "有 %d 項可領取", "%d claimable"},
            {"（今日 ", "（今日 ", " ("},
            {"确定", "確定", "OK"},
            {"增加账户", "增加帳戶", "Add account"},
            {"管理账户", "管理帳戶", "Manage accounts"},
            {"选择平台", "選擇平台", "Choose a platform"},
            {"账号 %d", "帳號 %d", "Account %d"},
            {"共 %d 个账号", "共 %d 個帳號", "%d accounts"},
            {"已添加 %d 个", "已新增 %d 個", "%d added"},
            {"未添加", "未新增", "Not added"},
            {"已添加 %s", "已新增 %s", "Added %s"},
            {"删除 %s？", "刪除 %s？", "Delete %s?"},
            {"这个账号的登录状态会一起清除，签到记录保留。", "這個帳號的登入狀態會一併清除，簽到記錄保留。", "This account's session will be removed. Check-in history stays."},
            {"还没有添加任何账户", "還沒有新增任何帳戶", "No accounts yet"},
            {"同一平台可以添加多个账号，签到结果分别记录。", "同一平台可以新增多個帳號，簽到結果分別記錄。", "Multiple accounts per platform are allowed; results are recorded separately."},
            {"长按首页卡片也能到这里。删除账号会一并清除它的登录状态，签到记录保留。", "長按首頁卡片也能到這裡。刪除帳號會一併清除它的登入狀態，簽到記錄保留。", "Long-press a card on Home to get here. Deleting an account clears its session; history stays."},
            {"已登录", "已登入", "Signed in"},
            {"长按卡片可管理账户", "長按卡片可管理帳戶", "Long-press a card to manage accounts"},
            {"删除", "刪除", "Delete"},
            {"这是新增的账号，请先登录该账号再保存。",
                    "這是新增的帳號，請先登入該帳號再儲存。",
                    "This is a new account. Sign in to it before saving."},
            {"正在打开一个未登录的页面…", "正在開啟一個未登入的頁面…", "Opening a clean, signed-out page…"},
            {"正在恢复这个账号的登录状态…", "正在還原這個帳號的登入狀態…", "Restoring this account's session…"},
            {"这是新的空白页面，登录好这个账号再点「保存」。", "這是新的空白頁面，登入好這個帳號再點「儲存」。", "This is a clean page. Sign in to the new account, then tap Save."},
            {"还没有保存过登录状态，请在页面里登录。", "還沒有儲存過登入狀態，請在頁面裡登入。", "No saved session yet. Sign in on the page."},
            {"已载入这个账号的登录状态（%s），可直接保存或更换。", "已載入這個帳號的登入狀態（%s），可直接儲存或更換。", "Loaded this account's session (%s). Save or switch freely."},
            {"登录状态已载入，可直接签到或更换账号。", "登入狀態已載入，可直接簽到或更換帳號。", "Session loaded. You can check in or switch accounts."},
            {"查看登录状态", "查看登入狀態", "View session"},
            {"重新载入这个账号的登录状态", "重新載入這個帳號的登入狀態", "Reload this account's session"},
            {"清除这个账号的登录状态", "清除這個帳號的登入狀態", "Clear this account's session"},
            {"清除这个账号的登录状态？", "清除這個帳號的登入狀態？", "Clear this account's session?"},
            {"会删除已保存的 Cookie 与页面存储，下次需要重新登录。", "會刪除已儲存的 Cookie 與頁面儲存，下次需要重新登入。", "Saved cookies and page storage will be deleted; you'll need to sign in again."},
            {"已清除这个账号的登录状态", "已清除這個帳號的登入狀態", "This account's session was cleared"},
            {"Cookie 与页面存储", "Cookie 與頁面儲存", "Cookies and page storage"},
            {"保存于 %s", "儲存於 %s", "Saved %s"},
            {"这个账号还没有保存 Cookie。", "這個帳號還沒有儲存 Cookie。", "No cookies saved for this account yet."},
            {"页面存储 %d 项 · 签到只在本机读取，不会上传", "頁面儲存 %d 項 · 簽到只在本機讀取，不會上傳", "%d page-storage entries · read on this device only"},
            {"复制", "複製", "Copy"},
            {"已复制到剪贴板", "已複製到剪貼簿", "Copied to clipboard"},
            {"点账号打开它的登录页，会自动恢复这个账号自己的登录状态。右上角「排序」可以调整显示顺序，首页会同步。", "點帳號開啟它的登入頁，會自動還原這個帳號自己的登入狀態。右上角「排序」可以調整顯示順序，首頁會同步。", "Tap an account to open its sign-in page with its session restored. Use Sort at top right to reorder accounts; Home follows."},
            {"排序", "排序", "Sort"},
            {"排序方式", "排序方式", "Sort by"},
            {"手动调整（上移 / 下移）", "手動調整（上移 / 下移）", "Manual (move up / down)"},
            {"按平台归组", "依平台分組", "Group by platform"},
            {"未签到在前", "未簽到在前", "Unchecked first"},
            {"已签到在前", "已簽到在前", "Checked first"},
            {"按名称", "依名稱", "By name"},
            {"手动排序中", "手動排序中", "Manual order"},
            {"顺序已更新", "順序已更新", "Order updated"},
            {"每日 100 Credits（仅会员）", "每日 100 Credits（僅會員）", "100 Credits a day (members only)"},
            {"更多平台（Qoder，仅会员）", "更多平台（Qoder，僅會員）", "More platforms (Qoder, members only)"},
            {"默认隐藏，需要手动添加", "預設隱藏，需要手動新增", "Hidden by default; add manually"},
            {"选择 Qoder 版本", "選擇 Qoder 版本", "Choose a Qoder edition"},
            {"中国版", "中國版", "China edition"},
            {"国际版", "國際版", "Global edition"},
            {"Qoder 每日签到仅限会员", "Qoder 每日簽到僅限會員", "Qoder daily reward is members-only"},
            {"Qoder 从 2026 年 11 月 19 日起只对 Pro 试用和个人订阅用户开放每日签到，免费账号没有入口，也领不到 Credits。\n\n这个入口没有经过完整测试：如果你有会员，可以添加后试一下，但能否成功取决于平台当时的下发情况。", "Qoder 從 2026 年 11 月 19 日起只對 Pro 試用和個人訂閱使用者開放每日簽到，免費帳號沒有入口，也領不到 Credits。\n\n這個入口沒有經過完整測試：如果你有會員，可以新增後試一下，但能否成功取決於平台當時的下發情況。", "Since Nov 19, 2026 Qoder only offers the daily reward to Pro trials and paid individual plans. Free accounts see no entry and cannot claim Credits.\n\nThis entry has not been fully tested: if you have a membership you can add it and try, but success depends on what the platform currently offers."},
            {"仍然添加", "仍然新增", "Add anyway"},
            {"设备号", "裝置號", "Device ID"},
            {"Trae 设备号", "Trae 裝置號", "Trae device ID"},
            {"Trae 只让安装过客户端并登录过的设备签到，否则一律回「当前参与用户太多」。\n\n电脑上打开 TRAE 的用户目录：Windows 是 %APPDATA%\\Trae CN\\User\\globalStorage\\storage.json，macOS 是 ~/Library/Application Support/Trae CN/ahanet/tt_net_config.config。\n\nstorage.json 里 iCubeAuthInfo://icube-dc: 开头的键，冒号后那串 12~20 位数字就是设备号；tt_net_config.config 里 device_id&#* 后面的数字也行。填进来之后领取就能过。", "Trae 只讓安裝過用戶端並登入過的裝置簽到，否則一律回「當前參與用戶太多」。\n\n電腦上開啟 TRAE 的使用者目錄：Windows 是 %APPDATA%\\Trae CN\\User\\globalStorage\\storage.json，macOS 是 ~/Library/Application Support/Trae CN/ahanet/tt_net_config.config。\n\nstorage.json 裡 iCubeAuthInfo://icube-dc: 開頭的鍵，冒號後那串 12~20 位數字就是裝置號；tt_net_config.config 裡 device_id&#* 後面的數字也行。填進來之後領取就能過。", "Trae only lets a device that has the desktop client installed and signed in claim, otherwise it answers \"too many users\".\n\nOpen the TRAE user folder: on Windows %APPDATA%\\Trae CN\\User\\globalStorage\\storage.json, on macOS ~/Library/Application Support/Trae CN/ahanet/tt_net_config.config.\n\nIn storage.json the key starting with iCubeAuthInfo://icube-dc: — the 12-20 digits after the colon are the device id. In tt_net_config.config it is the number after device_id&#*. Paste it here and claiming will pass."},
            {"填写", "填寫", "Enter"},
            {"12~25 位纯数字", "12~25 位純數字", "12-25 digits"},
            {"设备号应为 6~25 位纯数字", "裝置號應為 6~25 位純數字", "Device ID must be 6-25 digits"},
            {"已清除设备号", "已清除裝置號", "Device ID cleared"},
            {"已保存设备号", "已儲存裝置號", "Device ID saved"},
            {"Trae 设备标识被拒（9004），请在账户管理页为这个账号设置设备号", "Trae 裝置識別被拒（9004），請在帳戶管理頁為這個帳號設定裝置號", "Trae rejected the device id (9004). Set a device ID for this account in Manage accounts."},
            {"Trae 排队失败（9074，已试 %d 次）。这个码多数是设备号没被认，请在账户管理页设置设备号；只是高峰期排队的话稍后再试即可", "Trae 排隊失敗（9074，已試 %d 次）。這個碼多半是裝置號沒被認，請在帳戶管理頁設定裝置號；只是高峰期排隊的話稍後再試即可", "Trae claim failed (9074, %d tries). Usually the device ID is not recognised - set it in Manage accounts; if it is just peak-hour queueing, retry later."},
            {"Trae 风控未通过（设备标识被拒），请点卡片重新登录后再试", "Trae 風控未通過（裝置識別被拒），請點卡片重新登入後再試", "Trae rejected the device id. Tap the card to sign in again and retry."},
            {"Qoder CN 登录已失效，请回登录页重新登录并保存", "Qoder CN 登入已失效，請回登入頁重新登入並儲存", "Qoder CN session expired. Sign in again and save."},
            {"Qoder Global 登录已失效，请回登录页重新登录并保存", "Qoder Global 登入已失效，請回登入頁重新登入並儲存", "Qoder Global session expired. Sign in again and save."},
            {"同一设备今天已有其他账号领取过，这个号今天领不到了", "同一裝置今天已有其他帳號領取過，這個號今天領不到了", "Another account already claimed today on this device."},
            {"这个账号没有领取资格（Qoder 签到仅限会员）", "這個帳號沒有領取資格（Qoder 簽到僅限會員）", "This account is not eligible (Qoder rewards are members-only)."},
            {"没有想要的平台？告诉我", "沒有想要的平台？告訴我", "Missing a platform? Tell me"},
            {"在 GitHub Issues 里提一个需求", "在 GitHub Issues 裡提一個需求", "Open a request on GitHub Issues"},
            {"这是新增的账号，请先登录该账号再保存。", "這是新增的帳號，請先登入該帳號再儲存。", "This is a new account. Sign in to it before saving."},
            {"通知", "通知", "Notifications"},
            {"允许通知", "允許通知", "Allow notifications"},
            {"签到完成与每日提醒", "簽到完成與每日提醒", "Check-in results and daily reminders"},
            {"未授予通知权限 · 点一下申请", "未授予通知權限 · 點一下申請", "Permission not granted · tap to allow"},
            {"签到完成通知", "簽到完成通知", "Check-in result notification"},
            {"跑完后推一条结果，含成功数量", "跑完後推一條結果，含成功數量", "One summary after the batch, with the success count"},
            {"签到提醒", "簽到提醒", "Daily reminder"},
            {"到点提醒还没签完的平台", "到點提醒還沒簽完的平台", "Reminds you when some platforms are still unchecked"},
            {"提醒时间", "提醒時間", "Reminder time"},
            {"通知已开启", "通知已開啟", "Notifications on"},
            {"通知已关闭", "通知已關閉", "Notifications off"},
            {"没有通知权限，签到提醒与完成通知都不会显示", "沒有通知權限，簽到提醒與完成通知都不會顯示", "No notification permission: results and reminders will not appear"},
            {"没有通知权限，请到系统设置里允许通知", "沒有通知權限，請到系統設定裡允許通知", "No notification permission. Allow it in system settings."},
            {"自动签到", "自動簽到", "Auto check-in"},
            {"定时自动签到", "定時自動簽到", "Scheduled check-in"},
            {"每天 %s 自动跑一遍", "每天 %s 自動跑一遍", "Runs every day at %s"},
            {"关闭时只能手动点签到", "關閉時只能手動點簽到", "When off, you check in manually"},
            {"签到时间", "簽到時間", "Check-in time"},
            {"开机自启动", "開機自啟動", "Start on boot"},
            {"重启后补排闹钟，只用于自动签到，可以不开启", "重啟後補排鬧鐘，只用於自動簽到，可以不開啟", "Re-arms the alarm after reboot. Only for auto check-in; optional."},
            {"后台常驻", "後台常駐", "Keep in background"},
            {"常驻一条低优先级通知，到点更准时；只用于自动签到，可以不开启", "常駐一條低優先級通知，到點更準時；只用於自動簽到，可以不開啟", "Keeps a low-priority notification so the schedule stays on time. Only for auto check-in; optional."},
            {"自动签到准备中…", "自動簽到準備中…", "Preparing auto check-in…"},
            {"后台常驻中，到点自动签到", "後台常駐中，到點自動簽到", "Standing by for the next scheduled check-in"},
            {"自动签到完成", "自動簽到完成", "Auto check-in finished"},
            {"%d/%d 个平台已签到，点开查看今天的结果。", "%d/%d 個平台已簽到，點開查看今天的結果。", "%d/%d platforms checked in. Tap to see today's results."},
            {"自动签到超时", "自動簽到超時", "Auto check-in timed out"},
            {"已完成 %d/%d，剩下的没有返回结果，已停止。", "已完成 %d/%d，剩下的沒有返回結果，已停止。", "Finished %d/%d; the rest timed out and were stopped."},
            {"今天还没签完", "今天還沒簽完", "Not done yet today"},
            {"还有 %d 个平台没签到，点一下就能领今天的额度。", "還有 %d 個平台沒簽到，點一下就能領今天的額度。", "%d platforms are still unchecked. Tap to claim today's credits."},
            {"再按一次退出", "再按一次退出", "Press back again to exit"},
            {"自动签到服务", "自動簽到服務", "Auto check-in service"},
            {"签到完成", "簽到完成", "Check-in complete"},
            {"后台正在自动签到，请稍候", "後台正在自動簽到，請稍候", "Auto check-in is running in the background, please wait"},
            {"请在系统设置里允许通知", "請在系統設定裡允許通知", "Allow notifications in system settings"},
            {"这个登录方式要跳转到别的 App，内嵌页面打不开。请改用手机号 + 验证码登录。", "這個登入方式要跳轉到別的 App，內嵌頁面打不開。請改用手機號 + 驗證碼登入。", "This sign-in method needs to open another app, which cannot happen inside this page. Please use phone number + verification code instead."},
            {"精确闹钟", "精確鬧鐘", "Exact alarms"},
            {"已允许 · 可以准点触发", "已允許 · 可以準點觸發", "Allowed · fires on time"},
            {"未允许 · 系统可能延迟触发，点此开启", "未允許 · 系統可能延遲觸發，點此開啟", "Not allowed · may fire late, tap to allow"},
            {"忽略电池优化", "忽略電池優化", "Ignore battery optimization"},
            {"已忽略 · 后台不会被省电策略限制", "已忽略 · 後台不會被省電策略限制", "Ignored · background is not restricted"},
            {"未忽略 · 省电与待机可能延迟或拦截，点此设置", "未忽略 · 省電與待機可能延遲或攔截，點此設定", "Not ignored · battery saver may delay or block it, tap to set"},
            {"系统自启动管理", "系統自啟動管理", "System autostart"},
            {"小米 / 华为 / OPPO / vivo 等需在系统里允许自启动，否则可能收不到定时", "小米 / 華為 / OPPO / vivo 等需在系統裡允許自啟動，否則可能收不到定時", "On Xiaomi / Huawei / OPPO / vivo, allow autostart in system settings or the schedule may not fire"},
    };

    private Lang() {
    }

    public static void init(Context c) {
        init(Store.prefs(c).getInt(Store.K_LANG, SYSTEM));
    }

    public static void init(int mode) {
        cur = mode == SYSTEM || mode < 0 || mode > EN ? systemLang() : mode;
        if (cur == SYSTEM) {
            cur = systemLang();
        }
    }

    private static int systemLang() {
        Locale l = Locale.getDefault();
        String code = l.getLanguage() == null ? "" : l.getLanguage();
        if ("en".equals(code)) {
            return EN;
        }
        if ("zh".equals(code)) {
            String region = l.getCountry() == null ? "" : l.getCountry().toUpperCase(Locale.US);
            if ("TW".equals(region) || "HK".equals(region) || "MO".equals(region)) {
                return TW;
            }
        }
        return ZH;
    }

    public static int current() {
        return cur;
    }

    public static boolean isEn() {
        return cur == EN;
    }

    /** 按当前语言取文案；没翻译的条目回落到简体。 */
    public static String s(String zh) {
        if (cur == ZH || zh == null) {
            return zh;
        }
        HashMap<String, String> m = cur == EN ? enMap() : twMap();
        String v = m.get(zh);
        return v == null || v.length() == 0 ? zh : v;
    }

    /** 带参数的文案：译文中用 %s / %d 占位。 */
    public static String f(String zh, Object... args) {
        try {
            return String.format(s(zh), args);
        } catch (Exception e) {
            return s(zh);
        }
    }

    private static HashMap<String, String> twMap() {
        if (twMap == null) {
            twMap = build(1);
        }
        return twMap;
    }

    private static HashMap<String, String> enMap() {
        if (enMap == null) {
            enMap = build(2);
        }
        return enMap;
    }

    private static HashMap<String, String> build(int col) {
        HashMap<String, String> m = new HashMap<>(T.length * 2);
        for (String[] row : T) {
            if (row.length > col && row[col] != null && row[col].length() > 0) {
                m.put(row[0], row[col]);
            }
        }
        return m;
    }

    // ---------------- 日期 ----------------

    private static final String[] EN_MONTH = {"Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};

    /** 1=周日 … 7=周六，与 Calendar.DAY_OF_WEEK 一致。 */
    public static String weekdayShort(int dow) {
        String[] zh = {"日", "一", "二", "三", "四", "五", "六"};
        if (cur == EN) {
            String[] en = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
            return en[Math.max(0, Math.min(6, dow - 1))];
        }
        String k = zh[Math.max(0, Math.min(6, dow - 1))];
        return s(k);
    }

    public static String monthDay(int year, int month, int day) {
        if (cur == EN) {
            return EN_MONTH[Math.max(0, Math.min(11, month - 1))] + " " + day;
        }
        return month + "月" + day + "日";
    }

    /** 例：2026年9月 / September 2026（英文用简写避免过长）。 */
    public static String monthTitle(int year, int month) {
        if (cur == EN) {
            return EN_MONTH[Math.max(0, Math.min(11, month - 1))] + " " + year;
        }
        return year + "年" + month + "月";
    }

    public static String fullDate(int year, int month, int day, int dow) {
        if (cur == EN) {
            return weekdayShort(dow) + ", " + monthDay(year, month, day);
        }
        return monthDay(year, month, day) + " · " + s("周") + weekdayShort(dow);
    }
}
