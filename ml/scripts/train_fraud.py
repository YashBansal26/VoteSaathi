"""Generate synthetic voting logs, train the Isolation Forest and write models/fraud_iforest.joblib + metrics.

    python scripts/train_fraud.py
"""
import json
import sys
from datetime import datetime, timezone
from pathlib import Path

import joblib
import numpy as np
from sklearn.metrics import average_precision_score, f1_score, precision_score, recall_score, roc_auc_score

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))
from votesaathi_ml import __version__  # noqa: E402
from votesaathi_ml.features import FEATURES, build_features  # noqa: E402
from votesaathi_ml.fraud import anomaly_score, feature_quantiles, rule_flags, train_iforest  # noqa: E402
from votesaathi_ml.synth import generate  # noqa: E402


def evaluate(y, flags, scores=None):
    m = {"precision": round(precision_score(y, flags, zero_division=0), 3),
         "recall": round(recall_score(y, flags), 3),
         "f1": round(f1_score(y, flags), 3),
         "false_positive_rate": round(float(flags[y == 0].mean()), 4),
         "flagged": int(flags.sum())}
    if scores is not None:
        m["roc_auc"] = round(roc_auc_score(y, scores), 3)
        m["pr_auc"] = round(average_precision_score(y, scores), 3)
    return m


def main():
    out_data = ROOT / "datasets" / "synthetic"
    out_data.mkdir(parents=True, exist_ok=True)
    train = generate(seed=7, day="2026-04-19")    # model is fitted on this (labels ignored)
    val = generate(seed=11, day="2026-04-26")     # only used to pick the alert threshold
    test = generate(seed=23, day="2026-05-07")    # held-out election for the reported metrics
    train.to_csv(out_data / "voting_logs_train.csv", index=False)
    test.to_csv(out_data / "voting_logs_test.csv", index=False)

    Xtr, Xva, Xte = build_features(train), build_features(val), build_features(test)
    yva = val["is_fraud"].to_numpy()

    # hyperparameters: best PR-AUC on the validation election (the test election stays untouched)
    search = []
    for ms in (1024, 4096, 8192):
        for mf in (0.6, 1.0):
            m = train_iforest(Xtr, max_samples=ms, max_features=mf)
            search.append({"max_samples": ms, "max_features": mf,
                           "val_pr_auc": round(average_precision_score(yva, anomaly_score(m, Xva)), 4)})
            print(search[-1])
    best = max(search, key=lambda r: r["val_pr_auc"])
    model = train_iforest(Xtr, max_samples=best["max_samples"], max_features=best["max_features"])

    # threshold: best F1 on the validation election
    sva = anomaly_score(model, Xva)
    grid = np.quantile(sva, np.linspace(0.90, 0.995, 120))
    f1s = [f1_score(yva, sva >= t) for t in grid]
    thr = float(grid[int(np.argmax(f1s))])

    ste = anomaly_score(model, Xte)
    yte = test["is_fraud"].to_numpy()
    pred = ste >= thr
    rules = rule_flags(Xte)["any"].to_numpy()

    per = {}
    for scen, g in test.groupby("scenario"):
        idx = g.index.to_numpy()
        per[scen] = {"votes": int(len(idx)),
                     "iforest_flagged_pct" if scen == "normal" else "iforest_recall": round(float(pred[idx].mean()), 3),
                     "rules_flagged_pct" if scen == "normal" else "rules_recall": round(float(rules[idx].mean()), 3)}

    report = {
        "model": "IsolationForest", "version": __version__,
        "trained_at": datetime.now(timezone.utc).isoformat(timespec="seconds"),
        "data": {"train_votes": int(len(train)), "test_votes": int(len(test)),
                 "test_fraud_votes": int(yte.sum()), "test_fraud_rate": round(float(yte.mean()), 4),
                 "note": "Synthetic voting logs with labelled, injected fraud. Labels are not used for training."},
        "features": FEATURES,
        "hyperparameter_search": search, "chosen": best,
        "threshold": round(thr, 4),
        "test": {"isolation_forest": evaluate(yte, pred, ste), "rule_baseline": evaluate(yte, rules)},
        "test_by_scenario": per,
    }
    (ROOT / "models").mkdir(exist_ok=True)
    joblib.dump({"model": model, "threshold": thr, "quantiles": feature_quantiles(Xtr[anomaly_score(model, Xtr) < thr]),
                 "features": FEATURES, "version": __version__, "metrics": report["test"]},
                ROOT / "models" / "fraud_iforest.joblib")
    (ROOT / "models" / "fraud_metrics.json").write_text(json.dumps(report, indent=2))
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
