# Agent Check-in

把各家 Agent 平台的「每日签到」收进一个 App：用系统 WebView 登录一次并保存登录态，之后点「签到」直接调用平台官方接口领额度——不用去找签到页，也不用抓包。

**一个平台可以放多个账号**，各账号的登录态互不干扰，一键按顺序签完。

<p align="center">
  <img src="https://raw.githubusercontent.com/Lzyvd/agent-checkin/main/docs/screenshot-home.png" width="320" alt="首页：今日进度、全部平台列表与一键签到">
</p>

`Android 8.0+` · `175 KB` · `Material Design 3` · `三语` · `GPL-3.0`

- **包名**：`com.agentcheckin.app` ｜ **版本**：1.11.0 (12)
- **依赖**：零第三方库，不接任何服务端

---

## 多账号

同一个平台可以加任意多个账号，适合小号、备用号一起挂着签：

- **添加**：首页拉到底点「增加账户」→ 选平台 → 在新开的空白页面里登录一次。
- **隔离**：每个账号单独保存一份 Cookie（按域名分组）＋ `localStorage` / `sessionStorage` 快照 ＋ 页面令牌。打开哪个账号就整体替换成哪一份，先清空再铺，不会串号。
- **独立记录**：昵称、积分、签到结果、日历、历史都按账号分开存，互不覆盖。
- **批量**：底部「一键签到」按列表顺序把所有已登录账号跑一遍，某个号失败不影响后面的号。
- **管理**：长按卡片进账户管理页，可重命名、删除，也能排序（手动 / 按平台 / 未签到优先 / 已签到优先 / 按拼音）。
- **WorkBuddy 同样支持多号**：签到要在页面里跑，所以每次开页面前先把该账号的 Cookie 与页面存储铺回去，签到用的也是这个账号自己的登录态。

## 支持的平台

| 平台 | 每日收益 | 签到方式 |
|---|---|---|
| **WorkBuddy** | 100 积分，连签 7 天共 1000 | 隐藏 WebView 里执行页面脚本 |
| **Trae** | 100 积分，月底清零 | 接口直连（需设备号，见下） |
| **MiniMax Code** | 400 积分，第 4、7 天 1000 | 接口直连（MD5 签名） |
| **Qoder Global / Qoder CN** | 100 Credits，仅会员 | 接口直连（默认隐藏） |

> Qoder 从 2026-11-19 起只对会员开放每日签到，免费号没有入口，所以默认不出现在「增加账户」里，需要自己从「更多平台」添加并确认警告。

## 安装

下载 `Agent-Checkin-1.11.0.apk` 传到手机点开安装，或：

```bash
adb install -r Agent-Checkin-1.11.0.apk
```

使用本地自签名证书（`CN=Agent Checkin`），安装时提示「未知来源」属正常。签名与 1.10.0 一致，可直接覆盖安装，账号与登录态都不丢。

## 三步完成一次签到

1. 首页点平台卡片 → 在内嵌页面用账号密码 / 手机号登录（WebView 唤起不了微信、QQ 授权）。
2. 登录成功后点右上角「保存」。
3. 回首页点「签到」，或直接点底部「一键签到」把所有账号跑一遍，几秒出结果。

## Trae 的设备号

Trae 的领积分接口会校验 `x-device-id`，只认「装了 Trae 客户端的电脑上登记过的纯数字 ID」，否则返回 `9074`（提示文案是「当前参与用户太多」，实际是设备没被认）。这个号只能从电脑上取一次：

- **Windows**：`%APPDATA%\Trae CN\User\globalStorage\storage.json`，找 `iCubeAuthInfo://icube-dc:` 开头的键。
- **macOS**：`~/Library/Application Support/Trae CN/ahanet/tt_net_config.config`，找 `device_id&#*` 后面那串。

填在账户管理页（长按卡片 → 行尾盾牌图标），**每个账号单独填**。不填时 App 会按该账号的令牌派生一个 15 位数字兜底，但大概率过不了校验。

## 已知限制

- 接口来自各平台网页与客户端，**不是官方开放 API**，平台改版就可能失效，失效时提 Issue。
- Trae 的设备号要自己取一次；同一个设备号当天第二个账号去领，容易被 9074 挡下。
- 只做登录 ＋ 签到，不代刷、不改数据、不绕过任何付费。
- 登录态存在本机，换手机或清数据要重新登录。

## 从源码构建

不需要 Gradle，直接用 Android SDK 的 aapt2 / d8 / apksigner：

```bash
git clone https://github.com/Lzyvd/agent-checkin.git
cd agent-checkin
export ANDROID_HOME=/path/to/android-sdk   # 需 build-tools;34.0.0、platforms;android-34
./build.sh
# 产物：build/Agent-Checkin-1.11.0.apk
```

首次构建会自动生成本地签名密钥 `release.jks`（已被 `.gitignore` 忽略）。自己构建的包签名与 Release 不同，**不能覆盖安装**，需先卸载旧版。

## 隐私

Cookie、令牌、账号信息只写在本机 `SharedPreferences`，不上传、不统计、无服务端。签到请求直接发往各平台官方域名。

## 许可证

[GPL-3.0](LICENSE)
