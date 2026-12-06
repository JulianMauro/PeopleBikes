#!/usr/bin/env bash
# Escaneo de dependencias con Trivy (punto 31): CVE criticas y altas.
#
#   bash seguridad/dependencias.sh
#
# Antes hay que tener la app construida (docker compose up --build), porque escanea las
# imagenes: la del backend trae el .jar con TODAS las dependencias de Maven y el sistema
# operativo base; la del front, nginx. Ademas escanea el package-lock.json del front (npm).
# Se escanea lo construido y no el pom.xml para no consultar Maven Central (que corta
# con 429 si se le piden muchos POM seguidos).
#
# Resultados en seguridad/evidencias/trivy/. Excepciones justificadas en .trivyignore.
set -euo pipefail
cd "$(dirname "$0")/.."

VERSION=0.77.0
SALIDA=seguridad/evidencias/trivy
mkdir -p "$SALIDA" target/trivy-cache

trivy() {
  docker run --rm \
    -v /var/run/docker.sock:/var/run/docker.sock \
    -v "$PWD/target/trivy-cache":/root/.cache/trivy \
    -v "$PWD":/src -w /src \
    aquasec/trivy:$VERSION "$@"
}

COMUN=(--scanners vuln --severity CRITICAL,HIGH --ignorefile .trivyignore)

estado=0
for imagen in peoplebikes-backend peoplebikes-frontend; do
  echo "== imagen $imagen"
  trivy image "${COMUN[@]}" --format json --output "$SALIDA/$imagen.json" "$imagen"
  trivy image "${COMUN[@]}" --skip-db-update --format table --exit-code 1 "$imagen" \
    | tee "$SALIDA/$imagen.txt" || estado=1
done

echo "== npm (frontend/package-lock.json)"
trivy fs "${COMUN[@]}" --skip-db-update --format table --exit-code 1 frontend/package-lock.json \
  | tee "$SALIDA/npm-frontend.txt" || estado=1

if [ "$estado" -eq 0 ]; then echo "OK: 0 CVE criticas o altas sin mitigar"; else echo "HAY CVE criticas o altas"; fi
exit "$estado"
