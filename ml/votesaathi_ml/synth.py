"""Synthetic voting logs with labelled, injected fraud.

VoteSaathi is a prototype, so there are no real voting logs to learn from (and real Indian voting logs are not
public). This module simulates a polling day that looks like the app's own data: electors per constituency, the
usual daily rhythm of an Indian polling day, shared family phones, cyber cafes / CSC centres and booth kits.
On top of the normal votes it injects six kinds of fraud, each labelled, so the unsupervised model can be
evaluated honestly. The labels are NEVER used to train the Isolation Forest, only to measure it.
"""
from __future__ import annotations

import numpy as np
import pandas as pd

# Relative busyness of each IST hour, the same rhythm the Java TurnoutForecastService uses.
HOUR = np.array([0.05, 0.03, 0.02, 0.02, 0.03, 0.10, 0.35, 0.80, 1.10, 1.25, 1.20, 1.05,
                 0.90, 0.80, 0.85, 0.95, 1.05, 1.10, 0.95, 0.70, 0.45, 0.30, 0.18, 0.10])
POLL_OPEN, POLL_CLOSE = 7, 18  # 7 AM to 6 PM IST, the usual ECI polling hours

SCENARIOS = {
    "booth_capture": "a burst of votes in a few minutes from one or two devices",
    "proxy_device": "one device casting votes for many different electors",
    "ghost_registration": "electors added to the roll minutes before they vote",
    "night_stuffing": "votes cast in the middle of the night",
    "impersonation": "votes after repeated wrong OTPs and failed face checks",
    "dead_voter": "votes cast in the name of implausibly old electors",
}


def _ages(rng, n):
    # Rough shape of India's electorate: many young voters, a long tail into the 80s and 90s.
    a = 18 + rng.gamma(shape=2.2, scale=10.5, size=n)
    return np.clip(a, 18, 104).round()


def _vote_minutes(rng, n):
    """Minutes after midnight IST, following the polling-day rhythm between open and close."""
    hours = np.arange(POLL_OPEN, POLL_CLOSE)
    p = HOUR[hours] / HOUR[hours].sum()
    h = rng.choice(hours, size=n, p=p)
    return h * 60 + rng.uniform(0, 60, size=n)


def generate(seed: int = 7, n_constituencies: int = 30, day: str = "2026-04-19",
             fraud_rate: float = 0.03) -> pd.DataFrame:
    rng = np.random.default_rng(seed)
    day0 = pd.Timestamp(day, tz="Asia/Kolkata")
    rows = []
    vid = 0

    def add(cons, voter, minute, source, reg_minutes_before, age, otp, face, label, scenario):
        nonlocal vid
        t = day0 + pd.Timedelta(minutes=float(minute))
        rows.append({
            "vote_id": f"v{seed}-{vid}", "voter": voter, "constituency": cons,
            "voted_at": t.tz_convert("UTC"),
            "source": source,
            "registered_at": (t - pd.Timedelta(minutes=float(reg_minutes_before))).tz_convert("UTC"),
            "age": int(age), "otp_wrong": int(otp), "face_failed": int(face),
            "is_fraud": label, "scenario": scenario,
        })
        vid += 1

    # ---------- normal votes ----------
    for c in range(n_constituencies):
        cons = f"AC-{seed}-{c:02d}"
        electors = int(rng.integers(800, 2600))
        turnout = float(np.clip(rng.normal(0.66, 0.07), 0.45, 0.85))
        n = int(electors * turnout)
        minutes = _vote_minutes(rng, n)
        ages = _ages(rng, n)
        # how long ago each voter joined the roll: mostly years, a few recent additions (never under 2 hours)
        reg = rng.uniform(0.5, 15, size=n) * 365 * 24 * 60
        recent = rng.random(n) < 0.03
        reg[recent] = rng.uniform(2 * 60, 60 * 24 * 60, size=recent.sum())
        otp = rng.poisson(0.15, size=n)               # typos happen
        face = (rng.random(n) < 0.03).astype(int)     # bad light, old photo
        kind = rng.choice(["own", "family", "cafe", "kit"], size=n, p=[0.68, 0.22, 0.05, 0.05])
        cafes = [f"cafe-{seed}-{c}-{k}" for k in range(2)]
        i = 0
        while i < n:
            voter = f"{cons}-e{i}"
            if kind[i] == "own":
                add(cons, voter, minutes[i], f"dev-{seed}-{c}-{i}", reg[i], ages[i], otp[i], face[i], 0, "normal")
                i += 1
            elif kind[i] == "family":
                # a family of 2-4 shares one phone; members often vote within the same hour
                size = int(rng.integers(2, 5))
                dev = f"fam-{seed}-{c}-{i}"
                base = minutes[i]
                for k in range(size):
                    if i >= n:
                        break
                    m = base + rng.normal(0, 25) if rng.random() < 0.7 else minutes[i]
                    m = float(np.clip(m, POLL_OPEN * 60, POLL_CLOSE * 60 - 1))
                    add(cons, f"{cons}-e{i}", m, dev, reg[i], ages[i], otp[i], face[i], 0, "normal")
                    i += 1
            elif kind[i] == "cafe":
                add(cons, voter, minutes[i], cafes[int(rng.integers(0, 2))], reg[i], ages[i], otp[i], face[i], 0, "normal")
                i += 1
            else:
                add(cons, voter, minutes[i], f"kit:{seed}-{c}", reg[i], ages[i], otp[i], face[i], 0, "normal")
                i += 1

    n_normal = len(rows)
    target = int(n_normal * fraud_rate / (1 - fraud_rate))
    cons_ids = [f"AC-{seed}-{c:02d}" for c in range(n_constituencies)]
    injected = 0
    k = 0
    order = list(SCENARIOS)
    while injected < target:
        scen = order[k % len(order)]
        k += 1
        cons = cons_ids[int(rng.integers(0, n_constituencies))]
        tag = f"{cons}-f{k}"
        if scen == "booth_capture":
            start = rng.uniform(POLL_OPEN * 60 + 30, POLL_CLOSE * 60 - 30)
            m = int(rng.integers(25, 60))
            devs = [f"cap-{tag}-{d}" for d in range(int(rng.integers(1, 3)))]
            for j in range(m):
                add(cons, f"{tag}-{j}", start + rng.uniform(0, 15), devs[j % len(devs)],
                    rng.uniform(1, 15) * 525600, _ages(rng, 1)[0], 0, 0, 1, scen)
        elif scen == "proxy_device":
            start = rng.uniform(POLL_OPEN * 60, POLL_CLOSE * 60 - 90)
            m = int(rng.integers(8, 22))
            span = rng.uniform(30, 90)
            for j in range(m):
                add(cons, f"{tag}-{j}", start + rng.uniform(0, span), f"proxy-{tag}",
                    rng.uniform(1, 15) * 525600, _ages(rng, 1)[0], rng.poisson(0.3), 0, 1, scen)
        elif scen == "ghost_registration":
            m = int(rng.integers(8, 25))
            start = rng.uniform(POLL_OPEN * 60, POLL_CLOSE * 60 - 120)
            devs = [f"ghost-{tag}-{d}" for d in range(int(rng.integers(2, 6)))]
            for j in range(m):
                add(cons, f"{tag}-{j}", start + rng.uniform(0, 120), devs[int(rng.integers(0, len(devs)))],
                    rng.uniform(2, 40), rng.integers(19, 35), 0, 0, 1, scen)
        elif scen == "night_stuffing":
            m = int(rng.integers(8, 30))
            for j in range(m):
                add(cons, f"{tag}-{j}", rng.uniform(0, 4.5 * 60), f"night-{tag}-{int(rng.integers(0, 3))}",
                    rng.uniform(1, 15) * 525600, _ages(rng, 1)[0], 0, 0, 1, scen)
        elif scen == "impersonation":
            m = int(rng.integers(3, 10))
            for j in range(m):
                add(cons, f"{tag}-{j}", _vote_minutes(rng, 1)[0], f"imp-{tag}-{j}",
                    rng.uniform(1, 15) * 525600, rng.integers(70, 95), rng.integers(4, 13), rng.integers(1, 4), 1, scen)
        else:  # dead_voter
            m = int(rng.integers(4, 12))
            dev = f"dead-{tag}"
            start = rng.uniform(POLL_OPEN * 60, POLL_CLOSE * 60 - 120)
            for j in range(m):
                add(cons, f"{tag}-{j}", start + rng.uniform(0, 120), dev if rng.random() < 0.6 else f"dead-{tag}-{j}",
                    rng.uniform(20, 60) * 525600, rng.integers(98, 116), rng.poisson(1.0), 0, 1, scen)
        injected = len(rows) - n_normal

    df = pd.DataFrame(rows).sort_values("voted_at").reset_index(drop=True)
    return df
