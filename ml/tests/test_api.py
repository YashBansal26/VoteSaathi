"""API tests. Run after training: python -m pytest tests"""
from datetime import datetime, timedelta, timezone

from fastapi.testclient import TestClient

from votesaathi_ml.api import app

client = TestClient(app)
T0 = datetime(2026, 4, 19, 4, 0, tzinfo=timezone.utc)  # 09:30 IST


def _normal(n=300):
    votes = []
    for i in range(n):
        votes.append({"vote_id": f"n{i}", "voter": f"h{i}", "constituency": f"AC-{i % 3}",
                      "voted_at": (T0 + timedelta(minutes=2 * i)).isoformat(), "source": f"dev{i}",
                      "registered_at": "2020-01-01T00:00:00Z", "age": 25 + i % 50, "otp_wrong": 0, "face_failed": 0})
    return votes


def test_health():
    r = client.get("/health")
    assert r.status_code == 200
    assert r.json()["status"] == "ok"


def test_fraud_flags_obvious_attack_not_normal_votes():
    votes = _normal()
    # 30 votes in 5 minutes from one device, at 02:30 IST, for electors added minutes earlier
    night = datetime(2026, 4, 18, 21, 0, tzinfo=timezone.utc)
    for j in range(30):
        t = night + timedelta(seconds=10 * j)
        votes.append({"vote_id": f"f{j}", "voter": f"g{j}", "constituency": "AC-0", "voted_at": t.isoformat(),
                      "source": "one-phone", "registered_at": (t - timedelta(minutes=5)).isoformat(), "age": 30})
    r = client.post("/fraud/score", json={"votes": votes})
    assert r.status_code == 200
    body = r.json()
    res = {x["vote_id"]: x for x in body["results"]}
    assert all(res[f"f{j}"]["anomaly"] for j in range(30))
    assert sum(res[f"n{i}"]["anomaly"] for i in range(300)) <= 6
    assert res["f0"]["reasons"], "flagged votes should carry reasons"


def test_fraud_empty_batch():
    r = client.post("/fraud/score", json={"votes": []})
    assert r.status_code == 200 and r.json()["scored"] == 0


def test_turnout_predict_ranges():
    r = client.post("/turnout/predict", json={"constituencies": [
        {"id": "a", "state": "Kerala", "category": "GEN", "electors": 1400000},
        {"id": "b", "state": "Bihar", "category": "SC", "previous_turnout": 55.0},
        {"id": "c"},
    ]})
    assert r.status_code == 200
    out = {x["id"]: x for x in r.json()["results"]}
    assert out["b"]["model"] == "with_history" and out["a"]["model"] == "no_history"
    for x in out.values():
        assert 0 <= x["low_pct"] <= x["predicted_pct"] <= x["high_pct"] <= 100
    assert 35 < out["b"]["predicted_pct"] < 75


def test_api_matches_offline_features():
    """Scoring through the API (JSON datetimes) must give the same flags as the training pipeline."""
    import pandas as pd
    from pathlib import Path
    import joblib
    from votesaathi_ml.fraud import score_events
    root = Path(__file__).resolve().parent.parent
    d = pd.read_csv(root / "datasets" / "synthetic" / "voting_logs_test.csv").head(4000)
    cols = ["vote_id", "voter", "constituency", "voted_at", "source", "registered_at", "age", "otp_wrong", "face_failed"]
    votes = [{k: (None if pd.isna(v) else v) for k, v in r.items()} for r in d[cols].to_dict("records")]
    api = client.post("/fraud/score", json={"votes": votes}).json()
    offline = score_events(joblib.load(root / "models" / "fraud_iforest.joblib"), d)
    assert api["flagged"] == int(offline["anomaly"].sum())
