# Removes the demo stack from the local Kubernetes of Docker Desktop (namespace "demo", including its data volumes).
#
#   .\scripts\k8s-local-down.ps1          the demo stack only (ECK operator and Traefik stay installed)
#   .\scripts\k8s-local-down.ps1 -All     also the ECK operator and Traefik
param(
	[string]$Context = "docker-desktop",
	[string]$EckVersion = "3.6.0",
	[switch]$All
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot

& kubectl --context $Context delete namespace demo --ignore-not-found --wait=true
if ($All) {
	& kubectl --context $Context delete -f (Join-Path $root "k8s\local-addons\traefik.yaml") --ignore-not-found
	& kubectl --context $Context delete -f "https://download.elastic.co/downloads/eck/$EckVersion/operator.yaml" --ignore-not-found
	& kubectl --context $Context delete -f "https://download.elastic.co/downloads/eck/$EckVersion/crds.yaml" --ignore-not-found
}
Write-Host "Done."
