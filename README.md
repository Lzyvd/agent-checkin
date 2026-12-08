# Agent Check-in

把各家 Agent 平台的「每日签到」收进一个 App：**用系统 WebView 登录一次并保存登录态，之后点「签到」直接调用平台官方接口领额度**——不用你去找签到页，也不用你抓包。

`Android 8.0+` · `87 KB` · `Material Design 3` · `MIT`

- **包名**：`com.agentcheckin.app` ｜ **版本**：1.2.0 (3)
- **支持系统**：Android 8.0 及以上（minSdk 26，targetSdk 34）
- **依赖**：零第三方库，不接任何服务端

---

## 一、安装

1. 下载 `Agent-Checkin-1.2.0.apk` 并传到手机。
2. 在文件管理器里点开安装，按提示允许「安装未知应用」。
3. 或使用 adb：

```bash
adb install -r Agent-Checkin-1.2.0.apk
```

> 安装包使用本地自签名证书（`CN=Agent Checkin`），非应用商店上架包，安装时出现「未知来源」提示属正常。

---

## 二、三步完成一次签到

| 步骤 | 操作 |
|---|---|
| 1 | 首页点平台卡片 → 在内嵌页面用**账号密码 / 手机号**登录（WebView 唤起不了微信、QQ 授权） |
| 2 | 登录成功后点右上角 **「保存」** |
| 3 | 回首页点 **「签到」**，几秒后出结果 |

保存的是一次**登录态快照**：系统 WebView 里的全量 Cookie（含 HttpOnly）＋ 页面 `localStorage` / `sessionStorage` 里的登录令牌。两个合起来，等价于浏览器的「已登录」状态。

之后每次点签到，App 用这份快照直接请求该平台的签到接口：

```
你点「签到」
   ↓
读取本机保存的 Cookie / 令牌
   ↓
按平台协议组装请求（含 MiniMax 的 MD5 签名）
   ↓
直连平台官方域名，领取今日额度
   ↓
把「到账多少积分」写进记录页
```

---

## 三、支持的平台与接口

| 平台 | 签到接口 | 方式 | 每日额度 |
|---|---|---|---|
| **WorkBuddy 加油站** | `POST copilot.tencent.com/v2/billing/meter/checkin-activity-status`<br>`POST …/daily-checkin` | 接口直连 | 100 积分，连签 7 天共 1000 |
| **Trae 每日积分** | `POST api.trae.cn/trae/api/v2/ug/checkin_credits/status`<br>`POST …/claim` | 接口直连（`Authorization: Cloud-IDE-JWT`） | 100 积分 |
| **Qoder** | `GET openapi.qoder.com.cn/sash/api/v1/me/campaigns`<br>`POST …/campaigns/{id}/claim` | 接口直连（`Bearer` + `Cosy-ClientType: 10`） | 100 Credits |
| **MiniMax Code** | `GET agent.minimax.cn/minimax-cloud/api/v1/signin/status`<br>`POST …/signin/claim` | 接口直连（MD5 签名：`yy` / `x-signature`） | 400，第 4、7 天 1000 |
| **千问办公 QwenWork** | 无公开领取接口 | 打开页面，服务端 0 点自动发放 | 100（当日清零） |
| **豆包工作** | 无网页接口 | 打开页面，尝试页面内领取 | 200（入口在桌面端） |

**为什么后两个不一样**：千问办公的每日积分是「登录即送、0 点重置」，没有可调的领取接口，页面加载本身就会触发发放；豆包工作的签到卡片目前只在桌面客户端里，网页端没有对应接口。这两个平台的卡片点「签到」时，App 会用隐藏 WebView 打开页面让站方自己完成动作，能领到就记成功，领不到会如实告诉你原因，而不是假装成功。

### 关于接口来源

四个直连接口都不是猜的，来自对官方客户端 / 网页同源请求的公开分析，并做了可达性验证：

- Trae：`status` 未授权时返回 `code: 1001`，`claim` 成功返回 `code: 0` + `data.credits`
- Qoder：未授权返回 `401 TOKEN_INVALID`；`claim` 幂等，重复领返回 `replayed: true` 不重复发放
- WorkBuddy：未授权返回 `401 invalid_token`；重复签到返回 `code: 10001`
- MiniMax：未签名返回 `400 invalid signature`，签名算法已与参考实现逐字节比对一致

平台改版会让接口失效，这种情况 App 会把服务端的原始错误显示在卡片副标题里，不会静默失败。

---

## 四、账户与余额

登录并保存后，卡片会显示这个账号是谁、还剩多少额度：

| 平台 | 昵称来源 | 余额接口 |
|---|---|---|
| **WorkBuddy** | 页面存储 / JWT | `POST /billing/meter/get-user-resource-summary`（Σ `Packages[].CycleRemainCapacity`） |
| **Trae** | JWT `email` / `account.username` | `GET /trae/api/v2/pay/ide_user_ent_usage`（Σ 各资源包 `credits_limit - credits_amount`） |
| **Qoder** | 页面存储 / JWT | `GET /sash/api/v1/me`（依次尝试 `me` / `user/info` / `me/credits` / `me/balance`） |
| **MiniMax** | 页面存储 / JWT | 签到面板不返回总余额，只显示昵称 |
| **千问办公 / 豆包** | 页面存储 / 页面昵称 | 从页面文本里读取「积分 / 额度」数字 |

昵称的解析顺序是：页面存储里的 `nickname` / `displayName` / `username` / `email` → 嵌套 JSON → JWT 载荷 → 保存时记下的账号。余额读取失败不影响签到，只是不显示数字。

## 五、界面

三屏 + 底部导航，全部按 Material Design 3 实现（无 AndroidX、无 Compose，纯 Canvas / Drawable 绘制）：

| 页面 | 内容 |
|---|---|
| **首页** | Medium top app bar（日期 + 28sp 标题）、今日进度卡（primaryContainer 28dp 圆角 + 线性进度条）、六个平台卡片（品牌图标 + 昵称 + 积分余额，未登录显示「登录」、已登录显示「签到」）、右下 Extended FAB「一键签到」 |
| **记录** | 按天分组的时间线，状态色点区分成功 / 需登录 / 失败，并记录「到账 100 积分」这类明细 |
| **设置** | 4 套配色、深浅色、签到间隔、打开时提示、清除登录状态、清空记录、GitHub 仓库入口 + 检查更新、关于 |

MD3 规范落地：

- **颜色**：4 套种子色板（紫罗兰 / 深海蓝 / 竹青绿 / 暖砂橙）× 明暗双模式，完整映射 `primary` `onPrimaryContainer` `secondaryContainer` `surfaceContainerLow/High/Highest` `outline` `error` 等 20+ 令牌。
- **字体**：28sp Headline、16sp Title、14sp Body、12sp Label，常规 / Medium 两档字重。
- **形状**：28dp（弹窗、底部弹层、概览卡）、20dp（分组卡、胶囊按钮）、16dp（服务卡）、全圆角（头像、FAB）。
- **组件**：80dp NavigationBar（64×32 pill 指示器）、56dp FAB、40dp 按钮、26dp Chip、自绘 52×32 Switch、Snackbar、28dp 圆角底部弹层。
- **状态层**：`onSurface` 12% 水波纹，触摸目标不小于 48dp。

---

## 六、隐私

1. **没有服务端**：签到请求由手机直接发往各平台官方域名，没有中转、没有统计上报。
2. **凭据只在本机**：Cookie 从系统 WebView 读取，令牌从页面存储读取，一起写进应用私有目录的 `SharedPreferences`，不落外部存储、不打印日志。
3. **只发给原平台**：请求头里的 Cookie / 令牌只出现在该平台自己的域名下。
4. **可随时清除**：设置页「清除登录状态」会同时删掉 Cookie、页面数据与本机凭据快照。

---

## 七、从源码构建

不需要 Gradle，直接用 Android SDK 的 aapt2 / d8 / apksigner：

```bash
git clone https://github.com/Lzyvd/agent-checkin.git
cd agent-checkin
export ANDROID_HOME=/path/to/android-sdk   # 需 build-tools;34.0.0、platforms;android-34
./build.sh
# 产物：build/Agent-Checkin-1.2.0.apk
```

首次构建会自动生成 `release.jks`（口令 `agentcheckin`），该文件已被 `.gitignore` 忽略，不会入库。

源码结构：

```
src/com/agentcheckin/app/
  MainActivity.java        单 Activity + 三个页面 + 底部导航
  CheckinWebActivity.java  登录页：WebView 登录 + 保存登录态
  CheckinEngine.java       签到执行器（接口直连 / 隐藏 WebView 兜底）
  Api.java                 六个平台的签到 / 余额协议（含 MiniMax MD5 签名）
  Cred.java / Http.java    登录态快照、直连 HTTP
  Profile.java             昵称 + 余额快照
  Update.java              GitHub Releases 检查更新
  HomePage / HistoryPage / SettingsPage
  Widgets.java / M3Switch.java / Sheets.java / Ui.java / Theme.java
  Service.java / Store.java / Repo.java
res/                       28 个矢量图标（含 6 个品牌图标）+ MD3 主题
```

---

## 八、已知限制

- **令牌存 IndexedDB 的平台**：少数网站把登录令牌放在 IndexedDB 而不是 localStorage，这种情况只能靠 Cookie 鉴权；若平台拒绝，App 会提示「没读到登录令牌，请重新登录」。
- **接口会变**：平台改版后接口路径或字段可能调整，届时需要更新 `Api.java`，属于正常维护成本。
- **微信 / QQ 授权登录**在 WebView 内无法唤起，请改用手机号 + 验证码 / 密码。
- **千问办公**积分当日清零，过期不补；**豆包工作**网页端暂不提供签到入口。
- 批量签到默认串行、间隔可在设置里调整；过密请求可能触发风控，建议保持默认。

---

## 许可证

[MIT](LICENSE) © 2026 Lzyvd
