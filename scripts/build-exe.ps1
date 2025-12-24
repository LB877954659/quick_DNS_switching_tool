param(
    [string]$Launch4jHome = "$env:ProgramFiles\Launch4j",
    [string]$Config = "launch4j-config.xml"
)

if (-not (Test-Path $Config)) {
    Write-Error "找不到配置文件 $Config"
    exit 1
}

if (-not (Test-Path $Launch4jHome)) {
    Write-Error "未找到 Launch4j 安装目录，请通过参数 -Launch4jHome 指定"
    exit 1
}

$launch4jExe = Join-Path $Launch4jHome "launch4j.exe"
if (-not (Test-Path $launch4jExe)) {
    Write-Error "在 $Launch4jHome 下找不到 launch4j.exe"
    exit 1
}

if (-not (Test-Path "dist")) {
    New-Item -ItemType Directory -Path "dist" | Out-Null
}

Write-Host "使用配置 $Config 构建 exe..."
& $launch4jExe $Config
if ($LASTEXITCODE -ne 0) {
    Write-Error "Launch4j 构建失败 (code=$LASTEXITCODE)"
    exit $LASTEXITCODE
}

Write-Host "构建成功 -> dist\aotuDNS.exe"

