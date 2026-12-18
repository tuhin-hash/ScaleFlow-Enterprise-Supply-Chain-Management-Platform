# Loads key=value pairs from .env into the current PowerShell session only.
# Never prints secret values to the console.

param(
    [string]$EnvFile = (Join-Path (Split-Path -Parent $PSScriptRoot) ".env")
)

if (-not (Test-Path $EnvFile)) {
    Write-Warning ".env file not found at $EnvFile. Copy .env.example to .env first."
    return
}

$loaded = 0
Get-Content $EnvFile | ForEach-Object {
    $line = $_.Trim()
    if ($line -and -not $line.StartsWith("#")) {
        $idx = $line.IndexOf("=")
        if ($idx -gt 0) {
            $key = $line.Substring(0, $idx).Trim()
            $val = $line.Substring($idx + 1).Trim()
            [Environment]::SetEnvironmentVariable($key, $val, "Process")
            $loaded++
        }
    }
}

Write-Host "Loaded $loaded environment variables from .env into current session."
