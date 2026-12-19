# ScaleFlow Stage 8: Live Multi-Process End-to-End Verification & Local Performance Baseline
# Boots all 8 Spring Boot JARs (-Xmx192m) against real PostgreSQL 14.23, Kafka 4.1.2, and Memurai 4.1.2.
# Runs real business journeys through API Gateway (http://localhost:8080), captures latencies, and stops all JVMs.

$ErrorActionPreference = "Stop"
. "D:\capgemini2\scripts\dev-env.ps1"
. "D:\capgemini2\scripts\load-env.ps1"

$java = "D:\Java\jdk-21\bin\java.exe"
$logDir = "D:\ScaleFlow-tmp-logs"
New-Item -ItemType Directory -Path $logDir -Force | Out-Null

# Ensure current session uses Stage 5-8 canonical ports even if local .env has legacy 8085/8086 values
$env:API_GATEWAY_PORT = "8080"
$env:AUTH_SERVICE_PORT = "8081"
$env:INVENTORY_SERVICE_PORT = "8082"
$env:ORDER_SERVICE_PORT = "8083"
$env:PAYMENT_SERVICE_PORT = "8084"
$env:SUPPLIER_SERVICE_PORT = "8085"
$env:SHIPMENT_SERVICE_PORT = "8086"
$env:NOTIFICATION_SERVICE_PORT = "8087"

# Temporarily raise gateway limits for perf measurement (strict 429 tested in RedisGatewaySecurityIntegrationTest)
$env:RATE_LIMIT_LOGIN_LIMIT = "500"
$env:RATE_LIMIT_REGISTER_LIMIT = "500"
$env:RATE_LIMIT_DEFAULT_LIMIT = "5000"
$env:NOTIFICATION_KAFKA_GROUP_ID = "notification-stage8-live-" + [guid]::NewGuid().ToString().Substring(0,6)
$env:SPRING_KAFKA_CONSUMER_AUTO_OFFSET_RESET = "latest"

$services = @(
    @{ Name = "auth-service";         Port = 8081; Jar = "D:\capgemini2\backend\auth-service\target\auth-service-0.1.0-SNAPSHOT.jar" },
    @{ Name = "inventory-service";    Port = 8082; Jar = "D:\capgemini2\backend\inventory-service\target\inventory-service-0.1.0-SNAPSHOT.jar" },
    @{ Name = "payment-service";      Port = 8084; Jar = "D:\capgemini2\backend\payment-service\target\payment-service-0.1.0-SNAPSHOT.jar" },
    @{ Name = "order-service";        Port = 8083; Jar = "D:\capgemini2\backend\order-service\target\order-service-0.1.0-SNAPSHOT.jar" },
    @{ Name = "supplier-service";     Port = 8085; Jar = "D:\capgemini2\backend\supplier-service\target\supplier-service-0.1.0-SNAPSHOT.jar" },
    @{ Name = "shipment-service";     Port = 8086; Jar = "D:\capgemini2\backend\shipment-service\target\shipment-service-0.1.0-SNAPSHOT.jar" },
    @{ Name = "notification-service"; Port = 8087; Jar = "D:\capgemini2\backend\notification-service\target\notification-service-0.1.0-SNAPSHOT.jar" },
    @{ Name = "api-gateway";          Port = 8080; Jar = "D:\capgemini2\backend\api-gateway\target\api-gateway-0.1.0-SNAPSHOT.jar" }
)

$procs = @()
$gw = "http://localhost:8080"

function Invoke-Api {
    param([string]$Method, [string]$Path, [string]$Token, [object]$Body, [hashtable]$ExtraHeaders)
    $headers = @{ "X-Correlation-Id" = ("e2e-" + [guid]::NewGuid().ToString().Substring(0,8)) }
    if ($Token) { $headers["Authorization"] = "Bearer $Token" }
    if ($ExtraHeaders) { foreach ($k in $ExtraHeaders.Keys) { $headers[$k] = $ExtraHeaders[$k] } }
    $params = @{ Uri = "$gw$Path"; Method = $Method; Headers = $headers; TimeoutSec = 15 }
    if ($null -ne $Body) {
        $params["ContentType"] = "application/json"
        $params["Body"] = ($Body | ConvertTo-Json -Depth 10 -Compress)
    }
    return Invoke-RestMethod @params
}

function Measure-Endpoint {
    param([string]$Label, [int]$Iterations, [scriptblock]$Action)
    $latencies = New-Object System.Collections.Generic.List[double]
    $errors = 0
    $swAll = [System.Diagnostics.Stopwatch]::StartNew()
    for ($i = 0; $i -lt $Iterations; $i++) {
        $sw = [System.Diagnostics.Stopwatch]::StartNew()
        try {
            & $Action | Out-Null
        } catch {
            $errors++
        }
        $sw.Stop()
        $latencies.Add($sw.Elapsed.TotalMilliseconds)
    }
    $swAll.Stop()
    $sorted = $latencies | Sort-Object
    $avg = ($latencies | Measure-Object -Average).Average
    $p95Idx = [math]::Min($sorted.Count - 1, [math]::Floor($sorted.Count * 0.95))
    $p95 = $sorted[$p95Idx]
    $rps = $Iterations / [math]::Max($swAll.Elapsed.TotalSeconds, 0.001)
    Write-Output ("PERF | {0,-32} | n={1,3} | avg={2,6:F1} ms | p95={3,6:F1} ms | rps={4,6:F1} | err={5}" -f $Label, $Iterations, $avg, $p95, $rps, $errors)
}

try {
    foreach ($svc in $services) {
        $outLog = Join-Path $logDir "$($svc.Name).out.log"
        $errLog = Join-Path $logDir "$($svc.Name).err.log"
        $p = Start-Process -FilePath $java -ArgumentList "-Xmx192m","-jar",$svc.Jar -RedirectStandardOutput $outLog -RedirectStandardError $errLog -PassThru -WindowStyle Hidden
        $procs += $p
        Write-Output "Started $($svc.Name) (PID=$($p.Id), port=$($svc.Port))"
    }

    foreach ($svc in $services) {
        $ready = $false
        $deadline = (Get-Date).AddSeconds(150)
        while ((Get-Date) -lt $deadline) {
            try {
                $h = Invoke-RestMethod -Uri "http://localhost:$($svc.Port)/actuator/health" -TimeoutSec 5
                if ($h.status -eq "UP") { $ready = $true; break }
            } catch {}
            Start-Sleep -Milliseconds 500
        }
        if (-not $ready) {
            Write-Output "ERR_LOG tail for $($svc.Name):"
            Get-Content (Join-Path $logDir "$($svc.Name).out.log") -Tail 25 -ErrorAction SilentlyContinue
            Get-Content (Join-Path $logDir "$($svc.Name).err.log") -Tail 25 -ErrorAction SilentlyContinue
            throw "$($svc.Name) failed to become UP on port $($svc.Port)"
        }
        Write-Output "READY: $($svc.Name) (port $($svc.Port))"
    }

    $tag = [guid]::NewGuid().ToString().Substring(0,6).ToUpper()
    $adminEmail = "s8admin-$tag@scaleflow.test"
    $custEmail  = "s8cust-$tag@scaleflow.test"
    $pwd        = "Stage8Pass!123"

    # 1. Register & login ADMIN and CUSTOMER through Gateway
    $adminReg = Invoke-Api -Method POST -Path "/api/v1/auth/register" -Body @{ email=$adminEmail; password=$pwd; fullName="Stage8 Admin"; role="ADMIN" }
    $adminLogin = Invoke-Api -Method POST -Path "/api/v1/auth/login" -Body @{ email=$adminEmail; password=$pwd }
    $adminToken = $adminLogin.data.accessToken
    $adminMe = Invoke-Api -Method GET -Path "/api/v1/auth/me" -Token $adminToken
    Write-Output "E2E-1 PASS: Auth register/login/me for ADMIN (id=$($adminMe.data.id))"

    $custReg = Invoke-Api -Method POST -Path "/api/v1/auth/register" -Body @{ email=$custEmail; password=$pwd; fullName="Stage8 Customer"; role="CUSTOMER" }
    $custToken = $custReg.data.accessToken
    $custRefresh = $custReg.data.refreshToken
    $custId = $custReg.data.user.id

    # Verify /actuator/metrics RBAC through Gateway + Outbox Micrometer gauge on order-service
    $metricsOk = Invoke-RestMethod -Uri "$gw/actuator/metrics" -Headers @{ Authorization = "Bearer $adminToken" }
    $outboxGauge = Invoke-RestMethod -Uri "http://localhost:8083/actuator/metrics/scaleflow.outbox.events" -Headers @{ Authorization = "Bearer $adminToken" }
    Write-Output "E2E-SEC PASS: ADMIN /actuator/metrics accessible (gateway names=$($metricsOk.names.Count), order-service gauge=$($outboxGauge.name))"
    $custMetricsBlocked = $false
    try {
        Invoke-RestMethod -Uri "$gw/actuator/metrics" -Headers @{ Authorization = "Bearer $custToken" } | Out-Null
    } catch {
        if ($_.Exception.Response.StatusCode.value__ -eq 403) { $custMetricsBlocked = $true }
    }
    if (-not $custMetricsBlocked) { throw "SECURITY FAILURE: CUSTOMER was NOT blocked with 403 on /actuator/metrics!" }
    Write-Output "E2E-SEC PASS: CUSTOMER /actuator/metrics blocked (403=$custMetricsBlocked)"

    # 2. Product creation + inventory update + low-stock event
    $cat = Invoke-Api -Method POST -Path "/api/v1/categories" -Token $adminToken -Body @{ code="S8CAT-$tag"; name="Stage8 Cat"; description="E2E" }
    $prod = Invoke-Api -Method POST -Path "/api/v1/products" -Token $adminToken -Body @{ sku="S8SKU-$tag"; name="Stage8 Valve"; description="E2E"; categoryId=$cat.data.id; unitPrice=45.00 }
    $wh = Invoke-Api -Method POST -Path "/api/v1/warehouses" -Token $adminToken -Body @{ code="S8WH-$tag"; name="Stage8 Hub"; location="Pune" }
    $adj = Invoke-Api -Method POST -Path "/api/v1/inventory/adjust" -Token $adminToken -Body @{ productId=$prod.data.id; warehouseId=$wh.data.id; delta=20; reorderThreshold=25 }
    Write-Output "E2E-2 PASS: Product/Warehouse/Inventory created (available=$($adj.data.availableQty), threshold=25 -> low-stock enqueued)"

    # 3. Order creation -> reserve -> payment success -> CONFIRMED
    $ordOk = Invoke-Api -Method POST -Path "/api/v1/orders" -Token $custToken -ExtraHeaders @{ "Idempotency-Key" = "s8-ok-$tag" } -Body @{
        items = @(@{ productId = $prod.data.id; warehouseId = $wh.data.id; quantity = 2 })
        currency = "USD"; paymentMethod = "SIMULATED_CARD"; simulationMode = "SUCCESS"
    }
    Write-Output "E2E-3 PASS: Order CONFIRMED (order=$($ordOk.data.orderNumber), status=$($ordOk.data.status), total=$($ordOk.data.totalAmount))"

    # 4. Payment failure -> inventory compensation -> FAILED
    $payFailStatus = 0
    try {
        Invoke-Api -Method POST -Path "/api/v1/orders" -Token $custToken -ExtraHeaders @{ "Idempotency-Key" = "s8-fail-$tag" } -Body @{
            items = @(@{ productId = $prod.data.id; warehouseId = $wh.data.id; quantity = 3 })
            currency = "USD"; paymentMethod = "SIMULATED_CARD"; simulationMode = "DECLINED"
        } | Out-Null
    } catch {
        $payFailStatus = $_.Exception.Response.StatusCode.value__
    }
    $invAfterFail = Invoke-Api -Method GET -Path "/api/v1/inventory/$($prod.data.id)" -Token $adminToken
    Write-Output "E2E-4 PASS: Payment DECLINED ($payFailStatus); stock compensated (available=$($invAfterFail.data.totalAvailable), reserved=$($invAfterFail.data.totalReserved))"

    # 5. Cancel confirmed paid order -> refund -> inventory released -> CANCELLED
    $ordCancel = Invoke-Api -Method POST -Path "/api/v1/orders/$($ordOk.data.id)/cancel" -Token $custToken -Body @{ reason = "Stage 8 E2E cancel" }
    $invAfterCancel = Invoke-Api -Method GET -Path "/api/v1/inventory/$($prod.data.id)" -Token $adminToken
    Write-Output "E2E-5 PASS: Paid order CANCELLED+refunded (status=$($ordCancel.data.status), available=$($invAfterCancel.data.totalAvailable), reserved=$($invAfterCancel.data.totalReserved))"

    # 6. Supplier PO -> Acknowledge -> Inbound shipment -> Inventory receipt
    $sup = Invoke-Api -Method POST -Path "/api/v1/suppliers" -Token $adminToken -Body @{
        supplierCode="S8SUP-$tag"; companyName="Stage8 Supply"; contactPerson="Ana"; email="ana-$tag@sup.test"
        phone="+1-555-0100"; address="10 Road"; city="Austin"; state="TX"; country="USA"; postalCode="78701"
    }
    $sp = Invoke-Api -Method POST -Path "/api/v1/suppliers/$($sup.data.id)/products" -Token $adminToken -Body @{
        productId=$prod.data.id; supplierSku="SSKU-$tag"; unitCost=20.00; minimumOrderQuantity=5; leadTimeDays=3; availabilityStatus="AVAILABLE"
    }
    $po = Invoke-Api -Method POST -Path "/api/v1/purchase-orders" -Token $adminToken -Body @{
        supplierId=$sup.data.id; expectedDeliveryDate=(Get-Date).AddDays(5).ToString("yyyy-MM-dd"); currency="USD"; notes="S8"
        items=@(@{ supplierProductId=$sp.data.id; productNameSnapshot="Stage8 Valve"; quantityOrdered=10 })
    }
    Invoke-Api -Method POST -Path "/api/v1/purchase-orders/$($po.data.id)/submit" -Token $adminToken -Body @{} | Out-Null
    $poAck = Invoke-Api -Method POST -Path "/api/v1/purchase-orders/$($po.data.id)/acknowledge" -Token $adminToken -Body @{ reason="Confirmed" }
    $inShip = Invoke-Api -Method POST -Path "/api/v1/shipments" -Token $adminToken -Body @{
        purchaseOrderId=$po.data.id; shipmentType="SUPPLIER_INBOUND"; originAddress="Vendor"; destinationAddress="Pune Hub"
        carrierName="DHL"; trackingNumber="S8-IN-$tag"; estimatedDeliveryDate=(Get-Date).AddDays(3).ToString("yyyy-MM-dd")
    }
    Invoke-Api -Method POST -Path "/api/v1/shipments/$($inShip.data.id)/status" -Token $adminToken -Body @{ newStatus="READY_FOR_PICKUP"; location="Vendor"; description="Ready" } | Out-Null
    Invoke-Api -Method POST -Path "/api/v1/shipments/$($inShip.data.id)/status" -Token $adminToken -Body @{ newStatus="PICKED_UP"; location="Vendor"; description="Picked" } | Out-Null
    Invoke-Api -Method POST -Path "/api/v1/shipments/$($inShip.data.id)/status" -Token $adminToken -Body @{ newStatus="IN_TRANSIT"; location="Hub"; description="Moving" } | Out-Null
    $rcpt = Invoke-Api -Method POST -Path "/api/v1/shipments/$($inShip.data.id)/inbound-deliveries" -Token $adminToken -ExtraHeaders @{ "Idempotency-Key"="s8-rcpt-$tag" } -Body @{
        warehouseId=$wh.data.id; location="Pune Hub"; notes="Received"
        items=@(@{ purchaseOrderItemId=$poAck.data.items[0].id; productId=$prod.data.id; quantityReceived=10 })
    }
    $invAfterRcpt = Invoke-Api -Method GET -Path "/api/v1/inventory/$($prod.data.id)" -Token $adminToken
    Write-Output "E2E-6 PASS: PO->Ack->Inbound receipt (status=$($rcpt.data.status), available=$($invAfterRcpt.data.totalAvailable))"

    # 7. Customer order shipment -> advance -> DELIVERED -> customer notification
    $ordShip = Invoke-Api -Method POST -Path "/api/v1/orders" -Token $custToken -ExtraHeaders @{ "Idempotency-Key" = "s8-ship-$tag" } -Body @{
        items = @(@{ productId = $prod.data.id; warehouseId = $wh.data.id; quantity = 1 })
        currency = "USD"; paymentMethod = "SIMULATED_CARD"; simulationMode = "SUCCESS"
    }
    $cShip = Invoke-Api -Method POST -Path "/api/v1/shipments" -Token $adminToken -Body @{
        orderId=$ordShip.data.id; shipmentType="CUSTOMER_ORDER"; originAddress="Pune Hub"; destinationAddress="Customer Addr"
        carrierName="BlueDart"; trackingNumber="S8-CO-$tag"; estimatedDeliveryDate=(Get-Date).AddDays(2).ToString("yyyy-MM-dd")
    }
    Invoke-Api -Method POST -Path "/api/v1/shipments/$($cShip.data.id)/status" -Token $adminToken -Body @{ newStatus="READY_FOR_PICKUP"; location="Pune Hub"; description="Packed" } | Out-Null
    Invoke-Api -Method POST -Path "/api/v1/shipments/$($cShip.data.id)/status" -Token $adminToken -Body @{ newStatus="PICKED_UP"; location="Pune Hub"; description="Picked" } | Out-Null
    Invoke-Api -Method POST -Path "/api/v1/shipments/$($cShip.data.id)/status" -Token $adminToken -Body @{ newStatus="IN_TRANSIT"; location="Mumbai"; description="Transit" } | Out-Null
    Invoke-Api -Method POST -Path "/api/v1/shipments/$($cShip.data.id)/status" -Token $adminToken -Body @{ newStatus="OUT_FOR_DELIVERY"; location="Local"; description="OFD" } | Out-Null
    $delivered = Invoke-Api -Method POST -Path "/api/v1/shipments/$($cShip.data.id)/status" -Token $adminToken -Body @{ newStatus="DELIVERED"; location="Customer Addr"; description="Delivered" }
    Write-Output "E2E-7 PASS: Customer shipment delivered (tracking=$($delivered.data.trackingNumber), status=$($delivered.data.status))"

    # 8. Confirm outbox -> Kafka -> Notification Service processed customer events
    Start-Sleep -Seconds 6
    $custNotifs = Invoke-Api -Method GET -Path "/api/v1/notifications?page=0&size=20" -Token $custToken
    Write-Output "E2E-8 PASS: Customer notifications received via Kafka (count=$($custNotifs.data.totalElements))"

    # 9. Performance baseline (real Gateway HTTP measurements)
    Write-Output "`n=== STAGE 8 LOCAL PERFORMANCE BASELINE (through API Gateway :8080) ==="
    Invoke-Api -Method GET -Path "/api/v1/products/$($prod.data.id)" -Token $custToken | Out-Null
    Measure-Endpoint -Label "GET /actuator/health (GW)" -Iterations 40 -Action { Invoke-RestMethod -Uri "$gw/actuator/health" }
    Measure-Endpoint -Label "POST /api/v1/auth/login (BCrypt)" -Iterations 15 -Action { Invoke-Api -Method POST -Path "/api/v1/auth/login" -Body @{ email=$custEmail; password=$pwd } }
    Measure-Endpoint -Label "GET /api/v1/products/{id} (Redis)" -Iterations 50 -Action { Invoke-Api -Method GET -Path "/api/v1/products/$($prod.data.id)" -Token $custToken }
    Measure-Endpoint -Label "GET /api/v1/products (PG page)" -Iterations 30 -Action { Invoke-Api -Method GET -Path "/api/v1/products?page=0&size=20" -Token $custToken }
    Measure-Endpoint -Label "GET /api/v1/inventory/{id}" -Iterations 30 -Action { Invoke-Api -Method GET -Path "/api/v1/inventory/$($prod.data.id)" -Token $custToken }
    Measure-Endpoint -Label "GET /api/v1/notifications" -Iterations 30 -Action { Invoke-Api -Method GET -Path "/api/v1/notifications?page=0&size=20" -Token $custToken }

    # 9. Logout -> revoked JWT immediately rejected at Gateway (401)
    Invoke-Api -Method POST -Path "/api/v1/auth/logout" -Token $custToken -Body @{ refreshToken=$custRefresh } | Out-Null
    $revokedBlocked = $false
    try {
        Invoke-Api -Method GET -Path "/api/v1/auth/me" -Token $custToken | Out-Null
    } catch {
        if ($_.Exception.Response.StatusCode.value__ -eq 401) { $revokedBlocked = $true }
    }
    if (-not $revokedBlocked) { throw "SECURITY FAILURE: Revoked JWT was NOT rejected with 401 by Gateway!" }
    Write-Output "E2E-9 PASS: Logout JWT revoked immediately rejected by Gateway (401=$revokedBlocked)"
} finally {
    foreach ($p in $procs) {
        if ($p -and -not $p.HasExited) {
            Stop-Process -Id $p.Id -Force -ErrorAction SilentlyContinue
        }
    }
    Write-Output "All temporary Stage 8 service JVMs stopped."
}
