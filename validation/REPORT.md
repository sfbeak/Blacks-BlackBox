# LiteSpace P0、T1 验收与 T2 复测报告

**v2 在 PJZ110 上通过 P0、T1。T2 收到 1 次有效响应后停止，未通过。v3 已在电脑端验证，待上机。** T7 本地回归通过。尚未证明真机上的内部 IPC 全部通过，独立商店来源、商店启动、Google 服务运行和国际服兼容性均未验证。未进入 P2。操作和判据见同目录《真机清单》（仓库内为 `validation/README.md`）。

## 构建与来源

- [sfbeak/Blacks-BlackBox](https://github.com/sfbeak/Blacks-BlackBox) 检出提交与 `origin/main` 和目标基线均为 `ef0b30d8d7291b152ac35b1c46915927ead294c8`。首编前工作区无改动。开发分支 `dev/litespace-smoke`，本次 v3 容器编译代码为 `a09b1874ccda01dc8ca246e12ac8d3762e00846a`。Fedora 引导脚本版本为 `a24c667`。没有推送远端。
- Linux x86_64，Temurin 21.0.13，Gradle 8.11.1，AGP 8.10.1，Kotlin 2.2.20，SDK 35，Build Tools 35.0.0，NDK 28.2.13676358。保留 targetSdk 28、图库占位模块、上游许可证和署名。本环境预装了工具和依赖缓存，Gradle 初始化脚本把第三方镜像限定到五组旧依赖。首次在其他电脑构建需联网取得依赖和 Robolectric 的 API 35 运行库。
- 上游原配置首次编译成功。原始 ARM64 APK 的 SHA-256 为 `41fdcd9ec5e18e9294e2456f386c419d437b252cdf0eedf781d778cf363d2fb1`。原始单测 Bcore 112 项、app 51 项全部通过。首编产物包含对外开放的自动化入口，未放进交付包。安全设置和精简清单针对开发测试版，复现时须保留 `-PblackboxDevtest=true`。
- 交付版使用同一个本地调试证书，证书 SHA-256 为 `c253e1e49cfb8589ea0a4a26d8eadb8307be5e7a7c93598a64d8518e11940a79`。私钥不随包交付。另行构建时证书或文件摘要可能变化，三个包应使用一致的构建环境。签名不符时不要直接卸载或清除数据。

| 文件 | 包名 | APK SHA-256 |
|---|---|---|
| `LiteSpace-arm64-debug.apk` | `com.onebitmonochrome.blacksbbox.devtest` | `f62edb1b387f68af56c321bdd832720d75f28c1dc204c13ace496985c2adba55` |
| `A-probe-client.apk` | `org.litespace.probe.client` | `e57f1d9542bb9212bc1a64c5a4b56279c506de298100ed9a9df640af414eef6d` |
| `B-probe-service.apk` | `org.litespace.probe.service` | `bf22c7abb6015b8133cec7d6b99712d1affd58017ae1e42157f90db4a21aeae8` |

## 真机记录与复测范围

PJZ110 的首轮结果来自用户在 Fedora 端提供的 USB 摘要。系统构建号 `BP2A.250805.005`，代码 `97ae187aa0783d9fe5a7a0ab86d3a356c2461a66`。首轮容器 SHA-256 为 `3854aea45d4a36a6bef70d516822983ac7bad684ef605a338b59ab670e3bd934`。两个探针与上表逐字节一致。最早一次冷启动确认 1633 ms 后，下一次启动被系统判为非冷启动，该组不计入通过。后续两组各完成连续三次冷启动。

v2 实测代码为 `76a608086aad1476345f7f1e9536863e1097dadf`，容器 SHA-256 为 `27ce9ea6df10a46ee9eeb3e4c4fe745a3dd29250668abbaf5664ecc12e14c4ba`，系统构建号同上。以下 v2 成绩来自用户提供的本机摘要、A 的结果行和 B 计数变化。真实设备连接在用户的 Fedora 电脑上，构建端没有直接访问手机。

**v3 复测范围**　保留已通过的 P0 和 T1 记录。User 0 已装两个探针，直接从 T2 继续。更新容器会重启相关进程，因此只通过 T2 不能单独验证旧进程能否看到新装的 B。T3 到 T4 在 User 1 重现先查不到 B、再安装 B 的顺序，T5 验证移除后的反向变化。重测时不清空空间。

## 验收记录

| 阶段或用例 | 设备或环境 | 实际结果与首个错误 | 结论 |
|---|---|---|---|
| P0 安装前检查 | Linux，最终调试 APK | 原清单声明 251 项权限，调试入口可外部启动，按路径自动安装默认清数据。测试包清单现仅含网络、网络状态、唤醒锁和前台服务 4 项普通权限。自动化及两个 VPN 服务均不在合并清单中，代理组件默认受容器签名权限保护，关闭备份和自动采集、上传整份日志。 | 电脑端通过 |
| P0 冷启动 | PJZ110，/e/OS，Android 16 | 首轮两组分别为 1725、1341、1718 ms 和 861、1083、1000 ms。v2 连续 853、1475、1350 ms，每次均确认进入 User 0 并能打开和取消文件选择器。 | 首轮及 v2 通过 |
| T1 缺少服务 | PJZ110，User 0 | 首轮两次均无绑定证据。v2 仅添加 A，手机显示两次均不可用。两次解析未找到服务，按动作、显式组件各拒绝 1 次，目标均为空，分发 0，最慢绑定 1 ms。 | v2 通过 |
| T2 同空间 | PJZ110，User 0，v2 | 刚导入 B 时提示「启动失败」，重试后打开。停止 B 后由 A 发起调用。动作第 1 次显示无包、已解析、响应正确但查询不一致，1072 ms。B 的计数增加 1。工具报 `resolve 0 action - missing`。 | 未通过，待 v3 复测 |
| T3 跨空间 | 真机待测 | JVM 回归已阻止来宾指定另一空间及在错配进程创建服务。尚未核实真实 User 0 的 B 计数。 | 待测 |
| T4 两空间同名 | 真机待测 | 探针可识别错误标记并中止。尚未在两个真实空间比较标记。 | 待测 |
| T5 移除服务 | 真机待测 | 已验证解绑释放原连接记录。尚未在一空间卸载后验证另一空间。 | 待测 |
| T6 重开 | 真机待测 | 测试覆盖重新打开 B 活动后标记仍存在。尚未停止并重开完整容器。 | 待测 |
| T7 同名宿主 | Linux JVM，模拟宿主和空间解析器 | 首次缺失 B 时宿主收到 1 次绑定。修复后两种方式在有 B 时各提交 1 次本空间代理绑定，缺 B 时返回 0。四种组合的宿主同名服务绑定均为 0。另对 Android 16 的 `bindServiceInstance` 入口复测了上述组合，验证原连接解绑后代理记录释放。 | 本地通过 |
| P1-B 商店 | 源码与本地单测 | 上游曾直接导入宿主同名组件、返回固定版本与安装来源，签名及部分内容提供器可回退宿主。已移除这些回退。无可验证的原版商店来源或设备运行记录。 | 外部条件未满足 |

v3 的 Android 项目本地测试共 **201 项，失败、错误、跳过均为 0**。其中 Bcore 144 项，包括 25 项服务路由与查询测试、1 项安装后启动测试、6 项商店来源和签名测试，app 51 项，探针 6 项。两探针 Android Lint 均无问题。服务测试初始 8 项中有 6 项失败，补足到 14 项后有 11 项失败。对错配进程分发另补了失败用例。商店相关的 5 项回归先失败后通过。新增测试直接使用服务代理和包管理代理，替换了 Android 宿主和 Binder 后端。用 Robolectric Android 16 框架包 `16-robolectric-13921718-2` 核对了系统绑定方法的参数和调用位置。探针的消息测试在 Robolectric API 35 同进程运行，不能代替 ARM64 手机上的 T1–T6。

## T2 排查与本地回归

1. **第一次打开 B。** 旧版在包管理接口连续报错两次后，即使随后安装成功，仍可能跳过首次启动入口查询。用模拟包管理服务重现了安装成功却拿不到启动入口的情况。v3 仅在空间安装成功后重置失败计数，回归测试验证首次能找到本空间入口，另一个空间仍返回空，未查询宿主。手机上当时没有这一步的记录，尚不能确定启动失败的原因。新工具会单独检查 B 的入口，再由用户确认实际打开。
2. **A 只显示 1 行。** A 先查询包、解析服务，再绑定并检查回复的随机数与空间标记。v2 第 1 次两项回复校验均正确，但包查询与服务查询不一致，A 按规则解绑并终止。未完成动作 5 次和显式 5 次。Robolectric 复现了同一条结果和计数增加 1 的情况。正常用例仍要求 10 次正确回复、10 次解绑和计数增加 10。
3. **包查询缓存。** Android 16 的 `getPackageInfoAsUserCached` 会记住空结果。空间内部安装不会更新手机系统的缓存版本。独立 JVM 实验使用 Android 16 框架的 PackageManager、PropertyInvalidatedCache 和工程生成的 BRPackageManager，模拟系统接口、包记录与原生依赖。按 v2 的调用方式，首次查无 B 后模拟加入 B，再查仍为空，后端总共只被查询一次。v3 在 LiteSpace 来宾进程内调用 `disablePackageInfoCache()` 后查询得到了 B，模拟移除后又返回空。该调用只关闭当前进程的包信息缓存，不改系统全局设置。实验验证了可复现的原因，真机效果待测。
4. **手机与电脑显示不同。** v2 的摘要只给出首条异常，无法确认那条解析缺失是否来自 A 当次请求。v3 单独记录 A 对 B 的包查询，只将 A 对测试动作或指定组件的查询计为解析，保持对 B 的绑定和分发检查。遇到错误汇总整轮记录，保留第一条异常。检测到错空间、宿主转发、分发不匹配或证据不足均不能通过。不推断上次存在或不存在宿主回退。

## USB 工具验证

v2 已将「看到 A 图标」和「打开 A 做检查」分开。v3 把打开 B、停止 B、运行 A、复查 B 次数分成四次确认。仅调试测试版为自建探针记录阶段、方式、空间、结果、去向和耗时。工具通过 USB 和 Android 的 `run-as` 读取本轮临时文件，检查后移除。无需读取系统整份日志。记录不含随机数或标记。

Fedora 脚本 16 项单测通过。用模拟 ADB 和真实交付 APK 走通了 5 种流程，包括全新安装从 P0 或 T1 开始、首轮更新、v2 更新后从 T2 继续、复用 v3。另 10 个场景分别注入错空间、宿主转发、只有解析、无记录、包缺失但有分发、解析缺失但有分发、B 无入口、包管理服务不可用、找到入口但未确认打开、B 计数未确认，均按预期停止。这些模拟不计入手机成绩。

## 运行边界

- 只有容器安装到手机系统。A 和 B 不申请系统运行时权限或网络权限。B 的清单给测试服务设置了签名级权限，A 声明使用这一权限。只用自建探针验证消息。标记和随机数不写进路由日志。自动冻结和 VPN 默认关闭，测试包没有 VPN 服务。没有新增广告、推荐或账号系统，静态检查没有发现常见广告 SDK。日用界面和网络运行情况仍待真机验收。
- 已覆盖的来宾服务绑定路径使用调用进程的空间。查无服务、代理为空、空间或组件不符、解析异常时停止，不转发原请求。Android 自身、列入允许范围的 WebView 和输入法仍走平台。此轮使用可信探针验证路由，不提供对任意不可信应用的系统级安全隔离保证。
- 上游 `GmsCore.installGApps` 曾从系统包名导入。测试版关闭批量导入和 Google 组件的系统克隆。已去掉 `IPackageManagerProxy` 固定商店版本 `33.8.16-21 / 83381621`、默认 Play 安装器和宿主证书回退。文件导入不借用宿主分包。菜单“检查本空间的商店”只读本空间安装记录、独立文件路径、版本、实际 APK 证书 SHA-256 和目标解析结果。摘要本身不能证明渠道可靠。
- **来源**　没有提供经授权且可核验的独立商店安装文件。宿主 microG、FakeStore、OurPlay 都未用作组件来源。**启动**　未启动商店。**解析**　未在真机核实 `com.android.vending` 的 `com.android.vending.securedatatransfer.IAntiTamperKeyTransferService` 是否可用。未向专有服务发送请求，未测试购买、账号或游戏授权。无需提交账号、密钥或原始日志。
- **下一步**　按《真机清单》在 PJZ110 上复测 T2 并完成 T3–T6，核对本地路由与商店合法来源、证书、启动、解析。只有全部满足才能进入 P2。若确认必须引入完整原版 GMS，记录原因并先暂停接入。P2 分包与图形、P3 原签名国际服 `com.elementagames.silverpalace.google`、P4 真实更新保留数据与 OurPlay 对照均未执行。没有验证先前的 `KeyImportException` 是否解决。
- **回退**　强行停止 LiteSpace，继续使用原有 OurPlay。不要动系统商店或系统分区。回退开发改动仅在开发分支进行。确认测试包内没有未同步的唯一数据后再考虑卸载。

## 复现

解压后，Linux 可执行 `sha256sum -c SHA256SUMS.txt`。Windows PowerShell 可执行 `Get-FileHash -Algorithm SHA256 *.apk` 与上表核对。文件摘要仅对应本次交付。v3 已编译并执行单测和探针 Lint。与 v2 相比，只有容器 APK 的摘要改变，签名证书、打包清单、ARM64 原生库、图库占位 APK 和两个探针均一致。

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
