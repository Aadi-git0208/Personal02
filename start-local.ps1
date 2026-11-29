# Starts the Windows development stack using the existing local MySQL server.
$ErrorActionPreference = 'Stop'

function Read-EnvFile($Path) {
    $settings = @{}
    if (Test-Path -LiteralPath $Path) {
        foreach ($line in Get-Content -LiteralPath $Path) {
            if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)$') {
                $key = $Matches[1]
                $value = $Matches[2].Trim()
                if ($value -match '^("|'')(.*)\1$') { $value = $Matches[2] }
                $settings[$key] = $value
            }
        }
    }
    $settings
}

function Start-JavaService($Service, $Build, $ExtraArguments = @()) {
    $arguments = @('-Xms32m', '-Xmx384m', '-jar', $Build.Jar,
        "--server.port=$($Service.Port)", '--server.address=127.0.0.1') + $ExtraArguments
    $process = Start-Process -FilePath $java -ArgumentList $arguments -WorkingDirectory $Build.Directory `
        -WindowStyle Hidden -PassThru -RedirectStandardOutput "$runPath/$($Service.Name).log" `
        -RedirectStandardError "$runPath/$($Service.Name).err.log"
    $started.Add($process)
    $Service.Process = $process
}

function Wait-Service($Service, $Path, $Address = '127.0.0.1', [switch]$Quiet) {
    $url = "http://${Address}:$($Service.Port)$Path"
    $deadline = (Get-Date).AddMinutes(3)
    do {
        if ($Service.Process -and $Service.Process.HasExited) {
            throw "$($Service.Name) exited. See $runPath/$($Service.Name).log and .err.log."
        }
        try {
            $response = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 3
            if ($response.StatusCode -eq 200) {
                if ($Quiet) { return }
                if ($Service.Process) {
                    Write-Host "$($Service.Name) ready on port $($Service.Port) (PID $($Service.Process.Id))"
                } else {
                    Write-Host "Using existing $($Service.Name) on port $($Service.Port)"
                }
                return
            }
        } catch {
            $lastError = $_.Exception.Message
        }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    throw "$($Service.Name) did not become ready at $url. $lastError See $runPath/$($Service.Name).log and .err.log."
}

$backend = Join-Path $PSScriptRoot 'Backend'
$frontend = Join-Path $PSScriptRoot 'Frontend'
$settings = Read-EnvFile (Join-Path $backend '.env')
if (-not $settings.PHARMACY_INTERNAL_TOKEN) {
    $settings.PHARMACY_INTERNAL_TOKEN = (Read-EnvFile (Join-Path $PSScriptRoot '.env')).PHARMACY_INTERNAL_TOKEN
}
$previous = @{}
$started = New-Object 'System.Collections.Generic.List[System.Diagnostics.Process]'

try {
    foreach ($key in $settings.Keys) {
        $existing = [Environment]::GetEnvironmentVariable($key, 'Process')
        if ($null -eq $existing -and -not [string]::IsNullOrEmpty($settings[$key])) {
            $previous[$key] = $existing
            [Environment]::SetEnvironmentVariable($key, $settings[$key], 'Process')
        }
    }
    foreach ($key in 'DB_PASSWORD', 'JWT_SECRET', 'PHARMACY_INTERNAL_TOKEN') {
        if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($key, 'Process'))) {
            throw "Set $key in Backend/.env using Backend/.env.example as a template."
        }
    }
    if ([Text.Encoding]::UTF8.GetByteCount($env:JWT_SECRET) -lt 32) { throw 'JWT_SECRET must be at least 32 bytes.' }

    $java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else { (Get-Command java.exe).Source }
    $maven = (Get-Command mvn.cmd).Source
    $node = (Get-Command node.exe).Source
    $discovery = @{ Name = 'discovery'; Port = 8761; Module = 'medicurex-discovery' }
    $gateway = @{ Name = 'gateway'; Port = 8080; Module = 'medicurex-gateway' }
    $web = @{ Name = 'frontend'; Port = 5173 }
    $services = @(
        @{ Name = 'auth'; Port = 8071; Module = '.' }
        @{ Name = 'profile-1'; Port = 8081; Module = 'medicurex-profile' }
        @{ Name = 'profile-2'; Port = 8082; Module = 'medicurex-profile' }
        @{ Name = 'appointment'; Port = 8083; Module = 'medicurex-appointment' }
        @{ Name = 'chat'; Port = 8084; Module = 'medicurex-chat' }
        @{ Name = 'prescription'; Port = 8085; Module = 'medicurex-prescription' }
        @{ Name = 'pharmacy'; Port = 8086; Module = 'medicurex-pharmacy' }
        @{ Name = 'order'; Port = 8087; Module = 'medicurex-order' }
    )
    foreach ($service in (@($discovery) + $services + @($gateway, $web))) {
        $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, $service.Port)
        try { $listener.Start() }
        catch {
            $portError = "Port $($service.Port) for $($service.Name) is already in use or reserved."
            if ($service.Name -notin 'discovery', 'gateway') { throw $portError }
            try {
                $registry = Invoke-RestMethod 'http://127.0.0.1:8761/eureka/apps' -Headers @{ Accept = 'application/json' } -TimeoutSec 3
                $health = Invoke-RestMethod "http://127.0.0.1:$($service.Port)/actuator/health" -TimeoutSec 3
            } catch { throw $portError }
            if ($null -eq $registry.applications -or $health.status -ne 'UP') { throw $portError }
            if ($service.Name -eq 'gateway') {
                $registration = $registry.applications.application | Where-Object name -eq 'MEDICUREX-GATEWAY'
                if ('medicurex-gateway:8080' -notin $registration.instance.instanceId) { throw $portError }
            }
            $service.Reuse = $true
        }
        finally { $listener.Stop() }
    }

    $runPath = Join-Path $PSScriptRoot ('.local-services/' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
    $null = New-Item -ItemType Directory -Path $runPath
    Write-Host "Build and service logs are in $runPath"
    $builds = @{}
    foreach ($service in (@($discovery) + $services + @($gateway))) {
        if ($service.Reuse -or $builds.ContainsKey($service.Module)) { continue }
        $source = Join-Path $backend $service.Module
        $buildPath = Join-Path $runPath "$($service.Name)-build"
        $null = New-Item -ItemType Directory -Path $buildPath
        Copy-Item -LiteralPath (Join-Path $source 'pom.xml') -Destination $buildPath
        Copy-Item -LiteralPath (Join-Path $source 'src') -Destination $buildPath -Recurse
        Write-Host "Building $($service.Name)"
        $buildLog = Join-Path $runPath "$($service.Name)-build.log"
        & $maven -B -f (Join-Path $buildPath 'pom.xml') '-Dmaven.test.skip=true' -l $buildLog package
        if ($LASTEXITCODE -ne 0) { throw "Build failed for $($service.Name). See $buildLog." }
        $jar = @(Get-ChildItem -LiteralPath (Join-Path $buildPath 'target') -Filter '*-SNAPSHOT.jar')
        if ($jar.Count -ne 1) { throw "Expected one executable jar in $buildPath/target." }
        $builds[$service.Module] = @{ Jar = $jar[0].Name; Directory = $jar[0].DirectoryName }
    }

    $vite = Join-Path $frontend 'node_modules/vite/bin/vite.js'
    if (-not (Test-Path -LiteralPath $vite)) {
        & npm.cmd --prefix $frontend install
        if ($LASTEXITCODE -ne 0) { throw 'Frontend dependency installation failed.' }
    }

    if (-not $discovery.Reuse) { Start-JavaService $discovery $builds[$discovery.Module] }
    Wait-Service $discovery '/actuator/health'
    foreach ($service in $services) {
        $extraArguments = @()
        if ($service.Module -eq 'medicurex-profile') { $extraArguments += '--app.instance-diagnostics.enabled=true' }
        Start-JavaService $service $builds[$service.Module] $extraArguments
    }
    foreach ($service in $services) { Wait-Service $service '/actuator/health' }
    if (-not $gateway.Reuse) { Start-JavaService $gateway $builds[$gateway.Module] }
    Wait-Service $gateway '/api/profiles/doctor/directory'
    $web.Process = Start-Process -FilePath $node -ArgumentList 'node_modules/vite/bin/vite.js --host 127.0.0.1 --strictPort' `
        -WorkingDirectory $frontend -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput "$runPath/frontend.log" -RedirectStandardError "$runPath/frontend.err.log"
    $started.Add($web.Process)
    Wait-Service $web '/api/profiles/doctor/directory' -Address localhost -Quiet
    Wait-Service $web '/' -Address localhost
    Write-Host 'MediCurex is running at http://localhost:5173'
} catch {
    foreach ($process in $started) {
        if (-not $process.HasExited) { Stop-Process -InputObject $process -ErrorAction SilentlyContinue }
    }
    throw
} finally {
    foreach ($key in $previous.Keys) { [Environment]::SetEnvironmentVariable($key, $previous[$key], 'Process') }
}
