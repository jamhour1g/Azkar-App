"""Packaged Linux memory saver. The JVM owns scheduling and all data writes."""

import fcntl
import html
import json
import os
from pathlib import Path
import socket
import subprocess
import sys
import time

import dbus
import dbus.service
import dbus.mainloop.glib
from gi.repository import GLib, Gio


ITEM = "org.kde.StatusNotifierItem"
WATCHER = "org.kde.StatusNotifierWatcher"
MENU = "com.canonical.dbusmenu"
NOTIFICATIONS = "org.freedesktop.Notifications"
ICON = "azkar" if os.getenv("APPIMAGE") else str(Path(__file__).parent / "gnome/azkar-prayers@azkar.app/azkar.png")


class Tray(dbus.service.Object):
    def __init__(self, bus, owner):
        super().__init__(bus, "/StatusNotifierItem")
        self.owner = owner

    @dbus.service.method(ITEM, in_signature="ii", out_signature="")
    def Activate(self, x, y):
        self.owner.open()

    @dbus.service.method("org.freedesktop.DBus.Properties", in_signature="ss", out_signature="v")
    def Get(self, interface, key):
        return self.GetAll(interface)[key]

    @dbus.service.method("org.freedesktop.DBus.Properties", in_signature="s", out_signature="a{sv}")
    def GetAll(self, interface):
        return {
            "Category": "ApplicationStatus", "Id": "azkar", "Status": "Active",
            "Title": "Azkar", "IconName": ICON, "Menu": dbus.ObjectPath("/Menu"),
            "ItemIsMenu": False,
            "ToolTip": dbus.Struct((ICON, dbus.Array([], signature="(iiay)"),
                                    "Azkar", self.owner.plan["prayer"]), signature="sa(iiay)ss"),
        }

    @dbus.service.signal(ITEM, signature="")
    def NewToolTip(self):
        pass


class TrayMenu(dbus.service.Object):
    def __init__(self, bus, owner):
        super().__init__(bus, "/Menu")
        self.owner = owner
        self.revision = 1

    @dbus.service.method(MENU, in_signature="iias", out_signature="u(ia{sv}av)")
    def GetLayout(self, parent, depth, properties):
        plan = self.owner.plan
        children = []
        for item, key in enumerate(("prayer", "open", "quit"), 1):
            props = dbus.Dictionary({"label": plan[key], "enabled": item != 1}, signature="sv")
            children.append(dbus.Struct(
                (item, props, dbus.Array([], signature="v")), signature="ia{sv}av", variant_level=1
            ))
        return self.revision, (0, {"children-display": "submenu"}, children)

    @dbus.service.method(MENU, in_signature="isvu", out_signature="")
    def Event(self, item, event, data, timestamp):
        if event == "clicked":
            if item == 2:
                self.owner.open()
            elif item == 3:
                self.owner.quit()

    @dbus.service.method(MENU, in_signature="i", out_signature="b")
    def AboutToShow(self, item):
        return False

    @dbus.service.signal(MENU, signature="ui")
    def LayoutUpdated(self, revision, parent):
        pass


class Background:
    def __init__(self, bus, launcher, directory, plan):
        self.launcher = launcher
        self.directory = directory
        self.plan = plan
        self.loop = GLib.MainLoop()
        self.worker = None
        self.pending = None
        self.quitting = False
        self.notifications = {}
        self.sounds = {}
        self.service = dbus.Interface(bus.get_object(NOTIFICATIONS, "/org/freedesktop/Notifications"), NOTIFICATIONS)
        self.service.connect_to_signal("ActionInvoked", self.clicked)
        self.service.connect_to_signal("NotificationClosed", self.closed)
        self.item = Tray(bus, self)
        self.menu = TrayMenu(bus, self)
        watcher = dbus.Interface(bus.get_object(WATCHER, "/StatusNotifierWatcher"), WATCHER)
        watcher.RegisterStatusNotifierItem("/StatusNotifierItem", timeout=3)

    def serve(self):
        # Match UnixInstance.kt. Block new launches at byte 0, then wait for
        # the outgoing desktop to release byte 1 before replacing show.sock.
        with (self.directory / "instance.lock").open("r+b") as lock:
            fcntl.lockf(lock, fcntl.LOCK_EX, 1, 0)
            print("READY", flush=True)
            if sys.stdin.readline().strip() != "COMMIT":
                return
            fcntl.lockf(lock, fcntl.LOCK_EX, 1, 1)
            path = self.directory / "show.sock"
            with socket.socket(socket.AF_UNIX) as server:
                path.unlink(missing_ok=True)
                server.bind(str(path))
                server.listen()
                GLib.io_add_watch(server.fileno(), GLib.IO_IN, lambda *_: self.activate(server))
                fcntl.lockf(lock, fcntl.LOCK_UN, 1, 0)
                # Re-read wall time after suspend and clock changes.
                GLib.timeout_add_seconds(2, self.check)
                GLib.idle_add(self.first_check)
                self.loop.run()
                path.unlink(missing_ok=True)

    def activate(self, server):
        connection, _ = server.accept()
        connection.close()
        self.open()
        return True

    def clicked(self, notice, action):
        if action == "default" and notice in self.notifications:
            self.open(self.notifications[notice])

    def closed(self, notice, reason):
        self.notifications.pop(notice, None)

    def open(self, passage=None):
        self.pending = [f"--open-remembrance={passage}"] if passage else []
        if not self.worker:
            self.loop.quit()

    def quit(self):
        # Let an in-flight database write finish under the single-instance lock.
        self.quitting = True
        self.pending = None
        if not self.worker:
            self.loop.quit()

    def first_check(self):
        self.check()
        return False

    def check(self):
        now = time.time_ns() // 1_000_000
        if not self.worker and (now >= self.plan["wake"] or now < self.plan["since"]):
            launcher = Gio.SubprocessLauncher.new(Gio.SubprocessFlags.STDOUT_PIPE)
            launcher.setenv("AZKAR_POLL_SINCE", str(min(now, self.plan["since"])), True)
            launcher.setenv("JAVA_TOOL_OPTIONS", os.environ.get("JAVA_TOOL_OPTIONS", "") +
                            " -XX:TieredStopAtLevel=1 -Djava.awt.headless=true", True)
            try:
                self.worker = launcher.spawnv([self.launcher, "--background-poll"])
                self.worker.communicate_utf8_async(None, None, self.complete)
                self.timeout = GLib.timeout_add_seconds(60, self.stop_worker)
            except GLib.Error:
                self.fallback()
        return True

    def stop_worker(self):
        self.timeout = None
        self.worker.force_exit()
        return False

    def fallback(self):
        # A failed headless poll should leave a working resident scheduler.
        if self.pending is None and not self.quitting:
            self.pending = ["--start-hidden", "--resident"]
        self.loop.quit()

    def complete(self, process, result):
        if self.timeout:
            GLib.source_remove(self.timeout)
        self.worker = None
        try:
            _, output, _ = process.communicate_utf8_finish(result)
            if self.quitting and self.pending is None:
                self.loop.quit()
                return
            if not process.get_successful():
                self.fallback()
                return
            self.plan = json.loads(next(line.removeprefix("AZKAR_PLAN ") for line in output.split("\n")
                                        if line.startswith("AZKAR_PLAN ")))
            self.item.NewToolTip()
            self.menu.revision += 1
            self.menu.LayoutUpdated(self.menu.revision, 0)
            for notice in self.plan["notices"]:
                self.notify(notice)
        except (GLib.Error, dbus.DBusException, ValueError, StopIteration, KeyError) as error:
            print("Background delivery failed:", error, file=sys.stderr)
            self.fallback()
        if self.pending is not None:
            self.loop.quit()

    def notify(self, notice):
        notice_id = self.service.Notify(
            "Azkar", 0, ICON, notice["title"], html.escape(notice["message"]),
            ["default", self.plan["open"]], {"suppress-sound": True, "desktop-entry": "azkar"},
            notice["duration"], timeout=5,
        )
        # Some servers never emit NotificationClosed for expired notifications.
        if len(self.notifications) >= 128:
            self.notifications.pop(next(iter(self.notifications)))
        self.notifications[notice_id] = notice["passage"]
        if notice["audio"]:
            channel = "prayer" if notice["passage"] is None else "reminder"
            previous = self.sounds.get(channel)
            if previous and previous.get_identifier():
                previous.force_exit()
            self.sounds[channel] = Gio.Subprocess.new(
                ["/usr/bin/gst-play-1.0", "--no-interactive", "--quiet",
                 "--volume=" + str(notice["volume"]), Path(notice["audio"]).as_uri()],
                Gio.SubprocessFlags.NONE,
            )

    def finish(self):
        if self.worker:
            self.worker.force_exit()
            self.worker.wait(None)
        for player in self.sounds.values():
            if player.get_identifier():
                player.force_exit()
        if self.pending is not None:
            subprocess.Popen([self.launcher, *self.pending], stdin=subprocess.DEVNULL,
                             stdout=subprocess.DEVNULL, start_new_session=True,
                             env={**os.environ, "AZKAR_RESUME_SINCE": str(self.plan["since"])})


def main():
    # The jpackage launcher sets this for its own re-exec. Passing it to another launch
    # makes the JVM parse application arguments such as --background-poll as VM flags.
    os.environ.pop("_JPACKAGE_LAUNCHER", None)
    dbus.mainloop.glib.DBusGMainLoop(set_as_default=True)
    bus = dbus.SessionBus()
    if not bus.name_has_owner(WATCHER) or not os.access("/usr/bin/gst-play-1.0", os.X_OK):
        return 1
    service = bus.get_object(NOTIFICATIONS, "/org/freedesktop/Notifications")
    capabilities = dbus.Interface(service, NOTIFICATIONS).GetCapabilities(timeout=2)
    if "body" not in capabilities:
        return 1
    if sys.argv[-1] == "--check":
        return 0
    plan = json.loads(sys.stdin.readline())
    app = Background(bus, sys.argv[1], Path(sys.argv[2]) / ".azkar/run", plan)
    app.serve()
    app.finish()
    return 0


if __name__ == "__main__":
    sys.exit(main())
