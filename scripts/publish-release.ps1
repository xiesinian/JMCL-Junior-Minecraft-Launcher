#requires -Version 5.1
# 发布 JMCL 1a 正式版 Release 并上传构建产物。
# 用法：在仓库根目录执行  powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\publish-release.ps1
# Token 来源：优先读 GH_TOKEN 环境变量，否则安全提示输入（输入内容不回显）。
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $PSScriptRoot)

$token = $env:GH_TOKEN
if (-not $token) {
    # 用可见输入：安全输入框在部分终端里粘贴会丢字符，可见输入便于核对是否完整
    $token = Read-Host '请输入 GitHub PAT（需 repo 权限，会明文显示以便核对粘贴是否完整）'
}
if (-not $token) { throw '未提供 token' }
# 粘贴 token 时可能带入空格、回车换行等字符，会导致 HTTP 头出现非法控制字符，这里统一清洗
$token = $token -replace '[\x00-\x20\x7F]', ''
# 只输出长度用于诊断，绝不打印 token 本身；classic PAT 应为 40 位左右
Write-Host "token 长度：$($token.Length)（classic PAT 一般为 40，过短说明粘贴不完整）"

$headers = @{
    Authorization = "Bearer $token"
    Accept        = 'application/vnd.github+json'
    'User-Agent'  = 'JMCL-release-script'
}
$repo = 'xiesinian/JMCL-Junior-Minecraft-Launcher'
$tag = '1a'

# 若该 tag 已有 Release 则复用，否则创建正式版（非 draft、非 pre-release）
try {
    $release = Invoke-RestMethod -Uri "https://api.github.com/repos/$repo/releases/tags/$tag" -Headers $headers -TimeoutSec 60
    Write-Host "复用已存在的 Release：$($release.html_url)"
} catch {
    $notes = @'
JMCL 1a 正式版

- 统一联机大厅：俄罗斯方块、贪吃蛇、工作台三款游戏共用同一个局域网大厅（UDP 发现 + TCP 行协议）
- 房间内聊天，游戏内实时查看对方比分并发送消息
- 房间用户名取游戏账号名（离线/正版），不再使用系统主机名
- 房主开始游戏后各自独立游玩，全部结束后按比分判定胜负
- 工作台挑战模式通过大厅协议同步题目种子与比分
- 保留 EasterEggs 彩蛋原样，贪吃蛇仅从大厅新增联机入口

附件：Windows 可执行文件（.exe）、跨平台 Jar（.jar）、Linux/macOS 启动脚本（.sh）及各自 sha1/sha256/sha512 校验文件。
'@
    $body = @{
        tag_name   = $tag
        name       = "JMCL $tag"
        body       = $notes
        draft      = $false
        prerelease = $false
    } | ConvertTo-Json
    $release = Invoke-RestMethod -Method Post -Uri "https://api.github.com/repos/$repo/releases" -Headers $headers -Body $body -ContentType 'application/json' -TimeoutSec 60
    Write-Host "已创建 Release：$($release.html_url)"
}

# 直接用 release id 构造官方上传端点，避免对 upload_url 模板做字符串处理引入非法 URI
$uploadBase = "https://uploads.github.com/repos/$repo/releases/$($release.id)/assets"
Write-Host "release.id=[$($release.id)]"
Write-Host "uploadBase=[$uploadBase]"
$existing = @($release.assets | ForEach-Object { $_.name })

$files = Get-ChildItem 'JMCL\build\libs\JMCL-1a.*'
if (-not $files) { throw '未找到 JMCL/build/libs 下的 JMCL-1a 产物，请先运行 makeExecutables' }

foreach ($f in $files) {
    if ($existing -contains $f.Name) {
        Write-Host "跳过已存在的附件 $($f.Name)"
        continue
    }
    $contentType = switch -Regex ($f.Name) {
        '\.exe$' { 'application/vnd.microsoft.portable-executable' }
        '\.jar$' { 'application/java-archive' }
        '\.sh$'  { 'application/x-sh' }
        default  { 'text/plain' }
    }
    $bytes = [System.IO.File]::ReadAllBytes($f.FullName)
    Invoke-RestMethod -Method Post -Uri "$uploadBase?name=$($f.Name)" -Headers $headers -Body $bytes -ContentType $contentType -TimeoutSec 300 | Out-Null
    Write-Host "已上传 $($f.Name)"
}

$token = $null
Write-Host '全部完成。'
