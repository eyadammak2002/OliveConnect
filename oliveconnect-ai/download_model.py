from inference import get_model
import os

API_KEY = os.environ["ROBOFLOW_API_KEY"]

model = get_model(
    model_id="olive-tree-diseases-wtpki/1",
    api_key=API_KEY
)

print("Modèle chargé avec succès !")