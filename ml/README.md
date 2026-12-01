# VoteSaathi ML service

A separate Python service (scikit-learn + FastAPI) that adds two machine-learning models to VoteSaathi:

| Model | What it does | Trained on | Algorithm |
|---|---|---|---|
| **Vote anomaly detection** | Scores every vote for how unusual it is and explains flagged votes in plain English (booth capture, proxy voting, ghost electors, night-time stuffing, impersonation, dead electors) | **Synthetic** voting logs with labelled, injected fraud (see *Data*) | Isolation Forest (unsupervised) |
| **Turnout prediction** | Predicts a constituency's final turnout with an 80% range | **Real** 2019 and 2024 Lok Sabha constituency results (ECI figures) | Gradient-boosted trees |

The Java app calls this service when it is running and falls back to its own rule-based fraud checks and turnout curve when it is not.

## Results

### Vote anomaly detection (held-out synthetic election, 34,834 votes, 3% fraud)

| | Isolation Forest | Rule baseline (the Java app's rules) |
|---|---|---|
| Precision | **0.77** | 0.43 |
| Recall | 0.75 | **0.88** |
| F1 | **0.76** | 0.57 |
| Legitimate votes wrongly flagged | **0.7%** | 3.7% |
| ROC-AUC / PR-AUC | 0.991 / 0.82 | – |

Recall by attack: ghost registrations 100%, impersonation 100%, dead electors 91%, night stuffing 78%, booth capture 75%, **proxy voting from one device 6%** (it looks too much like a busy cyber café; the hard same-device rule catches 98%). That is why the app keeps its rules running alongside the model.

### Turnout prediction (real Lok Sabha data)

| Setting | Model MAE | Best simple baseline MAE |
|---|---|---|
| **No history**: train on 2019, test on all 542 seats of 2024 | **4.66 pts** (R² 0.66) | 4.96 pts (2019 state average) |
| **With history**: 5-fold CV on 2024, knowing the seat's 2019 turnout | **1.99 pts** (R² 0.92) | 2.85 pts (2019 + national swing) |

The share of women on the electoral roll and the state are the strongest signals. Predictions come with an 80% range taken from out-of-sample errors (about ±6 points without history, ±3 with).

Full analysis with charts: [`notebooks/01_fraud_detection.ipynb`](notebooks/01_fraud_detection.ipynb) and [`notebooks/02_turnout_prediction.ipynb`](notebooks/02_turnout_prediction.ipynb). Exact numbers from the last training run: [`models/fraud_metrics.json`](models/fraud_metrics.json), [`models/turnout_metrics.json`](models/turnout_metrics.json).

## Run it

You need **Python 3.11 or newer** (built and tested with 3.13).

```
cd ml
python -m venv .venv
.venv\Scripts\activate            (Windows)
source .venv/bin/activate          (macOS / Linux)
pip install -r requirements-dev.txt

python scripts/train_fraud.py      # writes models/fraud_iforest.joblib
python scripts/train_turnout.py    # writes models/turnout.joblib
uvicorn votesaathi_ml.api:app --port 8001
```

Trained models are committed in `models/`, so you can skip the training step. Open **http://localhost:8001/docs** for interactive API docs. Run the tests with `python -m pytest tests`.

With Docker: `docker build -t votesaathi-ml ml` then `docker run -p 8001:8001 votesaathi-ml`.

## API

### `GET /health`
Which models are loaded, with their test metrics.

### `POST /fraud/score`
Send every vote of an election (or of the last 24 hours). Burst and shared-device features are computed across the whole batch, so a single vote on its own cannot be judged.

```json
{"votes": [{
  "vote_id": "123", "voter": "9f2c1a0b7e", "constituency": "VS-1",
  "voted_at": "2026-04-19T04:12:00Z", "source": "a81c...", "registered_at": "2019-02-01T00:00:00Z",
  "age": 34, "otp_wrong": 0, "face_failed": 0
}]}
```

`voter` and `source` must be hashes: never send EPIC numbers, phone numbers or IP addresses. `registered_at`, `age`, `otp_wrong` and `face_failed` are optional. Response:

```json
{"model": "IsolationForest", "threshold": 0.61, "scored": 1, "flagged": 0,
 "results": [{"vote_id": "123", "score": 0.41, "anomaly": false, "reasons": []}]}
```

### `POST /turnout/predict`

```json
{"constituencies": [
  {"id": "VS-1", "state": "Uttar Pradesh", "category": "GEN", "electors": 1800000},
  {"id": "VS-2", "state": "Kerala", "category": "SC", "previous_turnout": 71.2}
]}
```

Every field except `id` is optional (unknown values fall back to national medians). With `previous_turnout` the more accurate *with-history* model is used. Response per constituency: `predicted_pct`, `low_pct`, `high_pct`, `model`.

## Features used by the anomaly model

Each vote is measured in seven ways, and each measurement is turned into *how far past normal* it is (0 for an ordinary vote), which makes unusual votes much easier for an Isolation Forest to isolate.

| Measurement | Model feature | Why |
|---|---|---|
| Time of day (IST) | hours before 6 AM or after 8 PM | Polling runs 7 AM to 6 PM; votes at 2 AM are odd |
| Minutes between joining the roll and voting | how far short of one day | Ghost electors are added just before they vote |
| Distinct voters on the same device within 30 minutes | extra voters on the device | One phone voting for many people |
| Votes in this 10-minute window ÷ the constituency's usual | excess over usual | Booth capture shows up as a burst |
| Elector age | years over 85 | Votes cast for implausibly old (likely dead) electors |
| Wrong OTPs / failed face checks in the last 24 h | as is | Someone trying to sign in as another person |

Two hyperparameters (samples per tree, share of features per tree) are chosen by PR-AUC on a separate validation election. Every flagged vote comes with plain-English reasons, such as *"35 different electors used the same device within 30 minutes"*.

## Data

* **Turnout (real):** `datasets/raw/lok_sabha_pc_summary_2019_2024.csv`, the constituency-wise data summary of the 2019 and 2024 Lok Sabha general elections (Election Commission of India figures) from the [India Data Portal](https://ckandev.indiadataportal.com/dataset/loksabha-general-election-results). 1,085 rows: 543 seats in 2019, 542 in 2024.
* **Voting logs (synthetic):** real voting logs are not public and VoteSaathi is a prototype, so `votesaathi_ml/synth.py` simulates polling days (daily rhythm, shared family phones, cyber cafés, booth kits, OTP typos, elderly voters) and injects about 3% fraud across six labelled scenarios. The Isolation Forest is trained **without** labels; labels are used only to pick the alert threshold (on a separate validation election) and to report metrics on a third, held-out election. `datasets/synthetic/` holds the generated train and test logs.

## Layout

```
ml/
  votesaathi_ml/   features.py  synth.py  fraud.py  turnout.py  api.py
  scripts/         train_fraud.py  train_turnout.py
  notebooks/       01_fraud_detection.ipynb  02_turnout_prediction.ipynb
  datasets/        raw/ (real ECI data)  synthetic/ (generated logs)
  models/          trained models + metrics JSON
  tests/           API tests
```
