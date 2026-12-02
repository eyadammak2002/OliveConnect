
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

model: Any = None
model_error: str | None = None


def load_model() -> Any:
    api_key = os.getenv("ROBOFLOW_API_KEY")
    if not api_key:
        raise RuntimeError("ROBOFLOW_API_KEY n'est pas configurée.")

    from inference import get_model

    return get_model(model_id=MODEL_ID, api_key=api_key)


async def initialize_model():
    global model, model_error

    try:
        logger.info("Chargement du modèle Roboflow...")
        model = await asyncio.to_thread(load_model)
        logger.info("Modèle Roboflow chargé avec succès.")
    except Exception:
        model_error = "Impossible de charger le modèle IA."
        logger.exception("Erreur pendant le chargement du modèle Roboflow.")


@asynccontextmanager
async def lifespan(_: FastAPI):
    asyncio.create_task(initialize_model())
    yield


app = FastAPI(title="OliveConnect AI Diagnosis", lifespan=lifespan)


@app.get("/health")
def health() -> dict[str, str]:
    if model is None:
        if model_error:
            raise HTTPException(status_code=503, detail=model_error)
        raise HTTPException(
            status_code=503,
            detail="Le modèle IA est en cours de chargement."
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

    current_model = model

    if current_model is None:
        raise HTTPException(
            status_code=503,
            detail="Le modèle IA n'est pas encore disponible."
        )

    try:
        inference_result = await asyncio.to_thread(
            current_model.infer, pil_image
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
