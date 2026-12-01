# VoteSaathi

*Formerly CastMyVote.*

A working prototype of a digital voting website modelled on the Indian election process, built in **Java 17+ with Spring Boot 3**, an H2 database and a plain HTML/JavaScript front end.

> **Prototype only.** Every voter, party, candidate, booth and constituency is fictional sample data, and candidate photos are placeholders. This project is not affiliated with the Election Commission of India and must not be used for a real election.

## Run it

You need **JDK 17 or newer**. Maven is optional because the Maven wrapper is included.

```
mvnw.cmd spring-boot:run        (Windows)
./mvnw spring-boot:run          (macOS / Linux)
```

Then open **http://localhost:8080**. Run the tests with `mvnw.cmd test`.

Data is saved in `./data/` (H2 file database). Delete the `data` folder to start fresh. Data from older versions (including the CastMyVote versions) is upgraded automatically on start: earlier votes, receipts and poll status become part of the Vidhan Sabha election.

## Features

| Area | What it does |
|---|---|
| **Multiple elections** | Lok Sabha (1 parliamentary constituency covering all 3 assembly seats), Vidhan Sabha (3 assembly constituencies) and a Municipal Council (3 wards). Each has its own polling schedule, status (Upcoming / Open / Closed), ballots, receipts and results. A voter can vote once in **each** open election |
| **Candidate profiles** | Age, education, profession, movable and immovable assets, liabilities and pending criminal cases, as in a Form 26 affidavit, with a comparison table |
| **Polling booth finder** | EPIC number + captcha shows the polling station, address, part and serial number, polling dates and an **OpenStreetMap** map (Leaflet, no API key) |
| **Voter slip PDF** | Printable slip with name, EPIC, booth, part and serial number and polling dates. Needs EPIC + date of birth |
| **Voting** | EPIC + date of birth + captcha, then a one-time password by **SMS or email** (or on screen in demo mode). EVM-style ballot with party symbols and NOTA, VVPAT slip for 7 seconds, receipt code |
| **Accessibility** | Screen-reader labels and live announcements, larger text (A+ button, 100/115/130%), **audio ballot**: press a number to hear a candidate, Enter to vote, R to repeat, Esc to stop. English plus 11 Indian languages (see *Languages and Bhashini*) and dark / light themes |
| **Officer roles** | Separate logins for returning officer, presiding officer and observer (see below). BCrypt-hashed passwords, 15-minute lock after 5 wrong passwords, every action written to the audit log with the officer's name |
| **Live turnout tracker** | Hourly votes and cumulative turnout per constituency for the last 12 hours (IST) |
| **Results** | Sealed until the poll closes; then vote-share charts, winners and margins (NOTA cannot win), CSV download |
| **Integrity** | One vote per voter per election enforced by a database unique constraint and a row lock; choices stored apart from identities; receipts on a public bulletin board; SHA-256 hash-chained audit log; captcha on every sign-in and form; OTP requests limited to 5 per EPIC per 10 minutes |

## Officer accounts and roles

| Username | Starting password | Role | Can do |
|---|---|---|---|
| `returning` | `returning@2026` | Returning officer | Everything: open/close polls, set schedules, approve voters, export results, test votes |
| `presiding` | `presiding@2026` | Presiding officer | Watch turnout and results, add test votes, export results |
| `observer` | `observer@2026` | Observer | Read-only: turnout, results, audit log, export |

These accounts are created the **first time** the app starts. Change each password from *Election office → Change password*, or set your own starting passwords before the first run with the environment variables `VOTESAATHI_RO_PASSWORD`, `VOTESAATHI_PO_PASSWORD` and `VOTESAATHI_OBSERVER_PASSWORD`. (The old `CASTMYVOTE_...` names still work.)

## Sending real OTPs (SMS or email)

With nothing configured, the OTP is shown on screen (demo mode). To send real OTPs, set environment variables **before** starting the app. Never put real keys in `application.properties` or commit them to Git.

The app tries SMS first, then email (if the voter gave an email address when registering), then demo mode. Set `VOTESAATHI_SHOW_DEMO_OTP=false` to turn demo mode off completely.

**SMS with Twilio**
```
set VOTESAATHI_SMS_PROVIDER=twilio
set TWILIO_ACCOUNT_SID=ACxxxxxxxx
set TWILIO_AUTH_TOKEN=your-auth-token
set TWILIO_FROM_NUMBER=+1xxxxxxxxxx
```

**SMS with Fast2SMS (India)** — uses its OTP route
```
set VOTESAATHI_SMS_PROVIDER=fast2sms
set FAST2SMS_API_KEY=your-api-key
```

**Email with any SMTP server** (for Gmail use an *app password*, not your normal password)
```
set MAIL_HOST=smtp.gmail.com
set MAIL_PORT=587
set MAIL_USERNAME=you@gmail.com
set MAIL_PASSWORD=your-app-password
set MAIL_FROM=you@gmail.com
```

The `set` lines are for Command Prompt. In PowerShell use `$env:MAIL_HOST="smtp.gmail.com"`; on macOS/Linux use `export MAIL_HOST=smtp.gmail.com`. Run `mvnw.cmd spring-boot:run` in the same window. The start-up log shows `OTP delivery: SMS=..., email=...` so you can check what was picked up. Sample voters have made-up mobile numbers, so to test real SMS, register a new voter with your own number and approve them.

## Languages and Bhashini

The language menu in the top bar offers English, Hindi, Bengali, Marathi, Telugu, Tamil, Gujarati, Kannada, Malayalam, Punjabi, Odia and Assamese.

**How it works: translate once, then cache.** Every translation lives in the `TRANSLATION` table of the database.

* Hindi works out of the box: the built-in dictionary (`static/i18n/hi.json`) is loaded into the table on every start. It works offline and without any key.
* For other languages, the first time a page needs a piece of text that is not in the table yet, the server asks **Bhashini** (the Government of India's language platform) to translate it and saves the result. Every later visitor gets the saved copy, so each piece of text is sent to Bhashini only once per language.
* Without a Bhashini key, text that is not translated yet is shown in English.
* Only the site's own text (the English side of `hi.json`) can be translated, so nobody can use the server to send arbitrary text to Bhashini. When you add new text to the site, add it to `hi.json` too.
* Placeholders like `{n}` are protected on the way to Bhashini. If one goes missing, the translation is kept but marked *Needs review* and is not shown until an officer fixes it.

**Officers** see a *Translations* card at the bottom of **Election office**. Everyone can browse it; the returning officer can correct any translation (or type one by hand, even without Bhashini), clear one so it is translated again, and press *Translate all missing with Bhashini* to fill a whole language at once. Every correction is written to the audit log.

**Getting a Bhashini key (free)**

1. Go to https://bhashini.gov.in/ulca and sign up (*ULCA* is Bhashini's developer portal). Verify your email.
2. Sign in, open **My Profile**, and copy your **User ID**.
3. On the same page, under **API Key**, generate a key (give it any name, e.g. `votesaathi`) and copy the **ULCA API key**.
4. Set them before starting the app, the same way as the OTP settings below:
```
set BHASHINI_USER_ID=your-user-id
set BHASHINI_API_KEY=your-ulca-api-key
mvnw.cmd spring-boot:run
```
The start-up log shows `Bhashini translation: on` when the key is picked up. Never commit the key to Git. `BHASHINI_PIPELINE_ID` is optional; the default is Bhashini's public MeitY pipeline.

## Try the demo

1. **Home** shows the three elections and their schedules. By default Vidhan Sabha and Lok Sabha are open and the Municipal Council poll starts in 3 days (the returning officer can change this).
2. **Vote**: click a sample EPIC (e.g. `NVP1024581`), type the captcha, *Send OTP*, enter the OTP, choose an election and press a blue button. Try *Audio ballot*. Then vote in the other open election.
3. **Candidates**: compare candidates' affidavit details per election and constituency.
4. **Find booth**: enter an EPIC to see the booth and map, then download the voter slip PDF.
5. **Register** a new voter (optional email), then approve it as `returning` in **Election office**.
6. **Election office**: sign in as `presiding` and add test votes to see the hourly turnout chart; sign in as `returning` to close a poll and declare results; try `observer` to see read-only access.
7. **Results** and **Verify receipt** are public.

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

The H2 console is at http://localhost:8080/h2-console (JDBC URL `jdbc:h2:file:./data/castmyvote`, user `sa`, no password). The database file keeps its original name so data from before the rename still loads.

## Project layout

```
src/main/java/com/votesaathi/
  model/    ElectionData (elections, constituencies, candidates + affidavits, parties, booths),
            Voter, VoterElection (who voted in which election), Ballot, Receipt, Registration,
            Officer, AuditEntry, Setting, Translation
  repo/     Spring Data JPA repositories
  service/  VotingService, ElectionService (schedules/status), OfficeService (results, hourly turnout,
            simulation), OfficerService (roles, BCrypt, lockout), OtpDeliveryService (Twilio, Fast2SMS, SMTP),
            VoterInfoService (booth finder, PDF slip), RegistrationService, CaptchaService, AuditService,
            TranslationService + BhashiniClient (translate once, cache in the database),
            DataSeeder (sample data + upgrade of older databases)
  web/      ApiController (REST API), TranslationController, ErrorHandler
src/main/resources/static/   index.html, css/app.css, js/app.js, js/i18n.js (language picker and translation cache), i18n/hi.json (built-in Hindi)
src/test/java/.../VotingFlowTest.java, TranslationTest.java   API tests
```

## REST API (summary)

Public: `GET /api/captcha`, `GET /api/stats`, `GET /api/elections`, `GET /api/elections/{id}` (constituencies + candidate profiles), `GET /api/elections/{id}/results`, `POST /api/booth`, `POST /api/voter-slip` (PDF), `POST /api/registrations`, `GET /api/registrations/{ref}`, `GET /api/receipts/{code}`, `GET /api/bulletin`, `GET /api/audit/verify`, `GET /api/i18n/{lang}` (cached translations), `POST /api/i18n/{lang}/translate {texts}`.

Voter: `POST /api/auth/otp` → `POST /api/auth/verify` (returns a voter token) → `GET /api/voter/session` (header `X-Voter-Token`) → `POST /api/vote {voterToken, electionId, candidateIndex}`.

Officer (header `X-Officer-Token`): `POST /api/office/login`, `GET /api/office/me`, `POST /api/office/password`, `GET /api/office/dashboard?election=VS`, `POST /api/office/elections/{id}/poll`, `POST /api/office/elections/{id}/schedule`, `POST /api/office/elections/{id}/simulate`, `GET /api/office/elections/{id}/results.csv`, `POST /api/office/registrations/{ref}/approve|reject`, `GET /api/office/translations?lang=ta`, `POST /api/office/translations {lang, source, text}`, `POST /api/office/translations/fill {lang}`.

## What a real system would still need
Real identity checks (e-KYC), HTTPS, a production database, rate limiting at the network edge, independent security audits, accessibility testing with real assistive-technology users, and legal approval of the Election Commission. Online voting also raises coercion and device-security issues that this prototype does not solve.
#   V o t e S a a t h i  
 