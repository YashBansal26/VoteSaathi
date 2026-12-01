"""Turns raw vote events into the numeric features the anomaly model uses.

The same function is used for training (on synthetic logs) and at serving time (on events the Java app sends),
so the model never sees features computed two different ways.

Input columns (one row per vote):
    vote_id        any id, echoed back
    voter          opaque voter id (the app sends a hash, never the EPIC)
    constituency   constituency id
    voted_at       timestamp (timezone-aware or UTC)
    source         hashed device / network id, may be empty. Ids starting with "kit:" are booth kits.
    registered_at  when the voter joined the roll, may be empty
    age            voter age in years, may be empty
    otp_wrong      wrong OTPs for this voter in the last 24 h, may be empty
    face_failed    failed face checks for this voter in the last 24 h, may be empty
"""
from __future__ import annotations

import numpy as np
import pandas as pd

# Raw, human-readable measurements of each vote (used for explanations and the rule baseline).
RAW = [
    "hour_ist",          # time of day in IST, 0-24
    "log_mins_since_reg",  # log1p(minutes between joining the roll and voting)
    "same_source_30m",   # distinct voters using the same device/network within +-30 minutes
    "bucket_ratio",      # votes in this 10-minute window / the constituency's usual 10-minute count
    "age",
    "otp_wrong",
    "face_failed",
]

# What the model sees: each raw measurement turned into "how far past normal" (0 for an ordinary vote).
# Isolation Forest isolates points that stick out on any axis, so putting every ordinary vote at or near 0
# makes the unusual ones much easier to isolate than the raw values would (and the score stops depending on,
# say, whether a normal vote was at 9 AM or 4 PM).
FEATURES = [
    "hours_outside_day",   # hours before 6 AM or after 8 PM IST
    "reg_freshness",       # log-minutes short of one day between joining the roll and voting
    "extra_on_device",     # other voters on the same device within 30 min
    "burst_excess",        # how far the 10-minute vote count is above usual (ratio - 1, at least 0)
    "age_over_85",
    "otp_wrong",
    "face_failed",
]

# Human-readable names used in explanations.
LABELS = {
    "hour_ist": "time of day",
    "log_mins_since_reg": "time since joining the roll",
    "same_source_30m": "voters on the same device",
    "bucket_ratio": "burst of votes in the constituency",
    "age": "voter age",
    "otp_wrong": "wrong OTPs",
    "face_failed": "failed face checks",
}

IST = "Asia/Kolkata"
UNKNOWN_REG_MINUTES = 60 * 24 * 365  # treat an unknown registration date as "long ago" (normal)
MAX_REG_MINUTES = 60 * 24 * 365 * 5
DEFAULT_AGE = 40


def _epoch_seconds(t: pd.Series) -> np.ndarray:
    """Seconds since 1970, whatever the datetime resolution (pandas may store ns or us)."""
    return (t - pd.Timestamp(0, tz="UTC")).dt.total_seconds().to_numpy()


def _same_source_counts(df: pd.DataFrame, window_min: float = 30) -> np.ndarray:
    """For each vote, the number of distinct voters from the same source within +-window minutes."""
    out = np.ones(len(df), dtype=float)
    src = df["source"].fillna("").astype(str)
    mask = (src != "") & ~src.str.startswith("kit:")
    if not mask.any():
        return out
    sub = df.loc[mask, ["source", "voted_at", "voter"]].copy()
    sub["_pos"] = np.flatnonzero(mask.to_numpy())
    sub["_t"] = _epoch_seconds(sub["voted_at"]) / 60.0  # minutes
    for _, g in sub.groupby("source", sort=False):
        if len(g) == 1:
            continue
        g = g.sort_values("_t")
        t = g["_t"].to_numpy()
        voters = g["voter"].astype(str).to_numpy()
        pos = g["_pos"].to_numpy()
        lo = np.searchsorted(t, t - window_min, side="left")
        hi = np.searchsorted(t, t + window_min, side="right")
        for k in range(len(g)):
            out[pos[k]] = len(set(voters[lo[k]:hi[k]]))
    return out


def _bucket_ratio(df: pd.DataFrame, minutes: int = 10) -> np.ndarray:
    """Votes in the vote's 10-minute bucket divided by the median bucket of that constituency."""
    bucket = (_epoch_seconds(df["voted_at"]) // (minutes * 60)).astype("int64")
    key = df["constituency"].astype(str)
    counts = pd.DataFrame({"c": key, "b": bucket}).groupby(["c", "b"]).size()
    med = counts.groupby(level=0).median().clip(lower=1.0)
    n = counts.reindex(pd.MultiIndex.from_arrays([key, bucket])).to_numpy()
    m = med.reindex(key).to_numpy()
    return n / m


def build_features(events: pd.DataFrame) -> pd.DataFrame:
    """Return RAW + FEATURES columns, row-aligned with `events`."""
    df = events.copy().reset_index(drop=True)
    for col in ["source", "registered_at", "age", "otp_wrong", "face_failed"]:
        if col not in df:
            df[col] = np.nan
    if "voter" not in df:
        df["voter"] = df.index.astype(str)
    df["voted_at"] = pd.to_datetime(df["voted_at"], utc=True)
    reg = pd.to_datetime(df["registered_at"], utc=True, errors="coerce")

    local = df["voted_at"].dt.tz_convert(IST)
    mins = (df["voted_at"] - reg).dt.total_seconds() / 60.0
    mins = mins.where(mins >= 0).fillna(UNKNOWN_REG_MINUTES).clip(upper=MAX_REG_MINUTES)

    out = pd.DataFrame({
        "hour_ist": local.dt.hour + local.dt.minute / 60.0,
        "log_mins_since_reg": np.log1p(mins),
        "same_source_30m": _same_source_counts(df),
        "bucket_ratio": _bucket_ratio(df),
        "age": pd.to_numeric(df["age"], errors="coerce").fillna(DEFAULT_AGE).clip(18, 120),
        "otp_wrong": pd.to_numeric(df["otp_wrong"], errors="coerce").fillna(0).clip(lower=0),
        "face_failed": pd.to_numeric(df["face_failed"], errors="coerce").fillna(0).clip(lower=0),
    })
    out["hours_outside_day"] = np.maximum(0, 6 - out["hour_ist"]) + np.maximum(0, out["hour_ist"] - 20)
    out["reg_freshness"] = np.maximum(0, np.log1p(60 * 24) - out["log_mins_since_reg"])
    out["extra_on_device"] = out["same_source_30m"] - 1
    out["burst_excess"] = np.maximum(0, out["bucket_ratio"] - 1)
    out["age_over_85"] = np.maximum(0, out["age"] - 85)
    return out[RAW + FEATURES[:5]].astype(float)
