param([string]$Root)

$exts = @("*.java","*.kts","*.properties","*.md","*.json","*.css","*.fxml","*.txt","*.xml","*.sh")
$files = Get-ChildItem -Path $Root -Recurse -File -Include $exts -ErrorAction SilentlyContinue |
    Where-Object { $_.FullName -notmatch '\\(build|\.gradle|\.git|build-tools)\\' }
$files += Get-ChildItem -Path $Root -File -Filter "NOTICE"

$utf8 = New-Object System.Text.UTF8Encoding($false)
$count = 0
foreach ($f in $files) {
    $text = [System.IO.File]::ReadAllText($f.FullName)
    $new = $text.Replace("XMCL", "JMCL").Replace("xmcl", "jmcl").Replace("Xmcl", "Jmcl")
    if ($new -ne $text) {
        [System.IO.File]::WriteAllText($f.FullName, $new, $utf8)
        $count++
        Write-Output ($f.FullName.Replace($Root + "\", ""))
    }
}
Write-Output "changed=$count"
