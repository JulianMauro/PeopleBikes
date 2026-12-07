#!/usr/bin/env bash
# Corre la coleccion de Postman con Newman en Docker (no hay que instalar nada) (puntos 35 y 37).
#
#   bash postman/correr.sh
#
# Requiere la app levantada (docker compose up --build). Newman corre dentro de la red del
# compose y le pega al nginx ("frontend"), el mismo camino que un usuario.
# Ademas de los tests de cada pedido, la coleccion valida cada respuesta exitosa contra el
# esquema del contrato publicado en /api/docs y cada error contra Problem Details (RFC 9457).
# Resultados en postman/resultados/ (salida.txt y junit.xml).
set -euo pipefail
cd "$(dirname "$0")/.."

RED=$(docker inspect mediconecta-frontend --format '{{range $k, $v := .NetworkSettings.Networks}}{{$k}}{{end}}')
SALIDA=postman/resultados
mkdir -p "$SALIDA"
chmod 777 "$SALIDA" # newman escribe el junit con otro usuario

docker run --rm --network "$RED" -v "$PWD/postman":/etc/newman postman/newman:6-alpine \
  run PeopleBikes.postman_collection.json \
  --environment local.postman_environment.json \
  --env-var baseUrl=http://frontend \
  --env-var adminEmail="${ADMIN_EMAIL:-admin@mediconecta.com}" \
  --env-var adminPassword="${ADMIN_PASSWORD:-admin1234}" \
  --reporters cli,junit --reporter-junit-export resultados/junit.xml \
  --color off | tee "$SALIDA/salida.txt"
