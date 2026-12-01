"""Isolation Forest anomaly model for votes, plus the rule-based baseline it is compared against."""
from __future__ import annotations

import numpy as np
import pandas as pd
from sklearn.ensemble import IsolationForest

from .features import FEATURES, LABELS, RAW, build_features

# Which way is "unusual" for each feature when explaining a flag.
_DIRECTION = {
    "hour_ist": "both", "log_mins_since_reg": "low", "same_source_30m": "high", "bucket_ratio": "high",
    "age": "high", "otp_wrong": "high", "face_failed": "high",
}


def train_iforest(X: pd.DataFrame, seed: int = 42, n_estimators: int = 300, max_samples: int = 8192,
                  max_features: float = 0.6) -> IsolationForest:
    model = IsolationForest(n_estimators=n_estimators, max_samples=min(max_samples, len(X)), max_features=max_features,
                            contamination="auto", random_state=seed, n_jobs=-1)
    model.fit(X[FEATURES].to_numpy())
    return model


def anomaly_score(model: IsolationForest, X: pd.DataFrame) -> np.ndarray:
    """0..1, higher = more unusual (the negated Isolation Forest score from the original paper)."""
    return -model.score_samples(X[FEATURES].to_numpy())


def feature_quantiles(X: pd.DataFrame) -> dict:
    return {f: {"p005": float(X[f].quantile(0.005)), "p50": float(X[f].median()),
                "p995": float(X[f].quantile(0.995))} for f in RAW}


def explain_row(row: pd.Series, q: dict) -> list[str]:
    """Plain-English reasons: features that sit outside 99% of normal training votes."""
    out = []
    for f in RAW:
        v, lo, hi = row[f], q[f]["p005"], q[f]["p995"]
        d = _DIRECTION[f]
        if f == "hour_ist" and (v < lo or v > hi):
            h, m = int(v), int(round((v - int(v)) * 60)) % 60
            out.append(f"voted at {h:02d}:{m:02d} IST, outside normal polling hours")
        elif f == "log_mins_since_reg" and d == "low" and v < lo:
            out.append(f"voted {np.expm1(v):.0f} minutes after joining the roll")
        elif f == "same_source_30m" and v > hi:
            out.append(f"{int(v)} different electors used the same device within 30 minutes")
        elif f == "bucket_ratio" and v > hi:
            out.append(f"part of a burst: {v:.1f}x the constituency's usual votes per 10 minutes")
        elif f == "age" and v > hi:
            out.append(f"elector age {int(v)} is unusually high")
        elif f in ("otp_wrong", "face_failed") and v > hi:
            out.append(f"{int(v)} {LABELS[f]} in the last 24 hours")
    return out


def rule_flags(X: pd.DataFrame) -> pd.DataFrame:
    """Per-vote versions of the explainable rules in the Java FraudService, used as a baseline."""
    r = pd.DataFrame(index=X.index)
    r["burst"] = X["bucket_ratio"] >= 4
    r["same_device"] = X["same_source_30m"] >= 4
    r["night"] = X["hour_ist"] < 5
    r["fresh_elector"] = np.expm1(X["log_mins_since_reg"]) <= 15
    r["otp_guessing"] = X["otp_wrong"] >= 5
    r["face_failed"] = X["face_failed"] >= 2
    r["any"] = r.any(axis=1)
    return r


def score_events(bundle: dict, events: pd.DataFrame, threshold: float | None = None) -> pd.DataFrame:
    """Score raw vote events with a saved model bundle. Returns vote_id, score, anomaly, reasons."""
    X = build_features(events)
    s = anomaly_score(bundle["model"], X)
    thr = bundle["threshold"] if threshold is None else threshold
    flagged = s >= thr
    reasons = [explain_row(X.iloc[i], bundle["quantiles"]) if flagged[i] else [] for i in range(len(X))]
    ids = events["vote_id"].astype(str).to_numpy() if "vote_id" in events else np.arange(len(X)).astype(str)
    return pd.DataFrame({"vote_id": ids, "score": np.round(s, 4), "anomaly": flagged, "reasons": reasons})
