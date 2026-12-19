$ErrorActionPreference = 'Stop'
$jar = Join-Path $PSScriptRoot 'server\target\server-1.0-SNAPSHOT.jar'
if (!(Test-Path -LiteralPath $jar)) {
    throw 'Build the server first with mvn -pl server -am package'
}
$java = Get-Command java.exe -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty Source
if ($env:JAVA_HOME) {
    $java = Join-Path $env:JAVA_HOME 'bin\java.exe'
} elseif (Test-Path "$HOME\.jdks\openjdk-24.0.1\bin\java.exe") {
    $java = "$HOME\.jdks\openjdk-24.0.1\bin\java.exe"
}
if (!$java) { throw 'Set JAVA_HOME to JDK 24.' }

$file = Join-Path $env:LOCALAPPDATA 'RAS\history.credential.xml'
$credential = Import-Clixml -LiteralPath $file
$start = [System.Diagnostics.ProcessStartInfo]::new($java, ('-jar "{0}"' -f $jar))
$start.WorkingDirectory = $PSScriptRoot
$start.UseShellExecute = $false
$start.EnvironmentVariables['RAS_DB_URL'] = 'jdbc:postgresql://127.0.0.1:5432/ras'
$start.EnvironmentVariables['RAS_DB_USER'] = $credential.UserName
$start.EnvironmentVariables['RAS_DB_PASSWORD'] = $credential.GetNetworkCredential().Password
$server = [System.Diagnostics.Process]::Start($start)
$server.WaitForExit()
exit $server.ExitCode
