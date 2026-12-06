#!/usr/bin/env bash
# Amorce SonarQube (éphémère) : mot de passe admin aléatoire, jeton d'analyse, Quality Gate, webhook vers Jenkins.
# Écrit SONAR_TOKEN dans le fichier $SONAR_ENV_FILE (par défaut $GITHUB_ENV) et masque les secrets dans les logs.
set -euo pipefail
SONAR="${SONAR_URL:-http://127.0.0.1:9000}"
ENV_FILE="${SONAR_ENV_FILE:-${GITHUB_ENV:-/dev/stdout}}"
json() { node -e 'let s="";process.stdin.on("data",d=>s+=d).on("end",()=>{const j=JSON.parse(s);console.log(eval("j."+process.argv[1]))})' "$1"; }

echo "Attente de SonarQube..."
for i in $(seq 1 90); do
  st="$( (curl -s --max-time 5 "$SONAR/api/system/status" || true) | node -e 'let s="";process.stdin.on("data",d=>s+=d).on("end",()=>{try{console.log(JSON.parse(s).status)}catch(e){console.log("DOWN")}})')" || st=DOWN
  [[ "$st" == "UP" ]] && break
  sleep 5
done
[[ "$st" == "UP" ]] || { echo "SonarQube ne démarre pas (statut: $st)"; exit 1; }

PASS="$(openssl rand -base64 18 | tr -d "/+=")Aa1!"
[[ -n "${GITHUB_ENV:-}" ]] && echo "::add-mask::$PASS" || true
curl -fsS -u admin:admin -X POST "$SONAR/api/users/change_password" -d login=admin -d previousPassword=admin --data-urlencode "password=$PASS" >/dev/null
AUTH="admin:$PASS"

TOKEN="$(curl -fsS -u "$AUTH" -X POST "$SONAR/api/user_tokens/generate" -d name=jenkins-ci -d type=GLOBAL_ANALYSIS_TOKEN | json token)"
[[ -n "${GITHUB_ENV:-}" ]] && echo "::add-mask::$TOKEN" || true

# Quality Gate « OliveConnect » (politique : docs/devsecops/SONARQUBE.md)
GATE=OliveConnect
curl -fsS -u "$AUTH" -X POST "$SONAR/api/qualitygates/create" -d name=$GATE >/dev/null
cond() { curl -fsS -u "$AUTH" -X POST "$SONAR/api/qualitygates/create_condition" -d gateName=$GATE -d metric="$1" -d op="$2" -d error="$3" >/dev/null; }
# Notes : 1=A 2=B 3=C 4=D 5=E ; « GT 2 » = échec si la note est pire que B.
cond reliability_rating GT 3
cond security_rating GT 3
cond duplicated_lines_density GT 20
curl -fsS -u "$AUTH" -X POST "$SONAR/api/qualitygates/set_as_default" -d name=$GATE >/dev/null

# Jenkins est un hôte interne du réseau Docker : SonarQube 26.x refuse par défaut les webhooks vers une adresse privée
# (« Invalid URL ... private network addresses »). La variable d'environnement SONAR_VALIDATE_WEBHOOKS n'est pas lue
# (le paramètre est en camelCase) : on le règle par l'API. Sans cela, waitForQualityGate attend 5 min puis le build est ABORTED.
curl -fsS -u "$AUTH" -X POST "$SONAR/api/settings/set" -d key=sonar.validateWebhooks -d value=false >/dev/null

# Webhook SonarQube -> Jenkins (waitForQualityGate)
curl -fsS -u "$AUTH" -X POST "$SONAR/api/webhooks/create" -d name=jenkins --data-urlencode "url=http://jenkins:8080/sonarqube-webhook/" >/dev/null

echo "SONAR_TOKEN=$TOKEN" >> "$ENV_FILE"
echo "SonarQube prêt (gate $GATE, webhook Jenkins configuré)."
