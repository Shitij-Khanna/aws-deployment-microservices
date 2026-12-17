# Publishes one product to the RabbitMQ import queue through the broker's HTTP API (the lab stand-in for a PIM feed
# message). search-service consumes it and indexes it into Elasticsearch.
#
#   .\scripts\publish-test-product.ps1 -Name "Feed Test Book" -Author "Test Author"
param(
	[string]$Name = "Feed Test Book",
	[string]$Author = "Test Author",
	[decimal]$Price = 9.95,
	[string]$Id = "",
	[string]$ManagementUrl = "http://localhost:35673",
	[string]$User = "lab",
	[string]$Password = "lab-rabbit-pw"
)

if (-not $Id) { $Id = "feed-" + [guid]::NewGuid().ToString("N").Substring(0, 8) }

$product = @{ id = $Id; name = $Name; author = $Author; description = "Published through RabbitMQ"; price = $Price; category = "feed" }
$message = @{
	properties       = @{ content_type = "application/json" }
	routing_key      = "products.import"
	payload          = ($product | ConvertTo-Json -Compress)
	payload_encoding = "string"
}

# curl.exe instead of Invoke-RestMethod: the vhost "/" must stay encoded as %2F in the URL
$file = [IO.Path]::GetTempFileName()
try {
	[IO.File]::WriteAllText($file, ($message | ConvertTo-Json -Compress -Depth 5), (New-Object Text.UTF8Encoding $false))
	$response = & curl.exe -s -u "${User}:${Password}" -H "content-type: application/json" -X POST --data-binary "@$file" "$ManagementUrl/api/exchanges/%2F/products.import/publish"
}
finally {
	Remove-Item $file -ErrorAction SilentlyContinue
}

if ($response -notmatch '"routed":\s*true') { throw "Publish failed or not routed: $response" }
Write-Host "Published product $Id ($Name)"
$Id
