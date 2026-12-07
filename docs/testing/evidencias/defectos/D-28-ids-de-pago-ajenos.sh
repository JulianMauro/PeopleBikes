#!/usr/bin/env bash
# D-28: un cliente pide el pago de otro y un pago que no existe. Si los codigos difieren (403 y 404),
# se puede saber que ids de pago existen.
set -euo pipefail
B=http://localhost
TS=$(date +%s)
json() { python3 -c "import sys,json;print(json.load(sys.stdin)$1)"; }
login() { curl -s -X POST $B/api/auth/login -H 'Content-Type: application/json' -d "{\"email\":\"$1\",\"password\":\"$2\"}" | json "['accessToken']"; }
registrar() { curl -s -o /dev/null -X POST $B/api/auth/register -H 'Content-Type: application/json' -d "{\"nombre\":\"Enum\",\"apellido\":\"$1\",\"email\":\"enum-$1-$TS@grupo3.test\",\"password\":\"Cliente2026\",\"dni\":\"$2\",\"telefono\":\"1100000002\"}"; login enum-$1-$TS@grupo3.test Cliente2026; }
A1=$(login admin@mediconecta.com admin1234)
PLAN=$(curl -s $B/api/membresias -H "Authorization: Bearer $A1" | python3 -c "import sys,json;print([m['id'] for m in json.load(sys.stdin) if m['activa']][0])")
CA=$(registrar a $(( ${TS: -8} + 11 )))
CB=$(registrar b $(( ${TS: -8} + 12 )))
echo "plan $PLAN"; PAGO=$(curl -s -X POST $B/api/suscripciones -H "Authorization: Bearer $CA" -H 'Content-Type: application/json' -d "{\"membresiaId\":${PLAN}}" | json "['id']")
echo "pago del cliente A: $PAGO"
for ruta in "GET /api/pagos/$PAGO" "GET /api/pagos/999999999" "POST /api/pagos/$PAGO/confirmar" "POST /api/pagos/999999999/confirmar"; do
  set -- $ruta
  extra=(); [ "$1" = POST ] && extra=(-H 'Content-Type: application/json' -d '{"referenciaPasarela":"enum"}')
  printf '%-40s cliente B -> ' "$ruta"
  curl -s -o /dev/null -w "%{http_code}\n" -X $1 $B$2 -H "Authorization: Bearer $CB" ${extra[@]+"${extra[@]}"}
done
