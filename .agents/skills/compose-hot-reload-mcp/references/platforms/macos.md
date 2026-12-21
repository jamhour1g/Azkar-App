# macOS desktop interaction

The Unix wrapper in [server setup](../setup.md) applies on macOS. An IDE or GUI agent may
inherit a different Java environment from Terminal. Check the wrapper's working directory,
executable bit and Java runtime using `./gradlew --version` in the agent environment.
A bundled JetBrains Runtime's Java home commonly ends in `Contents/Home`.

For live interaction, an example app command is `./gradlew :app:hotRun` in a dedicated
logged-in graphical session, such as a macOS VM with a disposable user. Keep the server
and application on the same checkout and target. An SSH shell or launch daemon alone
does not establish a graphical login session. Xvfb cannot host a native Cocoa window.

For a runner without a usable graphical login, [offscreen rendering](../offscreen.md)
may still support capture. The JVM headless flag alone cannot make an ordinary desktop
window interactive. Separate application files, Keychain access and account state from
personal data when preparing a test session.

[Apple execution contexts](https://developer.apple.com/library/archive/technotes/tn2083/_index.html)
· [Gradle wrapper](https://docs.gradle.org/current/userguide/gradle_wrapper.html)
