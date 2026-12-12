$ErrorActionPreference = 'Stop'

Push-Location (Join-Path $PSScriptRoot '..\backend')
try {
    Write-Host "Compiling backend and resolving classpath..." -ForegroundColor Cyan
    mvn -q test-compile dependency:build-classpath "-Dmdep.outputFile=target/bench.cp"
    if ($LASTEXITCODE -ne 0) {
        throw "Maven compilation/classpath resolution failed with exit code $LASTEXITCODE"
    }

    $deps = (Get-Content -Raw 'target/bench.cp').Trim()
    $classpath = "target/test-classes;target/classes;$deps"

    Write-Host "Running SearchEngineBenchmark (5,000-document corpus)..." -ForegroundColor Cyan
    java -cp $classpath com.searchengine.benchmark.SearchEngineBenchmark
} finally {
    Pop-Location
}
