param(
    [string]$DatabaseUser = 'careerconnect',
    [string]$DatabaseUrl = 'jdbc:mysql://localhost:3306/careerconnect_db',
    [switch]$InitializeAdmin,
    [switch]$Build
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$jar = Join-Path $root 'target/careerconnect-1.0.0.jar'

function Read-Secret([string]$Prompt) {
    $secure = Read-Host $Prompt -AsSecureString
    return ([PSCredential]::new('placeholder', $secure)).GetNetworkCredential().Password
}

if ($Build -or !(Test-Path -LiteralPath $jar)) {
    $maven = (Get-Command mvn.cmd -ErrorAction SilentlyContinue).Source
    if (!$maven) {
        $wrapperCache = Join-Path $env:USERPROFILE '.m2/wrapper/dists'
        $maven = Get-ChildItem -LiteralPath $wrapperCache -Filter 'mvn.cmd' -Recurse -ErrorAction SilentlyContinue |
            Select-Object -First 1 -ExpandProperty FullName
    }
    if (!$maven) { throw 'Install Apache Maven 3.6.3 or later, or put an existing Maven installation on PATH.' }
    & $maven -f (Join-Path $root 'pom.xml') package
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

$previous = @{}
$variables = @('DB_URL', 'DB_USERNAME', 'DB_PASSWORD', 'ADMIN_EMAIL', 'ADMIN_PASSWORD')
foreach ($name in $variables) { $previous[$name] = [Environment]::GetEnvironmentVariable($name, 'Process') }
try {
    $localDatabase = Join-Path $root '.careerconnect-local/database.clixml'
    if (!$env:DB_USERNAME -and !$env:DB_PASSWORD -and !$PSBoundParameters.ContainsKey('DatabaseUser') -and (Test-Path -LiteralPath $localDatabase)) {
        $credential = Import-Clixml -LiteralPath $localDatabase
        $env:DB_USERNAME = $credential.UserName
        $env:DB_PASSWORD = $credential.GetNetworkCredential().Password
    }
    if (!$env:DB_URL) { $env:DB_URL = $DatabaseUrl }
    if (!$env:DB_USERNAME) { $env:DB_USERNAME = $DatabaseUser }
    if (!$env:DB_PASSWORD) { $env:DB_PASSWORD = Read-Secret 'MySQL password' }
    if ($InitializeAdmin) {
        if (!$env:ADMIN_EMAIL) { $env:ADMIN_EMAIL = Read-Host 'First administrator email' }
        if (!$env:ADMIN_PASSWORD) { $env:ADMIN_PASSWORD = Read-Secret 'First administrator password' }
    }
    & java -jar $jar --server.address=127.0.0.1 --careerconnect.otp.local-demo=true "--careerconnect.otp.directory=$(Join-Path $root 'target/otp')"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
} finally {
    foreach ($name in $variables) { [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process') }
}
