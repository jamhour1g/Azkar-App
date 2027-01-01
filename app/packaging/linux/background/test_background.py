"""Linux integration checks. Run with /usr/bin/python3 test_background.py."""

import fcntl
import json
import os
from pathlib import Path
import select
import socket
import subprocess
import sys
import tempfile
import time
import unittest

import dbus
import dbus.mainloop.glib
import dbus.service
from gi.repository import GLib

WATCHER = "org.kde.StatusNotifierWatcher"
SERVICE = "org.freedesktop.Notifications"
MENU = "com.canonical.dbusmenu"
HELPER = Path(__file__).with_name("azkar_background.py")


class Watcher(dbus.service.Object):
    target = None

    @dbus.service.method(WATCHER, in_signature="s", out_signature="", sender_keyword="sender")
    def RegisterStatusNotifierItem(self, path, sender):
        self.target = sender

    @dbus.service.method("org.freedesktop.DBus.Properties", in_signature="ss", out_signature="v")
    def Get(self, interface, key):
        return dbus.Boolean(True) if key == "IsStatusNotifierHostRegistered" else dbus.Int32(0)


class Notifications(dbus.service.Object):
    body = None

    @dbus.service.method(SERVICE, in_signature="", out_signature="as")
    def GetCapabilities(self):
        return ["body", "actions", "body-markup"]

    @dbus.service.method(SERVICE, in_signature="susssasa{sv}i", out_signature="u")
    def Notify(self, app, replace, icon, title, body, actions, hints, duration):
        self.body = body
        return 42

    @dbus.service.signal(SERVICE, signature="us")
    def ActionInvoked(self, notice, action):
        pass


def until(condition):
    deadline = time.monotonic() + 8
    context = GLib.MainContext.default()
    while not condition():
        if time.monotonic() >= deadline:
            raise TimeoutError("background helper did not respond")
        context.iteration(False)
        time.sleep(0.01)


class BackgroundTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        if os.environ.get("AZKAR_TEST_SESSION") != "private":
            raise unittest.SkipTest("run this file directly to start a private D-Bus session")
        dbus.mainloop.glib.DBusGMainLoop(set_as_default=True)
        cls.bus = dbus.SessionBus()
        cls.tray = Watcher(dbus.service.BusName(WATCHER, cls.bus), "/StatusNotifierWatcher")
        cls.notices = Notifications(dbus.service.BusName(SERVICE, cls.bus), "/org/freedesktop/Notifications")

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        home = Path(tmp.name)
        self.tray.target = self.notices.body = None
        self.directory = home / ".azkar/run"
        self.directory.mkdir(parents=True)
        self.lock = (self.directory / "instance.lock").open("w+b")
        self.addCleanup(self.lock.close)
        fcntl.lockf(self.lock, fcntl.LOCK_EX, 1, 1)
        self.result = home / "result"
        self.app = home / "launcher"
        self.app.write_text("""#!/usr/bin/python3
import json, os, sys, time
from pathlib import Path
assert "_JPACKAGE_LAUNCHER" not in os.environ
if sys.argv[1:] == ["--background-poll"]:
    assert os.environ["AZKAR_POLL_SINCE"] == "100"
    if os.environ["WORKER_MODE"] == "failure":
        sys.exit(1)
    if os.environ["WORKER_MODE"] == "busy":
        Path(__file__).with_name("busy").touch()
        while not Path(__file__).with_name("release").exists():
            time.sleep(0.01)
    notice = dict(title="Test", message="A & B", passage=123, duration=8000, audio=None, volume=0)
    plan = dict(since=200, wake=int(time.time()*1000)+60000, prayer="Fajr", open="Open", quit="Quit", notices=[notice])
    print("AZKAR_PLAN " + json.dumps(plan))
else:
    Path(__file__).with_name("result").write_text(json.dumps([sys.argv[1:], os.environ["AZKAR_RESUME_SINCE"]]))
""")
        self.app.chmod(0o700)

    def start(self, due=False, commit=True, worker="normal", appimage=False):
        helper = HELPER
        env = {**os.environ, "_JPACKAGE_LAUNCHER": "0", "WORKER_MODE": worker}
        if appimage:
            env["APPIMAGE"] = str(self.app)
            helper = self.app.with_name("mounted-helper.py")
            helper.write_bytes(HELPER.read_bytes())
        self.child = subprocess.Popen(
            [sys.executable, "-I", helper, self.app, self.directory.parents[1]],
            stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True,
            env=env,
        )
        self.addCleanup(self.child.wait, timeout=5)
        self.addCleanup(self.child.kill)
        self.addCleanup(self.child.stdout.close)
        self.addCleanup(self.child.stdin.close)
        wake = 0 if due else int(time.time() * 1000) + 60000
        plan = dict(since=100, wake=wake, prayer="Isha", open="Open", quit="Quit", notices=[])
        print(json.dumps(plan), file=self.child.stdin, flush=True)
        until(lambda: select.select([self.child.stdout], [], [], 0)[0])
        self.assertEqual(self.child.stdout.readline().strip(), "READY")
        self.assertFalse((self.directory / "show.sock").exists())
        if commit:
            print("COMMIT", file=self.child.stdin, flush=True)
            self.lock.close()
            until(lambda: (self.directory / "show.sock").exists())
        self.child.stdin.close()

    def test_cancelled_handoff(self):
        self.start(commit=False)
        self.assertEqual(self.child.wait(timeout=5), 0)
        self.assertFalse((self.directory / "show.sock").exists())
        self.assertFalse(self.result.exists())

    def test_relaunch_via_single_instance_socket(self):
        self.start()
        with socket.socket(socket.AF_UNIX) as connection:
            connection.connect(str(self.directory / "show.sock"))
        until(lambda: self.result.exists() and self.result.stat().st_size > 0)
        self.assertEqual(json.loads(self.result.read_text()), [[], "100"])

    def test_appimage_reopens_after_mount_disappears(self):
        self.start(appimage=True)
        self.app.with_name("mounted-helper.py").unlink()
        item = self.bus.get_object(self.tray.target, "/StatusNotifierItem")
        props = dbus.Interface(item, "org.freedesktop.DBus.Properties")
        self.assertEqual(props.Get("org.kde.StatusNotifierItem", "IconName"), "azkar")
        dbus.Interface(item, "org.kde.StatusNotifierItem").Activate(0, 0)
        until(lambda: self.result.exists() and self.result.stat().st_size > 0)
        self.assertEqual(json.loads(self.result.read_text()), [[], "100"])

    def test_poll_menu_and_click(self):
        self.start(due=True)
        until(lambda: self.notices.body is not None)
        self.assertEqual(self.notices.body, "A &amp; B")
        menu = dbus.Interface(self.bus.get_object(self.tray.target, "/Menu"), MENU)
        _, layout = menu.GetLayout(0, -1, [])
        self.assertEqual([entry[1]["label"] for entry in layout[2]], ["Fajr", "Open", "Quit"])
        self.notices.ActionInvoked(42, "default")
        until(lambda: self.result.exists() and self.result.stat().st_size > 0)
        self.assertEqual(json.loads(self.result.read_text()), [["--open-remembrance=123"], "200"])

    def test_quit_releases_socket_without_opening(self):
        self.start()
        menu = dbus.Interface(self.bus.get_object(self.tray.target, "/Menu"), MENU)
        menu.Event(3, "clicked", dbus.Int32(0, variant_level=1), 0)
        self.assertEqual(self.child.wait(timeout=5), 0)
        self.assertFalse((self.directory / "show.sock").exists())
        self.assertFalse(self.result.exists())

    def test_quit_waits_for_poll_and_does_not_publish(self):
        self.start(due=True, worker="busy")
        until(self.app.with_name("busy").exists)
        menu = dbus.Interface(self.bus.get_object(self.tray.target, "/Menu"), MENU)
        menu.Event(3, "clicked", dbus.Int32(0, variant_level=1), 0)
        self.assertIsNone(self.child.poll())
        self.app.with_name("release").touch()
        until(lambda: self.child.poll() is not None)
        self.assertEqual(self.child.returncode, 0)
        self.assertIsNone(self.notices.body)
        self.assertFalse(self.result.exists())

    def test_worker_failure_restores_resident_scheduler(self):
        self.start(due=True, worker="failure")
        until(lambda: self.result.exists() and self.result.stat().st_size > 0)
        self.assertEqual(json.loads(self.result.read_text()), [["--start-hidden", "--resident"], "100"])


if __name__ == "__main__":
    if os.environ.get("AZKAR_TEST_SESSION") != "private":
        os.environ["AZKAR_TEST_SESSION"] = "private"
        os.execlp("dbus-run-session", "dbus-run-session", "--", sys.executable, __file__)
    unittest.main(warnings=None)
