"""FastAPI service the Java app calls. Run with:

    uvicorn votesaathi_ml.api:app --port 8001

Endpoints
    GET  /health            which models are loaded, with their test metrics
    POST /fraud/score       anomaly score for each vote, plus plain-English reasons for flagged ones
    POST /turnout/predict   expected final turnout (percent) with an 80% range, per constituency
"""
from __future__ import annotations

import os
from datetime import datetime
from pathlib import Path
from typing import Optional

import joblib
import numpy as np
import pandas as pd
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

from . import __version__
from .fraud import score_events
from .turnout import CAT_FEATURES, HIST_FEATURES, NUM_FEATURES

MODEL_DIR = Path(os.environ.get("VOTESAATHI_ML_MODELS", Path(__file__).resolve().parent.parent / "models"))
MAX_VOTES = 200_000


def _load(name: str):
    p = MODEL_DIR / name
    return joblib.load(p) if p.exists() else None


FRAUD = _load("fraud_iforest.joblib")
TURNOUT = _load("turnout.joblib")

app = FastAPI(title="VoteSaathi ML", version=__version__,
              description="Vote anomaly detection (Isolation Forest) and turnout prediction (gradient boosting).")


# ---------- schemas ----------
class Vote(BaseModel):
    vote_id: str = Field(..., description="Any id; echoed back")
    voter: str = Field(..., description="Opaque voter id. Send a hash, never the EPIC number")
    constituency: str
    voted_at: datetime
    source: Optional[str] = Field(None, description="Hashed device/network id. 'kit:...' for booth kits")
    registered_at: Optional[datetime] = None
    age: Optional[float] = None
    otp_wrong: Optional[int] = Field(None, description="Wrong OTPs for this voter in the last 24 h")
    face_failed: Optional[int] = Field(None, description="Failed face checks for this voter in the last 24 h")


class FraudRequest(BaseModel):
    votes: list[Vote] = Field(..., description="Send every vote of the election (or the last 24 h): burst and "
                                               "shared-device features are computed across the whole batch")
    threshold: Optional[float] = Field(None, description="Override the trained alert threshold")


class VoteScore(BaseModel):
    vote_id: str
    score: float
    anomaly: bool
    reasons: list[str]


class FraudResponse(BaseModel):
    model: str
    version: str
    threshold: float
    scored: int
    flagged: int
    results: list[VoteScore]


class Constituency(BaseModel):
    id: str
    state: Optional[str] = Field(None, description="Indian state or UT name, e.g. 'Bihar'. Unknown -> national pattern")
    category: Optional[str] = Field("GEN", description="GEN, SC or ST")
    electors: Optional[int] = None
    women_share: Optional[float] = Field(None, ge=0, le=1)
    electors_per_station: Optional[float] = None
    candidates: Optional[int] = None
    days_into_schedule: Optional[float] = Field(None, description="Days after the first polling day of the election")
    previous_turnout: Optional[float] = Field(None, ge=0, le=100, description="Turnout % at the last election")


class TurnoutRequest(BaseModel):
    constituencies: list[Constituency]


class TurnoutResult(BaseModel):
    id: str
    predicted_pct: float
    low_pct: float
    high_pct: float
    model: str


class TurnoutResponse(BaseModel):
    version: str
    results: list[TurnoutResult]


# ---------- routes ----------
@app.get("/health")
def health():
    return {
        "status": "ok" if FRAUD and TURNOUT else "degraded",
        "version": __version__,
        "models": {
            "fraud": None if FRAUD is None else {"type": "IsolationForest", "threshold": round(FRAUD["threshold"], 4),
                                                 "test_metrics": FRAUD["metrics"]["isolation_forest"]},
            "turnout": None if TURNOUT is None else {"type": "GradientBoostingRegressor", "test_metrics": TURNOUT["metrics"]},
        },
    }


@app.post("/fraud/score", response_model=FraudResponse)
def fraud_score(req: FraudRequest):
    if FRAUD is None:
        raise HTTPException(503, "Fraud model not trained. Run scripts/train_fraud.py")
    if len(req.votes) > MAX_VOTES:
        raise HTTPException(413, f"At most {MAX_VOTES} votes per request")
    thr = FRAUD["threshold"] if req.threshold is None else req.threshold
    if not req.votes:
        return FraudResponse(model="IsolationForest", version=__version__, threshold=thr, scored=0, flagged=0, results=[])
    events = pd.DataFrame([v.model_dump() for v in req.votes])
    res = score_events(FRAUD, events, thr)
    results = [VoteScore(vote_id=r.vote_id, score=float(r.score), anomaly=bool(r.anomaly), reasons=r.reasons)
               for r in res.itertuples()]
    return FraudResponse(model="IsolationForest", version=__version__, threshold=round(thr, 4), scored=len(results),
                         flagged=int(res["anomaly"].sum()), results=results)


@app.post("/turnout/predict", response_model=TurnoutResponse)
def turnout_predict(req: TurnoutRequest):
    if TURNOUT is None:
        raise HTTPException(503, "Turnout model not trained. Run scripts/train_turnout.py")
    d = TURNOUT["defaults"]
    out = []
    for c in req.constituencies:
        cat = (c.category or "GEN").upper()
        row = {
            "state": c.state if c.state in TURNOUT["states"] else "unknown",
            "category": cat if cat in ("GEN", "SC", "ST") else "GEN",
            "log_electors": float(np.log(c.electors)) if c.electors and c.electors > 0 else d["log_electors"],
            "women_share": c.women_share if c.women_share is not None else d["women_share"],
            "electors_per_station": c.electors_per_station or d["electors_per_station"],
            "candidates": c.candidates or d["candidates"],
            "days_into_schedule": c.days_into_schedule if c.days_into_schedule is not None else d["days_into_schedule"],
        }
        hist = c.previous_turnout is not None
        if hist:
            row["prev_turnout"] = c.previous_turnout
        key = "with_history" if hist else "no_history"
        cols = CAT_FEATURES + (HIST_FEATURES if hist else NUM_FEATURES)
        p = float(TURNOUT[key].predict(pd.DataFrame([row])[cols])[0])
        lo_off, hi_off = TURNOUT["interval_80"][key]
        clamp = lambda v: round(min(100.0, max(0.0, v)), 1)  # noqa: E731
        out.append(TurnoutResult(id=c.id, predicted_pct=clamp(p), low_pct=clamp(p + lo_off), high_pct=clamp(p + hi_off),
                                 model=key))
    return TurnoutResponse(version=__version__, results=out)
