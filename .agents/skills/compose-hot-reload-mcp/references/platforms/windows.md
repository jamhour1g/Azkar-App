# Windows desktop interaction

From the checkout root, PowerShell can list the module's Gradle tasks with
`.\gradlew.bat :app:tasks --all`. For a stdio client that launches executables directly,
`cmd.exe` can run the batch wrapper. This [server configuration](../setup.md) assumes the checkout root as the working directory.

```json
{
  "mcpServers": {
    "compose-hot-reload": {
      "command": "cmd.exe",
      "args": ["/d", "/c", ".\\gradlew.bat", "--quiet", "--console=plain", ":app:hotMcpServer"]
    }
  }
}
```

For live interaction, an example app command is `.\gradlew.bat :app:hotRun`.
Use the target's actual tasks and the same checkout within a dedicated interactive
Windows session or VM with a disposable account. A Windows service in Session 0 may
have no access to that desktop. A hidden console does not hide a GUI window.

For capture on a runner without an interactive desktop, check the server's
[offscreen support](../offscreen.md). Use absolute paths on the server for saved files.
A remote client's filesystem may be separate.

[Batch files and process launch](https://nodejs.org/api/child_process.html#spawning-bat-and-cmd-files-on-windows)
· [Windows interactive services](https://learn.microsoft.com/en-us/windows/win32/services/interactive-services)
