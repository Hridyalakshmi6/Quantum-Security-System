$root = Split-Path $PSScriptRoot -Parent
. "$PSScriptRoot\load-env.ps1"
if (-not $env:ML_INTERNAL_KEY) {
    Write-Error "ML_INTERNAL_KEY is missing from .env"
    exit 1
}
& C:\venvs\qss\Scripts\Activate.ps1
Set-Location "$root\ml-service"
uvicorn api.main:app --port 8000
