#!/usr/bin/env bash
# Crée la VM CI/CD (Jenkins + SonarQube) sur Azure. À lancer dans Azure Cloud Shell (portal.azure.com, icône >_, mode Bash).
# NE CRÉE RIEN sans votre confirmation explicite : le coût estimé est affiché d'abord.
#
# Variables (toutes optionnelles sauf MY_IP) :
#   MY_IP=<votre IP publique>            obligatoire : seule adresse autorisée en SSH (https://ifconfig.me)
#   LOCATION=francecentral               région (une région peut être interdite par votre abonnement étudiant)
#   SIZE=Standard_B2as_v2                2 vCPU / 8 Go (minimum viable pour Jenkins + SonarQube)
#   DISK_GB=64                           disque système
#   AUTO_SHUTDOWN_UTC=2100               extinction automatique quotidienne (HHMM UTC) ; vide = désactivé
set -euo pipefail

: "${MY_IP:?Définissez MY_IP (votre IP publique), ex. : MY_IP=203.0.113.7 bash create-vm.sh}"
RG="${RG:-rg-oliveconnect-cicd}"
LOCATION="${LOCATION:-francecentral}"
VM="${VM:-vm-oliveconnect-cicd}"
SIZE="${SIZE:-Standard_B2as_v2}"
DISK_GB="${DISK_GB:-64}"
AUTO_SHUTDOWN_UTC="${AUTO_SHUTDOWN_UTC:-}"

cat <<MSG
Ressources qui seront créées dans l'abonnement :
  - Groupe de ressources : $RG ($LOCATION)
  - VM Linux $SIZE, disque Standard SSD ${DISK_GB} Go, IP publique Standard statique
  - Réseau + pare-feu (NSG) : SSH uniquement depuis $MY_IP, HTTP/HTTPS ouverts
  - Identité managée système sur la VM (aucun secret Azure stocké sur la VM)

Coût estimé (tarifs publics au 2026-12-06, région francecentral, hors trafic sortant) :
  VM 24h/24  : ~62 USD/mois   |  disque ~5 USD/mois  |  IP publique ~4 USD/mois   =>  ~71 USD/mois
  VM éteinte (deallocate) : ~9 USD/mois (disque + IP seulement)
Ces montants sont prélevés sur votre crédit Azure for Students.
MSG
read -r -p "Tapez OUI pour créer ces ressources payantes : " answer
[[ "$answer" == "OUI" ]] || { echo "Annulé. Rien n'a été créé."; exit 1; }

az group create --name "$RG" --location "$LOCATION" --output none

az network nsg create --resource-group "$RG" --name "${VM}-nsg" --output none
az network nsg rule create --resource-group "$RG" --nsg-name "${VM}-nsg" --name allow-ssh-myip \
  --priority 100 --direction Inbound --access Allow --protocol Tcp \
  --source-address-prefixes "${MY_IP}/32" --destination-port-ranges 22 --output none
az network nsg rule create --resource-group "$RG" --nsg-name "${VM}-nsg" --name allow-http-https \
  --priority 110 --direction Inbound --access Allow --protocol Tcp \
  --source-address-prefixes Internet --destination-port-ranges 80 443 --output none

az vm create \
  --resource-group "$RG" --name "$VM" --location "$LOCATION" \
  --image Canonical:ubuntu-24_04-lts:server:latest \
  --size "$SIZE" \
  --admin-username azureuser --generate-ssh-keys --authentication-type ssh \
  --os-disk-size-gb "$DISK_GB" --storage-sku StandardSSD_LRS \
  --public-ip-sku Standard --public-ip-address-allocation static \
  --nsg "${VM}-nsg" \
  --assign-identity '[system]' \
  --output none

if [[ -n "$AUTO_SHUTDOWN_UTC" ]]; then
  az vm auto-shutdown --resource-group "$RG" --name "$VM" --time "$AUTO_SHUTDOWN_UTC" --output none
fi

IP="$(az vm show -d -g "$RG" -n "$VM" --query publicIps -o tsv)"
DASHED="${IP//./-}"
echo
echo "VM créée. IP publique : $IP"
echo "  JENKINS_DOMAIN=jenkins.${DASHED}.sslip.io"
echo "  SONAR_DOMAIN=sonar.${DASHED}.sslip.io"
echo "Connexion : ssh azureuser@${IP}"
echo "Économiser le crédit : az vm deallocate -g $RG -n $VM   |   redémarrer : az vm start -g $RG -n $VM"
