# Agent Check-in

把各家 Agent 平台的「每日签到」收进一个 App：用系统 WebView 复用你已登录的会话，在页面内自动点击签到按钮，领到当天免费积分 / 额度。

`Android 8.0+` · `62 KB` · `Material Design 3` · `MIT`

- **包名**：`com.agentcheckin.app` ｜ **版本**：1.0.0 (1)
- **支持系统**：Android 8.0 及以上（minSdk 26，targetSdk 34）
- **依赖**：零第三方库，不接任何服务端

---

## 一、安装

1. 下载 `Agent-Checkin-1.0.0.apk` 并传到手机。
2. 在文件管理器里点开安装，按提示允许「安装未知应用」。
3. 或使用 adb：

```bash
adb install -r Agent-Checkin-1.0.0.apk
```

> 安装包使用本地自签名证书（`CN=Agent Checkin`），非应用商店上架包，安装时出现「未知来源」提示属正常。

---

## 二、首次使用：先登录，再校准签到页

这是能否签到成功的关键一步，请务必做完：

1. 首页点某个平台的 **「签到」**，进入内嵌网页。
2. 在页面里用 **手机号 / 邮箱 + 密码** 登录。
   - WebView 内**不支持**微信、QQ 等 App 内跳转登录，请选账号密码方式。
3. 登录后进入该平台的 **积分 / 每日领取 / 额度** 页面。
4. 点右上角 **⋮ → 「用当前页作为签到页」**。
5. 返回首页，此后点「签到」会直接打开这个页面并自动点击签到按钮。

> 内置地址只到各平台官网首页：积分页的具体路径经常变动，写死会 404，所以做成「一次校准、长期复用」。

### 自动签到没生效怎么办

- 页面里手动点一下签到按钮，然后按底部 **「标记已签」**，同样会记入今日记录。
- 或点右上角 ⋮ → **「运行签到脚本」** 再试一次。
- 特殊站点可在 ⋮ → **「编辑签到脚本」** 里换成自己的 JS（约定返回 `JSON.stringify({c:true})`）。

---

## 三、支持的平台

| 平台 | 默认打开地址 | 说明 |
|---|---|---|
| WorkBuddy 加油站 | www.workbuddy.cn | 登录后进「加油站」页校准 |
| Trae 每日积分 | www.trae.cn | 原 trae.com.cn 会跳转至此 |
| Qoder | qoder.com | 登录后进账户 / 用量页校准 |
| 豆包工作 | www.doubao.com | 登录后进「工作 / 我的」领取入口 |
| 千万办公 | www.qianwen.com | 千问办公版积分页 |
| MiniMax Code | platform.minimax.cn | 控制台权益 / 额度页 |

六个平台的登录态彼此独立，互不影响。

---

## 四、界面

三屏 + 底部导航，全部按 Material Design 3 实现（无 AndroidX、无 Compose，纯 Canvas / Drawable 绘制）：

| 页面 | 内容 |
|---|---|
| **首页** | Medium top app bar（日期 + 28sp 标题）、今日进度卡（primaryContainer 28dp 圆角 + 线性进度条）、六个平台的签到卡片、右下 Extended FAB「一键签到」 |
| **记录** | 按天分组的时间线，状态色点区分成功 / 需登录 / 未完成 |
| **设置** | 配色方案、深色模式、签到间隔、打开时提示、清除登录状态、清空记录、关于 |

MD3 规范落地：

- **颜色**：4 套种子色板（紫罗兰 / 深海蓝 / 竹青绿 / 暖砂橙）× 明暗双模式，完整映射 `primary` `onPrimaryContainer` `secondaryContainer` `surfaceContainerLow/High/Highest` `outline` `error` 等 20+ 令牌。
- **字体**：28sp Headline、16sp Title、14sp Body、12sp Label，常规 / Medium 两档字重。
- **形状**：28dp（弹窗、底部弹层、概览卡）、20dp（分组卡、胶囊按钮）、16dp（服务卡）、全圆角（头像、FAB）。
- **组件**：80dp NavigationBar（64×32 pill 指示器）、56dp FAB、40dp 按钮、26dp Chip、自绘 52×32 Switch、Snackbar、28dp 圆角底部弹层。
- **状态层**：`onSurface` 12% 水波纹，触摸目标不小于 48dp。

---

## 五、隐私与工作原理

1. 签到发生在系统 WebView 里，请求由手机直接发往各平台官方域名。
2. 登录 Cookie 由系统 WebView 保存（与本机浏览器机制相同），App 只设置「接受 Cookie」，不读取、不上传、不落盘到自有文件。
3. 签到脚本只做一件事：`querySelector` 找到形似「签到 / 领取」的按钮并 `click()`，等价于手动点一下。
4. 没有服务端、没有账号体系、没有统计上报，所以安装包只有 62 KB。

---

## 六、从源码构建

不需要 Gradle，直接用 Android SDK 的 aapt2 / d8 / apksigner：

```bash
git clone https://github.com/Lzyvd/agent-checkin.git
cd agent-checkin
export ANDROID_HOME=/path/to/android-sdk   # 需 build-tools;34.0.0、platforms;android-34
./build.sh
# 产物：build/Agent-Checkin-1.0.0.apk
```

首次构建会自动生成 `release.jks`（口令 `agentcheckin`），该文件已被 `.gitignore` 忽略，不会入库。

源码结构：

```
src/com/agentcheckin/app/
  MainActivity.java        单 Activity + 三个页面 + 底部导航
  CheckinWebActivity.java  内嵌页面：登录、校准、手动兜底
  CheckinEngine.java       隐藏 WebView 批量签到状态机
  HomePage / HistoryPage / SettingsPage
  Widgets.java / M3Switch.java / Sheets.java / Ui.java / Theme.java
  Service.java / Store.java / Repo.java
res/                       22 个矢量图标 + MD3 主题
```

---

## 七、已知限制

- 平台若改版（按钮文案、页面结构变化），自动脚本可能失效 → 用「标记已签」或「编辑签到脚本」兜底。
- 微信 / QQ 授权登录在 WebView 内无法唤起，需改用账号密码。
- 部分平台带行为验证（滑块、图形码），自动流程会停在验证页，手动完成即可。
- 「一键签到」按 1~5 秒间隔串行执行，间隔可在设置里调整；过快可能被风控。

---

## 许可证

[MIT](LICENSE) © 2026 Lzyvd
