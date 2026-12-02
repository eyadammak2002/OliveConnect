
import asyncio
import io
import logging
import os
from contextlib import asynccontextmanager
from typing import Any

from fastapi import FastAPI, File, Form, HTTPException, UploadFile
from PIL import Image, UnidentifiedImageError

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

MODEL_ID = "olive-tree-diseases-wtpki/1"
MAX_IMAGE_BYTES = 5 * 1024 * 1024

inference_client: Any = None


@asynccontextmanager
async def lifespan(_: FastAPI):
    global inference_client
    api_key = os.getenv("ROBOFLOW_API_KEY")
    if not api_key:
        logger.error("ROBOFLOW_API_KEY n'est pas configurée — /api/analyze retournera 503.")
    else:
        from inference_sdk import InferenceHTTPClient
        inference_client = InferenceHTTPClient(
            api_url="https://detect.roboflow.com",
            api_key=api_key,
        )
        logger.info("Client Roboflow initialisé.")
    yield


app = FastAPI(title="OliveConnect AI Diagnosis", lifespan=lifespan)


@app.get("/health")
def health() -> dict[str, str]:
    if inference_client is None:
        raise HTTPException(
            status_code=503,
            detail="Client IA non disponible (ROBOFLOW_API_KEY manquante)."
        )
    return {"status": "ok", "model": MODEL_ID}


@app.post("/api/analyze")
async def analyze(
    image: UploadFile = File(...),
    image_type: str = Form(default="LEAF"),
) -> dict[str, Any]:

    if image_type.upper() not in {"LEAF", "BRANCH", "FRUIT"}:
        raise HTTPException(status_code=400, detail="Type d'image invalide.")

    content_type = (image.content_type or "").lower()
    if content_type not in image_types_allowed():
        raise HTTPException(
            status_code=400,
            detail="Formats acceptés : JPG, JPEG ou PNG."
        )

    content = await image.read(MAX_IMAGE_BYTES + 1)

    if len(content) > MAX_IMAGE_BYTES:
        raise HTTPException(status_code=413, detail="L'image dépasse 5 Mo.")

    try:
        pil_image = Image.open(io.BytesIO(content))
        pil_image.verify()
        pil_image = Image.open(io.BytesIO(content)).convert("RGB")
    except (UnidentifiedImageError, OSError):
        raise HTTPException(
            status_code=400,
            detail="Le fichier n'est pas une image valide."
        )

    current_client = inference_client

    if current_client is None:
        raise HTTPException(
            status_code=503,
            detail="Le modèle IA n'est pas disponible (ROBOFLOW_API_KEY manquante)."
        )

    try:
        inference_result = await asyncio.to_thread(
            current_client.infer, pil_image, model_id=MODEL_ID
        )
    except Exception as exc:
        raise HTTPException(
            status_code=502,
            detail="Le modèle IA n'a pas pu analyser l'image."
        ) from exc

    response = inference_result

    if isinstance(response, list) and response:
        response = response[0]

    if hasattr(response, "model_dump"):
        response = response.model_dump(by_alias=True)
    elif hasattr(response, "dict"):
        response = response.dict(by_alias=True)

    predictions = (
        response.get("predictions", [])
        if isinstance(response, dict)
        else []
    )

    normalized = []

    for prediction in predictions:
        if hasattr(prediction, "model_dump"):
            prediction = prediction.model_dump(by_alias=True)
        elif hasattr(prediction, "dict"):
            prediction = prediction.dict(by_alias=True)

        if not isinstance(prediction, dict):
            continue

        class_name = prediction.get("class_name") or prediction.get("class")
        confidence = prediction.get("confidence")

        x = prediction.get("x")
        y = prediction.get("y")
        width = prediction.get("width")
        height = prediction.get("height")

        if class_name is None or confidence is None:
            continue

        normalized.append({
            "class_name": str(class_name),
            "confidence": float(confidence),
            "x": float(x or 0),
            "y": float(y or 0),
            "width": float(width or 0),
            "height": float(height or 0),
        })

    return {
        "predictions": normalized,
        "image_width": pil_image.width,
        "image_height": pil_image.height,
    }


def image_types_allowed() -> tuple[str, str, str, str]:
    return (
        "image/jpeg",
        "image/jpg",
        "image/png",
        "application/octet-stream",
    )
