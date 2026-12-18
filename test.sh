#!/usr/bin/env bash
# Ejecuta TODAS las pruebas (servidor + cliente) con un solo comando: ./test.sh
set -euo pipefail
cd "$(dirname "$0")"
echo "== Backend: unitarias, integración y rendimiento =="
(cd backend && ./gradlew test --console=plain)
echo "== Frontend: componentes, validación, almacenamiento y accesibilidad (axe) =="
(cd frontend && { [ -d node_modules ] || npm ci --no-audit --no-fund; } && npx ng test --watch=false --browsers=ChromeHeadless)
