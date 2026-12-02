# VoteSaathi: 2-minute demo script

A script for recording a short walkthrough video (for a portfolio, LinkedIn post or interview). A silent 34-second preview is in [`demo.gif`](demo.gif).

**Before you record**
* Start the app with `.\start.ps1` and the ML service with `cd ml; .venv\Scripts\python -m uvicorn votesaathi_ml.api:app --port 8001`.
* Open http://localhost:8080 in Chrome or Edge (both include a Hindi voice for the audio ballot), at 1280×720 or full screen, zoom 100%.
* In **Election office** (as `returning`), click *Simulate 60 voters* once so the turnout chart and fraud alerts have data.
* Record with **Win + Alt + R** (Xbox Game Bar) or Clipchamp's screen recorder. Turn system sound on so the voice ballot is heard.

| Time | On screen | What to say |
|---|---|---|
| 0:00–0:12 | **Home** page | "This is VoteSaathi, a working prototype of digital voting modelled on the Indian election process: registration, identity checks, an EVM-style ballot with a VVPAT slip, and verifiable results. It's Java 17 and Spring Boot, with a Python ML service." |
| 0:12–0:30 | **Vote**: click sample EPIC `NVP1024581`, type the captcha, *Send OTP*, enter the OTP shown in demo mode | "A voter signs in with their EPIC number, date of birth, a captcha and a one-time password. In production the OTP goes by SMS or email; here demo mode shows it on screen." |
| 0:30–0:50 | Choose **Vidhan Sabha** → *Open ballot* → click **Audio ballot**, press `2`, then `↓` | "For blind voters there's an audio ballot. The browser reads each candidate, party and symbol aloud, and the voter moves with number keys or arrows. Nothing is sent to a server: it uses the browser's own speech." |
| 0:50–1:02 | Click **Voice: हिंदी**, press `R`; click the **◐** high-contrast button and **A+** twice | "The voice works in Hindi and English, at three speeds. There's also a high-contrast mode and text up to 150 percent for low-vision voters." |
| 1:02–1:15 | Press **Enter** to vote, watch the **VVPAT** slip, copy the receipt code | "One press casts the vote, like a real EVM. The VVPAT slip shows for seven seconds, and the voter gets a receipt code." |
| 1:15–1:30 | **Verify receipt** → paste the code → *Check the whole ledger in my browser* | "Every vote is a block in a public hash-chained ledger. Anyone can recheck the whole chain in their browser, without seeing who voted for whom." |
| 1:30–1:45 | **Election office** → turnout prediction, then *Fraud alerts* | "Officers get a live turnout prediction, using a gradient-boosting model trained on real 2019 and 2024 Lok Sabha data, and fraud alerts from an Isolation Forest that scores every vote, alongside rule-based checks." |
| 1:45–1:55 | **Results** / **Live map**; click **Help** and ask "वोट कैसे दें?" | "Results open when the poll closes, with a plain-language summary. The help chatbot uses Google Gemini and answers in Hindi or English." |
| 1:55–2:00 | Back to **Home** | "It runs with Docker or on Render. The code is on GitHub. Thanks for watching." |

**Tips:** keep the mouse still while the voice reads; cut pauses in Clipchamp; add captions, since many people watch muted. If you upload the video to YouTube or LinkedIn, put the link at the top of the README next to the GIF.
