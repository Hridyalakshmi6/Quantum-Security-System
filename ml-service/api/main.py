"""ML service entry point. Stateless inference API called only by the Java backend."""
import os
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, ConfigDict, Field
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
# ---- Task 2.9: train a per-user model from real browser enrolment windows ----
from authentication.enrolment_train import train_from_samples


class TrainRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")
    user_id: str
    genuine: list[list[float]]     # the user's own windows
    impostors: list[list[float]]   # windows from other enrolled users (same browser pipeline)


@app.post("/ml/authentication/train")
def train_model(req: TrainRequest, x_internal_key: str | None = Header(default=None)):
    require_key(x_internal_key)
    try:
        meta = train_from_samples(req.user_id, req.genuine, req.impostors)
    except ValueError as e:
        raise HTTPException(status_code=422, detail=str(e))
    _cache.pop(req.user_id, None)   # use the freshly trained model on the next score
    return {"threshold": meta["threshold"], "n_train": meta["n_train"], "n_val": meta["n_val"],
            "n_genuine": meta["n_genuine"], "n_impostor": meta["n_impostor"],
            "data_source": meta["data_source"]}


# ---- Task 5.3: host intrusion detection (model trained on SYNTHETIC data) ----
from host_detection.serving import host_score


class HostWindow(BaseModel):
    model_config = ConfigDict(extra="forbid")   # unknown fields are rejected
    failed_logins: int = Field(ge=0, le=10000)
    denied_file_access: int = Field(ge=0, le=10000)
    restricted_resource_hits: int = Field(ge=0, le=10000)
    process_launches: int = Field(ge=0, le=10000)
    suspicious_processes: int = Field(ge=0, le=10000)
    config_change_attempts: int = Field(ge=0, le=10000)
    off_hours: int = Field(ge=0, le=1)
    distinct_resources: int = Field(ge=0, le=10000)


@app.post("/ml/host/predict")
def host_predict(w: HostWindow, x_internal_key: str | None = Header(default=None)):
    require_key(x_internal_key)
    try:
        return host_score(w.model_dump())
    except FileNotFoundError:
        raise HTTPException(status_code=503, detail="host model not trained")
