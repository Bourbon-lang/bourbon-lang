#MISE description="Configure .bazelproject.user with the local mise Java path for IntelliJ"

$targetFile = ".bazelproject.user"
$javaPath = mise where java

$proposed = @"
ide_java_home_override: $javaPath
java_language_level: 25
"@

if (Test-Path $targetFile) {
    $existing = (Get-Content $targetFile -Raw)
    if ($existing.Trim() -eq $proposed.Trim()) {
        exit 0
    }
}

$proposed | Set-Content -Path $targetFile -Encoding utf8
Write-Host "Updated $targetFile with ide_java_home_override: $javaPath"