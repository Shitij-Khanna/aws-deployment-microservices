# End-to-end check of the running stack, entirely through the gateway (the same path the browser and the ALB use):
# search (Elasticsearch, Redis), the RabbitMQ feed, accounts and orders (PostgreSQL), service to service calls.
#
#   .\scripts\smoke-test.ps1                       (local stack)
#   .\scripts\smoke-test.ps1 -GatewayUrl http://<alb-dns> -HostHeader api.testwebsite.com   (later, on AWS)
param(
	[string]$GatewayUrl = "http://localhost:38081",
	[string]$HostHeader = "",
	[string]$WebOrigin = "http://localhost:38080",
	[string]$RabbitManagementUrl = "http://localhost:35673",
	[switch]$SkipFeed
)

$ErrorActionPreference = "Stop"
$script:failures = 0

function Call([string]$Method, [string]$Path, $Body = $null, [hashtable]$Headers = @{}) {
	$h = @{} + $Headers
	if ($HostHeader) { $h["Host"] = $HostHeader }
	$args = @{ Uri = "$GatewayUrl$Path"; Method = $Method; UseBasicParsing = $true; Headers = $h; TimeoutSec = 20 }
	if ($null -ne $Body) { $args.Body = ($Body | ConvertTo-Json -Compress -Depth 6); $args.ContentType = "application/json" }
	try {
		$r = Invoke-WebRequest @args
		$json = if ($r.Content) { try { $r.Content | ConvertFrom-Json } catch { $null } } else { $null }
		return @{ Status = [int]$r.StatusCode; Body = $json; Headers = $r.Headers }
	}
	catch {
		$resp = $_.Exception.Response
		if ($null -eq $resp) { return @{ Status = 0; Body = $null; Headers = @{}; Error = $_.Exception.Message } }
		return @{ Status = [int]$resp.StatusCode; Body = $null; Headers = @{} }
	}
}

function Check([string]$Name, [bool]$Ok, [string]$Detail = "") {
	if ($Ok) { Write-Host "  PASS  $Name" -ForegroundColor Green }
	else { Write-Host "  FAIL  $Name $Detail" -ForegroundColor Red; $script:failures++ }
}

Write-Host "Waiting for the gateway and the seed data ..."
$ready = $false
for ($i = 0; $i -lt 60 -and -not $ready; $i++) {
	$r = Call GET "/api/products?size=1"
	if ($r.Status -eq 200 -and $r.Body.total -ge 24) { $ready = $true } else { Start-Sleep -Seconds 3 }
}
Check "gateway answers and the sample products are indexed" $ready
if (-not $ready) { Write-Host "Stack not ready, stopping." -ForegroundColor Red; exit 1 }

Write-Host "Search"
$r = Call GET "/api/products?q=harbour"
Check "search finds 'harbour'" ($r.Status -eq 200 -and ($r.Body.items | Where-Object { $_.name -eq "The Quiet Harbour" }))
$r = Call GET "/api/products?q=harbur"
Check "search tolerates a typo ('harbur')" ($r.Status -eq 200 -and ($r.Body.items | Where-Object { $_.name -eq "The Quiet Harbour" }))
$r = Call GET "/api/products?q=Priya"
Check "search finds by author" ($r.Status -eq 200 -and $r.Body.total -ge 2)
$r = Call GET "/api/products?page=1&size=5"
Check "paging works" ($r.Status -eq 200 -and $r.Body.items.Count -eq 5 -and $r.Body.page -eq 1)
$r1 = Call GET "/api/products/sample-001"
$r2 = Call GET "/api/products/sample-001"
Check "product detail, twice (the second answer comes from Redis)" ($r1.Status -eq 200 -and $r2.Status -eq 200 -and $r2.Body.name -eq "The Quiet Harbour")
$r = Call GET "/api/products/does-not-exist"
Check "unknown product is a 404" ($r.Status -eq 404)

if (-not $SkipFeed) {
	Write-Host "RabbitMQ feed"
	$feedName = "Feed Smoke " + [guid]::NewGuid().ToString("N").Substring(0, 6)
	$feedId = & "$PSScriptRoot\publish-test-product.ps1" -Name $feedName -Author "Smoke Tester" -ManagementUrl $RabbitManagementUrl | Select-Object -Last 1
	$found = $false
	for ($i = 0; $i -lt 15 -and -not $found; $i++) {
		$r = Call GET "/api/products/$feedId"
		if ($r.Status -eq 200) { $found = $true } else { Start-Sleep -Seconds 1 }
	}
	Check "a product published to RabbitMQ becomes searchable" $found
}

Write-Host "Accounts"
$email = "smoke-" + [guid]::NewGuid().ToString("N").Substring(0, 8) + "@example.com"
$r = Call POST "/api/accounts/register" @{ email = $email; password = "correct horse"; name = "Smoke Tester" }
Check "register" ($r.Status -eq 201 -and $r.Body.email -eq $email)
$accountId = $r.Body.id
$r = Call POST "/api/accounts/register" @{ email = $email; password = "correct horse"; name = "Again" }
Check "registering the same email twice is a 409" ($r.Status -eq 409)
$r = Call POST "/api/accounts/login" @{ email = $email; password = "correct horse" }
Check "login with the right password" ($r.Status -eq 200 -and $r.Body.id -eq $accountId)
$r = Call POST "/api/accounts/login" @{ email = $email; password = "wrong password" }
Check "login with a wrong password is a 401" ($r.Status -eq 401)

Write-Host "Cart and order"
$r = Call POST "/api/carts"
Check "create a cart" ($r.Status -eq 201 -and $r.Body.id)
$cartId = $r.Body.id
$r = Call POST "/api/carts/$cartId/items" @{ productId = "sample-001"; quantity = 2 }
Check "add 2 x sample-001" ($r.Status -eq 200 -and $r.Body.items.Count -eq 1)
$r = Call POST "/api/carts/$cartId/items" @{ productId = "sample-011"; quantity = 1 }
Check "add 1 x sample-011" ($r.Status -eq 200 -and $r.Body.items.Count -eq 2)
$r = Call POST "/api/carts/$cartId/items" @{ productId = "no-such-product"; quantity = 1 }
Check "an unknown product cannot be added (checkout asks the search service)" ($r.Status -eq 400)
$r = Call POST "/api/orders" @{ cartId = $cartId; accountId = $accountId }
Check "place the order (checkout asks search for prices, account for the customer)" ($r.Status -eq 201 -and $r.Body.status -eq "CONFIRMED")
Check "order total is 2 x 12.99 + 39.00 = 64.98" ([decimal]$r.Body.total -eq 64.98) "(got $($r.Body.total))"
$orderId = $r.Body.id
$r = Call POST "/api/orders" @{ cartId = $cartId; accountId = $accountId }
Check "the same cart cannot be checked out twice (409)" ($r.Status -eq 409)
$r = Call GET "/api/orders/$orderId"
Check "read the order back" ($r.Status -eq 200 -and $r.Body.lines.Count -eq 2)
$r = Call POST "/api/orders" @{ cartId = [guid]::NewGuid().ToString(); accountId = $null }
Check "an unknown cart is a 404" ($r.Status -eq 404)

Write-Host "Gateway rules"
$r = Call GET "/actuator/health"
Check "actuator is not reachable through the gateway" ($r.Status -eq 404)
$r = Call GET "/internal/anything"
Check "/internal is not routed" ($r.Status -eq 404)
$r = Call OPTIONS "/api/products" $null @{ Origin = $WebOrigin; "Access-Control-Request-Method" = "GET" }
Check "CORS preflight allows the web origin" ($r.Status -eq 200 -and $r.Headers["Access-Control-Allow-Origin"] -eq $WebOrigin)

Write-Host ""
if ($script:failures -eq 0) { Write-Host "ALL CHECKS PASSED" -ForegroundColor Green; exit 0 }
Write-Host "$script:failures CHECK(S) FAILED" -ForegroundColor Red
exit 1
