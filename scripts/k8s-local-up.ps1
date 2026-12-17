# Runs the demo stack on the local Kubernetes of Docker Desktop (Settings > Kubernetes > Enable, kubeadm).
#
#   docker-compose -p testwebsite-lab build      (once: builds the 5 images, tag "local")
#   .\scripts\k8s-local-up.ps1
#
# Installs the ECK operator (Elasticsearch) and Traefik (ingress) as plain manifests, applies k8s/overlays/local and waits
# until everything is ready. Then: http://app.localhost (web) and http://api.app.localhost (API).
param(
	[string]$Context = "docker-desktop",
	[string]$EckVersion = "3.6.0"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot

function Kube { & kubectl --context $Context @args; if ($LASTEXITCODE -ne 0) { throw "kubectl $args failed" } }

if (-not (& kubectl config get-contexts -o name | Where-Object { $_ -eq $Context })) {
	throw "No kubectl context '$Context'. Enable Kubernetes in Docker Desktop first."
}
foreach ($image in "search-service", "account-service", "checkout-service", "gateway", "web") {
	& docker image inspect "testwebsite-lab/${image}:local" *> $null
	if ($LASTEXITCODE -ne 0) { throw "Image testwebsite-lab/${image}:local is missing: run docker-compose -p testwebsite-lab build" }
}
$secrets = Join-Path $root "k8s\overlays\local\secrets.env"
if (-not (Test-Path $secrets)) {
	Copy-Item (Join-Path $root "k8s\overlays\local\secrets.env.example") $secrets
	Write-Host "Created k8s\overlays\local\secrets.env from the example (demo passwords)."
}

Write-Host "ECK operator $EckVersion"
Kube apply --server-side -f "https://download.elastic.co/downloads/eck/$EckVersion/crds.yaml" | Out-Null
Kube apply --server-side -f "https://download.elastic.co/downloads/eck/$EckVersion/operator.yaml" | Out-Null
Kube -n elastic-system rollout status statefulset/elastic-operator --timeout=180s

Write-Host "Traefik (ingress)"
Kube apply -f (Join-Path $root "k8s\local-addons\traefik.yaml") | Out-Null
Kube -n traefik rollout status deployment/traefik --timeout=120s

Write-Host "Demo stack"
Kube apply -k (Join-Path $root "k8s\overlays\local")

Write-Host "Waiting for Elasticsearch ..."
Kube -n demo wait elasticsearch/demo --for=jsonpath='{.status.phase}'=Ready --timeout=600s
foreach ($set in "postgres", "rabbitmq") { Kube -n demo rollout status statefulset/$set --timeout=300s }
foreach ($deployment in "redis", "search-service", "account-service", "checkout-service", "gateway", "web") {
	Kube -n demo rollout status deployment/$deployment --timeout=600s
}

Write-Host ""
Write-Host "Ready:  http://app.localhost  (web)   http://api.app.localhost  (API)" -ForegroundColor Green
Write-Host "Smoke test:"
Write-Host '  kubectl --context docker-desktop -n demo port-forward svc/rabbitmq 35673:15672   (separate window, for the feed check)'
Write-Host '  .\scripts\smoke-test.ps1 -GatewayUrl http://localhost -HostHeader api.app.localhost -WebOrigin http://app.localhost'
