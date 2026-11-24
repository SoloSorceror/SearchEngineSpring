$ErrorActionPreference = 'Stop'

function Wait-ForHealthy {
    param (
        [string]$ContainerName,
        [int]$TimeoutSeconds = 60
    )

    Write-Host "Waiting for $ContainerName to report healthy..."
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        $status = (docker inspect --format='{{.State.Health.Status}}' $ContainerName 2>$null).Trim()
        if ($status -eq "healthy") {
            Write-Host "$ContainerName is healthy!" -ForegroundColor Green
            return
        }
        Start-Sleep -Seconds 2
    }
    throw "$ContainerName did not become healthy within $TimeoutSeconds seconds."
}

Write-Host "=== Starting Zero-Downtime Rolling Refresh ===" -ForegroundColor Cyan

Write-Host "[1/2] Restarting engine-1 (engine-2 serves live traffic)..."
docker compose restart engine-1
Wait-ForHealthy -ContainerName "search-engine-1"

Write-Host "[2/2] Restarting engine-2 (updated engine-1 serves live traffic)..."
docker compose restart engine-2
Wait-ForHealthy -ContainerName "search-engine-2"

Write-Host "=== Rolling Refresh Complete: both engines synced from PostgreSQL ===" -ForegroundColor Green
