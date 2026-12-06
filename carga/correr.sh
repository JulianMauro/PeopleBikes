#!/usr/bin/env bash
# Corre la prueba de carga con k6 en Docker (no hay que instalar k6).
#
#   bash carga/correr.sh                       # 50 usuarios, 5 minutos (la de la catedra)
#   USUARIOS=2 DURACION=20s bash carga/correr.sh   # prueba rapida del script
#
# Requiere la app levantada (docker compose up --build). k6 se conecta a la red interna del
# compose y le pega al nginx del front ("frontend"), el mismo camino que un usuario: nginx -> API.
# Asi la medicion no incluye el reenvio de puertos de Docker Desktop.
# Resultados en carga/resultados/ (resumen.txt y resumen.json).
set -euo pipefail
cd "$(dirname "$0")/.."

RED=$(docker inspect mediconecta-frontend --format '{{range $k, $v := .NetworkSettings.Networks}}{{$k}}{{end}}')
SALIDA=${SALIDA:-carga/resultados}
mkdir -p "$SALIDA"

docker run --rm -i \
  --network "$RED" \
  -v "$PWD":/trabajo -w /trabajo \
  -e BASE_URL=http://frontend \
  -e USUARIOS="${USUARIOS:-50}" \
  -e DURACION="${DURACION:-5m}" \
  -e SALIDA="$SALIDA" \
  -e ADMIN_EMAIL="${ADMIN_EMAIL:-admin@mediconecta.com}" \
  -e ADMIN_PASSWORD="${ADMIN_PASSWORD:-admin1234}" \
  grafana/k6:2.4.0 run carga/carga.js
