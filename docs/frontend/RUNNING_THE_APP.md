# Running the Application — Developer Guide

**Project:** Smart Student Budget Tracker (WIX1002 Group Project)
**Audience:** Team developers testing the frontend GUI and its integration with the Java backend
**Branch with the GUI:** `frontend-dev`

---

## 1. Prerequisites

| Requirement | Version | Notes |
|---|---|---|
| Java JDK | 25+ | The project compiles with `--release 25`; a plain JDK 25 install works. |
| Maven | 3.9+ | **Not required to be installed** — the repo ships a Maven Wrapper (`mvnw`). |
| Git | any recent | To clone the repo. |
| OS | Windows / macOS / Linux | JavaFX artefacts are pulled per-OS automatically by Maven. |

No database, no API key and no IDE are required to run the app. An API key is only needed for the **AI advisor chat** (see §7).

## 2. Get the code

```bash
git clone https://github.com/mkhaifit08-eng/WIX1002-ERROR-Group-Works.git
cd WIX1002-ERROR-Group-Works/SmartSttudentBudgetTracker
git checkout frontend-dev   # branch containing the JavaFX GUI
```

## 3. Compile

Using the Maven Wrapper (recommended — no local Maven install needed):

```bash
./mvnw compile          # Linux / macOS / Git Bash
mvnw.cmd compile        # Windows cmd
```

A clean `BUILD SUCCESS` means everything is ready. There is nothing else to configure.

## 4. Run the app

```bash
./mvnw javafx:run       # Linux / macOS / Git Bash
mvnw.cmd javafx:run     # Windows cmd
```

This launches the JavaFX window (400×844 mobile-portrait frame). Close the window to exit — the app performs its clean shutdown automatically.

You can also run it from **NetBeans/IntelliJ** by executing the Maven goal `javafx:run`, or by running the main class
`com.errorocc8.smartsttudentbudgettracker.SmartSttudentBudgetTracker`
with the JavaFX modules on the module path (the Maven plugin handles this for you).

## 5. First-time setup (onboarding)

On the very first launch the app shows a **Welcome onboarding card**:

1. Enter an **Available Balance**, **Emergency Savings**, **Unallocated Savings**, and optionally a **Custom Target** name + amount.
2. Press **Get Started**.

These values are persisted as your opening balance in `data/opening_balance.txt`. They are *not* recorded as income. After onboarding the main dashboard appears with the hero balance card and quick actions.

## 6. Where data lives (and how to reset)

All persistence is plain TXT files, created automatically under:

```
SmartSttudentBudgetTracker/data/
```

Key files: `opening_balance.txt`, `transactions.txt`, `categories.txt`, `savings.txt`, `financial_adjustments.txt`, `debt_*.txt`, `subscriptions.txt`, `f2_*.txt` (budget planner), `f3_*.txt` (advisor), `id_counters.txt`.

**To reset the app to a fresh first-run state:**

```bash
rm -rf data             # Linux / macOS / Git Bash
rmdir /s /q data        # Windows cmd
```

Then relaunch — onboarding appears again. **Never edit the TXT files by hand** while the app is running; the backend owns them.

## 7. Testing the AI advisor chat (optional)

The **History tab → AI Advisor** works without configuration: with no API key it shows a disclosed fallback message and the rest of the app is unaffected (graceful-failure requirement).

To test live AI replies:

1. Create the file `SmartSttudentBudgetTracker/config/config.txt` containing the API key per the backend setup instructions (see `docs/technical-design/AIHELPER_SETUP.md`).
2. **Never commit your real key** — `config/` content is local-only.

## 8. Suggested smoke-test walkthrough (UI/UX + functionality)

A quick pass that exercises all features after merging:

1. **Onboarding** — enter values, click *Get Started* → dashboard hero card should show your Available Balance.
2. **Dashboard** — tap the **+ Transaction** quick action → fill the form → Apply → the transaction appears in the recent list; hero balance updates.
3. **Transactions tab** — *+ Add* a second transaction; **Edit** one in place; **Delete** one with the confirmation modal. Try the month/type filters and pagination arrows.
4. **Savings & Debt tab** — *+ Target* (create), *Adjust* (uses the amber warning modal), *+ Debt*, then *Update* on a debt row (confirmation modal).
5. **History tab** — review monthly summaries and mapping history; press **Run Assessment** (discloses honestly when no budget period exists for the month); send the AI advisor a question (fallback message is expected without an API key).
6. **Restart** the app — all data must reload exactly (persistence requirement).

## 9. Troubleshooting

| Symptom | Cause / fix |
|---|---|
| `javafx:run` downloads nothing / fails offline | JavaFX 25.0.1 artefacts must be fetched once from Maven Central; connect to the internet for the first build. |
| Window opens but no styles | Ensure `src/main/resources/com/errorocc8/smartsttudentbudgettracker/styles.css` exists (it is packaged by Maven automatically). |
| "Opening balance file missing" at startup | You deleted `data/` while the app was closed — this is normal; the onboarding flow will collect a new opening balance. |
| AI chat says the advisor is unavailable | Expected without `config/config.txt`; see §7. |
| App won't start with a `Data file corrupted` message | A TXT data file failed integrity checks — delete `data/` to start fresh (see §6). |

## 10. Questions / issues

Frontend code lives in
`SmartSttudentBudgetTracker/src/main/java/com/errorocc8/smartsttudentbudgettracker/frontend/`
with the theme in `src/main/resources/.../styles.css`. Backend services are untouched by the frontend work. Raise issues on the repository tracker or contact Nizar (frontend owner) for UI/UX topics, or the relevant backend owner (Amzar — F1, Fawwaz — F2, Khairul — F3) for business-logic behaviour.
