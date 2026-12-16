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
    return input(message + "\n符合预期请输入 y 再回车，其他输入停止 > ").strip().lower() == "y"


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
        if installed and digest != PREVIOUS:
            raise Stop("手机上的同名包与本次交付不同，未覆盖、未卸载")
        if installed:
            print("已核对首轮测试包，将保留空间数据更新 LiteSpace。")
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
    resolved = 0
    dispatched = 0
    target = "proxy result=submitted" if present else "none result=unavailable"
    result = "local" if present else "missing"
    for line in log.splitlines():
        match = re.fullmatch(rf"stage=bind space={space} mode=(action|explicit) target={target} ms=(\d+)", line)
        if match:
            modes.append(match[1])
            times.append(int(match[2]))
        elif re.fullmatch(rf"stage=resolve space={space} mode=(action|explicit) result={result}", line):
            resolved += 1
        elif present and line == f"stage=dispatch space={space} result=matched":
            dispatched += 1
        else:
            failure = re.fullmatch(r"stage=(resolve|bind|dispatch) space=(-?\d+) (?:mode=(action|explicit) )?(?:target=([a-z]+) )?result=([a-z_]+)(?: ms=\d+)?", line)
            raise Stop("异常路由 " + (" ".join(failure.groups("-")) if failure else "记录格式未知"))
    repeat = 5 if present else 1
    counts = (f"解析 {resolved}，绑定 {len(times)}（动作 {modes.count('action')}，"
              f"显式 {modes.count('explicit')}），分发 {dispatched}")
    if modes != ["action"] * repeat + ["explicit"] * repeat or (present and not dispatched):
        raise Stop("私有记录可读，路由证据不足或重复。" + counts)
    return f"User{space} {target.split()[0]}×{len(times)} {counts}，最慢绑定 {max(times)}ms"


def run(user, start, report):
    def probe(space, present, action):
        report.append(f"{step} User{space} 待确认")
        with route_round(user) as lines:
            print(f"\n{step} · User {space}　{action}")
            if present:
                ok = observed("在 A 输入本空间 B 的标记，核验同空间响应。应显示 10 次均正确，核对本空间 B 计数增加 10。")
            else:
                ok = observed("在 A 点一次检查 B 缺失。应显示两次均不可用，界面可继续操作。若另一空间有 B，核对其计数未变。")
        summary = check_routes("\n".join(lines), space, present)
        if not ok:
            raise Stop("界面或计数未确认，不能通过。路由记录为 " + summary)
        report[-1] = step + " " + summary
        print(report[-1])

    for step in STEPS[STEPS.index(start):]:
        print("\n开始 " + step)
        if step == "P0":
            for attempt in range(1, 4):
                timing = cold_start(user)
                confirm(f"第 {attempt}/3 次启动。确认出现 User 0，点添加应用能打开文件选择器，取消返回。拒绝无关授权。")
                report.append(f"P0 {attempt}/3 启动及选择器已确认 {timing}")
        elif step == "T1":
            probe(0, False, "打开 LiteSpace · Test，确认 User 0 只有 A。已导入 A 就直接打开，否则从下载/LiteSpace-P1 导入 A。不要导入 B。")
        elif step == "T2":
            probe(0, True, "导入并打开 B。私下记下标记和请求数，返回容器长按 B 选停止运行。")
        elif step == "T3":
            probe(1, False, "记下 User 0 的 B 计数。切换至 User 1，仅导入 A。")
        elif step == "T4":
            confirm("在 User 1 导入并打开 B。确认两个空间的标记不同。")
            for space in (0, 1):
                probe(space, True, "确认当前空间和两边 B 的计数，另一空间计数须保持不变。")
        else:
            if step == "T5":
                confirm("等 A 解绑。确认只有测试数据后，仅在 LiteSpace 的 User 0 长按 B 卸载。确认 User 1 仍有 B。")
            else:
                cold_start(user)
                confirm("重开后确认 User 1 的 B 标记保留。")
            probe(0, False, "先记下 User 1 的 B 计数，再切到 User 0。")
            probe(1, True, "切到 User 1，继续使用原标记。")
    print("请在右上角检查本空间的商店，另行记录安装、来源、启动与解析。无可信来源请停在此处。")


def main():
    report = []
    try:
        start = sys.argv[1] if len(sys.argv) == 2 else "P0"
        if len(sys.argv) > 2 or start not in STEPS:
            raise Stop("可选参数为起始步骤 P0 或 T1 至 T6")
        print("仅对接入 USB 的目标机操作。只安装 LiteSpace，探针只复制到下载目录。Ctrl+C 可停止。")
        user, build = verify_device()
        with zipfile.ZipFile(sys.argv[0]) as bundle, tempfile.TemporaryDirectory() as tmp:
            manifest = json.loads(bundle.read("verification.json"))
            report.append(f"系统 {build}　代码 {manifest['code']}　起始步骤 {start}")
            report += [f"{name} {manifest['apks'][name]['sha256']}" for name in (APK, *PROBES)]
            for name in (APK, *PROBES):
                (Path(tmp) / name).write_bytes(bundle.read(name))
            stage(user, Path(tmp), manifest)
        report.append("测试包和下载目录中的探针均已核对")
        run(user, start, report)
        return 0
    except (Stop, KeyboardInterrupt, EOFError, OSError, subprocess.TimeoutExpired, zipfile.BadZipFile) as error:
        if isinstance(error, FileNotFoundError) and error.filename == "adb":
            error = Stop("未找到 adb，请在 Fedora 的 adb 可用终端中运行")
        report.append("已停止　" + (str(error) if isinstance(error, Stop) else type(error).__name__))
        return 1
    finally:
        print("\n--- LiteSpace 本机核验摘要 ---", *report, sep="\n")


if __name__ == "__main__":
    sys.exit(main())
