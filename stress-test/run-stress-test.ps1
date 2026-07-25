# run-stress-test.ps1 — Orchestrates the full stress test suite
# Usage: .\run-stress-test.ps1 [-Scenario <name>] [-All]
#   -Scenario: Run a single scenario (smoke, load, stress, spike, endurance)
#   -All: Run all scenarios sequentially

param(
    [ValidateSet("smoke", "load", "stress", "spike", "endurance")]
    [string]$Scenario = "",
    [switch]$All
)

$ErrorActionPreference = "Continue"

$ORDER_URL        = "http://localhost:8081"
$INVENTORY_URL    = "http://localhost:8082"
$PAYMENT_URL      = "http://localhost:8083"
$NOTIFICATION_URL = "http://localhost:8084"

$SCRIPT_DIR = Split-Path -Parent $MyInvocation.MyCommand.Path
$K6_SCRIPT  = Join-Path $SCRIPT_DIR "k6-stress-test.js"

# ─── Banner ───────────────────────────────────────────────────────────────────
Write-Host ""
Write-Host "  ╔══════════════════════════════════════════════════════╗" -ForegroundColor Magenta
Write-Host "  ║  Event-Driven Orders — Performance Stress Test      ║" -ForegroundColor Magenta
Write-Host "  ║  Microservices | Kafka | MongoDB | Saga Pattern     ║" -ForegroundColor Magenta
Write-Host "  ╚══════════════════════════════════════════════════════╝" -ForegroundColor Magenta
Write-Host ""

# ─── Step 1: Health Checks ────────────────────────────────────────────────────
Write-Host "=== Step 1: Health Checks ===" -ForegroundColor Cyan

$services = @(
    @{ Name = "order-service";        Url = "$ORDER_URL/actuator/health" },
    @{ Name = "inventory-service";    Url = "$INVENTORY_URL/actuator/health" },
    @{ Name = "payment-service";      Url = "$PAYMENT_URL/actuator/health" },
    @{ Name = "notification-service"; Url = "$NOTIFICATION_URL/actuator/health" }
)

$allHealthy = $true
foreach ($svc in $services) {
    try {
        $health = Invoke-RestMethod -Uri $svc.Url -Method Get -TimeoutSec 5 -ErrorAction Stop
        $status = if ($health.status) { $health.status } else { "UNKNOWN" }
        if ($status -eq "UP") {
            Write-Host "  [UP] $($svc.Name)" -ForegroundColor Green
        } else {
            Write-Host "  [WARN] $($svc.Name) — status: $status" -ForegroundColor Yellow
        }
    }
    catch {
        Write-Host "  [DOWN] $($svc.Name) — $($_.Exception.Message)" -ForegroundColor Red
        $allHealthy = $false
    }
}

if (-not $allHealthy) {
    Write-Host "`n[ERROR] Not all services are healthy. Please start services first:" -ForegroundColor Red
    Write-Host "  docker-compose up -d" -ForegroundColor Yellow
    Write-Host "  (wait ~30 seconds for services to initialize)`n" -ForegroundColor Yellow
    exit 1
}

Write-Host "  All services healthy!`n" -ForegroundColor Green

# ─── Step 2: Verify k6 is installed ──────────────────────────────────────────
Write-Host "=== Step 2: Checking k6 ===" -ForegroundColor Cyan
try {
    $k6Version = & k6 version 2>&1
    Write-Host "  [OK] $k6Version`n" -ForegroundColor Green
}
catch {
    Write-Host "  [ERROR] k6 is not installed. Install with:" -ForegroundColor Red
    Write-Host "  winget install Grafana.k6" -ForegroundColor Yellow
    exit 1
}

# ─── Step 3: Seed Inventory ──────────────────────────────────────────────────
Write-Host "=== Step 3: Seeding Inventory ===" -ForegroundColor Cyan
& powershell -File (Join-Path $SCRIPT_DIR "seed-inventory.ps1") -InventoryUrl $INVENTORY_URL -Quantity 100000

# ─── Step 4: Run Scenarios ────────────────────────────────────────────────────
$scenarios = @()
if ($All) {
    $scenarios = @("smoke", "load", "stress", "spike", "endurance")
} elseif ($Scenario -ne "") {
    $scenarios = @($Scenario)
} else {
    # Default: run smoke + load + stress
    $scenarios = @("smoke", "load", "stress")
}

$results = @{}
$scenarioNum = 0

foreach ($sc in $scenarios) {
    $scenarioNum++
    Write-Host "`n=== Step 4.$scenarioNum Running '$sc' scenario ===" -ForegroundColor Cyan
    Write-Host "  Starting at $(Get-Date -Format 'HH:mm:ss')..." -ForegroundColor Gray

    $env:SCENARIO = $sc

    # Run k6 and capture output
    Push-Location $SCRIPT_DIR
    & k6 run `
        --env SCENARIO=$sc `
        --env ORDER_URL=$ORDER_URL `
        --env INVENTORY_URL=$INVENTORY_URL `
        --env PAYMENT_URL=$PAYMENT_URL `
        --env NOTIFICATION_URL=$NOTIFICATION_URL `
        $K6_SCRIPT 2>&1 | Tee-Object -Variable k6Output

    $exitCode = $LASTEXITCODE
    Pop-Location

    $results[$sc] = @{
        ExitCode = $exitCode
        Output = ($k6Output -join "`n")
        ResultsFile = Join-Path $SCRIPT_DIR "results-$sc.json"
    }

    if ($exitCode -eq 0) {
        Write-Host "`n  [PASS] '$sc' scenario completed successfully" -ForegroundColor Green
    } else {
        Write-Host "`n  [WARN] '$sc' scenario completed with threshold violations (exit code: $exitCode)" -ForegroundColor Yellow
    }

    # Re-seed inventory between scenarios to reset stock levels
    if ($sc -ne $scenarios[-1]) {
        Write-Host "`n  Reseeding inventory for next scenario..." -ForegroundColor Gray
        & powershell -File (Join-Path $SCRIPT_DIR "seed-inventory.ps1") -InventoryUrl $INVENTORY_URL -Quantity 100000 | Out-Null
    }
}

# ─── Step 5: Summary ─────────────────────────────────────────────────────────
Write-Host "`n"
Write-Host "  ╔══════════════════════════════════════════════════════╗" -ForegroundColor Magenta
Write-Host "  ║            STRESS TEST COMPLETE                     ║" -ForegroundColor Magenta
Write-Host "  ╚══════════════════════════════════════════════════════╝" -ForegroundColor Magenta
Write-Host ""

Write-Host "=== Results Summary ===" -ForegroundColor Cyan
foreach ($sc in $scenarios) {
    $r = $results[$sc]
    $statusIcon = if ($r.ExitCode -eq 0) { "[PASS]" } else { "[WARN]" }
    $statusColor = if ($r.ExitCode -eq 0) { "Green" } else { "Yellow" }
    $jsonExists = Test-Path $r.ResultsFile
    $jsonStatus = if ($jsonExists) { "saved" } else { "not found" }

    Write-Host "  $statusIcon $sc — JSON: $jsonStatus" -ForegroundColor $statusColor
}

Write-Host "`nJSON results saved in: $SCRIPT_DIR" -ForegroundColor White
Write-Host "Run generate-report.ps1 to create the performance report.`n" -ForegroundColor White
