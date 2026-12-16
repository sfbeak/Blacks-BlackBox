import hashlib
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import call, patch

import fedora_usb as usb


class UsbTest(unittest.TestCase):
    def test_missing_requires_two_denials_and_no_dispatch(self):
        line = "stage=bind space=1 target=none result=unavailable ms=3\n"
        self.assertIn("none×2", usb.check_routes(line * 2, 1, False))
        for log in ("", line, line * 3, line.replace("space=1", "space=0") * 2,
                    line * 2 + "stage=dispatch space=1 result=matched",
                    line.replace("none", "platform") * 2):
            with self.subTest(log=log), self.assertRaises(usb.Stop):
                usb.check_routes(log, 1, False)

    def test_positive_needs_matching_dispatch_and_all_binds(self):
        bind = "stage=bind space=0 target=proxy result=submitted ms=5\n"
        match = "stage=dispatch space=0 result=matched\n"
        self.assertIn("proxy×10", usb.check_routes((bind + match) * 10, 0, True))
        for log in (bind * 10, bind * 9 + match, bind * 10 + match.replace("0", "1"),
                    bind * 10 + match + match.replace("matched", "rejected")):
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
        adb.side_effect = ["", "", f"package:{usb.HOST} uid:10234", "package:/data/app/test/base.apk", "other"]
        with self.assertRaisesRegex(usb.Stop, "未覆盖"):
            usb.stage("0", self.folder, self.manifest)
        self.assertTrue(all(c.args[0] == "shell" for c in adb.call_args_list))

    @patch("fedora_usb.adb")
    def test_fresh_install_only_installs_host(self, adb):
        def digest(name):
            return self.manifest["apks"][name]["sha256"] + "  file"
        adb.side_effect = ["", "", "", "Success", f"package:{usb.HOST} uid:10234",
                           "package:/data/app/test/base.apk", digest(usb.APK), "",
                           "missing", "", digest(usb.PROBES[0]), "missing", "", digest(usb.PROBES[1])]
        self.assertEqual("10234", usb.stage("0", self.folder, self.manifest))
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
