import hashlib
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import call, patch

import fedora_usb as usb


class UsbTest(unittest.TestCase):
    def test_missing_requires_two_denials_and_no_dispatch(self):
        line = "stage=bind space=1 mode=action target=none result=unavailable ms=3\n"
        both = line + line.replace("action", "explicit")
        self.assertIn("none×2", usb.check_routes(both, 1, False))
        for log in ("", line, line * 2, both + line, both.replace("space=1", "space=0"),
                    both + "stage=dispatch space=1 result=matched",
                    both.replace("none", "platform")):
            with self.subTest(log=log), self.assertRaises(usb.Stop):
                usb.check_routes(log, 1, False)

    def test_positive_needs_matching_dispatch_and_all_binds(self):
        bind = "stage=bind space=0 mode=action target=proxy result=submitted ms=5\n"
        match = "stage=dispatch space=0 result=matched\n"
        both = bind * 5 + bind.replace("action", "explicit") * 5
        self.assertIn("proxy×10", usb.check_routes(match + both, 0, True))
        for log in (both, bind * 10 + match, bind * 9 + match, both + match.replace("0", "1"),
                    both + match + match.replace("matched", "rejected")):
            with self.subTest(log=log), self.assertRaises(usb.Stop):
                usb.check_routes(log, 0, True)

    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name)
        self.manifest = {"apks": {}}
        for name in (usb.APK, *usb.PROBES):
            payload = name.encode()
            (self.folder / name).write_bytes(payload)
            self.manifest["apks"][name] = dict(package=name, sha256=hashlib.sha256(payload).hexdigest())

    @patch("fedora_usb.adb")
    def test_corrupt_probe_stops_before_device_write(self, adb):
        (self.folder / usb.PROBES[0]).write_bytes(b"")
        with self.assertRaises(usb.Stop):
            usb.stage("0", self.folder, self.manifest)
        adb.assert_not_called()

    @patch("fedora_usb.adb")
    def test_conflicting_package_is_not_replaced(self, adb):
        adb.side_effect = ["", "", f"package:{usb.HOST}", "package:/data/app/test/base.apk", "other"]
        with self.assertRaisesRegex(usb.Stop, "未覆盖"):
            usb.stage("0", self.folder, self.manifest)
        self.assertTrue(all(c.args[0] == "shell" for c in adb.call_args_list))

    @patch("fedora_usb.adb")
    def test_fresh_install_only_installs_host(self, adb):
        def digest(name):
            return self.manifest["apks"][name]["sha256"] + "  file"
        adb.side_effect = ["", "", "", "Success",
                           "package:/data/app/test/base.apk", digest(usb.APK), "",
                           "missing", "", digest(usb.PROBES[0]), "missing", "", digest(usb.PROBES[1])]
        usb.stage("0", self.folder, self.manifest)
        self.assertEqual([call("install", "--user", "0", "-R", "-t", str(self.folder / usb.APK))] +
                         [call("push", str(self.folder / n), "/storage/emulated/0/Download/LiteSpace-P1/" + n)
                          for n in usb.PROBES],
                         [c for c in adb.call_args_list if c.args[0] != "shell"])

    @patch("fedora_usb.shell")
    def test_warm_launch_stops(self, shell):
        shell.side_effect = ["", "Status: ok\nLaunchState: WARM\nTotalTime: 31"]
        with self.assertRaises(usb.Stop):
            usb.cold_start("0")
        self.assertEqual(call("am", "force-stop", "--user", "0", usb.HOST), shell.call_args_list[0])

    def test_reports_first_missing_stage(self):
        with self.assertRaisesRegex(usb.Stop, "解析 0.*绑定 0.*分发 0"):
            usb.check_routes("", 0, False)
        with self.assertRaisesRegex(usb.Stop, "解析 1.*绑定 0"):
            usb.check_routes("stage=resolve space=0 mode=action result=missing", 0, False)

    @patch("fedora_usb.adb")
    def test_update_only_known_build_then_recheck_installed_bytes(self, adb):
        def digest(name):
            return self.manifest["apks"][name]["sha256"] + "  file"
        path = "package:/data/app/test/base.apk"
        adb.side_effect = ["", "", f"package:{usb.HOST}", path, usb.PREVIOUS + "  file",
                           "Success", path, digest(usb.APK), "", "", digest(usb.PROBES[0]),
                           "", digest(usb.PROBES[1])]
        usb.stage("0", self.folder, self.manifest)
        self.assertEqual([call("install", "--user", "0", "-r", "-t", str(self.folder / usb.APK))],
                         [c for c in adb.call_args_list if c.args[0] != "shell"])

    @patch("fedora_usb.shell")
    def test_round_uses_private_file_and_cleans_up_on_cancel(self, shell):
        shell.side_effect = ["", "begin"]
        with self.assertRaises(KeyboardInterrupt):
            with usb.route_round("10"):
                raise KeyboardInterrupt
        self.assertEqual(2, shell.call_count)
        for cmd in shell.call_args_list:
            self.assertEqual(("run-as", usb.HOST, "--user", "10"), cmd.args[:4])
        self.assertIn("rm -f cache/litespace-routes.txt", shell.call_args_list[-1].args[-1])

    @patch("fedora_usb.shell")
    def test_lost_round_file_cannot_be_treated_as_missing_service(self, shell):
        shell.side_effect = ["", ""]
        with self.assertRaisesRegex(usb.Stop, "记录文件"):
            with usb.route_round("0"):
                pass

    @patch("fedora_usb.observed", side_effect=[True, False])
    @patch("fedora_usb.shell")
    def test_correct_routes_cannot_override_failed_ui(self, shell, observed):
        records = "begin\n" + "\n".join(
            f"stage=bind space=0 mode={mode} target=none result=unavailable ms=8"
            for mode in ("action", "explicit"))
        shell.side_effect = ["", records]
        with self.assertRaisesRegex(usb.Stop, "不能通过.*none×2"):
            usb.run("0", "T1", [])
        self.assertEqual(("run-as", usb.HOST, "sh", "-c"), shell.call_args_list[0].args[:4])

    @patch("fedora_usb.observed", return_value=False)
    @patch("fedora_usb.shell")
    def test_adding_a_has_its_own_prompt_before_recording(self, shell, observed):
        with self.assertRaises(usb.Stop):
            usb.run("0", "T1", [])
        self.assertIn(usb.PROBES[0], observed.call_args.args[0])
        self.assertNotIn(usb.PROBES[1], observed.call_args.args[0])
        shell.assert_not_called()
