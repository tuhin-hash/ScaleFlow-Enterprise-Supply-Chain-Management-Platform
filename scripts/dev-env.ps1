# Project-local development environment setup (current PowerShell session only)
# Does NOT modify system-wide or user-wide environment variables.

$Candidates = @(
    "D:\Java\jdk-21",
    "C:\Program Files\Java\jdk-21.0.11",
    "C:\Program Files\Java\jdk-26.0.1"
)

$SelectedJdk = $Candidates | Where-Object { Test-Path (Join-Path $_ "bin\java.exe") } | Select-Object -First 1

if ($SelectedJdk) {
    $env:JAVA_HOME = $SelectedJdk
    $env:PATH = "$SelectedJdk\bin;$env:PATH"
    if ($SelectedJdk -notmatch "jdk-21") {
        Write-Warning "No complete JDK 21 found (jdk-21.0.11 is missing bin\java.exe). Using $SelectedJdk (can target Java 21 bytecode via --release 21)."
    }
} else {
    Write-Warning "No valid JDK found in candidate paths."
}

$env:MAVEN_USER_HOME = "D:\.m2"
$env:npm_config_cache = "D:\npm-cache"

Write-Host "Session configured for ScaleFlow:"
Write-Host "  JAVA_HOME       = $env:JAVA_HOME"
Write-Host "  MAVEN_USER_HOME = $env:MAVEN_USER_HOME"
Write-Host "  npm_config_cache= $env:npm_config_cache"
java -version
