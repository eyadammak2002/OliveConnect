#!/usr/bin/env bash
# Amorçage de la VM CI/CD (Ubuntu 24.04, Azure x86_64 ou Oracle ARM64).
# À exécuter UNE FOIS, avec sudo (utilisateur azureuser sur Azure, ubuntu sur Oracle) :  sudo bash docker/vm-bootstrap.sh
# Idempotent : peut être relancé sans danger.
set -euo pipefail

if [[ $EUID -ne 0 ]]; then echo "Exécuter avec sudo." >&2; exit 1; fi
TARGET_USER="${SUDO_USER:-ubuntu}"

echo "==> Paquets de base et mises à jour de sécurité automatiques"
apt-get update -y
DEBIAN_FRONTEND=noninteractive apt-get install -y ca-certificates curl gnupg git unattended-upgrades iptables-persistent
dpkg-reconfigure -f noninteractive unattended-upgrades || true

echo "==> Docker Engine + Compose + buildx"
if ! command -v docker >/dev/null; then
  install -m 0755 -d /etc/apt/keyrings
  curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
  echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "$VERSION_CODENAME") stable" \
    > /etc/apt/sources.list.d/docker.list
  apt-get update -y
  apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
fi
systemctl enable --now docker
usermod -aG docker "$TARGET_USER"

echo "==> Noyau : SonarQube (Elasticsearch) exige vm.max_map_count >= 262144"
cat > /etc/sysctl.d/99-sonarqube.conf <<'EOF'
vm.max_map_count=262144
fs.file-max=131072
EOF
sysctl --system >/dev/null

echo "==> Swap de 4 Go (les builds Maven/Angular pointent la mémoire)"
if ! swapon --show | grep -q /swapfile; then
  fallocate -l 4G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  grep -q '/swapfile' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

echo "==> Pare-feu de la VM : ouvrir 80 et 443 (les images Oracle bloquent tout sauf SSH par iptables)"
for port in 80 443; do
  iptables -C INPUT -p tcp --dport "$port" -j ACCEPT 2>/dev/null \
    || iptables -I INPUT 1 -p tcp --dport "$port" -j ACCEPT
done
netfilter-persistent save

if [[ "$(uname -m)" == "aarch64" ]]; then
  echo "==> VM ARM64 : émulation amd64 (les images pour AKS sont construites en linux/amd64)"
  docker run --privileged --rm tonistiigi/binfmt --install amd64
else
  echo "==> VM $(uname -m) : pas d'émulation nécessaire"
fi

echo "==> Répertoire Jenkins (UID 1000 = utilisateur jenkins du conteneur)"
install -d -o 1000 -g 1000 -m 0750 /opt/jenkins/home
install -d -o 1000 -g 1000 -m 0750 /opt/jenkins/cache

echo
echo "Terminé. Déconnectez-vous puis reconnectez-vous (groupe docker), puis :"
echo "  cd <repo>/docker && cp .env.example .env && nano .env"
echo "  DOCKER_GID à renseigner avec :  stat -c %g /var/run/docker.sock"
echo "  docker compose up -d --build"
