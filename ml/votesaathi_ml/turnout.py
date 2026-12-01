"""Turnout prediction trained on real Lok Sabha results (2019 and 2024, Election Commission of India figures).

Two models:
  * "no_history": predicts a constituency's final turnout from what is known before polling day (state, SC/ST
    reservation, electorate size, share of women electors, electors per polling station, number of candidates and
    how far into the multi-phase schedule it votes). Used for new constituencies, such as the app's own.
  * "with_history": the same features plus the constituency's turnout at the previous election. Much more accurate
    when that number is known.
"""
from __future__ import annotations

from pathlib import Path

import numpy as np
import pandas as pd
from sklearn.compose import ColumnTransformer
from sklearn.ensemble import GradientBoostingRegressor
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import OneHotEncoder

RAW = Path(__file__).resolve().parent.parent / "datasets" / "raw" / "lok_sabha_pc_summary_2019_2024.csv"

CATEGORY = {"General": "GEN", "Scheduled Caste": "SC", "Scheduled Tribe": "ST"}
CAT_FEATURES = ["state", "category"]
NUM_FEATURES = ["log_electors", "women_share", "electors_per_station", "candidates", "days_into_schedule"]
HIST_FEATURES = NUM_FEATURES + ["prev_turnout"]


def load_raw(path: Path = RAW) -> pd.DataFrame:
    """One row per constituency per year with the modelling columns and the target `turnout` (percent)."""
    d = pd.read_csv(path)
    d["polling_date"] = pd.to_datetime(d["polling_date"])
    first = d.groupby("year")["polling_date"].transform("min")
    out = pd.DataFrame({
        "year": d["year"],
        "state": d["state_name"].str.strip(),
        "state_code": d["state_code"],
        "pc_code": d["pc_code"],
        "pc_name": d["pc_name"],
        "category": d["majority_caste"].map(CATEGORY).fillna("GEN"),
        "electors": d["total_electors_total"],
        "log_electors": np.log(d["total_electors_total"]),
        "women_share": d["total_electors_women"] / d["total_electors_total"],
        "electors_per_station": d["avg_electors_per_polling_station"],
        "candidates": d["contested_candidates_total"],
        "days_into_schedule": (d["polling_date"] - first).dt.days,
        "turnout": d["polling_per_total"].astype(float),
    })
    return out


def with_previous(df: pd.DataFrame) -> pd.DataFrame:
    """2024 rows joined to the same constituency's 2019 turnout (541 of 542 seats match)."""
    prev = df[df.year == 2019][["state_code", "pc_code", "turnout"]].rename(columns={"turnout": "prev_turnout"})
    return df[df.year == 2024].merge(prev, on=["state_code", "pc_code"], how="inner")


def make_model(num_features: list[str], seed: int = 42) -> Pipeline:
    pre = ColumnTransformer([
        ("cat", OneHotEncoder(handle_unknown="ignore"), CAT_FEATURES),
        ("num", "passthrough", num_features),
    ])
    gbr = GradientBoostingRegressor(n_estimators=400, learning_rate=0.03, max_depth=3, subsample=0.8,
                                    min_samples_leaf=5, random_state=seed)
    return Pipeline([("pre", pre), ("gbr", gbr)])


def metrics(y_true, y_pred) -> dict:
    y_true, y_pred = np.asarray(y_true, float), np.asarray(y_pred, float)
    err = y_pred - y_true
    ss_res = float((err ** 2).sum())
    ss_tot = float(((y_true - y_true.mean()) ** 2).sum())
    return {"mae": round(float(np.abs(err).mean()), 3), "rmse": round(float(np.sqrt((err ** 2).mean())), 3),
            "r2": round(1 - ss_res / ss_tot, 3), "n": int(len(y_true))}
