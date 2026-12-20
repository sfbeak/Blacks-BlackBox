"""Offline USB acceptance helper. Run the packaged ZIP with python3 on the USB host."""
from contextlib import contextmanager
import hashlib
import json
from pathlib import Path
import re
import shlex
import subprocess
import sys
import tempfile
import zipfile

HOST = "com.onebitmonochrome.blacksbbox.devtest"
ENTRY = HOST + "/com.onebitmonochrome.blacksbbox.view.main.WelcomeActivity"
APK = "LiteSpace-arm64-debug.apk"
PREVIOUS = "3854aea45d4a36a6bef70d516822983ac7bad684ef605a338b59ab670e3bd934"
V2 = "27ce9ea6df10a46ee9eeb3e4c4fe745a3dd29250668abbaf5664ecc12e14c4ba"
V3 = "f62edb1b387f68af56c321bdd832720d75f28c1dc204c13ace496985c2adba55"
V4 = "fb4e72ec318f492461fb556fe1fe7b9b07222d9bed2d9204c22029c2a42604ca"
PROBES = ("A-probe-client.apk", "B-probe-service.apk")
STEPS = ("P0", "T1", "T2", "T3", "T4", "T5", "T6")


class Stop(Exception):
    pass


def adb(*args):
    p = subprocess.run(["adb", "-d", *args], text=True, capture_output=True, timeout=90)
    if p.returncode:
        error = p.stderr + p.stdout
        for key, message in [("unauthorized", "请在手机上确认 USB 调试授权"),
                             ("no devices", "未找到 USB 设备"), ("more than one", "接入了多台 USB 设备"),
                             ("offline", "USB 设备离线")]:
            if key in error:
                raise Stop(message)
        status = re.search(r"INSTALL_(?:FAILED|PARSE_FAILED)_[A-Z0-9_]+", error)
        operation = args[1].split()[0] if args[0] == "shell" else args[0]
        if operation == "run-as":
            raise Stop("无法访问 LiteSpace 调试包的本轮记录。请保留现场，无需 Root。")
        raise Stop(status[0] if status else f"ADB {operation} 失败，退出码 {p.returncode}")
    return p.stdout.strip()


def shell(*args):
    return adb("shell", shlex.join(args))


def observed(message):
    return input(message + "\n手机上完成这一步后，在电脑输入 y 再按回车。遇到问题输入 n 停止 > ").strip().lower() == "y"


def confirm(message):
    if not observed(message):
        raise Stop("未确认预期结果，请记录第一个不符项")


def verify_device():
    if adb("get-state") != "device":
        raise Stop("USB 设备未就绪")
    if shell("getprop", "ro.build.version.sdk") != "36" or "arm64-v8a" not in shell("getprop", "ro.product.cpu.abilist"):
        raise Stop("需要 Android 16 ARM64 目标机")
    if not any(shell("getprop", prop) == "PJZ110" for prop in ("ro.product.model", "ro.product.vendor.model")):
        confirm("系统属性未显示 PJZ110。请在手机设置中核实接入的是目标一加 13 PJZ110。")
    user = shell("am", "get-current-user")
    if not user.isdecimal():
        raise Stop("无法确定手机当前用户")
    return user, shell("getprop", "ro.build.display.id")


def stage(user, folder, manifest):
    apks = manifest["apks"]
    for name in (APK, *PROBES):
        if hashlib.sha256((folder / name).read_bytes()).hexdigest() != apks[name]["sha256"]:
            raise Stop(name + " 文件摘要不符")
    for name in PROBES:
        pkg = apks[name]["package"]
        if "package:" + pkg in shell("pm", "list", "packages", "--user", user, pkg).splitlines():
            raise Stop("系统层已有探针，请保留现状，先核实安装来源")

    def installed_digest():
        base = shell("pm", "path", "--user", user, HOST).splitlines()
        if len(base) != 1 or not base[0].startswith("package:/"):
            raise Stop("无法确认已安装的测试包")
        return shell("sha256sum", base[0][8:]).partition(" ")[0]

    packages = shell("pm", "list", "packages", "--user", user, HOST)
    installed = "package:" + HOST in packages.splitlines()
    digest = installed_digest() if installed else None
    if digest != apks[APK]["sha256"]:
        if installed and digest not in (PREVIOUS, V2, V3, V4):
            raise Stop("手机上的同名包与本次交付不同，未覆盖、未卸载")
        if installed:
            print("已核对旧版，将保留空间数据更新 LiteSpace。不要卸载 A、B 或 LiteSpace。")
        status = adb("install", "--user", user, "-r" if installed else "-R", "-t", str(folder / APK))
        if "Success" not in status:
            raise Stop("安装未成功")
        if installed_digest() != apks[APK]["sha256"]:
            raise Stop("安装后的 LiteSpace 摘要不符")
    dest = "/storage/emulated/" + user + "/Download/LiteSpace-P1"
    shell("mkdir", "-p", dest)
    for name in PROBES:
        path = dest + "/" + name
        digest = apks[name]["sha256"]
        if adb("shell", "if [ ! -e " + path + " ]; then echo missing; fi") == "missing":
            adb("push", str(folder / name), path)
        if not shell("sha256sum", path).startswith(digest + " "):
            raise Stop(name + " 在下载目录中的摘要不符，请核对现有文件")


def cold_start(user):
    shell("am", "force-stop", "--user", user, HOST)
    status = shell("am", "start", "-W", "--user", user, "-a", "android.intent.action.MAIN",
                   "-c", "android.intent.category.LAUNCHER", "-n", ENTRY)
    if not re.search(r"^Status: ok\s*$", status, re.M):
        raise Stop("系统未确认启动成功")
    state = re.search(r"^LaunchState: (\w+)", status, re.M)
    if state and state[1] != "COLD":
        raise Stop("系统记录的启动状态不是冷启动，状态为 " + state[1])
    elapsed = re.search(r"^TotalTime: (\d+)", status, re.M)
    return elapsed[1] + "ms" if elapsed else "耗时未知"


@contextmanager
def route_round(user):
    # Read exactly one test window, without relying on logcat retention or timestamps.
    profile = ("--user", user) if user != "0" else ()
    cmd = ("run-as", HOST, *profile, "sh", "-c")
    path = "cache/litespace-routes.txt"
    shell(*cmd, f"umask 077 && mkdir -p cache && echo begin > {path}")
    lines = []
    try:
        yield lines
    finally:
        result = shell(*cmd, f"cat {path} && rm -f {path}").splitlines()
        if not result or result[0] != "begin":
            raise Stop("本轮记录文件丢失，不能判定服务去向")
        lines.extend(result[1:])


def check_routes(log, space, present):
    times = []
    modes = []
    packages = 0
    resolved = []
    dispatched = 0
    first_error = None
    target, status = ("proxy", "submitted") if present else ("none", "unavailable")
    result = "local" if present else "missing"
    for line in log.splitlines():
        match = re.fullmatch(
            r"stage=(package|resolve|bind|dispatch) space=(-?\d+) (?:mode=(action|explicit) )?"
            r"(?:target=(none|proxy|platform) )?result=(local|missing|submitted|unavailable|matched|"
            r"rejected|forwarded|denied|invalid_proxy|routing_error)(?: ms=(\d+))?", line)
        if not match:
            first_error = first_error or "记录格式未知"
            continue
        stage, user, mode, route, outcome, ms = match.groups()
        if stage == "package":
            packages += 1
            valid = not mode and not route and ms is None and outcome == result
        elif stage == "resolve":
            resolved.append(mode)
            valid = mode and not route and ms is None and outcome == result
        elif stage == "bind":
            modes.append(mode)
            valid = mode and route == target and outcome == status and ms is not None
            if valid:
                times.append(int(ms))
        else:
            dispatched += 1
            valid = present and not mode and not route and ms is None and outcome == "matched"
        if (user != str(space) or not valid) and not first_error:
            first_error = " ".join(match.groups("-")[:5])
    repeat = 5 if present else 1
    expected = ["action"] * repeat + ["explicit"] * repeat
    counts = (f"包查询 {packages}，解析 {len(resolved)}，绑定 {len(modes)}（动作 {modes.count('action')}，"
              f"显式 {modes.count('explicit')}），分发 {dispatched}")
    if first_error:
        raise Stop("异常路由 " + first_error + "。本轮共记录 " + counts)
    if packages < len(expected) or resolved != expected or modes != expected or (present and not dispatched):
        raise Stop("私有记录可读，路由证据不足或重复。" + counts)
    return f"User{space} {target}×{len(times)} {counts}，最慢绑定 {max(times)}ms"


def run(user, start, report):
    def add(space, which):
        name, icon = (PROBES[0], "A · 绑定验证") if which == "A" else (PROBES[1], "B · 空间服务")
        confirm(f"手机打开 LiteSpace · Test，切到 User {space}。\n"
                f"点「添加应用」→「下载」→「LiteSpace-P1」→ 只选 {name}。\n"
                f"看到 User {space} 里有「{icon}」图标就可以了。已有图标就不用再添加。")

    def open_b(space):
        with route_round(user) as lines:
            ok = observed(f"在 User {space} 点一次「B · 空间服务」。记下 12 位标记和「累计收到」的数字。\n"
                          "看到这两项才输入 y。若提示「启动失败」，请直接输入 n，不要连续点。")
        if lines != [f"stage=launch space={space} result=ready"]:
            if lines == [f"stage=launch space={space} result=no_entry"]:
                raise Stop("没找到 B 的启动入口。请保留 B，把摘要发回来。")
            if lines == [f"stage=launch space={space} result=pm_unavailable"]:
                raise Stop("查询 B 的启动入口时，空间包管理服务暂不可用。")
            raise Stop("B 的启动入口记录缺失、重复或空间不符。请保留现场。")
        if not ok:
            raise Stop("已找到 B 的启动入口，但未确认打开成功。")
        report.append(f"{step} User{space} B 启动入口已找到，已确认看到标记和次数")

    def probe(space, present):
        report.append(f"{step} User{space} 待确认")
        with route_round(user) as lines:
            print(f"\n回到 LiteSpace，确认顶部是 User {space}，点开「A · 绑定验证」。")
            if present:
                ok = observed(f"用英文键盘输入 User {space} 的 B 显示的 12 位标记。只应有数字和字母 a 到 f。\n"
                              "如果提示「请输入 12 位标记」，清空输入框，切到英文后重新输入。\n"
                              "点一次「核验同空间响应 · 各 5 次」。看到「10 次响应均正确。」才输入 y。\n"
                              "如果停在第 1 行或显示其他错误，输入 n。请保留那一行，不要再点。")
            else:
                ok = observed("不用填任何内容。点一次「检查 B 缺失 · 各 1 次」。\n"
                              "等到显示「两次均不可用，请核对路由。」这就是本步想看到的结果。")
        if present and not lines:
            raise Stop("本轮没有记录到 A 的请求，无法判断去向。若提示「请输入 12 位标记」，请核对英文输入。")
        summary = check_routes("\n".join(lines), space, present)
        if not ok:
            raise Stop("手机结果未确认，不能通过。路由记录为 " + summary)
        report[-1] = step + " " + summary
        if present:
            confirm(f"手机返回 LiteSpace，打开 User {space} 的 B。\n"
                    "看「累计收到」的数字，应该比刚才多 10。例如之前是 1，现在就是 11。")
            report[-1] += "，已确认累计增加 10"
        elif step != "T1":
            other = 1 - space
            confirm(f"手机返回 LiteSpace，切到 User {other}，打开 B。\n"
                    "看「累计收到」的数字，应该和刚才一样。")
            report[-1] += f"，已确认 User{other} 的 B 次数不变"
        print(f"{step} · User {space} 已核对。")

    for step in STEPS[STEPS.index(start):]:
        print("\n开始 " + step)
        if step == "P0":
            for attempt in range(1, 4):
                timing = cold_start(user)
                confirm(f"第 {attempt}/3 次。手机上看到 User 0 后，点「添加应用」。\n"
                        "看到文件列表就点返回，这一步不用选文件。无需授权访问所有文件。")
                report.append(f"P0 {attempt}/3 启动及选择器已确认 {timing}")
        elif step == "T1":
            print("现在只添加 A。下载目录里有两个文件很正常。若 User 0 里已有 B 图标，请输入 n 停止。")
            add(0, "A")
            probe(0, False)
        elif step == "T2":
            if start == "T2":
                confirm("打开 LiteSpace · Test，切到 User 0。看到 A 和 B 两个图标就输入 y。\n"
                        "先不要点开它们，也不用重新添加。")
            else:
                print("现在才添加 B。保留刚才的 A。")
                add(0, "B")
            open_b(0)
            confirm("按返回键回到 LiteSpace，长按 B →「停止运行」→「确定」。不要卸载 B。")
            probe(0, True)
        elif step == "T3":
            print("记住 User 0 中 B 的累计次数，返回 LiteSpace，向左滑到 User 1。这里先只添加 A。")
            add(1, "A")
            probe(1, False)
        elif step == "T4":
            print("回到 User 1，这次给 User 1 添加 B。")
            add(1, "B")
            open_b(1)
            confirm("比较两个 B 的标记。两个空间的标记应该不同。")
            for space in (0, 1):
                confirm(f"回到 LiteSpace，切到 User {space}，打开 B，记下当前标记和次数。")
                probe(space, True)
                confirm(f"切到 User {1 - space}，打开 B，确认这个空间的累计次数没变。")
                report[-1] += f"，已确认 User{1 - space} 的 B 次数不变"
        else:
            confirm("先到 LiteSpace 的 User 1，打开 B。记下标记和累计次数。\n"
                    "这一步只看数字，先不要动其他应用。")
            if step == "T5":
                confirm("返回 LiteSpace，切到 User 0。先不要点 B。\n"
                        "下一步会删除 User 0 的测试 B 和它的标记、计数。\n"
                        "确认只有可删除的测试数据才输入 y。不确定就输入 n。")
                confirm("看清顶部是 User 0。长按「B · 空间服务」→「卸载应用」→「确定」。\n"
                        "看到 User 0 只剩 A 后输入 y。保留 LiteSpace 和 User 1 的 B。")
            else:
                cold_start(user)
                print("已重新打开 LiteSpace。不用卸载任何应用。")
            confirm("切到 User 1，打开 B。核对标记和累计次数。\n"
                    "两项都和刚才一样才输入 y。有变化就输入 n。")
            probe(0, False)
            probe(1, True)
    print("这一轮结束。请把下面的摘要发回来。先不用装商店或游戏。")


def main():
    report = []
    try:
        start = sys.argv[1] if len(sys.argv) == 2 else "P0"
        if len(sys.argv) > 2 or start not in STEPS:
            raise Stop("可选参数为起始步骤 P0 或 T1 至 T6")
        print("正在核对手机和 LiteSpace。手机上不用自己安装 APK。请按提示一次做一步。")
        user, build = verify_device()
        with zipfile.ZipFile(sys.argv[0]) as bundle, tempfile.TemporaryDirectory() as tmp:
            manifest = json.loads(bundle.read("verification.json"))
            report.append(f"系统 {build}　代码 {manifest['code']}　起始步骤 {start}")
            report += [f"{name} {manifest['apks'][name]['sha256']}" for name in (APK, *PROBES)]
            for name in (APK, *PROBES):
                (Path(tmp) / name).write_bytes(bundle.read(name))
            stage(user, Path(tmp), manifest)
        print("准备好了。手机上的操作都在 LiteSpace 里面做。")
        report.append("测试包和下载目录中的探针均已核对")
        run(user, start, report)
        return 0
    except (Stop, KeyboardInterrupt, EOFError, OSError, subprocess.TimeoutExpired, zipfile.BadZipFile) as error:
        if isinstance(error, FileNotFoundError) and error.filename == "adb":
            error = Stop("未找到 adb，请在 Fedora 的 adb 可用终端中运行")
        report.append("已停止　" + (str(error) if isinstance(error, Stop) else type(error).__name__))
        print("请把下面的摘要和手机上第一条报错发回来。不用发标记。")
        return 1
    finally:
        print("\n--- LiteSpace 本机核验摘要 ---", *report, sep="\n")


if __name__ == "__main__":
    sys.exit(main())
