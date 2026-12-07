#!/usr/bin/env bash
# Verifica desde afuera el deploy de produccion (DEPLOY.md), sin iniciar sesion ni crear datos.
#
#   bash seguridad/verificar-deploy.sh peoplebikes.autoplants.com.ar 216.151.165.223
#   bash seguridad/verificar-deploy.sh <dominio> <ip> > docs/testing/evidencias/deploy/verificacion.txt
#
# Mira: DNS, redireccion a HTTPS, certificado (emisor, dominio, vencimiento, TLS), cabeceras de
# seguridad, que la API pida token y no muestre stack traces, que no se lleguen a la consola H2 ni
# a actuator, y que desde internet solo respondan los puertos 22, 80 y 443.
# Sale con 1 si algun chequeo no cumple. Necesita curl, dig y python3. Para medir TLS 1.3, el
# python3 tiene que estar compilado con OpenSSL (el de macOS trae LibreSSL 2.8, sin TLS 1.3):
# PYTHON=/opt/homebrew/bin/python3.11 bash seguridad/verificar-deploy.sh ...
set -u
DOMINIO=${1:?uso: verificar-deploy.sh <dominio> <ip>}
IP=${2:?uso: verificar-deploy.sh <dominio> <ip>}
URL="https://$DOMINIO"
PYTHON=${PYTHON:-python3}
CUMPLEN=0
NO_CUMPLEN=0

chequeo() { # descripcion, resultado ("si" o "no"), detalle
	if [[ $2 == si ]]; then
		printf '  CUMPLE     %s · %s\n' "$1" "$3"
		CUMPLEN=$((CUMPLEN + 1))
	else
		printf '  NO CUMPLE  %s · %s\n' "$1" "$3"
		NO_CUMPLEN=$((NO_CUMPLEN + 1))
	fi
}
si() { "$@" >/dev/null 2>&1 && echo si || echo no; }

echo "Verificacion del deploy · $URL · $(date -u +%Y-%m-%dT%H:%M:%SZ)"
echo

echo "DNS y HTTPS"
resuelto=$(dig +short A "$DOMINIO" @1.1.1.1 | tail -1)
chequeo "El dominio apunta al servidor" "$( [[ $resuelto == "$IP" ]] && echo si || echo no)" "A $DOMINIO = $resuelto"

redir=$(curl -s -o /dev/null -w '%{http_code} %{redirect_url}' "http://$DOMINIO/")
chequeo "HTTP redirige a HTTPS" "$( [[ $redir =~ ^30[178]\ https://$DOMINIO/ ]] && echo si || echo no)" "$redir"

codigo=$(curl -s -o /dev/null -w '%{http_code}' "$URL/")
chequeo "La app responde por HTTPS" "$( [[ $codigo == 200 ]] && echo si || echo no)" "GET / -> $codigo"

# Certificado: el contexto por defecto de Python valida la cadena y el nombre; si no, falla.
cert=$("$PYTHON" - "$DOMINIO" <<'PY' 2>&1
import socket, ssl, sys, datetime
host = sys.argv[1]
ctx = ssl.create_default_context()
with socket.create_connection((host, 443), timeout=10) as s:
    with ctx.wrap_socket(s, server_hostname=host) as t:
        c = t.getpeercert()
        emisor = dict(x[0] for x in c["issuer"]).get("organizationName", "?")
        vence = datetime.datetime.strptime(c["notAfter"], "%b %d %H:%M:%S %Y %Z")
        dias = (vence - datetime.datetime.utcnow()).days
        nombres = ",".join(v for k, v in c.get("subjectAltName", ()) if k == "DNS")
        print(f"valido|{emisor}|{dias}|{nombres}|{t.version()}|{ssl.HAS_TLSv1_3}")
PY
)
IFS='|' read -r estado emisor dias nombres tls cliente13 <<<"$cert"
chequeo "Certificado valido para el dominio" "$( [[ $estado == valido && ,$nombres, == *",$DOMINIO,"* ]] && echo si || echo no)" "emisor $emisor, nombres $nombres"
chequeo "Certificado con mas de 14 dias de vigencia" "$( [[ $estado == valido && $dias -gt 14 ]] && echo si || echo no)" "vence en $dias dias (Caddy lo renueva solo)"
if [[ $cliente13 == True ]]; then
	chequeo "TLS 1.3" "$( [[ $tls == TLSv1.3 ]] && echo si || echo no)" "negociado: $tls"
else
	printf '  SIN MEDIR  TLS 1.3 · este python3 no soporta TLS 1.3 (negocio %s); ver PYTHON arriba\n' "$tls"
fi

echo
echo "Cabeceras de seguridad (GET /)"
cabeceras=$(curl -s -D - -o /dev/null "$URL/" | tr -d '\r')
cabecera() { grep -i "^$1:" <<<"$cabeceras" | head -1 | cut -d' ' -f2-; }
hsts=$(cabecera strict-transport-security)
chequeo "HSTS de al menos 6 meses" "$( [[ $hsts =~ max-age=([0-9]+) ]] && (( BASH_REMATCH[1] >= 15552000 )) && echo si || echo no)" "${hsts:-sin cabecera}"
csp=$(cabecera content-security-policy)
script_src=$(grep -o "script-src[^;]*" <<<"$csp")
chequeo "CSP sin scripts en linea ni eval" "$( [[ -n $script_src && $script_src != *unsafe-inline* && $script_src != *unsafe-eval* ]] && echo si || echo no)" "${script_src:-sin CSP}"
chequeo "X-Content-Type-Options: nosniff" "$( [[ $(cabecera x-content-type-options) == nosniff ]] && echo si || echo no)" "$(cabecera x-content-type-options)"
xfo=$(cabecera x-frame-options); fa=$(grep -o "frame-ancestors[^;]*" <<<"$csp")
chequeo "No se puede embeber en otro sitio" "$( [[ $xfo =~ ^(DENY|SAMEORIGIN)$ || $fa == "frame-ancestors 'none'" || $fa == "frame-ancestors 'self'" ]] && echo si || echo no)" "X-Frame-Options ${xfo:-—}; ${fa:-sin frame-ancestors}"
chequeo "Referrer-Policy" "$( [[ -n $(cabecera referrer-policy) ]] && echo si || echo no)" "$(cabecera referrer-policy)"
chequeo "Permissions-Policy" "$( [[ -n $(cabecera permissions-policy) ]] && echo si || echo no)" "$(cabecera permissions-policy)"
servidor=$(cabecera server)
chequeo "El servidor no dice su version" "$( [[ $servidor != *[0-9]* ]] && echo si || echo no)" "Server: ${servidor:-—}"

echo
echo "API sin sesion"
cuerpo=$(curl -s -w '\n%{http_code} %{content_type}' "$URL/api/auth/me")
estado=$(tail -1 <<<"$cuerpo")
chequeo "Un endpoint privado pide token" "$( [[ $estado == "401 application/problem+json"* ]] && echo si || echo no)" "GET /api/auth/me -> $estado"
cuerpo=$(curl -s -w '\n%{http_code} %{content_type}' -H 'Content-Type: application/json' -d '{' "$URL/api/auth/login")
estado=$(tail -1 <<<"$cuerpo")
chequeo "Un pedido mal armado da 400 sin stack trace" "$( [[ $estado == "400 application/problem+json"* ]] && ! grep -qE 'Exception|at com\.|at org\.' <<<"$cuerpo" && echo si || echo no)" "POST /api/auth/login con '{' -> $estado"
chequeo "La API responde" "$( [[ $(curl -s -o /dev/null -w '%{http_code}' "$URL/api/ping") == 200 ]] && echo si || echo no)" "GET /api/ping"
for ruta in /actuator/env /actuator/heapdump /h2-console; do
	r=$(curl -s -w '\n%{content_type}' "$URL$ruta")
	chequeo "No se llega a $ruta" "$( ! grep -qE 'propertySources|H2 Console' <<<"$r" && [[ $(tail -1 <<<"$r") != application/octet-stream* ]] && echo si || echo no)" "responde $(tail -1 <<<"$r" | cut -d';' -f1) (la app web, no el recurso)"
done

echo
echo "Puertos abiertos desde internet"
abiertos=$("$PYTHON" - "$IP" <<'PY'
import socket, sys
ip = sys.argv[1]
puertos = [21, 22, 25, 80, 443, 1099, 1883, 2019, 3000, 3306, 5050, 5432, 5672, 6379, 8080, 8081, 8090, 8161, 8443, 9000, 61613, 61614, 61616]
abiertos = []
for p in puertos:
    s = socket.socket(); s.settimeout(3)
    try:
        if s.connect_ex((ip, p)) == 0:
            abiertos.append(str(p))
    finally:
        s.close()
print(" ".join(abiertos))
PY
)
chequeo "Solo 22, 80 y 443" "$( [[ $abiertos == "22 80 443" ]] && echo si || echo no)" "abiertos: $abiertos (se probaron 23 puertos: base, broker, backend, consolas, pgAdmin)"

echo
echo "Resultado: $CUMPLEN cumplen, $NO_CUMPLEN no cumplen"
[[ $NO_CUMPLEN -eq 0 ]]
