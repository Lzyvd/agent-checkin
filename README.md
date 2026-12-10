# Agent Check-in

把各家 Agent 平台的「每日签到」收进一个 App：**用系统 WebView 登录一次并保存登录态，之后点「签到」直接调用平台官方接口领额度**——不用你去找签到页，也不用你抓包。

`Android 8.0+` · `175 KB` · `Material Design 3` · `三语` · `GPL-3.0`

<p align="center">
  <img src="https://raw.githubusercontent.com/Lzyvd/agent-checkin/main/docs/screenshot-home.png" width="320" alt="首页：今日进度、全部平台列表与一键签到">
</p>

- **包名**：`com.agentcheckin.app` ｜ **版本**：1.11.0 (12)
- **支持系统**：Android 8.0 及以上（minSdk 26，targetSdk 34）
- **依赖**：零第三方库，不接任何服务端

---

## 一、安装

1. 下载 `Agent-Checkin-1.11.0.apk` 并传到手机。
2. 在文件管理器里点开安装，按提示允许「安装未知应用」。
3. 或使用 adb：

```bash
adb install -r Agent-Checkin-1.11.0.apk
```

> 安装包使用本地自签名证书（`CN=Agent Checkin`），非应用商店上架包，安装时出现「未知来源」提示属正常。签名与 1.10.0 一致，可直接覆盖安装，账号与登录态都不丢。

---

## 二、三步完成一次签到

| 步骤 | 操作 |
|---|---|
| 1 | 首页点平台卡片 → 在内嵌页面用**账号密码 / 手机号**登录（WebView 唤起不了微信、QQ 授权） |
| 2 | 登录成功后点右上角 **「保存」** |
| 3 | 回首页点 **「签到」**，几秒后出结果 |

保存的是一次**登录态快照**：系统 WebView 里的全量 Cookie（含 HttpOnly）＋ 页面 `localStorage` / `sessionStorage`，**外加页面自己发请求时用的 `Authorization` 令牌**（登录时由注入的钩子记录下来）。

之后每次点签到，App 用这份快照直接请求该平台的签到接口：

```
你点「签到」
   ↓
读取本机保存的 Cookie / 页面存储 / 抓到的 Authorization
   ↓
按平台协议组装请求（含 MiniMax 的 MD5 签名）
   ↓
直连平台官方域名，领取今日额度
   ↓
把「到账多少积分」写进记录页与日历
```

> **WorkBuddy 例外**：它的签到接口只认页面自己的 Bearer 令牌，所以不在原生侧重放请求，而是把隐藏 WebView 停在 `www.workbuddy.cn`，在该页面上下文里执行签到脚本。Cookie、令牌、同源策略全都交给浏览器自己处理。
>
> **MiniMax Code**：登录页固定在 `https://agent.minimax.cn/`（账号登录走 `account.minimax.cn` 的 SSO，登录完自动跳回）。网页把令牌写在 `localStorage` 的 `_token`，用户资料写在 `user_detail_agent`；App 在页面加载完成后自动轮询这两个键，读到令牌就自动保存并签到，不必再点「保存」。

### Qoder 为什么默认隐藏

Qoder 从 **2026 年 11 月 19 日 10:00** 起调整了活动规则：每日 100 Credits 只对 Pro 试用期与个人订阅（Lite / Pro / Pro+ / Ultra）开放，免费账号的「权益中心」不再下发领取卡片，接口也不会返回可领取项。官方文档的变更记录写得很明确，论坛里也有一批免费账号反馈入口消失。

所以这个平台**不再出现在「增加账户」的一级列表里**：

1. 点「增加账户」→ 最后一项「更多平台（Qoder，仅会员）」；
2. 选 **Qoder Global（国际版，qoder.com）** 或 **Qoder CN（中国版，qoder.cn）**；
3. 弹出警告，说明只有会员能签、且这个入口没有经过完整测试，确认后才添加。

国际版与国内版是两套完全独立的账号体系：域名、Cookie、令牌、接口基址都不通用（`openapi.qoder.sh` / `openapi.qoder.com.cn`），不能拿一个号去试另一个版本。**免费账号即使登录成功，也只会看到「当前没有可领取的活动」，这是平台侧的限制，不是 App 的 bug。**

### Trae 设备号怎么取

Trae 的每日领取在服务端多了一道设备校验：`status` 只认令牌，`claim` 还要求 `x-device-id` 是客户端在 aha 注册服务登记过的纯数字 ID。没有这个号，查询正常、领取必定 `9074 当前参与用户太多`。

取法（任选其一，取到的是同一串 12~20 位数字）：

1. **Windows**：`%APPDATA%\Trae CN\User\globalStorage\storage.json`，找 `iCubeAuthInfo://icube-dc:` 开头的键，冒号后那串数字就是。
2. **macOS**：`~/Library/Application Support/Trae CN/ahanet/tt_net_config.config`，搜索 `device_id&#*`，后面的数字就是。

拿到后：首页长按卡片 → 账户管理页 → 该 Trae 账号行尾的盾牌图标 → 填入保存。之后领取就不再被 9074 挡。

> 一个设备号一天只能签一个账号。没填也能用，只是会被当成「陌生设备」而拿到 9074；这种情况 App 会自动退避重试两次。

### 多个账号

首页拉到最底部点「增加账户」，选平台 → 确定，列表里就多一条；每条账号的 Cookie、页面令牌、昵称、签到结果都按**独立键**保存（首个账号沿用平台 id，之后是 `平台#2`、`平台#3`），互不覆盖，日历与记录也会分别显示。

- **所有平台都支持多账号**（1.9.0 起）。Trae、MiniMax Code 按保存下来的快照发请求，天然可以并存；WorkBuddy 见下条。
- **WorkBuddy 也能加多个**：签到虽然要在网页里跑，但每次打开页面前会先把 WebView 的 Cookie 与 localStorage / sessionStorage 整块换成这个账号自己的那份，页面看到的就是它自己的登录态，不会串号。
- 每个 WorkBuddy 账号**第一次**都要在该账号自己的空白页面里登录一次（点「增加账户」会自动打开）；之后切换账号就是自动铺快照，不用重新扫码。

### 账户排序

账户管理页右上角「排序」提供五种方式：

| 方式 | 作用 |
|---|---|
| **手动调整** | 行尾出现 ↑ ↓，逐条上下挪；点右上角「完成」退出。排序模式下行尾的删除按钮会暂时收起，避免误删 |
| **按平台归组** | 同一平台的账号排在一起，平台之间按 WorkBuddy → Trae → MiniMax → Qoder 的固定顺序 |
| **未签到在前** | 今天还没签到的排最上面，打开就能看到要处理哪些 |
| **已签到在前** | 反过来，已完成的排上面 |
| **按名称** | 按账号昵称（没有昵称用平台名）的中文拼音排序 |

排序结果会直接写回存储，**首页卡片顺序同步变化**，重启 App 也保持。

### 登录态怎么隔离

WebView 的 Cookie 和 localStorage 是全局一份的，多个账号想共存，就得自己管快照：

1. **保存时按域拆开存**。Cookie 不是只存一串字符串，而是按取值地址分组（`[{u:"https://agent.minimax.cn/", c:"..."}]`），回填时才知道该写到哪个域上。`agent.minimax.cn` 的 Cookie 写到 `minimax.cn` 是无效的，这一步不能省。
2. **打开哪个账号，就先清空、再铺哪个账号的**。进入登录页时先 `removeAllCookies()` 等回调完成，再把该账号的 Cookie 逐条 `setCookie` 回去，最后才 `loadUrl` —— 顺序错了第一波请求就不带 Cookie。
3. **页面存储（localStorage / sessionStorage）整块替换**。页面加载完后把该账号的键值写回去再刷一次；只覆盖同名键不够，上一个账号留下的其它键（另一个 `_token`、缓存的用户信息）会混进来。快照为空的账号则直接清空并刷新，保证看到的是真正的未登录页面。
4. **新建账号开的是干净页面**。`EXTRA_FRESH` 进来的会话不清 Cookie 也不铺快照，直接 `localStorage.clear()`，页面一定是未登录状态，不会把上一个号带进去。
5. **后台签到同样先铺后跑**。首页点「签到」时，WorkBuddy 的隐藏 WebView 也会先清 Cookie、铺这个账号的 Cookie，再写回它的页面存储、刷新一次，最后才执行签到脚本 —— 和用户在登录页里看到的是同一套隔离，批量签到连跑多个账号也不会互相污染。

所以在同一个平台上，账号 1 和账号 2 是两份互不影响的快照；点账户管理页里的某一行，就是「把这个账号的登录态铺回浏览器」，不用重新扫码。

右上角「更多 → 查看登录状态」能看到这个账号存下来的 Cookie（按域名分组列出、可整段复制），方便核对是不是同一个号。

---

## 三、支持的平台与接口

| 平台 | 签到接口 | 方式 | 每日额度 |
|---|---|---|---|
| **WorkBuddy** | `POST www.workbuddy.cn/billing/meter/checkin-status`<br>`POST …/billing/meter/daily-checkin` | 页面内执行（Bearer 令牌由页面提供） | 100 积分，连签 7 天共 1000 |
| **Trae** | `POST api.trae.cn/trae/api/v2/ug/checkin_credits/status`<br>`POST …/claim` | 接口直连（`Authorization: Cloud-IDE-JWT` + `x-device-id` / `x-device-brand` / `x-app-version` 等客户端头） | 100 积分 |
| **Qoder Global**（默认隐藏） | `GET qoder.com/sash/api/v1/me/campaigns`<br>`POST …/campaigns/{id}/claim` | 接口直连（`Bearer` + `Cosy-ClientType: 10`，`openapi.qoder.sh` 兜底） | 100 Credits，**仅会员** |
| **Qoder CN**（默认隐藏） | `GET qoder.cn/sash/api/v1/me/campaigns`<br>`POST …/campaigns/{id}/claim` | 接口直连（同源 Cookie / `Bearer`，`openapi.qoder.com.cn`） | 100 Credits，**仅会员** |
| **MiniMax Code** | `GET agent.minimax.cn/minimax-cloud/api/v1/signin/status`<br>`POST …/signin/claim` | 接口直连（MD5 签名：`yy` / `x-signature`；令牌取页面 `_token`） | 400，第 4、7 天 1000 |

> 1.4.0 移除了「千问办公」与「豆包工作」：前者没有可调的领取接口、后者网页端没有签到入口，两个都只能靠打开页面撞运气，容易误导。老版本升级时对应条目与本地凭据会自动清理，签到历史保留。

### 关于接口来源

接口不是猜的，来自对官方客户端 / 网页同源请求的分析，并做了可达性验证：

- Trae：`status` 未授权时返回 `code: 1001`，`claim` 成功返回 `code: 0` + `data.credits`
- Qoder：未授权返回 `401 TOKEN_INVALID`；`claim` 幂等，重复领返回 `replayed: true` 不重复发放；同一设备当天第二个号会返回 `BLOCKED`
- Trae：`claim` 缺 `x-device-id` 回 `9004`；设备号不是客户端在 aha 注册过的纯数字 ID 则回 `9074 当前参与用户太多`（1.11.0 补全整套客户端头 + 退避重试 + 设备号设置）
- MiniMax：令牌要放在 `token` 头（不是 `Authorization`），公共参数里 `timezone_offset` 的单位是**秒**（北京 28800）；只发 `Authorization` 会被当成未登录，表现为「刚登录完就失效」
- WorkBuddy：`/billing/meter/*` 未授权一律返回 `401 {"error":"invalid_token"}`，说明鉴权在网关层、要求 `Authorization: Bearer`
- MiniMax：未签名返回 `400 invalid signature`；`GET /signin/status` 无令牌一律 `401`，说明校验的是请求里的 `token` 参数（页面 `_token`），签名只依赖 `x-timestamp` + 固定盐值

平台改版会让接口失效，这种情况 App 会把服务端的原始错误显示在卡片副标题里，不会静默失败。

---

## 四、账户与余额

登录并保存后，卡片会显示这个账号是谁、还剩多少额度：

| 平台 | 显示名来源 | 余额接口 |
|---|---|---|
| **WorkBuddy** | `sessionStorage.website-nickname` → `GET /console/accounts`（取 `enterpriseUserName` / `nickname`）→ 页面昵称 | `POST /billing/meter/get-user-resource-summary`（Σ `Packages[].CycleRemainCapacity`） |
| **Trae** | 页面存储 / JWT | `GET /trae/api/v2/pay/ide_user_ent_usage`（Σ 各资源包 `credits_limit - credits_amount`） |
| **Qoder** | 页面存储 / JWT | `GET /sash/api/v1/me`（依次尝试 `me` / `user/info` / `me/credits` / `me/balance`，按国际 / 国内域名分别请求） |
| **MiniMax** | `localStorage._token` 对应的 `user_detail_agent.nickname` | 签到面板不返回总余额，只显示昵称 |

**WorkBuddy 显示的是昵称，不是账号**：读不到昵称时宁可留空，也不把邮箱 / 手机号摆在卡片上。余额读取失败不影响签到，只是不显示数字。

---

## 五、界面

四屏 + 底部导航，全部按 Material Design 3 实现（无 AndroidX、无 Compose，纯 Canvas / Drawable 绘制）：

| 页面 | 内容 |
|---|---|
| **首页** | 今日进度卡（只统计**已登录**的账号，未登录不计入分母、不参与一键签到，避免「2 / 6」这种虚高）、平台卡片（官方图标 + 昵称 / 账号序号 + 余额 + 今日到账）、列表底部**「增加账户」**（含「更多平台」入口）、右下 Extended FAB；**长按任意卡片进入账户管理页** |
| **日历** | 月历网格，周一起始；每个日期下方一排小圆点对应各平台当天结果（成功=主色、失败=红色、未跑=浅灰），签过的日子整格填充 primaryContainer，今天带描边。**长按或点击某天**弹出当日明细：每个平台的状态、到账积分、时间，以及当天合计 |
| **记录** | 按天分组的时间线，状态色点区分成功 / 需登录 / 失败，右侧显示 `+100` 这类当次到账积分 |
| **管理账户** | 列出所有账号（平台、账号序号、昵称、是否已登录），**点某一行打开该账号的登录页并恢复它自己的登录态**，Trae 行尾多一个盾牌图标可设置设备号，也可页内继续增加；右上角「排序」支持手动上移 / 下移、按平台归组、未签到在前、已签到在前、按名称，顺序首页同步；删除会清除该账号的登录状态，签到记录保留 |
| **设置** | 8 套配色（**每项后面附三个该方案的颜色小样**）、跟随系统 / 浅色 / 深色 / **纯黑（OLED）**、**界面动画开关**、**语言（简体 / 繁體 / English）**、签到间隔、打开时提示、清除登录状态、清空记录、GitHub 仓库 + 检查更新、**「没有想要的平台？告诉我」→ GitHub Issues**、关于 |

MD3 规范落地：

- **颜色**：8 套种子色板（紫罗兰 / 深海蓝 / 竹青绿 / 暖砂橙 / 玫瑰红 / 青碧 / 琥珀金 / 石墨灰）× 明暗双模式；**OLED 模式**下 `surface` 为 `#000000`，卡片用 `#141418` + 描边，纯黑背景省电且不发光。
- **字体**：28sp Headline、16sp Title、14sp Body、12sp Label，常规 / Medium 两档字重。
- **形状**：28dp（弹窗、底部弹层、概览卡）、24dp（日历卡）、20dp（分组卡、胶囊按钮）、16dp（服务卡）、14dp（日期格）。
- **组件**：80dp NavigationBar（64×32 pill 指示器）、56dp FAB、40dp 按钮、26dp Chip、自绘 52×32 Switch、Snackbar、28dp 圆角底部弹层。
- **状态层**：`onSurface` 12% 水波纹，触摸目标不小于 48dp。

### 动效

所有转场都集中在 `Anim.java`，一处调参；设置里「界面动画」可整体关闭，系统开发者选项把动画缩放调成 0 时同样自动降级为瞬时切换。

| 位置 | 动效 |
|---|---|
| 板块切换 | 旧页 120ms 缩小淡出，新页延迟 70ms 放大淡入；页面内容自上而下错开 24ms 依次上浮 |
| 日历翻月 | 整块内容朝翻页方向退场（115ms），重建后从反侧滑入（235ms），月份标题同步轻推 |
| 二级菜单 / 弹窗 | 面板 0.9→1 回弹放大，系统遮罩由透明渐变到 45%，不再「啪」地变暗 |
| 底部弹层 | 从屏幕底部上滑 290ms，遮罩同步渐入；选中项后先收起再执行回调 |
| 关闭 | 按钮与返回键都走 140ms（弹窗）/ 200ms（弹层）退场动画后才真正 dismiss |
| 其余 | 今日进度条从当前值补间到新值、导航选中项轻微弹跳、悬浮按钮缩放进出、卡片水波纹 |

### 多语言

界面文案与日期格式全部走 `Lang` 表（约 240 条），支持简体中文、繁體中文、English；默认跟随系统语言（`zh-TW` / `zh-HK` / `zh-MO` 自动落到繁體，`en` 落到 English），也可在设置里手动锁定。桌面图标名同步提供 `values-en` / `values-zh-rTW`。

---

## 六、隐私

1. **没有服务端**：签到请求由手机直接发往各平台官方域名，没有中转、没有统计上报。
2. **凭据只在本机**：Cookie 从系统 WebView 读取，令牌从页面存储 / 页面请求头读取，一起写进应用私有目录的 `SharedPreferences`，不落外部存储、不打印日志。
3. **只发给原平台**：请求头里的 Cookie / 令牌只出现在该平台自己的域名下。
4. **可随时清除**：设置页「清除登录状态」会同时删掉 Cookie、页面数据与本机凭据快照，并把卡片状态复位成「未登录」。

---

## 七、从源码构建

不需要 Gradle，直接用 Android SDK 的 aapt2 / d8 / apksigner：

```bash
git clone https://github.com/Lzyvd/agent-checkin.git
cd agent-checkin
export ANDROID_HOME=/path/to/android-sdk   # 需 build-tools;34.0.0、platforms;android-34
./build.sh
# 产物：build/Agent-Checkin-1.11.0.apk
```

首次构建会自动生成 `release.jks`（口令 `agentcheckin`），该文件已被 `.gitignore` 忽略，不会入库。你自己构建的包用的是新生成的密钥，签名与 Release 里的官方包不同，**不能覆盖安装**，需要先卸载旧版。

源码结构：

```
src/com/agentcheckin/app/
  MainActivity.java        单 Activity + 四个页面 + 底部导航
  CheckinWebActivity.java  登录页：WebView 登录 + 保存登录态（含 Authorization 钩子）
  CheckinEngine.java       签到执行器（接口直连 / 页面内执行）
  WebCheckin.java          在页面上下文里跑签到脚本并回传结果
  Api.java                 平台的签到 / 余额 / 昵称协议（含 MiniMax MD5 签名）
  Cred.java / Http.java    登录态快照、直连 HTTP
  Sessions.java            多账号会话隔离的纯逻辑（域名判断、取样地址、存储回填脚本）
  CookieJar.java           WebView Cookie 的清空 / 按域铺回 / 快照
  Order.java               账户排序规则（手动 / 平台 / 签到状态 / 名称）
  Profile.java             昵称 + 余额快照
  Update.java              GitHub Releases 检查更新
  Lang.java                三语文案表 + 本地化日期
  HomePage / CalendarPage / HistoryPage / SettingsPage
  Widgets.java / M3Switch.java / Sheets.java / Ui.java / Theme.java
  Service.java / Store.java / Repo.java
res/drawable-nodpi/        4 个平台官方图标（132×132 PNG，圆角遮罩）
res/drawable/              29 个自绘矢量图标
res/values-en, values-zh-rTW  桌面图标名
```

图标取自各平台官网 / 官方 CDN 的 favicon 与 apple-touch-icon（WorkBuddy `assets.workbuddy.cn/logo.svg`、Trae `lf-cdn.trae.com.cn/favicon.png`、Qoder `img.alicdn.com/.../412-412.png`、MiniMax `agent.minimax.cn/assets/logo/apple-touch_v2.png`），统一居中裁切、加圆角后压到 132px。图标版权归各平台所有，本项目仅作识别用途。

---

## 八、已知限制

- **令牌存 IndexedDB 的平台**：页面存储抓不到，App 会在登录页里挂钩子记录页面请求头中的 `Authorization`；若平台连请求头都不带（纯 Cookie 鉴权），则只能靠 Cookie。两条路都走不通时会明确提示「没读到登录凭据」。
- **MiniMax 只认页面令牌**：`_token` 存在时才可能签到成功。老版本按「键名包含 token」取值，会被 `token_plan_*` 这类键带偏，因此 1.6.0 改为按固定键名读取，并在保存时把结果写成 `mm_token` / `mm_uid` / `mm_ticket` / `mm_name`；保存时读不到令牌会直接提示，而不是记成「已登录」。
- **WorkBuddy 签到是活动制**：按「期」进行，每期有截止日期，活动结束后接口会报错，届时需要等官方开下一期。
- **Qoder 只对会员开放**：2026-11-19 起免费账号没有每日签到入口，接口也不返回可领取项。国际版（`openapi.qoder.sh`）在桌面端还带一套设备风控头（UMID），App 只能带网页登录得到的 Cookie / Bearer，**不保证每个会员号都能成功**；国内版沿用最小鉴权头，相对更稳。
- **Trae 的领取要过设备校验**：服务端只认客户端在 aha 注册服务登记过的纯数字设备号，随便生成的号能查状态（`status` 不校验）但领取必定回 `9074`。所以账户管理页给 Trae 账号加了「设备号」入口：从装了客户端的电脑上取一次填进来即可，详见下方「Trae 设备号怎么取」。
- **设备号一天只能签一个账号**：多个 Trae 账号各用各自的设备号，别共用一个。
- **WorkBuddy 多账号要各登录一次**：每个新账号添加后会在空白页面里打开，登录并「保存」一次即可；之后签到由 App 自动铺快照，不再需要人工登录。切换账号时页面会整块换存储并刷新一次，多等 1~2 秒属正常。
- **1.8.0 之前存的老账号建议重新登录一次**：旧版只存一串合并后的 Cookie，没有域名归属，无法安全地拆回各个域；新版首次打开会按未登录处理，重新保存后即恢复正常。
- **接口会变**：平台改版后接口路径或字段可能调整，届时需要更新 `Api.java` / `Repo.java`，属于正常维护成本。
- **微信 / QQ 授权登录**在 WebView 内无法唤起，请改用手机号 + 验证码 / 密码。
- **积分数量依赖平台返回**：平台没在响应里给出到账数字时，记录里只显示状态（不猜数字）；日历的合计因此是「已知数量之和」。
- 批量签到默认串行、间隔可在设置里调整；过密请求可能触发风控，建议保持默认。

---

## 许可证

[GNU General Public License v3.0](LICENSE) © 2026 Lzyvd

本项目以 GPL-3.0 发布：你可以自由使用、修改、再分发，但分发时必须同样以 GPL-3.0 开源，并提供完整源码。
