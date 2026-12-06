param(
    [string]$ExePath
)

$root = Split-Path -Parent $PSScriptRoot
if (-not $ExePath) {
    $libs = Join-Path $root 'JMCL\build\libs'
    $ExePath = (Get-ChildItem -Path $libs -Filter '*.exe' -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1).FullName
}

if (-not $ExePath) { throw "no launcher executable found under JMCL\build\libs" }
if (-not (Test-Path $ExePath)) { throw "exe not found: $ExePath" }

# The launcher stub bundled by the upstream project shows Win32 message boxes that still mention
# HMCL when no suitable Java is installed. Every replacement below keeps the original character
# count, so the patched UTF-16 strings stay at their original offsets inside the PE image.
$replacements = @(
    @('HMCL 需要 Java 17', 'JMCL 需要 Java 17'),
    @('重新启动 HMCL。', '重新启动 JMCL。'),
    @('HMCL requires Java 17', 'JMCL requires Java 17'),
    @('Please restart HMCL after', 'Please restart JMCL after')
)

$bytes = [System.IO.File]::ReadAllBytes($ExePath)
# Decoding the whole PE image once keeps the search linear; every replacement below has the same
# character count as the original, so character offsets still map to the same byte offsets.
$text = [System.Text.Encoding]::Unicode.GetString($bytes)
$total = 0

foreach ($pair in $replacements) {
    $from = $pair[0]
    $to = $pair[1]
    if ($from.Length -ne $to.Length) {
        throw "replacement changes string length: $from -> $to"
    }

    $replacement = [System.Text.Encoding]::Unicode.GetBytes($to)

    $index = $text.IndexOf($from, [StringComparison]::Ordinal)
    while ($index -ge 0) {
        [Array]::Copy($replacement, 0, $bytes, $index * 2, $replacement.Length)
        $total++
        $index = $text.IndexOf($from, $index + $from.Length, [StringComparison]::Ordinal)
    }
}

if ($total -eq 0) {
    throw "no launcher stub text matched, the bundled HMCLauncher.exe may have changed"
}

[System.IO.File]::WriteAllBytes($ExePath, $bytes)
Write-Output "patched $total launcher stub strings"
