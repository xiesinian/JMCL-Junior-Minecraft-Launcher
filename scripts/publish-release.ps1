#requires -Version 5.1
# 发布 JMCL Release 并上传构建产物。
# 「预览版」只是 JMCL 内的版本号叫法（如 1a.1），在 GitHub 上仍以正式 Release 发布，
# 启动器按版本号是否带子版本后缀区分更新通道，不依赖 GitHub 的 pre-release 标记。
# 用法：在仓库根目录执行
#   默认：powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\publish-release.ps1
#   其它版本：追加  -Tag 1b
#   需要 GitHub 预发布标记时：追加  -Prerelease $true
# Token 来源：优先读 GH_TOKEN 环境变量，否则提示输入（输入明文可见，便于核对粘贴是否完整）。
param(
    [string]$Tag = '1a.1',
    [bool]$Prerelease = $false
)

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
$kind = if ($Prerelease) { '预览版' } else { '正式版' }

# 若该 tag 已有 Release 则复用，否则按参数创建（非 draft）
try {
    $release = Invoke-RestMethod -Uri "https://api.github.com/repos/$repo/releases/tags/$Tag" -Headers $headers -TimeoutSec 60
    Write-Host "复用已存在的 Release：$($release.html_url)"
} catch {
    $notes = switch ($Tag) {
        '1a.1' { @'
JMCL 1a.1 预览版

新功能
- 新增隐藏小游戏「纸牌」（斗地主玩法）：单机对战两个 AI，或三人在联机大厅开局
- 叫地主、出牌合法性校验、炸弹/火箭、春天与胜负结算均由统一引擎处理
- 联机通过大厅事件广播行动，发牌种子由房主下发，三端牌局完全一致
- 小游戏页输入 877f0292aa96401e327fea64f1d500e1 解锁单机入口；联机大厅输入 90312f69c72897ec16e11b653ee0d425 显示并联机
- 更新通道更名为「正式版 / 预览版」

修复
- JP-1：模拟工作台「加入房间」按钮被挤压隐藏，需要向右拖动才能看到
- JP-2：挑战模式剩余物品在合成模式无法处理，物品栏新增丢弃区，拖入即可删除
- JP-3：移除微软登录时的「非官方版本」提示

说明
- 本版本为预览版，联机斗地主仍需实测，欢迎通过 Issues 反馈
- 附件：Windows 可执行文件（.exe）、跨平台 Jar（.jar）、Linux/macOS 启动脚本（.sh）及各自 sha1/sha256/sha512 校验文件
'@ }
        default { "JMCL $Tag $kind`n`n附件：Windows 可执行文件（.exe）、跨平台 Jar（.jar）、Linux/macOS 启动脚本（.sh）及各自 sha1/sha256/sha512 校验文件。" }
    }
    $body = @{
        tag_name   = $Tag
        name       = "JMCL $Tag $kind"
        body       = $notes
        draft      = $false
        prerelease = $Prerelease
    } | ConvertTo-Json
    $release = Invoke-RestMethod -Method Post -Uri "https://api.github.com/repos/$repo/releases" -Headers $headers -Body ([System.Text.Encoding]::UTF8.GetBytes($body)) -ContentType 'application/json; charset=utf-8' -TimeoutSec 60
    Write-Host "已创建 $kind Release：$($release.html_url)"
}

# 直接用 release id 构造官方上传端点，避免对 upload_url 模板做字符串处理引入非法 URI
$uploadBase = "https://uploads.github.com/repos/$repo/releases/$($release.id)/assets"
$existing = @($release.assets | ForEach-Object { $_.name })

# 只匹配当前版本的产物，避免把其它版本的文件一并传上去
$files = Get-ChildItem "JMCL\build\libs\JMCL-$Tag.*" | Where-Object { -not $_.PSIsContainer }
if (-not $files) { throw "未找到 JMCL/build/libs 下的 JMCL-$Tag 产物，请先运行 makeExecutables" }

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
