"""Train the turnout models on real 2019 and 2024 Lok Sabha constituency data and write models/turnout.joblib.

    python scripts/train_turnout.py
"""
import json
import sys
from datetime import datetime, timezone
from pathlib import Path

import joblib
import numpy as np
from sklearn.model_selection import KFold, cross_val_predict

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))
from votesaathi_ml import __version__  # noqa: E402
from votesaathi_ml.turnout import (CAT_FEATURES, HIST_FEATURES, NUM_FEATURES, load_raw, make_model,  # noqa: E402
                                   metrics, with_previous)


def main():
    df = load_raw()
    d19, d24 = df[df.year == 2019], df[df.year == 2024]
    cols = CAT_FEATURES + NUM_FEATURES

    # 1) no-history model: train on 2019, test on the 2024 election it has never seen
    m = make_model(NUM_FEATURES).fit(d19[cols], d19["turnout"])
    pred24 = m.predict(d24[cols])
    state_mean = d24["state"].map(d19.groupby("state")["turnout"].mean()).fillna(d19["turnout"].mean())
    no_hist = {
        "split": "train 2019 (543 seats) -> test 2024 (542 seats)",
        "model": metrics(d24["turnout"], pred24),
        "baseline_national_mean_2019": metrics(d24["turnout"], np.full(len(d24), d19["turnout"].mean())),
        "baseline_state_mean_2019": metrics(d24["turnout"], state_mean),
    }

    # 2) with-history model: predict 2024 from 2024 features + 2019 turnout, 5-fold cross-validation
    h = with_previous(df)
    hcols = CAT_FEATURES + HIST_FEATURES
    kf = KFold(n_splits=5, shuffle=True, random_state=42)
    cv = cross_val_predict(make_model(HIST_FEATURES), h[hcols], h["turnout"], cv=kf)
    swing = h["turnout"].mean() - h["prev_turnout"].mean()
    with_hist = {
        "split": "5-fold cross-validation on 541 seats that exist in both 2019 and 2024",
        "model": metrics(h["turnout"], cv),
        "baseline_same_as_last_time": metrics(h["turnout"], h["prev_turnout"]),
        "baseline_last_time_plus_national_swing": metrics(h["turnout"], h["prev_turnout"] + swing),
    }
    resid_hist = h["turnout"].to_numpy() - cv

    # final models on all the data, with 80% prediction intervals from out-of-sample residuals
    final_nh = make_model(NUM_FEATURES).fit(df[cols], df["turnout"])
    cv_nh = cross_val_predict(make_model(NUM_FEATURES), df[cols], df["turnout"], cv=kf)
    resid_nh = df["turnout"].to_numpy() - cv_nh
    final_h = make_model(HIST_FEATURES).fit(h[hcols], h["turnout"])

    defaults = {
        "state": None, "category": "GEN",
        "log_electors": float(df["log_electors"].median()), "women_share": float(df["women_share"].median()),
        "electors_per_station": float(df["electors_per_station"].median()), "candidates": float(df["candidates"].median()),
        "days_into_schedule": 0.0,
    }
    gbr = final_nh.named_steps["gbr"]
    names = final_nh.named_steps["pre"].get_feature_names_out()
    imp = {}
    for n, v in zip(names, gbr.feature_importances_):
        key = n.split("__", 1)[1]
        key = "state" if key.startswith("state_") else "category" if key.startswith("category_") else key
        imp[key] = imp.get(key, 0) + float(v)

    report = {
        "model": "GradientBoostingRegressor", "version": __version__,
        "trained_at": datetime.now(timezone.utc).isoformat(timespec="seconds"),
        "data": "Lok Sabha 2019 and 2024 constituency-wise summary (Election Commission of India figures, via India Data Portal)",
        "target": "turnout, percent of electors who voted",
        "no_history": no_hist, "with_history": with_hist,
        "interval_80": {"no_history": [round(float(np.quantile(resid_nh, 0.1)), 2), round(float(np.quantile(resid_nh, 0.9)), 2)],
                        "with_history": [round(float(np.quantile(resid_hist, 0.1)), 2), round(float(np.quantile(resid_hist, 0.9)), 2)]},
        "feature_importance_no_history": {k: round(v, 3) for k, v in sorted(imp.items(), key=lambda x: -x[1])},
        "states": sorted(df["state"].unique().tolist()),
    }
    (ROOT / "models").mkdir(exist_ok=True)
    joblib.dump({"no_history": final_nh, "with_history": final_h, "defaults": defaults,
                 "interval_80": report["interval_80"], "states": report["states"], "version": __version__,
                 "metrics": {"no_history": no_hist["model"], "with_history": with_hist["model"]}},
                ROOT / "models" / "turnout.joblib")
    (ROOT / "models" / "turnout_metrics.json").write_text(json.dumps(report, indent=2))
    print(json.dumps({k: v for k, v in report.items() if k != "states"}, indent=2))


if __name__ == "__main__":
    main()
