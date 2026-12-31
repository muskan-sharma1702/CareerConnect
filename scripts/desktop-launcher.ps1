param(
    [ValidateSet('Start','Stop')][string]$Action = 'Start',
    [switch]$NoOpen
)

$ErrorActionPreference = 'Stop'
$project = Split-Path $PSScriptRoot -Parent
$runtime = Join-Path $project '.careerconnect-local'
$statePath = Join-Path $runtime 'desktop-run.json'
$stdout = Join-Path $runtime 'desktop-start.out.log'
$stderr = Join-Path $runtime 'desktop-start.err.log'
$port = 8080
$base = "http://localhost:$port"
$mysqlService = if ($env:CAREERCONNECT_MYSQL_SERVICE) { $env:CAREERCONNECT_MYSQL_SERVICE } else { 'MySQL80' }

function Get-PortOwners {
    $rows = netstat.exe -ano -p tcp
    if ($LASTEXITCODE -ne 0) { throw 'Windows could not check port 8080.' }
    foreach ($row in $rows) {
        if ($row -match "^\s*TCP\s+\S+:$port\s+\S+\s+LISTENING\s+(\d+)\s*$") { [int]$Matches[1] }
    }
}

function Get-OwnedInstance {
    if (!(Test-Path -LiteralPath $statePath)) { return }
    try {
        $record = Get-Content -Raw -LiteralPath $statePath | ConvertFrom-Json
        if ($record.stopName -notmatch '^stop-[a-f0-9]{32}\.signal$') { return }
        $instance = Get-Process -Id ([int]$record.pid) -ErrorAction SilentlyContinue
        if ($instance -and !$instance.HasExited -and $instance.ProcessName -eq 'java' -and
            $instance.StartTime.ToUniversalTime().Ticks.ToString() -eq $record.started) {
            [pscustomobject]@{ Process=$instance; StopName=$record.stopName }
        }
    } catch {
        Write-Warning "Could not read launch state at $statePath."
    }
}

function Wait-Ready($instance) {
    $deadline = [DateTime]::UtcNow.AddSeconds(100)
    do {
        if ($instance.HasExited) { throw "CareerConnect exited before it was ready. See $stdout and $stderr." }
        $owners = @(Get-PortOwners)
        if ($owners.Count -gt 0 -and $instance.Id -notin $owners) { throw 'Another program took port 8080 during startup.' }
        if ($instance.Id -in $owners) {
            try {
                $request = [Net.HttpWebRequest]::Create("http://127.0.0.1:$port/api/public/site-summary")
                $request.Proxy = $null
                $request.Timeout = 2200
                $request.ReadWriteTimeout = 2200
                $response = $request.GetResponse()
                try {
                    $reader = [IO.StreamReader]::new($response.GetResponseStream())
                    try { $summary = $reader.ReadToEnd() | ConvertFrom-Json } finally { $reader.Dispose() }
                    if ([int]$response.StatusCode -eq 200 -and $null -ne $summary.openJobs) { return }
                } finally { $response.Dispose() }
            } catch [Net.WebException] {
                if ($_.Exception.Response) { $_.Exception.Response.Dispose() }
            }
        }
        Start-Sleep -Milliseconds 600
    } while ([DateTime]::UtcNow -lt $deadline)
    throw "CareerConnect did not become ready within 100 seconds. See $stdout and $stderr."
}

function Start-MySql {
    if ($mysqlService -notmatch '^[A-Za-z0-9_.-]+$') { throw 'The configured MySQL service name is invalid.' }
    $service = Get-Service -Name $mysqlService -ErrorAction SilentlyContinue
    if (!$service) { throw "MySQL service '$mysqlService' was not found. Set CAREERCONNECT_MYSQL_SERVICE to the service that hosts careerconnect_db." }
    if ($service.Status -eq 'Running') {
        Write-Host "MySQL service $mysqlService is running."
        return
    }
    if ($service.Status -ne 'StartPending') {
        Write-Host "Starting MySQL service $mysqlService. Approve the Windows permission prompt if it appears."
        try {
            Start-Service -Name $mysqlService
        } catch {
            try {
                $arguments = @('-NoProfile','-Command', "Start-Service -Name '$mysqlService' -ErrorAction Stop")
                $elevated = Start-Process -FilePath "$PSHOME\powershell.exe" -Verb RunAs -Wait -PassThru -WindowStyle Hidden -ArgumentList $arguments
                if ($elevated.ExitCode -ne 0) { throw 'Windows could not start the service.' }
            } catch {
                throw "Could not start '$mysqlService'. Approve the Windows prompt or start that service in Windows Services."
            }
        }
    }
    $service.WaitForStatus('Running', [TimeSpan]::FromSeconds(30))
}

function Open-Site {
    Write-Host "CareerConnect is ready at $base/"
    if (!$NoOpen) {
        try { Start-Process "$base/" } catch { Write-Warning "Windows could not open the browser. Open $base/ manually." }
    }
}

function Get-JavaRuntime {
    if ($env:JAVA_HOME) {
        $configured = Join-Path $env:JAVA_HOME 'bin\java.exe'
        if (Test-Path -LiteralPath $configured -PathType Leaf) { return $configured }
    }
    if (!(Get-Command java.exe -CommandType Application -ErrorAction SilentlyContinue)) {
        throw 'Java was not found on PATH. Configure the Java 21+ runtime used to build CareerConnect.'
    }
    # Oracle's PATH shim can start the JVM in a child process. Launch the JVM directly so the PID is reliable.
    $settings = cmd.exe /d /c 'java.exe -XshowSettings:properties -version 2>&1'
    $line = $settings | Select-String '^\s*java\.home\s*=\s*(.+?)\s*$' | Select-Object -First 1
    if ($LASTEXITCODE -eq 0 -and $line) {
        $executable = Join-Path $line.Matches[0].Groups[1].Value 'bin\java.exe'
        if (Test-Path -LiteralPath $executable -PathType Leaf) { return $executable }
    }
    throw 'The Java runtime could not be located. Set JAVA_HOME to the installed Java 21+ directory.'
}

function Start-CareerConnect {
    $existing = Get-OwnedInstance
    if ($existing) {
        Write-Host 'CareerConnect is already running. Checking its database connection...'
        Start-MySql
        Wait-Ready $existing.Process
        Open-Site
        return
    }
    $owners = @(Get-PortOwners)
    if ($owners.Count) { throw "Port 8080 is already in use (PID $($owners -join ', ')). Close the other program or a manually started CareerConnect before retrying." }
    $jar = Join-Path $project 'target\careerconnect-1.0.0.jar'
    if (!(Test-Path -LiteralPath $jar -PathType Leaf)) {
        throw 'The packaged CareerConnect JAR is missing. Rebuild it once with scripts\start-local.ps1 -Build before the presentation.'
    }
    $java = Get-JavaRuntime
    $credentialPath = Join-Path $runtime 'database.clixml'
    if (!(Test-Path -LiteralPath $credentialPath)) { throw "Encrypted database credentials were not found at $credentialPath." }
    try {
        $credential = Import-Clixml -LiteralPath $credentialPath
        $password = $credential.GetNetworkCredential().Password
        if (!$password -or !$credential.UserName) { throw 'Empty credential.' }
    } catch {
        throw 'Cannot read the encrypted MySQL credential. Sign in to the same Windows account that configured CareerConnect.'
    }
    Start-MySql
    $stopName = 'stop-' + [Guid]::NewGuid().ToString('N') + '.signal'
    $environment = @{
        DB_USERNAME=$credential.UserName; DB_PASSWORD=$password
        DB_URL='jdbc:mysql://127.0.0.1:3306/careerconnect_db'
        ADMIN_EMAIL=$null; ADMIN_PASSWORD=$null
        OTP_LOCAL_DEMO='true'; OTP_DIRECTORY=(Join-Path $project 'target\otp')
    }
    $previous = @{}
    try {
        foreach ($name in $environment.Keys) {
            $previous[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
            [Environment]::SetEnvironmentVariable($name, $environment[$name], 'Process')
        }
        $signal = Join-Path $runtime $stopName
        $arguments = @('-jar', ('"' + $jar + '"'), '--server.address=127.0.0.1',
            "--server.port=$port", '--server.shutdown=graceful', '--spring.lifecycle.timeout-per-shutdown-phase=20s',
            ('"--careerconnect.desktop.stop-file=' + $signal + '"'))
        Write-Host 'Starting CareerConnect and waiting for its MySQL-backed API...'
        $options = @{FilePath=$java; ArgumentList=$arguments; WorkingDirectory=$project; WindowStyle='Hidden'
                     RedirectStandardOutput=$stdout; RedirectStandardError=$stderr; PassThru=$true}
        $instance = Start-Process @options
        @{pid=$instance.Id; started=$instance.StartTime.ToUniversalTime().Ticks.ToString(); stopName=$stopName} |
            ConvertTo-Json | Set-Content -LiteralPath $statePath -Encoding ASCII
    } finally {
        foreach ($name in $previous.Keys) { [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process') }
    }
    Wait-Ready $instance
    Open-Site
}

function Stop-CareerConnect {
    $existing = Get-OwnedInstance
    if (!$existing) {
        if (@(Get-PortOwners).Count) { throw 'Port 8080 is in use by a process this launcher does not manage. If you started CareerConnect manually, press Ctrl+C in its terminal.' }
        Write-Host 'CareerConnect is already stopped.'
        return
    }
    Write-Host 'Stopping CareerConnect gracefully...'
    $signal = Join-Path $runtime $existing.StopName
    $temp = $signal + '.tmp'
    [IO.File]::WriteAllText($temp, $existing.StopName)
    Move-Item -LiteralPath $temp -Destination $signal -Force
    if (!$existing.Process.WaitForExit(45000)) { throw "CareerConnect has not stopped yet. See $stdout for the shutdown status." }
    Write-Host 'CareerConnect stopped. MySQL remains running.'
}

$mutex = [Threading.Mutex]::new($false, 'Local\CareerConnect-Desktop-8080')
$acquired = $false
try {
    try { $acquired = $mutex.WaitOne([TimeSpan]::FromSeconds(110)) }
    catch [Threading.AbandonedMutexException] { $acquired = $true }
    if (!$acquired) { throw 'Another CareerConnect launch or shutdown is still in progress.' }
    if ($Action -eq 'Start') { Start-CareerConnect } else { Stop-CareerConnect }
} catch {
    Write-Host ("CareerConnect: " + $_.Exception.Message) -ForegroundColor Red
    exit 1
} finally {
    if ($acquired) { $mutex.ReleaseMutex() }
    $mutex.Dispose()
}
