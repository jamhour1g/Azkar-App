# Optional MCP-to-CLI bridge

[Apify mcpc](https://github.com/apify/mcpc) keeps an MCP connection alive across
shell commands. It is useful for CI and clients without native MCP access.
An agent that already has the tools can [chain calls directly](chaining.md).
The bridge exposes the same UI capabilities as its server.

## Connect once

The examples assume [`@apify/mcpc`](https://github.com/apify/mcpc#install) on PATH.
With compatible Node.js, `npx @apify/mcpc` is another option. Pin a reviewed
package version in CI.

From the checkout root, choose a trusted entry in a [client config](../setup.md).
A local stdio entry runs the configured command. A private agent registration
may have no corresponding file. Use a distinct session name per job in place of
`@compose-check`. Quote it as `'@compose-check'` in PowerShell.

```sh
mcpc --timeout 120 connect .mcp.json:compose-hot-reload @compose-check
mcpc @compose-check tools-list
mcpc @compose-check tools-get take_screenshot
mcpc --json @compose-check tools-call status
```

For a live app, see [Bash and PowerShell window capture](shell-capture.md).
For a single composable, the following example uses the same connection throughout.

## Capture an offscreen scene

This Bash example needs `jq`, [offscreen support](../setup.md#offscreen-tools)
and a shared filesystem. Replace the [entry point](../offscreen.md) with a real
class and function. Set `PNG_PATH` to a fresh absolute path in an existing directory.
The bridge name and the returned scene ID identify different resources.
A scene from a separate MCP server cannot be reused here.

```bash
(
  set -euo pipefail
  : "${PNG_PATH:?Set an absolute output path}"
  [[ "$PNG_PATH" == /* && ! -e "$PNG_PATH" && ! -L "$PNG_PATH" ]] || exit 1
  scene_id=$(mcpc --json @compose-check tools-call run_headless \
    class_name:=example.CardKt function_name:=CardPreview |
    jq -er 'if .isError then error(.content[0].text)
            else .content[0].text | fromjson | .id | select(type == "string" and length > 0) end')
  trap 'mcpc @compose-check tools-call close_headless session_id:="$scene_id"' EXIT
  mcpc --json @compose-check tools-call take_screenshot \
    session_id:="$scene_id" save_to:="$PNG_PATH" |
    jq -e '(.isError != true) and any(.content[]; .type == "image")' >/dev/null
  test -s "$PNG_PATH"
  printf '%s\n' "$PNG_PATH"
)
```

The snippet releases its scene and leaves the bridge open for subsequent calls.
The job that opened the bridge owns `mcpc close @compose-check` in its final cleanup,
including on failure. Check for [leftover processes](../troubleshooting.md#cleanup).
Keep raw responses with inline image data out of logs.
