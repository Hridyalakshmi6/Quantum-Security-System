"""ML service entry point. Stateless inference API called only by the Java backend."""
import os
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel
from authentication.model_store import load_bundle, score

app = FastAPI(title="QSS ML Service", version="0.1.0")

INTERNAL_KEY = os.environ.get("ML_INTERNAL_KEY")


def require_key(x_internal_key: str | None):
    # Refuse to run unprotected: a missing server key is a configuration error.
    if not INTERNAL_KEY:
        raise HTTPException(status_code=500, detail="ML_INTERNAL_KEY not configured")
    if x_internal_key != INTERNAL_KEY:
        raise HTTPException(status_code=401, detail="Invalid internal key")


@app.get("/ml/health")
def health(x_internal_key: str | None = Header(default=None)):
    require_key(x_internal_key)
    return {"status": "UP", "service": "ml-service"}

class AuthRequest(BaseModel):
    user_id: str
    features: list[float]


_cache: dict = {}


@app.post("/ml/authentication/predict")
def predict(req: AuthRequest, x_internal_key: str | None = Header(default=None)):
    require_key(x_internal_key)
    try:
        if req.user_id not in _cache:
            _cache[req.user_id] = load_bundle(req.user_id)
        return score(_cache[req.user_id], req.features)
    except FileNotFoundError:
        raise HTTPException(status_code=404, detail="no model for this user")
    except ValueError as e:
        raise HTTPException(status_code=422, detail=str(e))