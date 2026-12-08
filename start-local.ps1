# 本地启动脚本：检查 JAVA_HOME 后直接用 Maven 启动（嵌入式 SQLite，数据自动落 data/db/getjobs.db）
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

if (-not $env:JAVA_HOME -or -not (Test-Path "$env:JAVA_HOME/bin/java.exe")) {
    throw '请安装 JDK 21 并配置 JAVA_HOME（java -version 需为 21）。'
}
$env:Path = "$env:JAVA_HOME/bin;$env:Path"
$env:SERVER_ADDRESS = '127.0.0.1'
if ($env:JAVA_TOOL_OPTIONS -notmatch 'jdk.net.unixdomain.tmpdir') {
    $env:JAVA_TOOL_OPTIONS = "$env:JAVA_TOOL_OPTIONS -Djdk.net.unixdomain.tmpdir=$env:SystemRoot\Temp".Trim()
}

& mvn spring-boot:run @args
exit $LASTEXITCODE
