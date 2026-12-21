# Linux desktop interaction

A server-rendered offscreen scene needs no Xvfb when the runtime supports it.
For live interaction, the app can use an authenticated virtual X display while the
MCP server stays on its usual stdio connection. Xvfb supplies a display for X11 apps.
It does not provide a Wayland compositor or a data sandbox.

`command -v Xvfb xvfb-run xauth` checks the agent's PATH. Debian and Ubuntu package
these as `xvfb` and `xauth`. Other distributions may package the wrapper separately.
A smoke check with X11 utilities installed is
`xvfb-run -a -s "-screen 0 1280x800x24 -nolisten tcp" xdpyinfo`.
If the agent runs outside a login shell, its inherited PATH can differ from a terminal.

## Example for a JVM desktop app

When available, the target's `hotRunArgfile` task prepares a Java argument file.
This lets Gradle use its normal caches while the **app process** gets a temporary home.
The example assumes a Kotlin/JVM module called `app`, a compatible JetBrains Runtime
at `JBR_HOME`, and `dbus-run-session`. If `JBR_HOME` is unset, an IntelliJ installation's
`jbr` directory is a candidate. Check its `bin/java -version` against the project's
runtime requirements. Substitute the actual task and output path.
The generated file contains the project's Hot Reload settings and classpath.

```bash
set -eu
: "${JBR_HOME:?Set JBR_HOME to the absolute path of a compatible JetBrains Runtime}"
./gradlew --console=plain :app:hotRunArgfile
(
  profile=$(mktemp -d)
  trap 'rm -rf -- "$profile"' EXIT
  export HOME="$profile" XDG_CONFIG_HOME="$profile/config" XDG_DATA_HOME="$profile/data"
  export XDG_CACHE_HOME="$profile/cache" XDG_STATE_HOME="$profile/state" XDG_RUNTIME_DIR="$profile/run"
  mkdir -m 700 "$XDG_CONFIG_HOME" "$XDG_DATA_HOME" "$XDG_CACHE_HOME" "$XDG_STATE_HOME" "$XDG_RUNTIME_DIR"
  unset WAYLAND_DISPLAY DBUS_SESSION_BUS_ADDRESS XDG_CURRENT_DESKTOP SESSION_MANAGER
  xvfb-run -a -s "-screen 0 1600x1100x24 -nolisten tcp" \
    dbus-run-session -- "$JBR_HOME/bin/java" "-Duser.home=$profile" \
    -Duser.name=Reviewer -Dskiko.renderApi=SOFTWARE @app/build/run/main/main.argfile
)
```

The launch stays in the foreground for the app's lifetime. Run MCP calls concurrently.
Closing the owned app lets the wrapper release the display and the shell remove the profile.
An abrupt runner shutdown can leave processes behind. Verify cleanup before reusing the target.

Without an argfile task, a private CI runner can run the regular target's `hotRun`
under `xvfb-run -a`. That command alone uses the runner's normal data and account.
A temporary home and D-Bus session still allow network access and inherited environment
variables. Check app-specific profile overrides, credentials and startup services. The example sets
`user.name` because account names can appear in screenshots even with a temporary home.

[xvfb-run manual](https://manpages.debian.org/unstable/xvfb/xvfb-run.1.en.html)
· [JetBrains desktop launch options](https://github.com/JetBrains/compose-hot-reload#run-tasks)
