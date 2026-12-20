# LiteSpace P0 与 P1 验收报告

**内部 IPC 已通过，游戏兼容性未验证。** PJZ110 的 P0、T1（v2）和 T2 至 T6（v5）真机验收通过，T7 本地模拟通过。P1-B 已核对商店签名、空间内安装记录及服务归属。v5 可以打开登录页，但商店后台进程崩溃。v6 修复进程选择后，商店主进程和后台进程在第 168 秒仍在运行。P1-B 通过本阶段的来源、启动和解析检查，后续转入 P2。

成功的 T2、T4、T5、T6 合计 5 轮、50 次正确响应，按动作和显式组件各 25 次。缺少服务的 T1、T3、T5、T6 合计 8 次明确拒绝、0 次分发。上述通过轮次均未观察到向宿主同名应用转发。早期失败尝试不计入这些数字，见下表。具体操作见同目录《真机清单》（仓库内为 `validation/README.md`）。

## 构建与来源

- [sfbeak/Blacks-BlackBox](https://github.com/sfbeak/Blacks-BlackBox) 检出提交与 `origin/main` 和目标基线均为 `ef0b30d8d7291b152ac35b1c46915927ead294c8`。首编前工作区无改动。开发分支 `dev/litespace-smoke`，本次交付 v6 的代码为 `2dedff9176d49ec8655753090c522a2a0ead60de`。沿用 USB 脚本 v5.1（`5294002`）及探针测试（`1e8fa0f`）。没有推送远端。
- Linux x86_64，Temurin 21.0.13，Gradle 8.11.1，AGP 8.10.1，Kotlin 2.2.20，SDK 35，Build Tools 35.0.0，NDK 28.2.13676358。保留 targetSdk 28、图库占位模块、上游许可证和署名。本环境预装了工具和依赖缓存，Gradle 初始化脚本把第三方镜像限定到五组旧依赖。首次在其他电脑构建需联网取得依赖和 Robolectric 的 API 35 运行库。
- 上游原配置首次编译成功。原始 ARM64 APK 的 SHA-256 为 `41fdcd9ec5e18e9294e2456f386c419d437b252cdf0eedf781d778cf363d2fb1`。原始单测 Bcore 112 项、app 51 项全部通过。首编产物包含对外开放的自动化入口，未放进交付包。安全设置和精简清单针对开发测试版，复现时须保留 `-PblackboxDevtest=true`。
- 交付版使用同一个本地调试证书，证书 SHA-256 为 `c253e1e49cfb8589ea0a4a26d8eadb8307be5e7a7c93598a64d8518e11940a79`。私钥不随包交付。另行构建时证书或文件摘要可能变化，三个包应使用一致的构建环境。签名不符时不要直接卸载或清除数据。

| 文件 | 包名 | APK SHA-256 |
|---|---|---|
| `LiteSpace-arm64-debug.apk` | `com.onebitmonochrome.blacksbbox.devtest` | `eb9e9f578812a4f25c6838c710ba94cdf93fd04d4dd72a499762451f5b3c1d1c` |
| `A-probe-client.apk` | `org.litespace.probe.client` | `e57f1d9542bb9212bc1a64c5a4b56279c506de298100ed9a9df640af414eef6d` |
| `B-probe-service.apk` | `org.litespace.probe.service` | `bf22c7abb6015b8133cec7d6b99712d1affd58017ae1e42157f90db4a21aeae8` |

## 真机记录与复测范围

PJZ110 的首轮结果来自用户在 Fedora 端提供的 USB 摘要。系统构建号 `BP2A.250805.005`，代码 `97ae187aa0783d9fe5a7a0ab86d3a356c2461a66`。首轮容器 SHA-256 为 `3854aea45d4a36a6bef70d516822983ac7bad684ef605a338b59ab670e3bd934`。两个探针与上表逐字节一致。最早一次冷启动确认 1633 ms 后，下一次启动被系统判为非冷启动，该组不计入通过。后续两组各完成连续三次冷启动。

v2 实测代码为 `76a608086aad1476345f7f1e9536863e1097dadf`，容器 SHA-256 为 `27ce9ea6df10a46ee9eeb3e4c4fe745a3dd29250668abbaf5664ecc12e14c4ba`，系统构建号同上。以下 v2 成绩来自用户提供的本机摘要、A 的结果行和 B 计数变化。v2 测试由用户在 Fedora 执行。后续 v3、v4 和 v5 通过 Windows 本机 USB 与 SSH 反向转发直接核对同一型号、同一系统构建的手机。

v3 实测代码为 `a09b1874ccda01dc8ca246e12ac8d3762e00846a`，容器 SHA-256 为 `f62edb1b387f68af56c321bdd832720d75f28c1dc204c13ace496985c2adba55`。v2 到 v3 保留数据更新后，两个探针图标仍在，B 的计数为 1。v3 单次冷启动 1390 ms，不单独计作三次冷启动通过。

v4 实测代码为 `d18e06bb70dd5be534db3add87a4d7c577eeb398`，容器 SHA-256 为 `fb4e72ec318f492461fb556fe1fe7b9b07222d9bed2d9204c22029c2a42604ca`。保留数据更新后，B 的测试标记和计数均未改变。单次冷启动 1327 ms。

v5 实测代码为 `bcccb11d226389a152417172e965bfc720850829`，容器 SHA-256 为 `82b0e05dc7d1f095a35cf1ad6f0502ae7686573997793d5b812f60bb7f5c5ed7`，两个探针的摘要见上表。保留数据更新后第一次冷启动 1300 ms，等待 40 秒以上后首次点 B 即打开，停止后确认 B 进程退出。首次自动输入时拼音键盘改写了标记，A 提示「请输入 12 位标记」，没有发起绑定，B 仍为 1。Windows 重新连接后核对安装包，第二次冷启动 1795 ms，从打开 B 开始重做 T2。两次启动间有连接中断，不计作新一轮 P0。

**T2 复测范围**　保留已通过的 P0 和 T1 记录。User 0 已装两个探针，直接从 T2 继续。更新容器会重启相关进程，因此只通过 T2 不能单独验证旧进程能否看到新装的 B。T3 到 T4 在 User 1 实测了先查不到 B、再安装 B 的顺序。两个 A 的进程编号从 T3 缺失检查到 T5 测试结束保持不变。T5 只在 User 0 卸载了自建 B，没有清空空间。

## 验收记录

| 阶段或用例 | 设备或环境 | 实际结果与首个错误 | 结论 |
|---|---|---|---|
| P0 安装前检查 | Linux，最终调试 APK | 原清单声明 251 项权限，调试入口可外部启动，按路径自动安装默认清数据。测试包清单现仅含网络、网络状态、唤醒锁和前台服务 4 项普通权限。自动化及两个 VPN 服务均不在合并清单中，代理组件默认受容器签名权限保护，关闭备份和自动采集、上传整份日志。 | 电脑端通过 |
| P0 冷启动 | PJZ110，/e/OS，Android 16 | 首轮两组分别为 1725、1341、1718 ms 和 861、1083、1000 ms。v2 连续 853、1475、1350 ms，每次均确认进入 User 0 并能打开和取消文件选择器。 | 首轮及 v2 通过 |
| T1 缺少服务 | PJZ110，User 0 | 首轮两次均无绑定证据。v2 仅添加 A，手机显示两次均不可用。两次解析未找到服务，按动作、显式组件各拒绝 1 次，目标均为空，分发 0，最慢绑定 1 ms。 | v2 通过 |
| T2 同空间 | PJZ110，User 0，v2 | 刚导入 B 时提示「启动失败」，重试后打开。停止 B 后由 A 发起调用。动作第 1 次显示无包、已解析、响应正确但查询不一致，1072 ms。B 的计数增加 1。工具报 `resolve 0 action - missing`。 | 未通过 |
| T2 首次打开 B | PJZ110，User 0，v3 | LiteSpace 冷启动后等待，首次点 B 返回 `pm_unavailable`，仍停在首页。系统显示后台服务进程已冻结，主进程出现同步 Binder 调用失败。此轮未发起 A 的绑定。 | 未通过 |
| T2 停止 B | PJZ110，User 0，v4 | 等到后台服务进入冻结状态，首次点 B 就显示标记页，累计 1 次。长按 B 选择停止并确认后，B 的进程仍在。系统记录显示后台服务多次因冻结期间的 Binder 调用被终止。未发起 A 的绑定。 | 未通过 |
| T2 同空间 | PJZ110，User 0，v5 | 首次点 B 成功，记录标记及累计 1 次。长按停止并确认 B 进程退出。A 的 10 次包查询、10 次解析均为本空间，按动作和显式组件各绑定 5 次，代理提交 10 次，匹配分发 10 次，未见转发宿主。A 显示「10 次响应均正确。」B 重开后累计 11 次，标记不变。 | 通过 |
| T3 跨空间 | PJZ110，User 1，v5 | User 1 仅导入 A，User 0 保留 A 和 B。两次均查无包、未解析、绑定被拒绝，动作 8 ms、显式 9 ms。本地记录两次均为 User 1，目标为空，分发 0，最慢绑定 1 ms。User 0 的 B 前后均为 11 次。 | 通过 |
| T4 两空间同名 | PJZ110，User 0 与 User 1，v5 | 只在 User 1 添加 B，首次即打开，两个标记不同。按 User 0、User 1 的顺序各发起一轮，两个 B 的计数依次为 (11, 0) → (21, 0) → (21, 10)。每轮包查询、解析、代理绑定、匹配分发各 10 次，同空间内两种方式各 5 次，随机数和标记均正确。最慢绑定分别 20、24 ms。没有跨空间分发或转发宿主的记录。 | 通过 |
| T5 移除服务 | PJZ110，两个空间，v5 | 仅卸载 User 0 的测试 B，原计数 21。User 1 的 B 保留原标记及 10 次计数。User 0 的 A 两次均查无包、未解析、绑定被拒绝，动作 7 ms、显式 9 ms，目标为空，分发 0，最慢绑定 1 ms。User 1 计数未变。随后 User 1 各方式成功 5 次，最慢绑定 18 ms，计数从 10 增至 20。 | 通过 |
| T6 重开 | PJZ110，两个空间，v5 | 只强行停止并重开 LiteSpace，冷启动 2092 ms，旧 A、B 进程均已退出。User 1 的标记和 20 次计数保留。User 0 两次均查无包、未解析、绑定被拒绝，动作 10 ms、显式 9 ms，目标为空，分发 0，最慢绑定 1 ms。B 进程未被拉起，User 1 的计数仍为 20。再从 User 1 两种方式各成功 5 次，最慢绑定 23 ms，计数增至 30，标记不变。 | 通过 |
| T7 同名宿主 | Linux JVM，模拟宿主和空间解析器 | 首次缺失 B 时宿主收到 1 次绑定。修复后两种方式在有 B 时各提交 1 次本空间代理绑定，缺 B 时返回 0。四种组合的宿主同名服务绑定均为 0。另对 Android 16 的 `bindServiceInstance` 入口复测了上述组合，验证原连接解绑后代理记录释放。 | 本地通过 |
| P1-B 导入前 | PJZ110，两个空间，v5 | 用「检查本空间的商店」分别查询。两个空间都没有商店、Google Play 服务或 Google 服务框架，均未解析到目标服务。 | 空白对照符合预期 |
| P1-B 导入后 | PJZ110，两个空间，v5 | 仅向 User 0 导入商店。User 0 读到实际版本、证书及已启用的目标服务，User 1 仍无商店，也未解析到目标服务。两空间仍未安装 Google Play 服务和 Google 服务框架。 | 来源、安装和解析通过 |
| P1-B 首次启动 | PJZ110，User 0，v5 | 同一次点击后，商店主进程显示登录页，后台进程约在第 5、14、18 秒出现三次不同进程号的致命异常，首个错误为 `ClassCastException`。 | 前台启动通过，后台运行失败 |
| P1-B 进程修复 | Linux JVM，v6 | 旧代码在后台进程安装主进程的内容提供程序。修复后只安装分配给当前进程的组件及显式允许多进程的组件。 | 本地通过 |
| P1-B 复测 | PJZ110，v6 | 保留数据更新。User 0 商店进入登录页，前后台进程在观测期内未崩溃。仅 User 0 能解析到启用的目标服务，User 1 无商店、未解析到目标。 | 启动与归属通过，服务响应未测 |

T5 和 T6 中，User 1 每轮均有 10 次本地包查询、10 次本地服务解析、10 次提交到本空间代理的绑定以及 10 次匹配分发。A 校验每次回复的随机数和标记，B 界面与本地计数一致。T6 先读取 User 1 保留的标记与计数，保持 B 未启动，再检查 User 0 缺失。T6 结束时 User 0 只有 A，User 1 保留 A 和 B。已移除本轮私有路由文件，手机回到 User 0 首页。

v5 的 Android 项目本地测试共 **204 项，失败、错误、跳过均为 0**。其中 Bcore 146 项，包括 2 项服务连接和界面生命周期测试、25 项服务路由与查询测试、1 项安装后启动测试、6 项商店来源和签名测试，app 51 项，探针 7 项。两探针 Android Lint 均无问题。服务测试初始 8 项中有 6 项失败，补足到 14 项后有 11 项失败。对错配进程分发另补了失败用例。商店相关的 5 项回归先失败后通过。新增测试直接使用服务代理和包管理代理，替换了 Android 宿主和 Binder 后端。用 Robolectric Android 16 框架包 `16-robolectric-13921718-2` 核对了系统绑定方法的参数和调用位置。探针的消息测试在 Robolectric API 35 同进程运行，不能代替 ARM64 手机上的 T1–T6。

## P1-B 商店文件与验证范围

**下载来源和签名分开核对。** 从 [APKPure 的商店下载页](https://apkpure.com/google-play-store-app/com.android.vending/download) 选择版本代码 `85292100` 的 APK。只核验这份文件。APKMirror 返回 HTTP 403，没有取得其样本。商店文件没有放入代码仓库、补丁或交付包。

| 检查项 | 云端核验结果 |
|---|---|
| 文件 | 106,020,565 字节，SHA-256 为 `444e41ee8ef6ec8c55815087c51c28e516ea32f93d856f8bdd0025bb6fc36bc2` |
| 身份 | `com.android.vending`，版本 `52.9.21-24 [0] [PR] 968642861`，版本代码 `85292100` |
| 发行证书 | SHA-256 为 `f0fd6c5b410f25cb25c3b53346c8972fae30f8ee7411df910480ad6b2d60db83`。与 [Google Play 自有域名的关联声明](https://play.google.com/.well-known/assetlinks.json) 中 `com.android.vending` 对应的指纹逐字节匹配。 |
| APK 签名 | Android SDK Build Tools 35.0.0 的 apksigner 默认验证通过，v2、v3 和 Source Stamp 均通过。另将验证范围限定到手机的 API 36，v3 通过，签名者 1 个，证书指纹一致。 |
| 架构 | 最低 API 24，目标 API 37，含 ARM64 原生库。单 APK，清单中未见强制分包声明，含 `base` 和 `phonesky_data_loader` 合并模块，zipalign 的 16 KiB 检查通过。 |
| 启动入口 | 清单内的 `com.android.vending.AssetBrowserActivity` 是已启用、已导出的启动别名，指向 `com.google.android.finsky.activities.MainActivity`。 |
| 目标服务 | `com.google.android.finsky.securedatatransfer.antitamperservice.AntiTamperKeyTransferService` 声明了所需动作，导出为真，进程为 `:background`，没有显式禁用。当前空间运行时状态另行验收。 |

Google 的[商店帮助](https://support.google.com/googleplay/answer/190860?hl=zh-Hans)介绍了支持设备上的预装途径。[GMS 说明](https://www.android.com/gms/)单独描述了 GMS 许可。证书匹配可核实签名身份，不能据此推断 Google 授权第三方分发、该设备获得认证或游戏授权会成功。未从模拟器镜像、系统商店或 OurPlay 提取任何组件。

### v5 真机首次启动

用系统文件选择器将 `下载/LiteSpace-P1/Play-85292100.apk` 只导入 User 0。下载文件和容器私有目录 `blackbox/data/app/com.android.vending/base.apk` 的 SHA-256 均与上表一致，退出商店后再次核对无变化。空间内显示的版本和证书也与上表一致。

从 User 0 点一次商店图标。约 7 秒时前台为 `UnauthenticatedMainActivity`，能看到 Google Play 的「登录」按钮。窗口对应 LiteSpace 代理，进程属于 LiteSpace 的 UID。约 52 秒时仍为同一前台进程，随后按返回键回到 User 0。没有点击登录。

仅检查这次启动后 LiteSpace UID 的错误类别。三个 `com.android.vending:background` 进程先后崩溃，每个进程各有两个线程报告类型转换错误。首个为 `SecurityHubContentProvider` 中的 `ClassCastException: Cannot cast ssb to atjh`，另一个为 `CachedPackageContentProvider` 中的 `Cannot cast ssb to aucv`。目标服务也声明在这个后台进程内。本轮只查服务归属，没有证据表明服务执行过或触发了崩溃。

两个出错的内容提供程序（ContentProvider）均未声明独立进程或多进程。v5 的 `BActivityThread.installProviders` 在提供程序的进程名等于应用包名时，允许它随任意子进程初始化。该条件可以解释主进程组件为何会在后台运行。另观察到 Google API 的 `SERVICE_MISSING`，它与两空间都未装 Google Play 服务相符，不能单凭这一项断言崩溃由缺少完整 GMS 引起。

### v6 修复范围

新增 `ProviderProcessTest`，用自建包名和三个不同配置的组件调用容器的实际加载逻辑。旧代码触发一次不应发生的主进程组件安装。删除两个加载分支中按包名放行的条件后，回归测试通过。测试同时确认后台专用和明确允许多进程的组件仍各安装一次。未修改商店、签名或服务实现。

v6 已编译。Android 项目测试共 **205 项，失败、错误、跳过均为 0**，其中 Bcore 147 项、app 51 项、探针 7 项。两个探针 Lint 均无问题。

### v6 真机复测

USB 保留数据更新后，以无线 ADB 复核设备系统、容器和商店摘要。与 v5 共用同一商店文件及空间数据。打开前 LiteSpace UID 下没有运行商店。点一次 User 0 的商店图标，约第 6 秒同时观察到商店主进程和 `:background`。第 11、18、26、58、69 和 168 秒采样时，两个进程的编号均未改变。约第 70 秒退出登录页，重新检查两空间后回到 User 0。限定本次启动时间及容器 UID 的崩溃记录中未见致命异常。

本轮出现「无法完成更新」的语言更新提示，随后看到了未登录主页。用户说明手机未开网络代理，网络原因未单独验证。商店另提示「安装 Google Play 服务」，Google API 记录中出现 `SERVICE_MISSING`。两个空间均未安装 Google Play 服务或 Google 服务框架。没有改动手机网络设置。后续使用商店需要解决 Play 服务依赖，现有证据没有证明必须引入完整 GMS 套件。

复核时 User 0 的版本、证书及空间内 APK 摘要仍与上表一致。目标服务只在 User 0 解析成功。没有绑定专有服务或测试账号、下载、购买及游戏授权。此次通过限于启动、进程存活和服务归属。

## T2 排查与本地回归

1. **第一次打开 B。** 旧版在包管理接口连续报错两次后，即使随后安装成功，仍可能跳过首次启动入口查询。用模拟包管理服务重现了安装成功却拿不到启动入口的情况。v3 仅在空间安装成功后重置失败计数，回归测试验证首次能找到本空间入口，另一个空间仍返回空，未查询宿主。手机上当时没有这一步的记录，尚不能确定启动失败的原因。新工具会单独检查 B 的入口，再由用户确认实际打开。
2. **A 只显示 1 行。** A 先查询包、解析服务，再绑定并检查回复的随机数与空间标记。v2 第 1 次两项回复校验均正确，但包查询与服务查询不一致，A 按规则解绑并终止。未完成动作 5 次和显式 5 次。Robolectric 复现了同一条结果和计数增加 1 的情况。正常用例仍要求 10 次正确回复、10 次解绑和计数增加 10。
3. **包查询缓存。** Android 16 的 `getPackageInfoAsUserCached` 会记住空结果。空间内部安装不会更新手机系统的缓存版本。独立 JVM 实验使用 Android 16 框架的 PackageManager、PropertyInvalidatedCache 和工程生成的 BRPackageManager，模拟系统接口、包记录与原生依赖。按 v2 的调用方式，首次查无 B 后模拟加入 B，再查仍为空，后端总共只被查询一次。v3 在 LiteSpace 来宾进程内调用 `disablePackageInfoCache()` 后查询得到了 B，模拟移除后又返回空。该调用只关闭当前进程的包信息缓存，不改系统全局设置。v5 在真机 User 1 的 T3 到 T4 中通过了从查无包到查到包的同进程复测。
4. **手机与电脑显示不同。** v2 的摘要只给出首条异常，无法确认那条解析缺失是否来自 A 当次请求。v3 单独记录 A 对 B 的包查询，只将 A 对测试动作或指定组件的查询计为解析，保持对 B 的绑定和分发检查。遇到错误汇总整轮记录，保留第一条异常。检测到错空间、宿主转发、分发不匹配或证据不足均不能通过。不推断上次存在或不存在宿主回退。
5. **v3 在真机上启动失败。** 容器主进程仍在前台，Android 将其后台服务进程标为已冻结。旧逻辑在发现接口不响应后，又从缓存取回了同一个仍被标记为存活的 Binder。v4 在缓存命中时增加响应检查，无法响应时通过容器自身的 SystemCallProvider 重新获取接口。没有禁用系统冻结策略，没有常驻服务或循环重试。回归测试先复现故障，再验证健康连接复用、冻结时重新取得服务以及提供器不可用时返回失败。
6. **v4 在真机上无法真正停止 B。** 冻结期间的 Binder 调用触发 Android 终止服务进程，系统记录为 `FREEZER BINDER TRANSACTION`。单纯重新取得接口仍会丢失旧进程中的来宾记录。v5 在容器首页或来宾界面可见时，通过 Android 的 ContentProviderClient 保持与本应用内部提供器的连接，在最后一个可见界面停止后释放。测试覆盖两个界面交叠、最后一个离开和再次打开。不更改系统省电策略。
7. **v5 输入与复测。** 切到英文键盘输入后，比对 A 输入框和 B 的 12 位标记完全一致，再切回原来的拼音键盘。A 一次操作完成 10 次请求，每次都找到包并解析到服务，随机数和标记均正确。依次耗时为动作 871、53、55、45、50 ms，显式 49、48、51、42、46 ms。路由记录中最慢一次绑定提交为 719 ms，和等待响应的总耗时分开计算。重开 B 后界面和本地计数均为 11，已返回 LiteSpace 首页，本轮临时路由文件已移除。增加了输入格式错误时不绑定、纠正后可完成 10 次的回归测试。

## USB 工具验证

v2 已将「看到 A 图标」和「打开 A 做检查」分开。v3 把打开 B、停止 B、运行 A、复查 B 次数分成四次确认。仅调试测试版为自建探针记录阶段、方式、空间、结果、去向和耗时。工具通过 USB 和 Android 的 `run-as` 读取本轮临时文件，检查后移除。无需读取系统整份日志。记录不含随机数或标记。

USB 脚本 20 项单测通过。没有记录到请求时会提示核对输入，不据此推断服务去向。用模拟 ADB 和真实交付 APK 走通了 5 种流程，包括全新安装从 P0 或 T1 开始、首轮更新、v4 更新后从 T2 继续、复用 v5。另 10 个场景分别注入错空间、宿主转发、只有解析、无记录、包缺失但有分发、解析缺失但有分发、B 无入口、包管理服务不可用、找到入口但未确认打开、B 计数未确认，均按预期停止。这些模拟不计入手机成绩。

v5.1 将 T5 的记录、确认数据可删除、手动卸载、复查分开，T6 增加容器重开前后的标记与计数核对。另用模拟 ADB 从 T5、T6 分别单独开始，验证两条成功路径及 4 种停止情况。拒绝删除、卸载后另一空间状态不符、取消重开、重开后状态不符，均在下一次绑定前停止。脚本不自动卸载 B。上述脚本测试在 Linux 环境完成。

独立的 Robolectric API 35 实验以两个已安装空间初始化项目的 `BPackageSettings`，调用 `removeUser(0)` 后用 Android Parcel 写入字节并重新读取。移除后和读取后均只有 User 1 保留安装状态。实验只覆盖空间状态字段，没有执行真实卸载事务、进程重启或服务调用，不计入 204 项项目测试或真机验收。

## 运行边界

- 只有容器安装到手机系统。A 和 B 不申请系统运行时权限或网络权限。B 的清单给测试服务设置了签名级权限，A 声明使用这一权限。只用自建探针验证消息。标记和随机数不写进路由日志。自动冻结和 VPN 默认关闭，测试包没有 VPN 服务。没有新增广告、推荐或账号系统，静态检查没有发现常见广告 SDK。日用界面和网络运行情况仍待真机验收。
- 已覆盖的来宾服务绑定路径使用调用进程的空间。查无服务、代理为空、空间或组件不符、解析异常时停止，不转发原请求。Android 自身、列入允许范围的 WebView 和输入法仍走平台。此轮使用可信探针验证路由，不提供对任意不可信应用的系统级安全隔离保证。
- 上游 `GmsCore.installGApps` 曾从系统包名导入。测试版关闭批量导入和 Google 组件的系统克隆。已去掉 `IPackageManagerProxy` 固定商店版本 `33.8.16-21 / 83381621`、默认 Play 安装器和宿主证书回退。文件导入不借用宿主分包。菜单“检查本空间的商店”只读本空间安装记录、独立文件路径、版本、实际 APK 证书 SHA-256 和目标解析结果。摘要本身不能证明渠道可靠。
- **来源**　经用户许可，在 User 0 测试了上表中的 APKPure 单文件样本。未从系统 microG、FakeStore 或 OurPlay 导入组件。两个空间都没有安装 `com.google.android.gms` 或 `com.google.android.gsf`。
- **启动**　v5 能进入商店登录页，后台进程崩溃。v6 的同一测试未复现崩溃。未登录、未测试购买，测试人员未向专有服务发起绑定或构造测试请求。
- **解析**　按包名 `com.android.vending` 和动作 `com.android.vending.securedatatransfer.IAntiTamperKeyTransferService` 查询各自空间的包管理器。User 0 返回上表的目标组件，包名匹配、应用和服务均启用、服务已导出。User 1 仍显示「本空间未安装」和「密钥传输服务未解析到或未启用」。这次检查仅覆盖服务解析，未检验服务能否正常响应。
- **下一步**　转入 P2，以自建样例测试分包与图形。如果必须引入完整 GMS，先记录原因并暂停接入。P3 原签名国际服 `com.elementagames.silverpalace.google`、P4 真实更新保留数据与 OurPlay 对照均未执行。先前的 `KeyImportException` 仍未验证是否解决。
- **回退**　强行停止 LiteSpace，继续使用原有 OurPlay。不要动系统商店或系统分区。回退开发改动仅在开发分支进行。确认测试包内没有未同步的唯一数据后再考虑卸载。

## 复现

解压后，Linux 可执行 `sha256sum -c SHA256SUMS.txt`。Windows PowerShell 可执行 `Get-FileHash -Algorithm SHA256 *.apk` 与开头的交付文件表核对。与 v5 相比，只有容器 APK 的摘要改变，签名证书、打包清单、ARM64 原生库、图库占位 APK 和两个探针均一致。

使用上游基线 `ef0b30d8d7291b152ac35b1c46915927ead294c8` 和干净工作区时，在仓库根目录应用补丁。已有开发分支的工作区跳过这段。路径请指向解压后的交付目录。

```sh
git rev-parse HEAD
git status --short
git switch -c dev/litespace-smoke
git apply --check /path/to/LiteSpace.patch
git apply /path/to/LiteSpace.patch
```

配置 JDK 21、Android SDK 和 NDK 后，在仓库根目录执行。Windows 可用 `gradlew.bat` 替换 `./gradlew`，每条命令分开运行。

```sh
./gradlew --version
./gradlew -PblackboxDevtest=true :app:assembleDebug :probe-client:assembleDebug :probe-service:assembleDebug
./gradlew -PblackboxDevtest=true :Bcore:testDebugUnitTest :app:testDebugUnitTest :probe-client:testDebugUnitTest
./gradlew -PblackboxDevtest=true :probe-client:lintDebug :probe-service:lintDebug
python3 -B -m unittest discover -s validation
```

选择 `app/build/outputs/apk/debug/BlackBox_4.9_arm64-v8a-debug.apk`。探针分别位于 `probe-client/build/outputs/apk/debug/` 和 `probe-service/build/outputs/apk/debug/`。交付时只改了文件名。确认测试包名后才装机。最终三个文件均用 apksigner 验签、zipalign 验证 16 KiB 对齐并检查打包后的清单，ARM64 库的 ELF 加载段对齐为 16 KiB。探针验签时，apksigner 对旧式 JAR 签名未覆盖的 META-INF 构建元数据给出警告，两个探针的 APK v2 签名均验证通过。构建仍有上游 Java 8 注解处理器和废弃 API 提示。清单合并器会提示显式移除读存储权限时未找到其他声明，保留该移除项是为了防止库的写权限隐式补回读取权限。最终 APK 已核实没有存储权限。
