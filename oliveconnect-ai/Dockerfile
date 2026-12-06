FROM python:3.11-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    PIP_DISABLE_PIP_VERSION_CHECK=1

WORKDIR /app

# Correctifs de sécurité Debian publiés depuis la construction de l'image de base, puis retrait des
# outils de build inutiles à l'exécution (setuptools/wheel embarquent des bibliothèques vulnérables).
RUN apt-get update \
 && apt-get upgrade -y --no-install-recommends \
 && rm -rf /var/lib/apt/lists/* \
 && pip uninstall -y setuptools wheel || true

# Utilisateur non-root (UID/GID fixes)
RUN groupadd --system --gid 10001 app \
 && useradd --system --uid 10001 --gid app --home-dir /app --shell /usr/sbin/nologin app

COPY requirements.txt .
RUN pip install -r requirements.txt

COPY --chown=app:app app.py .

USER 10001:10001
EXPOSE 8000

# Le modèle (Roboflow) est chargé au démarrage : /health répond 503 tant qu'il n'est pas prêt.
# start-period large pour le chargement du modèle. PORT est injecté par Render ; 8000 par défaut.
HEALTHCHECK --interval=30s --timeout=5s --start-period=180s --retries=3 \
  CMD python -c "import os,urllib.request; urllib.request.urlopen('http://127.0.0.1:%s/health' % os.getenv('PORT','8000'), timeout=4)" || exit 1

# ROBOFLOW_API_KEY doit être fourni à l'exécution (jamais dans l'image).
CMD ["sh", "-c", "exec uvicorn app:app --host 0.0.0.0 --port ${PORT:-8000}"]
