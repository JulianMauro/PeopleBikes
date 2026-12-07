#!/usr/bin/env bash
# OWASP ZAP contra la app levantada con Docker (punto 30). Dos corridas:
#
#   1. baseline: arana sobre el front (http://frontend) y escaneo pasivo de lo que encuentra.
#      Revisa cabeceras, cookies, CSP, comentarios, etc. No ataca.
#   2. api: escaneo ACTIVO de los 113 endpoints del contrato OpenAPI (/api/docs), autenticado
#      como un CLIENTE comun (no como admin: lo que importa es que un cliente no pueda romper nada).
#      Manda inyecciones, rutas raras y cuerpos malformados. Crea datos basura en la base local.
#
#   bash seguridad/zap.sh            # las dos
#   bash seguridad/zap.sh baseline   # solo la pasiva (2-3 min)
#   bash seguridad/zap.sh api        # solo la activa (~10-15 min)
#
# Requiere la app levantada (docker compose up --build). ZAP corre en Docker dentro de la red
# del compose, asi que le pega al nginx como un navegador. No se apaga ninguna regla: cada alerta
# que queda se justifica en docs/testing/informe-seguridad.md. Resultados en seguridad/evidencias/zap/.
set -euo pipefail
cd "$(dirname "$0")/.."

IMAGEN=zaproxy/zap-stable:2.17.1
SALIDA=seguridad/evidencias/zap
RED=$(docker inspect mediconecta-frontend --format '{{range $k, $v := .NetworkSettings.Networks}}{{$k}}{{end}}')
WEB=http://localhost${PUERTO_WEB:+:$PUERTO_WEB}
QUE=${1:-todo}
mkdir -p "$SALIDA"
chmod 777 "$SALIDA" # el usuario "zap" de la imagen escribe los reportes aca

zap() {
  docker run --rm --network "$RED" -v "$PWD/$SALIDA":/zap/wrk:rw "$@"
}

if [[ $QUE == todo || $QUE == baseline ]]; then
  echo "== ZAP baseline (pasivo) contra http://frontend"
  # -I: no cortar con codigo de salida por los WARN; el veredicto se lee del reporte.
  zap "$IMAGEN" zap-baseline.py -t http://frontend -I -j \
    -r baseline.html -J baseline.json -w baseline.md
fi

if [[ $QUE == todo || $QUE == api ]]; then
  echo "== ZAP API (activo) contra http://frontend/api/docs, como CLIENTE"
  CORRIDA=$(date +%s)
  EMAIL="zap-$CORRIDA@grupo3.test"
  CLAVE="ZapScan-$CORRIDA!"
  curl -sf -o /dev/null -H 'Content-Type: application/json' \
    -d "{\"nombre\":\"Zap\",\"apellido\":\"Scan\",\"email\":\"$EMAIL\",\"password\":\"$CLAVE\"}" \
    "$WEB/api/auth/register"
  TOKEN=$(curl -sf -H 'Content-Type: application/json' \
    -d "{\"email\":\"$EMAIL\",\"password\":\"$CLAVE\"}" "$WEB/api/auth/login" |
    sed -E 's/.*"accessToken":"([^"]+)".*/\1/')
  # ZAP agrega el header a cada pedido (replacer). El access token dura 15 minutos, asi que el
  # escaneo activo se corta a los 12 y cada regla a los 2 (si no, tarda horas).
  zap -e ZAP_AUTH_HEADER=Authorization -e ZAP_AUTH_HEADER_VALUE="Bearer $TOKEN" \
    "$IMAGEN" zap-api-scan.py -t http://frontend/api/docs -f openapi -O http://frontend -I -j \
    -r api.html -J api.json -w api.md \
    -z "-config scanner.maxScanDurationInMins=12 -config scanner.maxRuleDurationInMins=2"
  echo "Usuario del escaneo: $EMAIL"
fi

for f in "$SALIDA"/baseline.json "$SALIDA"/api.json; do
  [[ -f $f ]] || continue
  echo "== $(basename "$f"): alertas por riesgo"
  grep -o '"riskdesc": "[A-Za-z]*' "$f" | sed 's/"riskdesc": "//' | sort | uniq -c
done
