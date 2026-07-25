# seed-inventory.ps1 — Seeds inventory-service with large stock quantities for stress testing

param(
    [string]$InventoryUrl = "http://localhost:8082",
    [int]$Quantity = 100000
)

Write-Host "`n=== Seeding Inventory for Stress Test ===" -ForegroundColor Cyan
Write-Host "Target: $InventoryUrl"
Write-Host "Quantity per item: $Quantity`n"

$stockItems = @(
    @{ sku = "LAPTOP-14";     name = "14 inch developer laptop"; availableQuantity = $Quantity },
    @{ sku = "KEYBOARD-MECH"; name = "Mechanical keyboard";      availableQuantity = $Quantity },
    @{ sku = "MOUSE-WL";      name = "Wireless mouse";           availableQuantity = $Quantity }
)

foreach ($item in $stockItems) {
    $body = $item | ConvertTo-Json
    try {
        $response = Invoke-RestMethod -Uri "$InventoryUrl/api/stock" `
            -Method Post `
            -ContentType "application/json" `
            -Body $body `
            -ErrorAction Stop

        Write-Host "[OK] Seeded $($item.sku) with $Quantity units" -ForegroundColor Green
    }
    catch {
        Write-Host "[FAIL] Failed to seed $($item.sku): $($_.Exception.Message)" -ForegroundColor Red
    }
}

# Verify seeded stock
Write-Host "`n--- Verifying Stock Levels ---" -ForegroundColor Yellow
try {
    $stock = Invoke-RestMethod -Uri "$InventoryUrl/api/stock" -Method Get -ErrorAction Stop
    foreach ($s in $stock) {
        Write-Host "  $($s.sku): $($s.availableQuantity) units" -ForegroundColor White
    }
    Write-Host "`n[OK] Inventory seeding complete!`n" -ForegroundColor Green
}
catch {
    Write-Host "[WARN] Could not verify stock: $($_.Exception.Message)" -ForegroundColor Yellow
}
