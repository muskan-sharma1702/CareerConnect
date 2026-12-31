param(
    [string]$BaseUrl = 'http://localhost:8080',
    [string]$Chrome = "$env:ProgramFiles\Google\Chrome\Application\chrome.exe",
    [int]$DebugPort = 9227,
    [string]$StudentEmail,
    [string]$RecruiterEmail,
    [long]$AdminCase
)
$ErrorActionPreference = 'Stop'
if (!(Test-Path -LiteralPath $Chrome)) { throw 'Supply a Chrome or Edge executable with -Chrome.' }
$profile = Join-Path ([IO.Path]::GetTempPath()) ('careerconnect-browser-' + [guid]::NewGuid().ToString('N'))
$chromeArgs = @('--headless=new','--no-first-run','--disable-gpu', "--remote-debugging-port=$DebugPort",
    ('--user-data-dir="' + $profile + '"'), 'about:blank')
if ($AdminCase) { $chromeArgs += @('--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream') }
$browser = Start-Process -FilePath $Chrome -ArgumentList $chromeArgs -WindowStyle Hidden -PassThru
$socket = [Net.WebSockets.ClientWebSocket]::new()
$script:messageId = 0

function Invoke-DevTools([string]$Method, [hashtable]$Options = @{}) {
    $id = ++$script:messageId
    $json = ConvertTo-Json @{id=$id; method=$Method; params=$Options} -Depth 10 -Compress
    $bytes = [Text.Encoding]::UTF8.GetBytes($json)
    $limit = [Threading.CancellationTokenSource]::new([TimeSpan]::FromSeconds(12))
    try {
        $socket.SendAsync([ArraySegment[byte]]::new($bytes), [Net.WebSockets.WebSocketMessageType]::Text, $true, $limit.Token).GetAwaiter().GetResult()
        do {
            $buffer = New-Object byte[] 32768
            $stream = [IO.MemoryStream]::new()
            do {
                $read = $socket.ReceiveAsync([ArraySegment[byte]]::new($buffer), $limit.Token).GetAwaiter().GetResult()
                $stream.Write($buffer, 0, $read.Count)
            } until ($read.EndOfMessage)
            $reply = [Text.Encoding]::UTF8.GetString($stream.ToArray()) | ConvertFrom-Json
            $stream.Dispose()
        } until ($reply.id -eq $id)
        if ($reply.error) { throw $reply.error.message }
        return $reply.result
    } finally {
        $limit.Dispose()
    }
}

function Read-Page([string]$Expression) {
    $evaluation = Invoke-DevTools 'Runtime.evaluate' @{expression=$Expression; returnByValue=$true; awaitPromise=$true}
    if ($evaluation.exceptionDetails) { throw ('Browser script failed: ' + $evaluation.exceptionDetails.text) }
    return $evaluation.result.value
}

function Wait-Page([string]$Expression) {
    for ($attempt = 0; $attempt -lt 32; $attempt++) {
        try { if (Read-Page $Expression) { return } } catch { if ($attempt -eq 31) { throw } }
        Start-Sleep -Milliseconds 250
    }
    throw "Timed out waiting for browser condition: $Expression"
}

function Assert-NoOverflow {
    if (!(Read-Page 'document.documentElement.scrollWidth <= innerWidth + 1')) { throw 'Page has horizontal overflow.' }
}

function Set-Viewport([int]$Width, [int]$Height, [bool]$Mobile) {
    Invoke-DevTools 'Emulation.setDeviceMetricsOverride' @{width=$Width; height=$Height; deviceScaleFactor=1; mobile=$Mobile} | Out-Null
}

function Sign-In([string]$Email, [string]$Password, [string]$Role) {
    if (!$Password) { throw "Set the browser test password for $Role in the process environment." }
    $emailLiteral = ConvertTo-Json -InputObject $Email -Compress
    $passwordLiteral = ConvertTo-Json -InputObject $Password -Compress
    Invoke-DevTools 'Page.navigate' @{url="$BaseUrl/login.html"} | Out-Null
    Wait-Page 'location.pathname === "/login.html" && !!document.querySelector("[name=email]")'
    Read-Page "document.querySelector('[name=email]').value=$emailLiteral; document.querySelector('[name=password]').value=$passwordLiteral; document.querySelector('form').requestSubmit(); true" | Out-Null
    $headingCheck = if ($Role -eq 'Student') { 'document.querySelector(".student-hero h1")' } else { 'document.querySelector("h1")?.textContent === "Overview"' }
    if ($Role -eq 'Admin') { $headingCheck = 'document.querySelector("h1")?.textContent === "Administration overview"' }
    $roleCheck = if ($Role -eq 'Recruiter') { 'document.body.classList.contains("recruiter-workspace")' } else {
        "document.querySelector('#role-label')?.textContent === '" + $Role + " workspace'"
    }
    Wait-Page ("location.pathname === '/dashboard.html' && (" + $roleCheck + ") && (" + $headingCheck + ")")
    Assert-NoOverflow
}

function Sign-Out {
    Read-Page 'document.querySelector("#logout").click(); true' | Out-Null
    Wait-Page 'location.pathname === "/login.html"'
}

try {
    $tab = $null
    for ($attempt = 0; $attempt -lt 30 -and !$tab; $attempt++) {
        try {
            $tabs = Invoke-RestMethod "http://127.0.0.1:$DebugPort/json/list" -TimeoutSec 2
            $tab = $tabs | Where-Object type -eq 'page' | Select-Object -First 1
        } catch {
            if ($browser.HasExited) { throw 'Chrome closed before DevTools became available.' }
        }
        if (!$tab) { Start-Sleep -Milliseconds 300 }
    }
    if (!$tab) { throw 'Chrome DevTools did not start.' }
    $socket.ConnectAsync([uri]$tab.webSocketDebuggerUrl, [Threading.CancellationToken]::None).GetAwaiter().GetResult()
    Invoke-DevTools 'Page.enable' | Out-Null
    Invoke-DevTools 'Runtime.enable' | Out-Null
    Set-Viewport 1440 900 $false
    Invoke-DevTools 'Page.navigate' @{url="$BaseUrl/"} | Out-Null
    Wait-Page 'document.querySelector("#featured .job-card, #featured .empty") && document.querySelector(".product-window")'
    Wait-Page 'document.querySelector("[data-stat=openJobs]")?.textContent !== "—" && !!document.querySelector("footer a[href=\"/achievements.html\"]")'
    Assert-NoOverflow
    Set-Viewport 768 950 $true
    Assert-NoOverflow
    Set-Viewport 390 840 $true
    Assert-NoOverflow
    Read-Page 'document.querySelector("#opportunity-search input[name=title]").value = "no-matching-opening-90431"; document.querySelector("#opportunity-search").requestSubmit(); true' | Out-Null
    Wait-Page 'document.querySelector("#featured .empty")?.textContent.includes("match")'
    Read-Page 'document.querySelector("footer a[href=\"/achievements.html\"]").click(); true' | Out-Null
    Wait-Page 'location.pathname === "/achievements.html" && document.querySelectorAll(".story-card").length === 5'
    Assert-NoOverflow
    Read-Page 'document.querySelector("footer a[href=\"/support.html#contact\"]").click(); true' | Out-Null
    Wait-Page 'location.pathname === "/support.html" && location.hash === "#contact" && !!document.querySelector("#contact a[href=\"/login.html?next=support\"]")'
    Set-Viewport 1440 900 $false
    $notFound = Invoke-DevTools 'Page.navigate' @{url="$BaseUrl/unknown-page"}
    Wait-Page 'document.querySelector("h1")?.textContent === "Page not found"'

    if ($StudentEmail) {
        Set-Viewport 390 840 $true
        Sign-In $StudentEmail $env:CC_TEST_STUDENT_PASSWORD 'Student'
        Wait-Page 'document.querySelectorAll(".student-overview .student-widget").length === 5 && document.querySelectorAll(".stage-row").length === 6'
        Assert-NoOverflow
        Set-Viewport 768 950 $true
        Assert-NoOverflow
        Set-Viewport 1440 900 $false
        Assert-NoOverflow
        Set-Viewport 390 840 $true
        Read-Page 'document.querySelector("#student-notifications").click(); true' | Out-Null
        Wait-Page 'document.querySelector("dialog[open] h2")?.textContent === "Notifications"'
        Read-Page 'document.querySelector("dialog [data-dismiss]").click(); true' | Out-Null
        Read-Page 'location.hash="profile/resume"; true' | Out-Null
        Wait-Page 'document.querySelector("#resume input[type=file]")'
        Assert-NoOverflow
        Read-Page 'document.querySelector("#menu-toggle").click(); document.querySelector("a[href=\"#jobs\"]").click(); true' | Out-Null
        Wait-Page 'document.querySelector("h1")?.textContent === "Explore jobs" && !!document.querySelector("[data-results] .job-card, [data-results] .empty")'
        Assert-NoOverflow
        Read-Page 'location.hash="interviews"; true' | Out-Null
        Wait-Page 'document.querySelector("h1")?.textContent === "Interview schedule"'
        Sign-Out
    }
    if ($RecruiterEmail) {
        Set-Viewport 768 950 $true
        Sign-In $RecruiterEmail $env:CC_TEST_RECRUITER_PASSWORD 'Recruiter'
        Wait-Page 'document.querySelectorAll(".recruitment-stat").length === 7 && document.querySelector("[data-recruiter-search]")'
        Assert-NoOverflow
        Set-Viewport 1440 900 $false
        Assert-NoOverflow
        Read-Page 'location.hash="candidates"; true' | Out-Null
        Wait-Page 'document.querySelector("h1")?.textContent === "All candidates" && document.querySelector(".recruitment-table tbody tr")'
        Assert-NoOverflow
        Read-Page 'location.hash="pipeline"; true' | Out-Null
        Wait-Page 'document.querySelectorAll(".pipeline-lane").length === 6'
        Read-Page 'location.hash="screening"; true' | Out-Null
        Wait-Page 'document.querySelector("[data-screen-job]") && document.querySelector("[data-compare]")'
        Read-Page 'location.hash="messages"; true' | Out-Null
        Wait-Page 'document.querySelector("h1")?.textContent === "Messages" && document.querySelector(".message-thread")'
        Read-Page 'location.hash="payments"; true' | Out-Null
        Wait-Page 'document.querySelector("h1")?.textContent === "Payments and verification" && document.querySelector("a[href$=\"/receipt\"]")'
        Read-Page 'location.hash="analytics"; true' | Out-Null
        Wait-Page 'document.querySelector("[data-period]") && !!document.querySelector(".region-map")'
        Read-Page 'const choice=document.querySelector("[data-period]"); choice.value="WEEK"; choice.dispatchEvent(new Event("change")); true' | Out-Null
        Wait-Page 'document.querySelector("[data-trend] progress")'
        Set-Viewport 390 840 $true
        Assert-NoOverflow
        Read-Page 'location.hash="jobs"; true' | Out-Null
        Wait-Page 'document.querySelector("h1")?.textContent === "My jobs" && !!document.querySelector(".job-card")'
        Read-Page 'document.querySelector("[data-action=create]").click(); true' | Out-Null
        Wait-Page 'document.querySelector("dialog[open] input[name=title]")'
        Assert-NoOverflow
        if ($AdminCase) {
            Read-Page ('document.querySelector("dialog [data-dismiss]").click(); location.hash="verification-center/'+$AdminCase+'"; true') | Out-Null
            Wait-Page 'document.querySelector("[data-action=record]")'
            Read-Page 'document.querySelector("[data-action=record]").click(); document.querySelector("[data-consent]").click(); document.querySelector("[data-action=record-start]").click(); true' | Out-Null
            Wait-Page 'document.querySelector("[data-record-status]")?.textContent.includes("2 seconds")'
            Read-Page 'document.querySelector("[data-action=record-stop]").click(); true' | Out-Null
            Wait-Page 'document.querySelector("[data-action=record-upload]") && !document.querySelector("[data-action=record-upload]").hidden'
            Read-Page 'document.querySelector("[data-action=record-upload]").click(); true' | Out-Null
            Wait-Page 'document.body.textContent.includes("Optional recruiter video evidence")'
        }
        Sign-Out
    }
    if ($env:ADMIN_EMAIL -and $env:ADMIN_PASSWORD) {
        Set-Viewport 1440 900 $false
        Sign-In $env:ADMIN_EMAIL $env:ADMIN_PASSWORD 'Admin'
        if ($AdminCase) {
            Read-Page ('location.hash="verification/'+$AdminCase+'"; true') | Out-Null
            Wait-Page 'document.querySelector("h1")?.textContent.startsWith("Verification case") && !!document.querySelector("[data-action=play]")'
            Read-Page 'document.querySelector("[data-action=play]").click(); true' | Out-Null
            Wait-Page 'document.querySelector("dialog video")?.readyState >= 1'
            Read-Page 'document.querySelector("dialog [data-dismiss]").click(); location.hash="analytics"; true' | Out-Null
            Wait-Page 'document.querySelector("h1")?.textContent === "Reports and analytics" && !!document.querySelector("a[href*=\"export/pdf\"]")'
            Set-Viewport 768 950 $true
            Assert-NoOverflow
            Set-Viewport 390 840 $true
            Assert-NoOverflow
        } else {
            Read-Page 'location.hash="jobs"; true' | Out-Null
            Wait-Page 'document.querySelector("h1")?.textContent === "Job management" && !!document.querySelector("[data-filter-form]")'
            Assert-NoOverflow
            Read-Page 'location.hash="pending"; true' | Out-Null
            Wait-Page 'document.querySelector("h1")?.textContent === "Pending approvals"'
        }
        Sign-Out
    }
    Write-Output 'Chrome UI checks passed at 1440, 768 and 390 CSS pixels.'
} finally {
    $socket.Dispose()
    if (!$browser.HasExited) { Stop-Process -Id $browser.Id }
}
