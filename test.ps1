# Ejecuta TODAS las pruebas (servidor + cliente) con un solo comando: .\test.ps1
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
Write-Host '== Backend: unitarias, integracion y rendimiento =='
Push-Location backend; .\gradlew.bat test --console=plain; if ($LASTEXITCODE -ne 0) { Pop-Location; exit $LASTEXITCODE }; Pop-Location
Write-Host '== Frontend: componentes, validacion, almacenamiento y accesibilidad (axe) =='
Push-Location frontend
if (-not (Test-Path node_modules)) { npm ci --no-audit --no-fund }; if ($LASTEXITCODE -ne 0) { Pop-Location; exit $LASTEXITCODE }
npx ng test --watch=false --browsers=ChromeHeadless; $codigo = $LASTEXITCODE
Pop-Location; exit $codigo
