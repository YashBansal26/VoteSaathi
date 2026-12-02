# VoteSaathi

[![CI](https://github.com/YashBansal26/VoteSaathi/actions/workflows/ci.yml/badge.svg)](https://github.com/YashBansal26/VoteSaathi/actions/workflows/ci.yml)

**Live demo:** https://votesaathi-59no.onrender.com (free hosting: the first visit after a quiet spell can take about a minute to wake up)

A working prototype of a digital voting system modelled on the Indian election process: registration, identity checks, an EVM-style ballot with VVPAT slip, verifiable receipts, a public hash-chained vote ledger, offline polling booths, fraud alerts and live results. Built with **Java 17 and Spring Boot 3**, H2 (or PostgreSQL / MySQL) and a plain HTML/JavaScript front end in **English and Hindi**.

> **Prototype only.** Every voter, party, candidate, booth and constituency is fictional sample data, and candidate photos are placeholders. This project is not affiliated with the Election Commission of India and must not be used for a real election.

![Demo: voting, the audio ballot in Hindi, high contrast, ledger, results and the election office](docs/demo.gif)

*A 34-second tour. To show the app to someone live, follow the [2-minute demo script](docs/DEMO.md).*

## Contents

[Features](#features) · [Screenshots](#screenshots) · [Architecture](#architecture) · [Run it](#run-it) · [Databases](#databases) · [Docker](#docker) · [Deploy online](#deploy-online) · [Machine learning](#machine-learning) · [AI features](#ai-features-optional) · [Face match](#face-match-settings) · [Officer accounts](#officer-accounts-and-roles) · [Real OTPs](#sending-real-otps-sms-or-email) · [Hindi and English](#hindi-and-english) · [Try the demo](#try-the-demo) · [REST API](#rest-api) · [Testing and CI](#testing-and-ci) · [License](#license)

## Features

**Voting**

| Feature | What it does |
|---|---|
| **Multiple elections** | Lok Sabha, Vidhan Sabha and a Municipal Council, each with its own schedule, status (Upcoming / Open / Closed), ballots, receipts and results. One vote per voter in **each** open election |
| **Secure sign-in** | EPIC number + date of birth + captcha, then a one-time password by **SMS (Twilio, Fast2SMS) or email**, or on screen in demo mode |
| **Face match at login** | Voters who registered a photo look at the camera before the ballot opens. The face is turned into 128 numbers **in the browser** (face-api.js); the camera picture never leaves the device, and the server compares the numbers with the registered ones. 3 tries, then in-person voting |
| **EVM-style ballot** | Party symbols, NOTA, a VVPAT slip for 7 seconds and a receipt code. **Audio ballot** for blind voters (number keys + Enter) |
| **Offline booth mode** | A presiding officer downloads a booth kit (roll + ballot + secret key). The booth device works with no internet; votes upload later, **signed with HMAC-SHA256**, safe to resend, and refused if the elector already voted elsewhere or the time is outside polling hours |
| **Help chatbot** | Answers voter questions in **Hindi, English or Hinglish** from a built-in FAQ plus live election status. With a Gemini (free) or OpenAI key it answers more naturally; without one it still works fully offline |

**Transparency and integrity**

| Feature | What it does |
|---|---|
| **Public vote ledger** | Every counted vote adds a block (election, constituency, receipt fingerprint, time) chained by SHA-256. The **Verify** page lets anyone re-check the whole chain **in their own browser** and find the block for their receipt. No names or choices are in it |
| **Ledger vs ballots** | The number of blocks in each constituency is compared with the stored ballots, so a deleted or added ballot shows up |
| **Fraud detection** | Explainable alerts: bursts of votes, many electors on one device, night voting, turnout above 95%, votes straight after joining the roll, repeated wrong OTPs or failed face checks, double votes at booths, one-sided results, a broken ledger |
| **Duplicate electors** | Finds people who may be on the roll twice: names spelled differently (phonetic matching tuned for Indian names + Jaro-Winkler), day and month of birth swapped, shared mobile numbers. New registrations are flagged for the officer |
| **Secret ballot** | Choices are stored apart from identities; receipts and ledger blocks never say whom someone voted for |
| **Audit log** | Every officer action in a SHA-256 hash-chained log |

**Information**

| Feature | What it does |
|---|---|
| **Live results map** | Constituencies on a map of India (Leaflet + OpenStreetMap, no key), coloured by the leading party once the poll closes, by turnout while it is open. Seat tally by party, refreshes every 30 seconds |
| **Turnout prediction** | Predicts final turnout from the hourly numbers, blending the usual daily rhythm of polling with the pace of the last three hours, with a likely range |
| **Plain-language summaries** | "In plain words" comparison of the candidates (age, assets, education, criminal cases) and "What the results say", in Hindi and English. Written by rules offline; optional AI version |
| **Candidate profiles** | Affidavit details (Form 26 style) with a comparison table |
| **Booth finder and voter slip** | Polling station, map, part and serial number, and a printable PDF slip |

**Administration**

| Feature | What it does |
|---|---|
| **Officer roles** | Returning officer, presiding officer and observer, BCrypt passwords, lockout after 5 wrong tries |
| **Bulk import** | Electors and candidates from **Excel (.xlsx) or CSV**, with a preview that checks every row and skips duplicates. Templates included |
| **Live turnout tracker** | Hourly votes and cumulative turnout per constituency |
| **Results** | Sealed until the poll closes; vote shares, winners, margins, CSV download |
| **Hindi and English** | Every screen in both languages, offline (no translation service). Officers can correct any Hindi wording |
| **Accessibility** | **Audio ballot** that reads every candidate, party and symbol aloud in **Hindi or English** (browser speech, nothing sent to a server; three speeds; number keys or arrows, Enter to vote). **Read this page aloud** button on every screen, **high-contrast mode**, text up to 150%, screen-reader labels, dark and light themes |

## Screenshots

| | |
|---|---|
| ![Public vote ledger checked in the browser](docs/screenshots/ledger.png) **Vote ledger**, re-checked in the browser | ![Live results map](docs/screenshots/map.png) **Live results map** |
| ![Results with summary and turnout prediction](docs/screenshots/results.png) **Results**, plain-language summary and turnout prediction | ![Election office tools](docs/screenshots/office.png) **Election office**: fraud alerts, duplicates, booth kits, import |
| ![Offline booth mode](docs/screenshots/booth-mode.png) **Offline booth mode** | ![Help chatbot in Hindi](docs/screenshots/chatbot.png) **Help chatbot** in Hindi |
| ![Audio ballot with voice controls](docs/screenshots/audio-ballot.png) **Audio ballot**: voice, speed, keyboard voting | ![High-contrast mode in Hindi](docs/screenshots/high-contrast-hindi.png) **High contrast**, in Hindi |

## Architecture

```mermaid
flowchart LR
  subgraph Browser
    UI["index.html + app.js + extras.js<br/>English / Hindi"]
    FA["face-api.js<br/>(face numbers, on device)"]
    SW["Service worker<br/>(offline booth mode)"]
    WC["Web Crypto<br/>(ledger check, HMAC)"]
  end
  subgraph "Spring Boot (Java 17)"
    API["REST controllers<br/>ApiController · FeaturesController · TranslationController"]
    S["Services<br/>Voting · Ledger · BoothSync · Import · Duplicate · Fraud<br/>Forecast · Map · Summary · Chat · AI · Office · Officer"]
    R["Spring Data JPA"]
  end
  DB[("H2 file DB (default)<br/>or PostgreSQL / MySQL")]
  OAI["Gemini or OpenAI API<br/>(optional)"]
  ML["Python ML service<br/>(optional, ml/)"]
  SMS["Twilio / Fast2SMS / SMTP<br/>(optional)"]
  UI -- JSON over HTTPS --> API --> S --> R --> DB
  S -. key from env only .-> OAI
  S -.-> SMS
  S -. hashed ids only .-> ML
```

How a vote flows:

1. **Sign in**: EPIC + DOB + captcha → OTP → (face check if a photo is registered) → voter session token.
2. **Cast**: one transaction writes the *participation mark* (EPIC + election, unique; no choice), the *anonymous ballot* (choice; no identity), the *receipt* (code; no choice) and a *ledger block* (receipt fingerprint chained to the previous block).
3. **Verify**: anyone can look up a receipt, see its ledger block and re-hash the whole chain in the browser.
4. **Count**: when the poll closes, ballots are tallied; the ledger block count must equal the ballot count in every constituency.

Offline booths add the same four records when their signed batch is uploaded, so an elector who voted online cannot also vote at a booth (and the other way round).

```
src/main/java/com/votesaathi/
  model/    ElectionData (fixed elections, constituencies, candidates, booths), Voter, VoterElection (who voted where),
            Ballot, Receipt, LedgerEntry, AuthSession, BoothKit, OfflineVote, ImportedCandidate, Registration, Officer, AuditEntry, Setting, Translation
  repo/     Spring Data JPA repositories
  service/  VotingService, LedgerService, BoothSyncService, ImportService (+ TableReader for xlsx/csv), DuplicateService,
            FraudService, TurnoutForecastService, MapService, SummaryService, ChatService, AiService, FaceService,
            CandidateRegistry, ElectionService, PollService, OfficeService, OfficerService, OtpDeliveryService, VoterInfoService,
            RegistrationService, CaptchaService, AuditService, TranslationService, SessionStore, SourceHasher, MlClient, DataSeeder
  web/      ApiController, FeaturesController, TranslationController, ErrorHandler
src/main/resources/
  static/   index.html, css/app.css, js/app.js, js/extras.js, js/i18n.js, i18n/hi.json, sw.js
  application.properties, application-postgres.properties, application-mysql.properties
src/test/java/  VotingFlowTest, FeaturesTest, TranslationTest, MlIntegrationTest, service/HelpersTest, service/AiServiceTest
ml/             Python ML service (FastAPI + scikit-learn), see ml/README.md
```

## Run it

You need **JDK 17 or newer**. Maven is optional because the Maven wrapper is included.

```powershell
.\mvnw.cmd spring-boot:run       # Windows
```

```bash
./mvnw spring-boot:run           # macOS / Linux
```

On Windows you can instead run `.\start.ps1`, which picks up `GEMINI_API_KEY` and `OPENAI_API_KEY` from your user environment and applies the socket fix below.

Then open **http://localhost:8080**. Run the tests with `.\mvnw.cmd test` (or `./mvnw test`).

Data is saved in `./data/` (H2 file database). Delete the `data` folder to start fresh. Data from older versions is upgraded automatically on start; votes cast before the vote ledger existed become its first blocks.

> On some Windows machines Java cannot create its internal network socket in a temp folder whose path has a space. If start-up fails with *Unable to establish loopback connection*, run
> `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.jvmArguments=-Djdk.net.unixdomain.tmpdir=C:\Users\Public\jtmp"` (create that folder first).

## Databases

H2 is the default, so a plain `.\mvnw.cmd spring-boot:run` (or `./mvnw spring-boot:run`) keeps working with the existing `data` folder. For PostgreSQL or MySQL, choose a Spring profile and give the connection **as environment variables** (never in a file in Git):

PowerShell:
```powershell
$env:SPRING_PROFILES_ACTIVE="postgres"      # or mysql
$env:DB_URL="jdbc:postgresql://localhost:5432/votesaathi"
$env:DB_USERNAME="votesaathi"
$env:DB_PASSWORD="your-password"
.\mvnw.cmd spring-boot:run
```

`DB_HOST`, `DB_PORT` and `DB_NAME` can be used instead of `DB_URL`. Tables are created automatically on first start.

## Docker

`docker-compose.yml` runs the app, the Python ML service and PostgreSQL. Copy `.env.example` to `.env` (it is git-ignored) and fill it in:

```dotenv
POSTGRES_PASSWORD=choose-a-strong-password
GEMINI_API_KEY=            # optional, free AI key
OPENAI_API_KEY=            # optional
VOTESAATHI_RO_PASSWORD=    # starting officer passwords; unset ones are generated and printed in the log
VOTESAATHI_PO_PASSWORD=
VOTESAATHI_OBSERVER_PASSWORD=
```

then run `docker compose up --build` and open http://localhost:8080 (the ML service listens on port 8001). The `Dockerfile` alone builds a small image that runs as a non-root user with the H2 console turned off.

## Deploy online

The repository is ready for **Render** (free) or **Railway**. Each needs your own account; nothing secret is stored in the repository.

**Render (free: Java app + Python ML service + PostgreSQL)**

This is how the [live demo](https://votesaathi-59no.onrender.com) runs.

1. Push this repository to GitHub.
2. In Render: **New → Blueprint**, pick the repository and apply it. `render.yaml` creates three things: the `votesaathi` web service (from the `Dockerfile`), the `votesaathi-ml` service (from `ml/Dockerfile`) and a free PostgreSQL database, already connected to the app.
3. Open the `votesaathi` service's **Environment** tab and set `GEMINI_API_KEY` (free; or `OPENAI_API_KEY`) and the three officer passwords (`VOTESAATHI_RO_PASSWORD`, `VOTESAATHI_PO_PASSWORD`, `VOTESAATHI_OBSERVER_PASSWORD`). Choose strong ones: the site is public. The passwords only take effect if they are set before the officer accounts are created (see [Officer accounts](#officer-accounts-and-roles)).
4. Open the `votesaathi-ml` service, copy its address (for example `https://votesaathi-ml.onrender.com`), set it as `VOTESAATHI_ML_URL` in the same **Environment** tab and save (the app redeploys). Free Render services cannot talk over Render's private network, so the app reaches the ML service over HTTPS.
5. Open the `votesaathi` `onrender.com` address. Free services sleep after 15 minutes without visitors (the first visit then takes about a minute; the ML service wakes separately, and until it answers the app uses its built-in rules). Render's free PostgreSQL databases expire after 30 days unless upgraded.

**Railway**
1. **New Project → Deploy from GitHub repo**. `railway.json` tells it to use the `Dockerfile`.
2. Add a **PostgreSQL** service to the project.
3. In the app's *Variables*: `SPRING_PROFILES_ACTIVE=postgres`, `DB_URL=jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}`, `DB_USERNAME=${{Postgres.PGUSER}}`, `DB_PASSWORD=${{Postgres.PGPASSWORD}}`, the officer passwords and optionally `GEMINI_API_KEY` or `OPENAI_API_KEY`.
4. *Settings → Networking → Generate domain*.

HTTPS is provided by both hosts, which the camera (face check), the Web Crypto ledger check and offline booth mode need.

## Machine learning

A separate Python service in [`ml/`](ml/README.md) (scikit-learn + FastAPI) adds two models: an **Isolation Forest** that scores every vote for unusual patterns, and a **gradient-boosting turnout model** trained on real 2019 and 2024 Lok Sabha results. Start it with `cd ml` then `uvicorn votesaathi_ml.api:app --port 8001` (or `docker compose up`, which starts it for you). The Java app finds it at `VOTESAATHI_ML_URL` (default `http://127.0.0.1:8001`; set it empty to turn the ML service off):

* **Fraud alerts** gain *Unusual votes found by the ML model*, alongside the rules (which stay on, because the model misses some attacks the rules catch). Only hashed voter ids are sent, never EPIC numbers.
* **Turnout prediction** uses the model's estimate as a starting point while less than 30% of the poll has passed.

If the service is not running, both features quietly use the rules alone. See [ml/README.md](ml/README.md) for the data, training and accuracy.

## AI features (optional)

The help chatbot and the plain-language summaries can use **Google Gemini** (free tier, key from [aistudio.google.com/apikey](https://aistudio.google.com/apikey)) or the **OpenAI API** for more natural answers. Set keys **only as environment variables**, never in a file:

```powershell
setx GEMINI_API_KEY "your-key"      # Windows, then open a new terminal
```

```bash
export GEMINI_API_KEY=your-key      # macOS / Linux
```

`OPENAI_API_KEY` works the same way. When both are set, Gemini is tried first and OpenAI is used if Gemini fails (for example after hitting the free-tier rate limit). Optional: `GEMINI_MODEL` (default `gemini-flash-lite-latest`, an alias Google keeps pointing at a current free model), `OPENAI_MODEL` (default `gpt-4o-mini`). Without a key everything still works with the built-in answers. EPIC numbers, phone numbers, email addresses and OTPs are removed from anything sent, the AI is told never to recommend a candidate, summaries are generated only when someone presses *Explain in simpler words (AI)*, and answers are cached. The start-up log shows `AI features: Gemini (...)`, `OpenAI (...)` or `off`.

## Face match settings

`VOTESAATHI_FACE_REQUIRED=true` stops voters skipping the face check when their camera does not work (by default they may, and it is logged). The face model loads from the jsDelivr CDN, so the voter's device needs internet for it. This is a demonstration: a photo held up to the camera can fool it, so a real system would need liveness detection.

## Officer accounts and roles

| Username | Role | Can do |
|---|---|---|
| `returning` | Returning officer | Everything: polls, schedules, registrations, bulk import, booth kits, revoke kits, export, test votes, Hindi text |
| `presiding` | Presiding officer | Watch turnout and results, fraud and duplicate screens, issue booth kits, test votes, export |
| `observer` | Observer | Read-only: turnout, results, fraud and duplicate screens, audit log, export |

These accounts are created the **first time** the app starts with an empty database. `VOTESAATHI_RO_PASSWORD`, `VOTESAATHI_PO_PASSWORD` and `VOTESAATHI_OBSERVER_PASSWORD` set their starting passwords, but **only at that moment**: setting or changing them later has no effect on existing accounts. Any left unset get a random password that is printed **once** in the start-up log (look for `Starting password for officer`). On Render, open the service's **Logs** and widen the time range past the default *Last hour* to find that first start. Change passwords any time from *Election office → Change password*.

Officer and voter sign-ins are stored in the database (only a hash of each token), so restarting the app does not sign anyone out. Officer sessions last 8 hours, voter sessions 15 minutes and OTPs 5 minutes; expired ones are deleted every 10 minutes.

## Sending real OTPs (SMS or email)

With nothing configured, the OTP is shown on screen (demo mode). To send real OTPs, set environment variables **before** starting the app. Never put real keys in `application.properties` or commit them to Git.

The app tries SMS first, then email (if the voter gave an email address when registering), then demo mode. Set `VOTESAATHI_SHOW_DEMO_OTP=false` to turn demo mode off completely.

**SMS with Twilio**: `VOTESAATHI_SMS_PROVIDER=twilio`, `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN`, `TWILIO_FROM_NUMBER`.
**SMS with Fast2SMS (India)**: `VOTESAATHI_SMS_PROVIDER=fast2sms`, `FAST2SMS_API_KEY`.
**Email with any SMTP server** (for Gmail use an *app password*): `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`.

In PowerShell use `$env:MAIL_HOST="smtp.gmail.com"`; on macOS/Linux `export MAIL_HOST=smtp.gmail.com`. The start-up log shows `OTP delivery: SMS=..., email=...`.

## Hindi and English

The **हिं / EN** button switches language. Hindi works fully offline: no translation service or key is needed.

* The Hindi text lives in `src/main/resources/static/i18n/hi.json` (English text → Hindi) and is loaded into the `TRANSLATION` table on every start.
* Officers see a *Hindi text* card at the bottom of **Election office**; the returning officer can correct any wording, and clearing a box restores the built-in text.
* When you add new text to the site, add its Hindi version to `hi.json`. Anything missing shows in English.

## Try the demo

1. **Vote**: click a sample EPIC (e.g. `NVP1024581`), type the captcha, *Send OTP*, enter the OTP, choose an election and press a blue button. Keep the receipt code.
2. **Verify receipt**: enter the code to see its ledger block, then *Check the whole ledger in my browser*.
3. **Register** a new voter with a photo (camera or file), approve it as `returning` in **Election office**, then vote with the new EPIC to try the face check.
4. **Election office** as `returning` (password from the start-up log or `VOTESAATHI_RO_PASSWORD`): *Simulate 60 voters*, look at the turnout prediction and the fraud alerts (tick *Include test votes*), scan for duplicate electors, import the electors template, download a booth kit and open **booth mode**. Turn off Wi-Fi to see it work offline, vote, then turn Wi-Fi on and watch the votes upload.
5. **Accessibility**: on the ballot, click *Audio ballot*, then press `1`–`9` or the arrow keys to hear each candidate and Enter to vote; switch *Voice* to हिंदी and change the speed. Try the ◐ (high contrast), **A+** (text size) and speaker (read this page aloud) buttons at the top.
6. **Close** the Vidhan Sabha poll, then open **Results** (summary in plain words) and **Live map** (leading parties).
7. Click **Help** (bottom right) and ask "वोट कैसे दें?" or "booth kahan hai".

Sample electors:

| EPIC | Name | Date of birth | Assembly constituency |
|---|---|---|---|
| NVP1024581 | Aarav Sharma | 1990-04-12 | 12 Navapur |
| NVP1024592 | Priya Menon | 1985-11-03 | 12 Navapur |
| NVP1024603 | Imran Khan | 2001-01-26 | 12 Navapur |
| STE2048117 | Sneha Kulkarni | 1995-08-15 | 27 Sitapura East |
| STE2048128 | Gurpreet Kaur | 1978-02-09 | 27 Sitapura East |
| STE2048139 | Rahul Das | 2003-06-30 | 27 Sitapura East |
| RGN3072254 | Ananya Reddy | 1999-12-01 | 41 Rangnagar North |
| RGN3072265 | Vikram Joshi | 1968-07-21 | 41 Rangnagar North |
| RGN3072276 | Fatima Shaikh | 1992-03-18 | 41 Rangnagar North |

The H2 console is at http://localhost:8080/h2-console (JDBC URL `jdbc:h2:file:./data/votesaathi`, user `sa`, no password). Turn it off on a public server with `VOTESAATHI_H2_CONSOLE=false` (the Docker image does).

## REST API

**Public**: `GET /api/captcha`, `/api/stats`, `/api/elections`, `/api/elections/{id}`, `/api/elections/{id}/results`, `/api/elections/{id}/forecast`, `/api/elections/{id}/summary?lang=hi&ai=true`, `/api/elections/{id}/constituencies/{cid}/summary`, `/api/map/{id}`, `/api/ledger`, `/api/ledger/blocks?after=0&size=1000`, `/api/ledger/receipt/{code}`, `/api/receipts/{code}`, `/api/bulletin`, `/api/audit/verify`, `/api/features`, `/api/i18n/hi`, `/api/demo/voters`, `/api/registrations/{ref}`; `POST /api/chat {question, lang}`, `/api/booth`, `/api/voter-slip`, `/api/registrations` (optional `photo`, `faceDescriptor`).

**Voter** (header `X-Voter-Token`): `POST /api/auth/otp` → `/api/auth/verify` → `GET /api/voter/session` → `POST /api/voter/face {descriptor}` or `/api/voter/face/skip` → `POST /api/vote`, `POST /api/voter/logout`.

**Booth device**: `POST /api/booth-sync {kitId, votes[{id, epic, candidateIndex, castAt}], signature}` where `signature = HMAC-SHA256(kit secret, kitId + "\n" + "id|epic|candidateIndex|castAt" per vote, joined by "\n")`.

**Officer** (header `X-Officer-Token`): `POST /api/office/login`, `/api/office/logout`, `/api/office/password {current, next}`, `GET /api/office/me`, `/api/office/dashboard?election=VS`, `/api/office/fraud?election=VS&includeTest=true`, `/api/office/duplicates`, `/api/office/booth-kits`, `POST /api/office/booth-kits {electionId, acId, booth}`, `/api/office/booth-kits/{id}/revoke`, `POST /api/office/import/{voters|candidates}?commit=false` (multipart `file`), `GET /api/office/import/{kind}/template`, `POST /api/office/elections/{id}/poll {open}`, `/schedule {start, end}`, `/simulate`, `GET /api/office/elections/{id}/results.csv`, `POST /api/office/registrations/{ref}/approve` or `/reject`, `GET`/`POST /api/office/translations`.

## Testing and CI

`.\mvnw.cmd test` (or `./mvnw test`) runs 38 tests: the voting flow, roles and lockout, Hindi text (including the accessibility strings the voice reader speaks), the AI client, and every feature (ledger tampering, signed and repeated booth uploads, double votes, xlsx/csv import, duplicate detection, the face check, fraud alerts, map, forecast, chatbot, summaries, and the ML service with and without it running). The ML service has its own Python tests in `ml/tests`.

GitHub Actions (`.github/workflows/ci.yml`) runs on every push and pull request: build and tests on H2, the same tests against a PostgreSQL service, the Python ML tests, and both Docker image builds.

## What a real system would still need

Real identity checks (e-KYC) and face liveness detection, a production database with backups, rate limiting at the network edge, hardware-backed keys for booth devices, independent security audits, accessibility testing with real assistive-technology users, and legal approval of the Election Commission. Online voting also raises coercion and device-security issues that this prototype does not solve.

## License

[MIT](LICENSE)
