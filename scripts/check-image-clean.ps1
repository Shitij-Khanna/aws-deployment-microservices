# Guard before pushing images to a registry: fails (exit 1) when an image still contains a TLS-inspecting proxy's root
# certificate. That certificate may be used in the Docker BUILD stage only (see the Dockerfiles), never in a final image.
#
#   .\scripts\check-image-clean.ps1 -Image testwebsite-lab/search-service:local, testwebsite-lab/web:local
#
# Checks per image:
#   - no /certs folder
#   - no "corp-*" entry in the Java truststore (that is the alias the build stage uses)
#   - none of the local <service>/certs/*.crt certificates in the Java truststore (by SHA-256 fingerprint) or as a PEM
#     copy anywhere under /etc, /usr, /opt or /app
param(
	[Parameter(Mandatory = $true)][string[]]$Image
)

$ErrorActionPreference = "Stop"
$labRoot = Split-Path -Parent $PSScriptRoot

# Fingerprints and a PEM line of every local proxy certificate, so a copy is found under any name or alias.
$fingerprints = @()
$pemLines = @()
foreach ($file in Get-ChildItem -Path $labRoot -Filter *.crt -Recurse -ErrorAction SilentlyContinue | Where-Object { $_.Directory.Name -eq "certs" }) {
	$cert = New-Object Security.Cryptography.X509Certificates.X509Certificate2 -ArgumentList $file.FullName
	$hash = [Security.Cryptography.SHA256]::Create().ComputeHash($cert.RawData)
	$fingerprints += (($hash | ForEach-Object { $_.ToString("X2") }) -join ":")
	$pemLines += ([Convert]::ToBase64String($cert.RawData)).Substring(0, 64)
}
$fingerprints = @($fingerprints | Sort-Object -Unique)
$pemLines = @($pemLines | Sort-Object -Unique)
Write-Host "Local proxy certificates to look for: $($fingerprints.Count)"

# Runs inside the image. Prints one "FAIL ..." line per finding.
$inside = @'
[ -e /certs ] && echo "FAIL /certs folder is present"
if command -v keytool >/dev/null 2>&1; then
	list=$(keytool -list -v -cacerts -storepass changeit 2>/dev/null)
	echo "$list" | grep -i "^Alias name: corp-" | sed "s/^/FAIL Java truststore entry: /"
	for fp in $FINGERPRINTS; do
		echo "$list" | grep -qi "SHA256: $fp" && echo "FAIL proxy certificate in Java truststore ($fp)"
	done
fi
for line in $PEMLINES; do
	grep -rlF "$line" /etc /usr /opt /app 2>/dev/null | sed "s/^/FAIL proxy certificate copy in /"
done
echo "CHECKED"
'@ -replace "`r", ""

$failed = 0
foreach ($name in $Image) {
	Write-Host "== $name"
	# the checks go in through stdin: Windows PowerShell breaks quotes in arguments passed to native programs
	$output = $inside | & docker run -i --rm --entrypoint sh -e "FINGERPRINTS=$($fingerprints -join ' ')" -e "PEMLINES=$($pemLines -join ' ')" $name -s 2>&1
	$lines = @($output | ForEach-Object { "$_" })
	$findings = @($lines | Where-Object { $_ -like "FAIL *" })
	if ($LASTEXITCODE -ne 0 -or -not ($lines -contains "CHECKED")) {
		Write-Host "  FAIL could not inspect the image: $($lines -join ' ')" -ForegroundColor Red
		$failed++
	}
	elseif ($findings.Count -gt 0) {
		$findings | ForEach-Object { Write-Host "  $_" -ForegroundColor Red }
		$failed++
	}
	else {
		Write-Host "  clean" -ForegroundColor Green
	}
}

Write-Host ""
if ($failed -eq 0) { Write-Host "ALL IMAGES CLEAN" -ForegroundColor Green; exit 0 }
Write-Host "$failed IMAGE(S) NOT CLEAN: do not push" -ForegroundColor Red
exit 1
