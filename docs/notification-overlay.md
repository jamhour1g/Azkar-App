# Notification overlay

Azkar displays reminders in one transparent, non-focusable Compose window. The window
hides when the stack is empty. With **Fast reopening** (the default), Azkar keeps the
desktop and its overlay ready when you close the main window.

## Background mode

In the packaged Windows, macOS or Linux app, open **Settings → General → Background mode** to choose
**Memory saver**. After you close the window, Azkar waits for visible cards, audio
and pending update work to finish. It then exits the desktop JVM and leaves a
small tray helper running. Opening the app again starts the desktop and takes
longer. Choose **Fast reopening** to keep it ready on subsequent closes.

![The Background mode menu in the installed Linux app](images/background-mode.png)

The helper displays the next prayer time, Open and Quit. Quit ends reminders in either mode.
If the helper cannot start, the desktop scheduler stays running.

**Windows and macOS** use a tray icon from the bundled Java runtime. The helper
waits without loading the Compose desktop, database or scheduler. Opening Azkar
or reaching a scheduled wake starts the desktop in that process. For a scheduled
wake the main window stays hidden, the usual reminder cards and audio run, and
the app returns to the small tray after active work finishes. This requires a
system tray and does not require Python.

**Linux, including AppImage**, uses a Python tray helper. At a scheduled wake it
runs a short-lived headless JVM using the same queue, prayer rules, preferences
and progress as the desktop. The system notification server controls appearance,
truncation, actions and expiry. On servers supporting actions, clicking a reminder
opens the passage. The full prayer panel, pause controls and favorite button
return with the desktop. Keep the AppImage at its original location while the helper is running.

On Linux, Memory saver needs a StatusNotifier tray, desktop notifications supporting body
text, Python 3.9+ with D-Bus and GObject bindings, and `gst-play-1.0`. On Debian
and Ubuntu the optional packages are `python3-dbus`, `python3-gi` and
`gstreamer1.0-plugins-base-apps`. Source runs do not provide the packaged launcher.

For a local check, run the following on Linux. The Python tests use a private
D-Bus session and temporary settings. The packaged app uses your normal profile
when launched directly.

```bash
/usr/bin/python3 app/packaging/linux/background/test_background.py
./gradlew :app:smokeTestPackagedRuntime
```

Test the installed app by switching modes, closing to the tray, opening a reminder,
and reopening from the launcher. Verify that Quit stops the tray helper and that
a second launch in Fast reopening restores the existing window.

## Check the overlay locally

Run one of these commands at a time. Quit Azkar between runs.

```bash
./gradlew :app:run --args='--overlay-poc'
./gradlew :app:run --args='--update-notification-preview'
./gradlew :app:run
```

| Mode | What to check |
| --- | --- |
| `--overlay-poc` | The main window starts hidden. Synthetic cards arrive every three seconds until you quit, even after the counter reaches six. Hover, dismiss and open a card while another app has keyboard focus. |
| `--update-notification-preview` | Inspect a single synthetic update notice without waiting for a release. |
| Normal startup | Close the main window to the tray. Use a real passage reminder to test navigation and saving a favorite. Check that timed pauses skip queue slots while enabled prayer alerts continue. |

Both preview modes skip the reminder scheduler. The synthetic stack has no passage
content for testing the favorite button.

On each desktop, check transparent corners, focus while typing, placement on a second
monitor, and visibility over maximized and fullscreen apps. Try fitted and fixed heights,
especially in a bottom corner, and inspect Arabic layout and dark mode. The window
requests always-on-top placement. Record the desktop session and fullscreen mode when
reporting visibility issues. Window stacking depends on the host and needs manual testing.

## Trace a missing reminder

1. [NotificationRuntime](../app/src/main/kotlin/com/azkar/ui/notifications/NotificationRuntime.kt)
   polls every 30 seconds. [DeliveryPolicy](../app/src/main/kotlin/com/azkar/ui/notifications/DeliveryPolicy.kt)
   skips times before scheduler startup. A reminder due exactly at startup is eligible.
2. Queue slots use the system time zone, active days and cadence. A timed pause skips
   slots before its deadline, including when the next poll falls after the deadline.
   Prayer alerts use the prayer location's time zone and a two-minute grace period.
3. [OverlayNotificationPresenter](../app/src/main/kotlin/com/azkar/ui/notifications/presentation/OverlayNotificationPresenter.kt)
   ignores visible duplicates with the same title, message and action. New cards appear
   first and displace the oldest at the configured limit (one to five, default three).
4. Each card has its own reading-time or fixed countdown. Hover pauses that card's timer.
   Dismissing a delivered card leaves queue progress unchanged. The star saves a favorite
   without opening the app and reverts if the write fails.

Run `./gradlew :app:test` for the [scheduler, presenter and card tests](../app/src/test/kotlin/com/azkar/ui/notifications/).
See [logging](logging.md) for scheduler diagnostics.
