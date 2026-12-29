# LiteSpace · v26 已冻结

LiteSpace 是面向 Android 的通用游戏沙盒，目标是无广告、无需 Root，并让游戏与所需的 Google 组件在同一空间独立运行。

**基础沙盒已通过样例验证，独立 Google 服务兼容性仍未通过验收。** 在一加 13 的 /e/OS（Android 16）上，未登录个人 Google 账号时，游戏在显示账号页前退出。保留 v26 测试版及已有数据，暂停开发、技术研究和真机测试。请勿在测试版中输入真实账号或密码。

## 阶段结论

| 阶段 | 结果 | 验证范围 |
|---|---|---|
| [P0 基础启动](validation/REPORT.md) | 通过 | 真机连续三次冷启动，应用选择器可用。 |
| [P1-A 空间隔离与通信](validation/REPORT.md) | 通过 | T1–T6 真机验证，T7 本地模拟。v26 复核中，缺少服务的空间没有跨空间分发，另一空间收到 10 次正确响应。 |
| [P1-B 商店接入](validation/REPORT.md#p1-b-商店文件与验证范围) | 阶段通过 | 核对商店来源、签名、启动和服务归属。账号登录和应用许可仍待解决。 |
| [P2 分包与图形](validation/P2.md) | 样例通过 | 自建样例能读取分包、呈现 Vulkan 画面、从后台恢复 5 次并在更新后保留数据。 |
| [P3 原版游戏启动](validation/P3.md#v26-单次启动复测) | 受阻 | 游戏窗口短暂出现，未观察到账号页。已按重复授权失败的停止条件结束实测。 |
| [P4 日用功能](validation/P4.md) | 部分完成 | 已实现应用导入、占用查看和桌面快捷方式。真实游戏跨版本更新、持续游玩和性能对照尚未验收。 |

## 为什么停在 v26

2026-12-29，在 User 0 中启动原版游戏一次。LiteSpace 转交了同空间 Play 商店的连接回调，随后商店针对游戏报告 `No account` 和 `NOT_LICENSED`。约 77 毫秒后，Android 记录游戏进程自行退出（`EXIT_SELF`，状态 0）。[完整时间线](validation/P3.md#启动时间线)区分了资源文件访问、服务回调、授权报错和进程退出。

- **资源加载**　v24 的分包名称修复已包含在 v26 中，Google 资源接口能定位自建样例的分包。真机观察到资源文件访问，尚未确认游戏引擎完成加载。
- **账号与许可**　容器添加 Google 账号时受 Android 的 `ACCOUNT_MANAGER` 签名权限限制。商店报错与游戏退出在多个版本中紧邻出现，仍无法确定直接原因，也无法断言登录个人 Google 账号就能解决。
- **同机对照**　据机主反馈，在 OurPlay 中无需手动登录个人 Google 账号即可通过邮箱登录游戏。未核实该环境内部的账号、许可或最终安装文件。详见[同机对照](validation/P3.md#v24-同机对照和分包验证)。

## 路线选择

LiteSpace 与 LineageOS + GmsCompat 分开评估。若 LiteSpace 跑通，优先保留 /e/OS。只有在 LiteSpace 仍受阻、另一条路线通过真机验证后，才考虑切换。两条路线都以实际到达游戏账号页作为启动通过条件，进服和持续游玩另行验收。

[冻结版构建与检查结果](validation/P3.md#v26-构建核对) · [版本记录](validation/README.md) · [安装与回退](validation/P3.md#如何安装和回退)

---

以下保留原项目说明，LiteSpace 的验证范围以上述记录为准。

# Blacks BlackBox - [▣] ᚠᛟᚱᚲ

Android app virtualization fork focused on modern Android compatibility and practical validation workflows.

**In short**: Android 14+ support, Android 16 network/compat hardening, QoL improvements, and slight privacy hardening!


## Why this fork? + Scope

I made this fork to make the apps I actually care about usable in a virtualized setup.

- Priority target: BlackBox working in Work Profile + Instagram support

- Not everything works yet (and it might never fully do). This fork is deliberately focused on apps I use.

- I *might* take requests if an app is genuinely needed.
- No game support for now (it’s a whole different level of work) besides Hill Climb Racing and Geometry Dash Lite. (Used for testing the BlackBox).


## Changes vs BlackBox & NewBlackbox

- Work profiles now work 100% in my validation path

- Android 14+/16 compatibility hardening via additional/updated system-service hooks (e.g. Credential Manager, IME/InputMethodManager, telephony registry)

- Privacy-first behavior tightened in PackageManager surfaces, with an explicit opt-in compatibility fallback toggle (`host_signing_fallback`)

## Changelog

<details>
<summary>15.12.26 - 4.9 - Stable Beta: Browser, WebView, Backup, Restore and more!</summary>

### Adblock via VPN Toggle
The BBox now blocks ads with a DNS filter through Android’s local VPN. It checks for a new filter list when you turn it on or open BlackBox, then about every 4 hours while BlackBox stays active.

### Backup, Restore, Cloning and Android IDs
Apps can be exported as `.00z` packages, with or without their data, and restored later! I also made app discovery and APK/APKS installation more reliable. Virtual Android IDs stay the same between launches.

### WebView and Browser
Every virtual process gets its own WebView data directory. I tested an embedded login and cache flow on Android 12, plus cloned Brave 1.88.136 and Firefox 155.0.1.

### A few more things
The Freeze button can be moved by holding it, and its position is saved. I also improved Gallery and MediaStore handling.

</details>

---

---

<details>
<summary> 10.05.26 - 4.7 Update: .apks support and gallery reworked and updated slightly </summary>

### Gallery . ݁₊ ⊹ . ݁˖ . ݁

Gallery preview now exposes a ```Share to app``` sheet inside Black's B-Box. Images and videos are shared as URIs, and the selected app is started with temporary read permission when it supports the content type. (Beta, at best)

#### APKS / Split APK install
Added support for installing `.apks` bundles inside Black's B-Box.

If you have a split APK bundle, rename it to `.apks` and install it from inside Black's B-Box through the normal import flow.
</details>

---

<details>
<summary> 30.03.26 - 4.6 Update: Freezing, Device Spoofing, and Media Sharing  </summary>

### Gallery . ݁₊ ⊹ . ݁˖ . ݁

Added a ```Send to BlackBox Gallery``` share target that lets users send photos and videos from the phone’s gallery into the virtualized B-Box.

Also includes a barebones gallery app inside Black's B-Box. It even plays videos!
Barebones, but it works!

#### Freeze ₊˚｡⋆❆⋆｡˚₊

Added a freezer button that lets you instantly freeze and kill a running app.

Ending Instagram doomscrolling with a single click. It is satisfying to do to be honest.
>Settings -> ```Freeze App instantly```

Also added an auto-freeze feature that can automatically freeze apps when you leave BlackBox.
>Main view -> Snowflake button

Lastly you can choose per app whether it should be excluded from auto-freeze, so selected apps stay running while everything else is frozen automatically. A bit janky, but it works.

>Enable auto-freeze -> Long-press app in Black’s B-Box -> ```Freeze Options```

#### 𝔻𝕖𝕧𝕚𝕔𝕖 𝕊𝕡𝕠𝕠𝕗𝕚𝕟𝕘

Added device spoofing, so apps inside BlackBox can see a custom device model, manufacturer, and Android ID.
>Main view -> More options menu -> ```Device Spoofing```
</details>

---

<details>
<summary> 27.03.26 - Browser works now </summary>

Brave Browser now runs inside Black’s B-Box on Android 16 (launches successfully and reaches the home/new-tab screen).
</details>

---

## Current status

- Builds successfully with `:app:assembleDebug`
- Targets physical ARM64 devices as the primary test path
- Smoke install+launch flow validated for main + work profiles
- VPN mode intentionally disabled on Android 14+ until full forwarding is implemented, it was simply not working


## Project goals (maybe)

- Improve Android 14+/16 app compatibility (system-service enforcement + crash fixes)
- Keep validation practical: smoke install/launch runs that produce logs + screenshots
- Support both main profile and work profiles (multi-user aware)
- Prefer privacy-first defaults, with explicit opt-in compatibility fallbacks when needed


## Quick start

```bash
./gradlew :app:assembleDebug

adb devices
adb -s YOUR_DEVICE_SERIAL install --user 0 -r app/build/outputs/apk/debug/BlackBox_*_universal-debug.apk
```

Replace `0` with the Android user ID of the work profile when installing there.

The build includes `arm64-v8a` and `armeabi-v7a`; x86/x86_64 are not currently supported.


## Credits

- Black00Z - Blacks BlackBox
- ALEX5402 - NewBlackbox
- asLody - VirtualApp
- didi - VirtualAPK
- jmpews - Dobby
- hexhacking - xDL
- CodingGay - BlackReflection
- tiann - FreeReflection

Made with (a lot of) Legacy Code and AI.
