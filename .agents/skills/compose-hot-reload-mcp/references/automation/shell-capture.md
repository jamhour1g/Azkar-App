# Capture a live app through mcpc

These equivalent examples assume an owned, ready application and the existing
`@compose-check` session from [mcpc setup](mcpc.md). Set `WINDOW_TITLE` to the exact
title of the intended window and `PNG_PATH` to a fresh absolute file path in an
existing directory. The local server and shell share a filesystem. Each example
checks for one match, passes its ID into an error check and captures the window.
Neither example starts or closes the caller's connection. Run the chosen snippet in
a script so that error handling stays local to that script.

## Bash with jq

```bash
set -euo pipefail
: "${WINDOW_TITLE:?Expected window title}" "${PNG_PATH:?Absolute PNG path}"
[[ "$PNG_PATH" == /* && ! -e "$PNG_PATH" && ! -L "$PNG_PATH" ]] || exit 1
compose_call() {
  mcpc --json @compose-check tools-call "$@" |
    jq -e 'if .isError then error(.content[0].text) else .content end'
}
window_id=$(compose_call list_windows |
  jq -er --arg title "$WINDOW_TITLE" '
    [.[0].text | fromjson | .[] | select(.title == $title)] |
    if length == 1 and (.[0].id | type == "string" and length > 0)
    then .[0].id else error("Expected one window") end')
compose_call get_ui_error window_id:="$window_id" |
  jq -e '.[0].text | fromjson | .hasError == false' >/dev/null
compose_call take_screenshot window_id:="$window_id" save_to:="$PNG_PATH" |
  jq -e 'any(.[]; .type == "image")' >/dev/null
test -s "$PNG_PATH"
printf '%s\n' "$PNG_PATH"
```

## PowerShell 7

```powershell
$ErrorActionPreference = 'Stop'
function Invoke-ComposeTool([string]$Name, [string[]]$ToolArgs = @()) {
    $raw = & mcpc --json '@compose-check' tools-call $Name @ToolArgs
    if ($LASTEXITCODE -ne 0) { throw "mcpc failed on $Name" }
    $result = ($raw -join "`n") | ConvertFrom-Json
    if ($result.isError) { throw $result.content[0].text }
    return $result
}
$path = $env:PNG_PATH
if (!$env:WINDOW_TITLE -or !$path -or ![IO.Path]::IsPathFullyQualified($path) -or
    (Test-Path -LiteralPath $path)) {
    throw 'Set WINDOW_TITLE and a fresh absolute PNG_PATH'
}
$windows = (Invoke-ComposeTool list_windows).content[0].text | ConvertFrom-Json
$selected = @($windows | Where-Object { $_.title -ceq $env:WINDOW_TITLE })
if ($selected.Count -ne 1 -or !$selected[0].id) { throw 'Expected one window' }
$target = "window_id:=$($selected[0].id)"
$ui = (Invoke-ComposeTool get_ui_error @($target)).content[0].text | ConvertFrom-Json
if ($ui.hasError -ne $false) { throw 'Window failed its UI check' }
$capture = Invoke-ComposeTool take_screenshot @($target, "save_to:=$path")
if ('image' -notin $capture.content.type -or !(Get-Item -LiteralPath $path).Length) {
    throw 'Missing screenshot'
}
$path
```

These examples decode JSON inside an MCP text block and check for inline image
content. Adapt the extraction to the connected server's response shape. A tool can
report `isError` even when transport succeeds. Keep raw screenshot data out of logs.

[mcpc JSON mode](https://github.com/apify/mcpc#json-mode)
· [MCP tool results](https://modelcontextprotocol.io/specification/2025-11-25/server/tools)
