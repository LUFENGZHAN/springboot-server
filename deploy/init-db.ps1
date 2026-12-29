<#
.SYNOPSIS
    practice-web 一键初始化数据库（MySQL 8）。

.DESCRIPTION
    自动读取 springboot-server 的连接配置（application-secret.yml / application-local.yml 中的
    DB_HOST、DB_NAME、DB_USERNAME、DB_PASSWORD），定位本机 mysql.exe 客户端并执行
    deploy/init-db.sql：建库 -> 建表 -> 内置角色(admin/user) -> 基础菜单与按钮 -> 默认管理员。

    脚本幂等，可重复执行；显式参数优先级高于配置文件；缺少的配置项会交互询问。
    默认管理员账号：admin / 320332369（登录后请尽快修改密码）。

.EXAMPLE
    .\deploy\init-db.ps1

.EXAMPLE
    .\deploy\init-db.ps1 -DbHost 127.0.0.1 -Port 3306 -User root -Password 123456 -Database practice_web
#>
[CmdletBinding()]
param(
    [string]$DbHost,
    [int]$Port = 3306,
    [string]$User,
    [string]$Password,
    [string]$Database,
    [string]$SqlFile = (Join-Path $PSScriptRoot 'init-db.sql'),
    [string]$ConfigFile
)

$ErrorActionPreference = 'Stop'
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }

function Write-Step([string]$Message) { Write-Host "[init-db] $Message" -ForegroundColor Cyan }
function Write-Ok([string]$Message) { Write-Host "[init-db] $Message" -ForegroundColor Green }
function Stop-WithError([string]$Message) { Write-Host "[init-db] $Message" -ForegroundColor Red; exit 1 }

if (-not (Test-Path -LiteralPath $SqlFile)) {
    Stop-WithError "找不到 SQL 脚本：$SqlFile"
}

# ---------- 1. 连接配置：显式参数 > 配置文件 > 交互输入 ----------
if (-not $ConfigFile) {
    $projectRoot = Split-Path $PSScriptRoot -Parent
    $candidates = @(
        (Join-Path $projectRoot 'application-secret.yml'),
        (Join-Path $projectRoot 'application-local.yml'),
        (Join-Path $PSScriptRoot 'application-secret.yml'),
        (Join-Path $PSScriptRoot 'application-local.yml')
    )
    $ConfigFile = $candidates | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
}

$config = @{}
if ($ConfigFile) {
    Write-Step "读取配置文件：$ConfigFile"
    foreach ($rawLine in (Get-Content -LiteralPath $ConfigFile -Encoding UTF8)) {
        $line = $rawLine.Trim()
        if (-not $line -or $line.StartsWith('#')) { continue }
        $idx = $line.IndexOf(':')
        if ($idx -lt 1) { continue }
        $key = $line.Substring(0, $idx).Trim()
        $value = $line.Substring($idx + 1).Trim()
        if ($value.Length -ge 2 -and
            (($value.StartsWith('"') -and $value.EndsWith('"')) -or ($value.StartsWith("'") -and $value.EndsWith("'")))) {
            $value = $value.Substring(1, $value.Length - 2)
        }
        $config[$key] = $value
    }
}

if (-not $DbHost -and $config.ContainsKey('DB_HOST')) { $DbHost = $config['DB_HOST'] }
if (-not $User -and $config.ContainsKey('DB_USERNAME')) { $User = $config['DB_USERNAME'] }
if (-not $Database -and $config.ContainsKey('DB_NAME')) { $Database = $config['DB_NAME'] }
$passwordSpecified = $PSBoundParameters.ContainsKey('Password')
if (-not $passwordSpecified -and $config.ContainsKey('DB_PASSWORD')) {
    $Password = $config['DB_PASSWORD']
    $passwordSpecified = $true
}

if (-not $DbHost) {
    $DbHost = Read-Host 'MySQL 主机 [127.0.0.1]'
    if (-not $DbHost) { $DbHost = '127.0.0.1' }
}
if (-not $User) {
    $User = Read-Host 'MySQL 用户名 [root]'
    if (-not $User) { $User = 'root' }
}
if (-not $Database) {
    $Database = Read-Host '数据库名 [practice_web]'
    if (-not $Database) { $Database = 'practice_web' }
}
if (-not $passwordSpecified) {
    $secure = Read-Host 'MySQL 密码（留空表示无密码）' -AsSecureString
    $bstr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try {
        $Password = [System.Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
    } finally {
        [System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    }
}

# ---------- 2. 定位 mysql 客户端 ----------
$mysqlExe = $null
$cmd = Get-Command mysql.exe -ErrorAction SilentlyContinue
if ($cmd) { $mysqlExe = $cmd.Source }
if (-not $mysqlExe) {
    $patterns = @(
        'C:\Program Files\MySQL\MySQL Server *\bin\mysql.exe',
        'C:\Program Files (x86)\MySQL\MySQL Server *\bin\mysql.exe',
        'D:\Program Files\MySQL\MySQL Server *\bin\mysql.exe',
        'C:\xampp\mysql\bin\mysql.exe',
        'C:\laragon\bin\mysql\mysql-*\bin\mysql.exe',
        'C:\phpstudy_pro\Extensions\MySQL*\bin\mysql.exe',
        'D:\phpstudy_pro\Extensions\MySQL*\bin\mysql.exe'
    )
    foreach ($pattern in $patterns) {
        $hit = Get-ChildItem -Path $pattern -ErrorAction SilentlyContinue |
            Sort-Object FullName -Descending | Select-Object -First 1
        if ($hit) { $mysqlExe = $hit.FullName; break }
    }
}
if (-not $mysqlExe -or -not (Test-Path -LiteralPath $mysqlExe)) {
    Stop-WithError ("未找到 mysql.exe 客户端，请安装 MySQL 客户端并加入 PATH；" +
        "或直接在 MySQL 客户端中执行：source " + ($SqlFile -replace '\\', '/'))
}
Write-Step "使用 MySQL 客户端：$mysqlExe"

function Invoke-MySql {
    param(
        [string]$InputSql = '',
        [string]$ExtraArgs = ''
    )
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $mysqlExe
    $argLine = "--default-character-set=utf8mb4 -h `"$DbHost`" -P $Port -u `"$User`" --protocol=TCP"
    if ($ExtraArgs) { $argLine = "$argLine $ExtraArgs" }
    $psi.Arguments = $argLine
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    $psi.RedirectStandardInput = $true
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.StandardOutputEncoding = [System.Text.Encoding]::UTF8
    $psi.StandardErrorEncoding = [System.Text.Encoding]::UTF8
    if ($Password) {
        $psi.EnvironmentVariables['MYSQL_PWD'] = $Password
    }

    $process = New-Object System.Diagnostics.Process
    $process.StartInfo = $psi
    [void]$process.Start()

    # 以 UTF-8 字节写入标准输入，避免中文/符号在管道中被转码；
    # 若 mysql 已提前退出（如账号密码错误），写入可能抛异常，忽略后由退出码与 stderr 判断
    try {
        $bytes = [System.Text.Encoding]::UTF8.GetBytes($InputSql)
        if ($bytes.Length -gt 0) {
            $process.StandardInput.BaseStream.Write($bytes, 0, $bytes.Length)
        }
        $process.StandardInput.BaseStream.Flush()
        $process.StandardInput.Close()
    } catch { }

    $stdout = $process.StandardOutput.ReadToEnd()
    $stderr = $process.StandardError.ReadToEnd()
    $process.WaitForExit()

    return [pscustomobject]@{
        ExitCode = $process.ExitCode
        StdOut   = $stdout
        StdErr   = $stderr
    }
}

# ---------- 3. 执行初始化（把 SQL 里的默认库名 practice_web 替换为实际库名） ----------
$sqlText = Get-Content -LiteralPath $SqlFile -Raw -Encoding UTF8
$dbQuoted = '`' + $Database.Replace('`', '``') + '`'
$sqlText = $sqlText.Replace('`practice_web`', $dbQuoted)

Write-Step "连接 ${User}@${DbHost}:${Port} ，初始化数据库：${Database}"
$result = Invoke-MySql -InputSql $sqlText
if ($result.ExitCode -ne 0) {
    if ($result.StdErr) { Write-Host $result.StdErr.Trim() -ForegroundColor Red }
    Stop-WithError "数据库初始化失败（mysql 退出码 $($result.ExitCode)），请检查主机、账号密码与网络后重试。"
}

# ---------- 4. 校验结果 ----------
$dbForSql = $Database.Replace('`', '``').Replace("'", "''")
$checkSql = "SELECT (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '$dbForSql')," +
            " (SELECT COUNT(*) FROM " + $dbQuoted + ".sys_user);"
$check = Invoke-MySql -InputSql $checkSql -ExtraArgs '-N -B'
if ($check.ExitCode -eq 0) {
    $parts = $check.StdOut.Trim() -split "`t"
    if ($parts.Count -ge 2) {
        Write-Ok "初始化完成：库 ${Database} 当前共 $($parts[0]) 张表，sys_user 表 $($parts[1]) 个账号。"
    } else {
        Write-Ok "初始化完成：库 ${Database}。"
    }
} else {
    if ($check.StdErr) { Write-Host $check.StdErr.Trim() -ForegroundColor Yellow }
    Write-Ok "SQL 已执行完成，但校验查询失败，请手动检查库 ${Database}。"
}
Write-Ok '默认管理员账号：admin / 320332369（首次登录后请尽快修改密码）'
