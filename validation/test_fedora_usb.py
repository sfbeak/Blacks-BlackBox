import hashlib
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import call, patch

import fedora_usb as usb


class UsbTest(unittest.TestCase):
    @staticmethod
    def attempts(space, present):
        result = "local" if present else "missing"
        target = "proxy result=submitted" if present else "none result=unavailable"
        return "".join(
            f"stage=package space={space} result={result}\n"
            f"stage=resolve space={space} mode={mode} result={result}\n"
            f"stage=bind space={space} mode={mode} target={target} ms=3\n"
            for mode in ("action", "explicit") for _ in range(5 if present else 1))

    def test_missing_requires_two_denials_and_no_dispatch(self):
        line = "stage=bind space=1 mode=action target=none result=unavailable ms=3\n"
        both = self.attempts(1, False)
        self.assertIn("none×2", usb.check_routes(both, 1, False))
        for log in ("", line, line * 2, both + line, both.replace("space=1", "space=0"),
                    both + "stage=dispatch space=1 result=matched",
                    both.replace("none", "platform")):
            with self.subTest(log=log), self.assertRaises(usb.Stop):
                usb.check_routes(log, 1, False)

    def test_positive_needs_matching_dispatch_and_all_binds(self):
        bind = "stage=bind space=0 mode=action target=proxy result=submitted ms=5\n"
        match = "stage=dispatch space=0 result=matched\n"
        both = self.attempts(0, True)
        self.assertIn("proxy×10", usb.check_routes(match + both, 0, True))
        for log in (both, bind * 10 + match, bind * 9 + match, both + match.replace("0", "1"),
                    both + match + match.replace("matched", "rejected"),
                    both.replace("stage=package space=0 result=local\n", "") + match,
                    both.replace("stage=resolve space=0 mode=explicit result=local\n", "") + match,
                    both.replace("result=local", "result=missing", 1) + match):
            with self.subTest(log=log), self.assertRaises(usb.Stop):
                usb.check_routes(log, 0, True)

    def test_first_error_keeps_counts_for_the_whole_attempt(self):
        for stage in ("package", "resolve"):
            log = ("stage=package space=0 result=local\n"
                   "stage=resolve space=0 mode=action result=local\n"
                   "stage=bind space=0 mode=action target=proxy result=submitted ms=8\n"
                   "stage=dispatch space=0 result=matched")
            log = log.replace("result=local", "result=missing", 1) if stage == "package" else log.replace(
                "mode=action result=local", "mode=action result=missing")
            with self.assertRaisesRegex(usb.Stop, stage + ".*missing.*包查询 1.*解析 1.*绑定 1.*分发 1"):
                usb.check_routes(log, 0, True)

    def test_unknown_line_is_never_echoed(self):
        with self.assertRaises(usb.Stop) as failure:
            usb.check_routes("private contents\n" + self.attempts(0, False), 0, False)
        self.assertNotIn("private contents", str(failure.exception))
        self.assertIn("绑定 2", str(failure.exception))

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
        for old in (usb.PREVIOUS, "27ce9ea6df10a46ee9eeb3e4c4fe745a3dd29250668abbaf5664ecc12e14c4ba",
                    "f62edb1b387f68af56c321bdd832720d75f28c1dc204c13ace496985c2adba55",
                    "fb4e72ec318f492461fb556fe1fe7b9b07222d9bed2d9204c22029c2a42604ca"):
            adb.reset_mock()
            adb.side_effect = ["", "", f"package:{usb.HOST}", path, old + "  file",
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
        records = "begin\n" + self.attempts(0, False)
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

    @patch("fedora_usb.observed", side_effect=[True, False])
    @patch("fedora_usb.shell", side_effect=["", "begin\nstage=launch space=0 result=no_entry"])
    def test_t2_resume_separates_failed_b_launch_from_binding(self, shell, observed):
        with self.assertRaisesRegex(usb.Stop, "启动入口"):
            usb.run("0", "T2", [])
        self.assertNotIn(usb.PROBES[1], observed.call_args_list[0].args[0])
        self.assertEqual(2, shell.call_count)

    @patch("fedora_usb.observed", side_effect=[True, True, True, False])
    @patch("fedora_usb.shell")
    def test_t2_resume_keeps_partial_evidence_on_n(self, shell, observed):
        shell.side_effect = ["", "begin\nstage=launch space=0 result=ready", "",
                             "begin\nstage=package space=0 result=missing\n"
                             "stage=resolve space=0 mode=action result=local\n"
                             "stage=bind space=0 mode=action target=proxy result=submitted ms=10\n"
                             "stage=dispatch space=0 result=matched"]
        with self.assertRaisesRegex(usb.Stop, "package.*missing.*绑定 1.*分发 1"):
            usb.run("0", "T2", [])
        self.assertIn("10 次响应均正确", observed.call_args.args[0])

    @patch("fedora_usb.observed", side_effect=[True, True, True, False])
    @patch("fedora_usb.shell")
    def test_t2_no_request_after_input_error_stops_before_count_check(self, shell, observed):
        shell.side_effect = ["", "begin\nstage=launch space=0 result=ready", "", "begin"]
        with self.assertRaisesRegex(usb.Stop, "没有.*请求.*12 位标记"):
            usb.run("0", "T2", [])
        self.assertIn("英文", observed.call_args.args[0])
        self.assertEqual(4, observed.call_count)

    @patch("fedora_usb.observed", side_effect=[True, False])
    @patch("fedora_usb.shell")
    def test_t5_can_stop_before_uninstall_instructions(self, shell, observed):
        with self.assertRaises(usb.Stop):
            usb.run("0", "T5", [])
        before, consent = [c.args[0] for c in observed.call_args_list]
        self.assertIn("User 1", before)
        self.assertIn("累计", before)
        self.assertIn("User 0", consent)
        self.assertNotIn("卸载应用", before + consent)
        shell.assert_not_called()

    @patch("fedora_usb.observed", side_effect=[True, True, True, False])
    @patch("fedora_usb.shell")
    def test_t5_other_space_change_stops_before_any_bind(self, shell, observed):
        with self.assertRaises(usb.Stop):
            usb.run("0", "T5", [])
        uninstall, after = [c.args[0] for c in observed.call_args_list[-2:]]
        self.assertIn("User 0", uninstall)
        self.assertIn("卸载应用", uninstall)
        self.assertIn("User 1", after)
        self.assertIn("标记和累计次数", after)
        shell.assert_not_called()

    @patch("fedora_usb.observed", side_effect=[True, False])
    @patch("fedora_usb.cold_start")
    @patch("fedora_usb.shell")
    def test_t6_checks_retained_state_before_testing_routes(self, shell, cold_start, observed):
        with self.assertRaises(usb.Stop):
            usb.run("0", "T6", [])
        before, after = [c.args[0] for c in observed.call_args_list]
        for prompt in (before, after):
            self.assertIn("User 1", prompt)
            self.assertIn("标记和累计次数", prompt)
        cold_start.assert_called_once_with("0")
        shell.assert_not_called()
