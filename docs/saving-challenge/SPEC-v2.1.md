# VocaMoney — Saving & Challenge Integration
## Android implementation specification for Claude Code | v2.1 | 03/12/2026

**Status:** Proposed extension to the PRD (`docs/PRD.md`, v1.0). Supersedes v2.0. The baseline in §0 is now **verified against source code** at a pinned commit, not only derived from `FEATURES.md`. Vietnamese UI, English code identifiers. Do not overwrite the PRD or `FEATURES.md` with this file.

**What changed from v2.0** (full review in `docs/saving-challenge/REVIEW-v2.1.md`):
1. §0 baseline audited against real code (SHA `6cbcf56`); actual package paths, ID/timestamp conventions, category IDs, DI and navigation recorded. S0 shrinks to the items code reading cannot settle.
2. Positioning vs the PRD made explicit: this workstream is **outside PRD P0** and must not block Gate 2 (§1).
3. Schema aligned with existing conventions: `String` UUID IDs, `*_utc` epoch-millis columns, enums as TEXT; added `source`, `voice_session_id`, `icon_key`, defined `priority` (§6).
4. Blocker added: the Room v1 schema JSON is **not committed**; it must be committed before any migration (§6, AND-01).
5. Planner rounding bug fixed (weekly/monthly estimates could exceed the remaining amount) (SAV-05).
6. Contradictions removed: refund-linked challenge accounting (AC15) is deferred because the ledger has no refund link; "network retry" replaced by local retry; DST case dropped for `Asia/Ho_Chi_Minh`.
7. Missing rules added: paused goal linked to an active challenge, category deleted mid-challenge, uncategorised expenses in a category cap, navigation highlight for the nested Grow route, missing icons, notification permission, backup exclusion consequence.
8. Intent names aligned to the PRD convention; saving fixtures go in a separate file so existing fixture tests stay untouched.
9. Agent ownership per slice mapped to the 9-agent team.

---

## 0. Source baseline (verified 03/12/2026)

**Source:** `Andytran03/vocamoney`, branch `claude/project-thread-a2cshc` (PR #4), commit `6cbcf56e05fa5035f56fb71533358c662969b469`. PR stack, all open and unmerged: #1 `docs/readme` (README + `docs/PRD.md`) → `main`; #2 `feat/L0-scaffold` → `main`; #3 `claude/project-thread-i1eeey` → #2; #4 `claude/project-thread-a2cshc` → #3; #5 `claude/project-thread-ti2c9g` (adds `docs/FEATURES.md`) → #4. `main` contains only the initial commit. PR #4's title and description still describe the lime/coral palette, but its head reverted to dark neon `#2BEA7A` plus Hugeicons Duotone; the code is authoritative.

**Rule:** start Saving/Challenge code only on a branch that contains #2–#4 (preferably after they merge to `main`, in order #1/#2 → #3 → #4 → #5). Record the base SHA in every slice PR. Never merge, rebase or force-push the stack without owner approval.

### 0.1 Verified facts (code, not docs)
| Area | Fact | Where |
|---|---|---|
| Modules | `android/domain` (pure Kotlin JVM) and `android/app` (Android). Package root `com.vocamoney` | `android/settings.gradle.kts`, `android/*/build.gradle.kts` |
| App config | `namespace com.vocamoney`, `applicationId com.vocamoney.app`, minSdk 26, target/compileSdk 35, version 0.1.0, JDK 17 | `android/app/build.gradle.kts` |
| Libraries | Compose BOM 2024.12.01, Navigation Compose 2.8.5, Room 2.6.1 (+ `room-testing`), coroutines 1.9.0, kotlinx-serialization 1.7.3, Robolectric 4.14.1. **No `lifecycle-viewmodel-compose`, no Hilt** | `android/gradle/libs.versions.toml` |
| DI | Manual: `VocaMoneyApp.database` (lazy). `MainActivity` reads `categoryDao()` directly | `VocaMoneyApp.kt`, `MainActivity.kt` |
| State pattern | **None yet.** No ViewModel, repository or use-case exists; screens are stateless placeholders. L1 establishes the pattern; S1 must follow L1's, not invent its own | `feature/*` |
| Navigation | One flat `NavHost`, string routes `dashboard`, `history`, `voice`, `settings`; start `voice`; tab highlight via `destination.hierarchy` route match | `core/navigation/VocaMoneyNavHost.kt` |
| Room | `VocaMoneyDatabase` **version 1**, `exportSchema = true`, `room.schemaLocation = app/schemas`. **No schema JSON committed** (only uploaded as CI artifact `room-schema`). No migrations, no `MigrationTestHelper` usage | `data/local/VocaMoneyDatabase.kt` |
| IDs / time | All PKs are `String`. Timestamps are `Long` epoch millis UTC with `_utc` suffix (`occurred_at_utc`, `created_at_utc`, `updated_at_utc`). Enums stored as TEXT names. Local zone for interpretation: `Asia/Ho_Chi_Minh` | entities, `docs/ARCHITECTURE.md` |
| Ledger | `ledger_entries`: `type` EXPENSE/INCOME/TRANSFER, `status` DRAFT/CONFIRMED/EXCLUDED/DELETED, `source` VOICE/BANK/MANUAL, `payment_method`, `category_id` FK **ON DELETE SET NULL**, `voice_session_id` FK SET NULL, `batch_id`. **No refund link, no audit table** (`audit_events` planned for L4) | `entity/LedgerEntryEntity.kt` |
| Idempotency | Only `voice_sessions.idempotency_key` UNIQUE; `LedgerDao.insertAll` uses ABORT | `entity/VoiceSessionEntity.kt`, `dao/*` |
| DAOs | `CategoryDao.observeAll/getAll/insertAll`, `LedgerDao.insertAll/observeConfirmed/getById`, `VoiceSessionDao.insert/findByIdempotencyKey`. No `@Transaction` methods yet | `dao/*` |
| Amount | `AmountVnd.of(Long): AmountVnd?` accepts 1..100,000,000,000; `format()` → `"35.000 ₫"` | `domain/model/AmountVnd.kt` |
| Categories | IDs: `FOOD_BREAKFAST`, `FOOD_COFFEE`, `FOOD_LUNCH`, `FOOD_GROCERIES`, `TRANSPORT_FUEL`, `TRANSPORT_OTHER`, `EDUCATION_TUITION`, `UTILITIES_ELECTRICITY`, `SHOPPING_OTHER`, `INCOME_SALARY`, `UNCATEGORIZED`. No "essential" flag | `domain/model/Category.kt` |
| Fixtures | `fixtures/utterances_vi.json`, `schema_version "1.0"`, U01–U11, intents `EXPENSE`, `MULTI_EXPENSE`, `INCOME`, `EDIT_TRANSACTION`, `LINK_TRANSACTION`, `CLARIFICATION`, `UNKNOWN` (PRD §B uses `CREATE_EXPENSE`/`CREATE_INCOME`; pre-existing naming gap) | `fixtures/`, `FixturesTest.kt` |
| Icons | 42 `DuoGlyph` entries. **None** for piggy bank/goal, target, trophy/badge, calendar, flame/streak, pause/play | `core/designsystem/DuoIcons.kt` |
| Dashboard | Hard-coded string `dashboard_zero_amount = "0đ"` | `res/values/strings.xml` |
| Privacy | No permissions in manifest; `allowBackup=false`; `data_extraction_rules.xml` excludes all domains | `AndroidManifest.xml`, `res/xml/` |
| CI | `:domain:test :app:testDebugUnitTest`, then `:app:assembleDebug`; artifacts `test-reports`, `room-schema`, `vocamoney-debug-apk`. No lint, no instrumented tests | `.github/workflows/android.yml` |
| Local build | Cloud containers cannot download the Android SDK; only `./gradlew -PskipAndroid=true :domain:test` runs locally. `:app` is verified on CI only | `docs/ARCHITECTURE.md` |

### 0.2 What S0 still has to do
Code reading already covers module map, schema, IDs, navigation, AmountVnd, categories, fixtures and CI. S0 is reduced to:
1. Confirm the base SHA (stack merged or not) and record it in `docs/saving-challenge/audit.md`.
2. Commit `android/app/schemas/com.vocamoney.data.local.VocaMoneyDatabase/1.json` taken from a green CI run on that SHA (blocker for every migration).
3. Read the L1 PR once it exists and record the ViewModel/repository/use-case pattern, DI wiring and the voice state machine actually implemented; S1/S2 copy that pattern.
4. Record which schema versions L1–L8 have claimed (L4 `audit_events`, L7 `bank_transactions`, …) and pick the next free version at merge time (§6).
5. Record CI results for the base SHA (link the run). Do not claim local Android test runs.

If source contradicts this section, report exact evidence and reconcile with the owner before changing accounting, privacy or navigation.

---

## 1. Product objective and positioning
Evolve from recording money to acting on money: **Speak → Track → Save → Grow**. Preserve the low-friction voice capture flow; saving and challenges are optional and fully usable without voice. Target adults managing personal finances; light gamification, not children's UI. No real money custody, no bank transfers. A saving allocation is a **record of earmarked money**, not proof of a transfer. Label estimates clearly.

**Positioning vs the PRD (new in v2.1).** The PRD P0 does not include savings or challenges; budgets/spending alerts and voice inquiries are PRD **P1**, and the PRD non-goals exclude investment advice and "complex personal wealth forecasts". Therefore:
- The "P0" column below is P0 **of this workstream only**. It never blocks PRD Gate 2 (functional MVP) and never delays L1–L6.
- `COFFEE_LIMIT` is a category budget and `QUERY_SAVING`/`QUERY_GOAL_FORECAST` are voice inquiries; they are PRD-P1 features pulled forward and require owner approval of that scope (open decision D1).
- Forecasts stay linear and labelled "ước tính"; no investment or affordability advice.

### Scope
| Priority (workstream) | Capability | Delivery |
|---|---|---|
| P0 | Goal CRUD, planner, allocation/release, history (manual) | S1 |
| P0 | Voice intents for goals, Home summary card | S2 |
| P0 | Challenge catalogue, join, daily calendar, pause/quit, three rule types | S3 |
| P1 | Milestones/badges, opt-in reminders, deterministic insights | S4/S5 |
| P2 | Shared goals, family, personalisation | Out of scope |

Out of scope for this change: social leaderboards, cash prizes, automatic bank transfers, randomised rewards, automatic reading of bank notifications (that remains L7–L9 under its own gates).

---

## 2. UX / information architecture
Keep the floating four-tab pill (Tổng quan, Lịch sử, Ghi voice, Cài đặt); app still opens on Ghi voice. **Tích lũy** is a nested destination reached from one compact card on Tổng quan, with inner tabs **Mục tiêu / Thử thách** (Thành tựu later). A fifth tab is a later decision.

**Navigation (verified constraint).** The current pill highlights a tab only when the current route matches the tab route. Implement Tích lũy as a nested graph under the `dashboard` tab (e.g. graph route `dashboard` with `dashboard/home`, `grow`, `grow/goal/{goalId}`, `grow/challenge/{enrollmentId}`) so the Tổng quan pill stays selected inside Tích lũy, tab re-selection restores state (`saveState/restoreState` already used), and system Back returns to Tổng quan. Update the `startDestination`/`hierarchy` checks accordingly; AND-03 covers it.

Home shows at most one compact Tích lũy card (top active goal, or one CTA when empty) and at most one challenge line. Do not interrupt expense capture with challenge popups. Replace the hard-coded `"0đ"` only with real data or a truthful empty state.

| Screen | Elements / actions | States |
|---|---|---|
| Tích lũy overview | Confirmed earmarked total ("đã dành riêng"), Mục tiêu/Thử thách tabs, create CTA | loading, empty, error, populated |
| Goal list | Icon, name, net/target, progress, deadline, priority | active, paused, reached (derived), overdue (derived), archived |
| Create/edit goal | Name, target, optional deadline, priority, icon, suggested plan, confirm | invalid amount/date, duplicate name hint, save error |
| Goal detail | Net, target, remaining, plan, add/release, history, edit/pause/archive | overdue, reached, release > net, empty history |
| Allocation sheet | Amount, effective date, optional note, preview, confirm | pending, success, failure, retry |
| Challenge catalogue | Three templates: duration, exclusions, rules, evidence needed | already joined, unavailable (e.g. no coffee category) |
| Challenge detail | Target/cap, day grid with legend, measured vs limit, attestation, pause/resume/quit | active, paused, completed, not met, unverified, at risk |
| Achievements (P1) | Milestones, earned dates | locked/unlocked/revoked |
| Voice confirmation | Parsed intent, editable amount/goal/date, confirm/cancel | ambiguity, no speech, mic denied |

("offline" and "network error" states from v2.0 are removed: these features are local-only and never need the network.)

Design: existing dark neon tokens (`#2BEA7A`, amber for pending), Plus Jakarta Sans, glass cards, glow background, existing components. No new design system, no light theme. Text labels in addition to colour, 48dp targets, TalkBack progress semantics, font scaling, VND and `dd/MM/yyyy` formatting.

**Icons (new).** S1/S3 need about six glyphs missing today (goal/piggy bank, target, trophy, calendar, flame/streak, pause/play). Add them to `DuoGlyph` from the same Duotone source so styling matches, and list them in `third_party/hugeicons/NOTICE.md`. This **widens the unresolved Hugeicons Pro licence question** (open decision D5): if the licence is not confirmed before release, all glyphs including these swap to the MIT Stroke Rounded set.

### User flow
```mermaid
flowchart TD
 A[Tổng quan card or Tích lũy] --> B[Create goal: manual or voice]
 B --> C[Validate and preview plan]
 C --> D{Confirm?}
 D -->|No| B
 D -->|Yes| E[Goal detail]
 E --> F[Add or release allocation]
 F --> G[Validate amount vs net]
 G --> H[Atomic commit, progress recomputed]
 H --> E
 A --> I[Challenge catalogue]
 I --> J[Review snapshot rules and dates, join]
 J --> K[Day grid]
 K --> L[Confirmed ledger change, allocation or attestation]
 L --> M[Re-evaluate affected days]
 M --> K
```

---

## 3. Saving functional requirements
- **SAV-01 Create goal:** non-blank trimmed name (≤ 40 chars), target via `AmountVnd.of` (1..100 tỷ), optional deadline ≥ local today at creation, priority, icon. VND only, no currency selector. Duplicate names allowed; goals are identified by ID; show a hint suggesting a distinct name.
- **SAV-02 Edit:** name, target, priority, deadline, icon. Entries are untouched. Reached/overdue are derived (SAV-04), so lowering the target below net simply shows reached; raising it reopens. Confirm edits that change the plan.
- **SAV-03 Allocation/release:** positive amount, effective local date (default today, not in the future), optional note, explicit confirm. Release ≤ current net. Corrections are compensating entries, never deletes. **Paused** goal: new allocations blocked, release allowed. **Archive** only when net = 0 (offer "release all" first). No hard delete of a goal with entries; a goal with zero entries may be deleted.
- **SAV-04 Progress:** net = Σ ALLOCATE − Σ RELEASE (reversal entries included with their kind). Show the real amount even above 100%; cap only the bar. Remaining = max(0, target − net). `reached` and `overdue` are derived on read, never stored.
- **SAV-05 Planner:** only when remaining > 0 and a deadline exists. `days` = inclusive count of local days from today to deadline (deadline today ⇒ 1). Daily = ceil(remaining / days). Weekly = **min(remaining, ceil(remaining × 7 / days))**. Monthly = **min(remaining, ceil(remaining × 30 / days))**, labelled "khoảng". (v2.0 omitted the `min`, so a 3-day deadline showed a monthly figure 10× the remaining amount.) Past deadline ⇒ "Xem lại kế hoạch", no rate. No deadline ⇒ no rate. Use `Math.multiplyExact` and ceiling division on non-negative `Long`. Never claim feasibility.
- **SAV-06 Accounting:** earmarks live in their own tables. Never write `ledger_entries` (no synthetic EXPENSE/INCOME/TRANSFER), never show "available to spend" or "total assets". Copy says "do bạn tự ghi", not bank-verified. Wallet integration is a separate future decision.
- **SAV-07 History:** amount, kind, note, effective date, created time, source, reversal link. Single device/profile; no accounts. Archiving keeps all entries.
- **SAV-08 Data loss notice (new):** backups are disabled (`allowBackup=false`) and export does not exist yet, so goals are lost on reinstall or phone change. Settings must say so plainly; export is a later decision (PRD P1).

---

## 4. Challenge functional requirements
### Templates (versioned Kotlin definitions, not a table)
| Code | Rule type | Duration | Day is `met` when | Evidence |
|---|---|---|---|---|
| `SAVE_DAILY` v1 | DAILY_ALLOCATION | 30 days | net eligible allocation on that local day ≥ daily target | allocations |
| `NO_SPEND` v1 | NO_DISCRETIONARY_SPEND | 7 days | no CONFIRMED EXPENSE outside excluded categories **and** user attested the day | ledger + attestation |
| `CATEGORY_CAP` v1 (shown as "Hạn mức cà phê") | CATEGORY_SPEND_LIMIT | 14 days | evaluated on the whole window: Σ CONFIRMED EXPENSE in selected categories ≤ cap, and user confirmed coverage at the end | ledger + confirmation |

Defaults are editable suggestions: daily target 30.000 ₫; cap entered by the user. `CATEGORY_CAP` defaults to category `FOOD_COFFEE`; if it no longer exists, the user must pick a category. `NO_SPEND` exclusions are chosen at enrolment; the suggested default set is `FOOD_GROCERIES`, `TRANSPORT_FUEL`, `EDUCATION_TUITION`, `UTILITIES_ELECTRICITY` (there is no "essential" flag in the seed, so this list lives in the template, open decision D3). A challenge never creates or moves money; it may link one optional goal.

### Rules
- **Snapshot** at enrolment: template code+version, cap/target, selected/excluded category IDs, zone ID, local start/end dates (inclusive), linked goal ID. Default start = today. Show exact dates before confirm. One active enrolment per template code; different templates may run together.
- **Time:** ledger stores `occurred_at_utc`; a ledger entry belongs to the local date obtained by converting with the **snapshot zone**. Default zone `Asia/Ho_Chi_Minh` (no DST); if the device zone differs at enrolment, snapshot the device zone and say so.
- **Day states:** `PENDING` (future or today), `MET`, `NOT_MET`, `UNVERIFIED`, `PAUSED`. Absence of transactions ≠ no spending. `NO_SPEND` days need attestation; missing attestation after the day closes ⇒ `UNVERIFIED`, never `MET`. Attestation is allowed for closed days up to the end of the challenge + 1 day.
- **Only CONFIRMED** ledger entries count. DRAFT/EXCLUDED/DELETED and TRANSFER never count. INCOME never offsets spending.
- **Uncategorised (new):** an expense with `category_id` null or `UNCATEGORIZED` counts as discretionary for `NO_SPEND` and is **not** counted for `CATEGORY_CAP`; the cap screen shows "N khoản chưa phân loại trong kỳ" so the user can fix categories before confirming coverage.
- **Category deleted (new):** `category_id` FK is `ON DELETE SET NULL`; snapshot IDs that no longer exist are kept in the snapshot, evaluation treats affected entries as uncategorised, and the detail screen warns.
- **Refunds (changed):** the ledger has no refund link. v2.1 does **not** net refunds in challenge accounting; an INCOME is never treated as a refund. Refund handling is deferred until a validated linkage exists (AC15 deferred).
- **SAVE_DAILY:** count allocations of the linked goal, else of all goals. A reversal removes the original entry's contribution from the original date; a later ordinary release is an outflow on its own date. No carry-over between days.
- **Linked goal paused/archived (new):** joining with a paused goal is blocked; pausing or archiving a goal linked to an active `SAVE_DAILY` asks to also pause the challenge or unlink it.
- **Recompute** from authoritative data, never increment counters: on any ledger insert/edit/delete/status change (old and new date + category), on allocation/reversal, on attestation, on app foreground and local-day rollover. Upsert `challenge_days` idempotently. A completed enrolment can be corrected by late data; show why; badges recompute without duplicates. No hidden penalties.
- **Pause/resume:** pause takes effect the next local day; today is still evaluated. Paused days are `PAUSED`; resume extends end date by the paused day count. **Quit** ends the enrolment, keeps history and allocations. No auto re-enrol.
- **Completion:** after the last eligible day closes and evidence is sufficient; otherwise `UNVERIFIED` until the user confirms or quits. Exceeding a cap mid-window is "sắp vượt / đã vượt" (at risk), final only after close.
- **Streak:** consecutive closed `MET` days, skipping `PAUSED`; `UNVERIFIED` and `NOT_MET` break it. Current and best streak. No streak for `CATEGORY_CAP`; show period progress instead.
- **Milestones (P1):** 25/50/75/100%, informational, unique by entity + code, revocable on recompute.

---

## 5. Voice and AI behaviour
Depends on the parser from L1/L2 and the real recogniser from L3; neither exists at the baseline. All saving/challenge mutations need explicit confirmation. The parser returns proposals only; deterministic domain code validates IDs, amounts and dates. Manual UI covers every voice action.

Intent names follow the PRD `CREATE_*` convention:
| Utterance | Intent | Slots |
|---|---|---|
| Tôi muốn tiết kiệm 20 triệu đi Nhật trong 6 tháng | `CREATE_GOAL` | name, target, deadline |
| Bỏ 200 nghìn vào quỹ du lịch | `CREATE_ALLOCATION` | goal (resolved to ID), amount, note? |
| Rút 500 nghìn từ quỹ dự phòng | `CREATE_RELEASE` | goal, amount |
| Tháng này tôi dành riêng được bao nhiêu? | `QUERY_SAVING` (PRD-P1, D1) | period |
| Tôi còn bao lâu đủ tiền mua MacBook? | `QUERY_GOAL_FORECAST` (PRD-P1, D1) | goal; linear estimate only from ≥ 4 weeks of allocations, else "chưa đủ dữ liệu" |
| Cho tôi thử thách tiết kiệm | `SUGGEST_CHALLENGE` | — (opens catalogue) |
| Tham gia thử thách 30 ngày | `JOIN_CHALLENGE` | template; opens review screen, never auto-joins |
| Tạm dừng thử thách cà phê | `PAUSE_CHALLENGE` | enrolment |

Normalisation: `200 nghìn` = 200.000; `2,5 triệu` = 2.500.000; `1 triệu 2` = 1.200.000 shown for confirmation; ambiguous units or several amounts are never silently resolved. "Tiết kiệm 200 nghìn" without a goal ⇒ clarification (create goal or add to which goal). "Trong 6 tháng" ⇒ `LocalDate.plusMonths(6)` (31/08 + 6 tháng = 28/02 or 29/02), not 180 days. Goal name matching: exact or accent-insensitive prefix; several matches ⇒ pick list.

Existing expense/income behaviour and U01–U11 outputs must not change. Mixed utterances such as "Bỏ 100k vào quỹ du lịch và mua rau 30k" ⇒ preview both items in one confirmation, saved in one transaction, or reject with a clarification; never a partial hidden save.

Cloud: the Sprint 2 Haiku proxy (hard utterances) may later receive saving intents only after its privacy review; send the transcript and goal names only, never amounts history. S5 coach is deterministic first; any LLM use needs separate approval.

---

## 6. Android implementation contracts
Kotlin, Compose, Room, the state/DI pattern that L1 establishes (S0 item 3). Add `androidx.lifecycle:lifecycle-viewmodel-compose` only if L1 has not. No backend, accounts, wallet, sync, event bus or new DI framework for this scope. minSdk 26 / targetSdk 35 unchanged.

**Packages (proposed, matching current layout):** `domain/…/domain/saving` and `domain/…/domain/challenge` (pure: models, `SavingPlanner`, `ChallengeEvaluator`, templates), `app/…/data/local/entity|dao` (new entities/DAOs), `app/…/data/saving`, `app/…/data/challenge` (repositories), `app/…/feature/grow` (screens + ViewModels).

### Room schema (next free version after L1–L8 claims)
Conventions: `String` UUID PKs, `Long` epoch-millis `*_utc`, enums as TEXT, local dates as ISO `TEXT` (`yyyy-MM-dd`), money as `Long` dong.

| Table | Columns / constraints |
|---|---|
| `saving_goals` | `id` PK, `name`, `target_vnd`, `deadline_local` null, `priority` TEXT (`HIGH`/`NORMAL`/`LOW`), `icon_key` TEXT (DuoGlyph name), `lifecycle` (`ACTIVE`/`PAUSED`/`ARCHIVED`), `created_at_utc`, `updated_at_utc` |
| `saving_entries` | `id` PK, `goal_id` FK RESTRICT, `kind` (`ALLOCATE`/`RELEASE`), `amount_vnd`, `effective_local`, `zone_id`, `note` null, `source` (`MANUAL`/`VOICE`, reuse `EntrySource`), `voice_session_id` FK SET NULL null, `operation_key` UNIQUE, `reversal_of` FK RESTRICT null **UNIQUE**, `created_at_utc`. Append-only. Index (`goal_id`, `effective_local`) |
| `challenge_enrollments` | `id` PK, `template_code`, `template_version`, `rule_snapshot` (JSON via kotlinx-serialization), `start_local`, `end_local`, `zone_id`, `goal_id` FK RESTRICT null, `lifecycle` (`ACTIVE`/`PAUSED`/`COMPLETED`/`NOT_MET`/`UNVERIFIED`/`QUIT`), `created_at_utc`, `updated_at_utc`. Partial unique "one ACTIVE/PAUSED per template_code" enforced in the DAO transaction (Room cannot declare partial indices) |
| `challenge_days` | PK (`enrollment_id`, `local_date`), FK CASCADE, `state`, `measured_vnd` null, `attested_at_utc` null, `evaluated_at_utc` |
| `challenge_pauses` | `id` PK, `enrollment_id` FK CASCADE, `start_local`, `end_local` null |
| `achievement_records` (P1) | `id` PK, `entity_id`, `code`, `earned_at_utc`, `revoked_at_utc` null; UNIQUE (`entity_id`, `code`) |

`challenge_days` is a cache rebuilt from authoritative data; deleting it must be safe. Removed from v2.0: `version` columns (no sync, no optimistic concurrency needed on a single-writer local DB) and `evidence_fingerprint` (rebuild is cheap at these sizes).

**Migrations:** commit `schemas/…/1.json` first (S0). Each slice that changes the schema adds exactly one version and one `Migration` + `MigrationTestHelper` test from every previously shipped version. Never `fallbackToDestructiveMigration`. Version numbers are assigned at merge time on `main`, because L4 (`audit_events`) and L7 (`bank_transactions`) also bump the schema; rebase the migration if another slice merged first. Preserve all existing rows and the 11 category IDs; the seed callback runs only on create, so no re-seeding on upgrade.

### Contracts (illustrative names)
- `SavingRepository`: `observeGoals()`, `observeGoal(id)`, `observeEntries(goalId)`, `createGoal`, `updateGoal`, `allocate`, `release`, `reverse(entryId)`, `pause/resume/archive(goalId)`.
- `ChallengeRepository`: `catalogue()`, `observeEnrollments()`, `observeDays(id)`, `enroll`, `attest(day)`, `confirmCoverage`, `pause/resume/quit`, `reevaluate(change)`.
- `SavingPlanner`, `ChallengeEvaluator`: pure functions in `:domain`, injected `Clock` + `ZoneId`, unit-tested on JVM (these are the parts runnable locally with `-PskipAndroid=true`).
- **Atomic write** (`@Transaction`): look up `operation_key`; same payload ⇒ return original result; different payload ⇒ conflict error; else validate (net ≥ release, goal ACTIVE for allocate, reversal not already reversed and not making net negative), insert, then re-evaluate affected challenge days. Room serialises writes, so a DB transaction (not a mutex) satisfies AC05. `operation_key` is generated when the sheet opens and survives process death via `SavedStateHandle`.
- **Ledger hooks:** L1 (insert), L4 (edit/delete), L8 (bank link) call `ChallengeRepository.reevaluate(LedgerChange(old, new))` with old/new local date, category and status. S3 adds the hook; if L4 is not merged yet, S3 covers inserts only and documents the gap.
- No background scheduler. Re-evaluate on foreground and day rollover. Reminders (S4) need `POST_NOTIFICATIONS` (API 33+), requested just-in-time, off by default.

---

## 7. Delivery roadmap, owners and gates
S0–S5 are additive; L0–L10 keep their numbers and gates. No dependency on real bank integration.

| Step | Depends on | Deliverable | Owner (9-agent team) |
|---|---|---|---|
| S0 Audit rest | PR stack state | `audit.md` (base SHA, CI run), committed v1 schema JSON, L1 pattern notes | Architect |
| L1 (existing) | L0 | single expense end-to-end; establishes ViewModel/repository pattern | Android |
| S1 Manual saving | L1 merged, S0 | goal CRUD, planner, allocation/release/reversal, history, migration, nested nav | Android (+ Architect for schema) |
| S2 Voice saving + Home card | S1, L2, L3 | saving intents + fixtures, confirmation screen, Home card | AI/Parser + Android |
| S3 Challenge MVP | S1, L4 (for edit hooks), L5 | 3 templates, snapshot, attestation, evaluator, day grid, lifecycle | Android + AI/Parser (evaluator) |
| S4 Polish | S2, S3, L6 | milestones, opt-in reminders, a11y pass | Android + Product/UX |
| S5 Coach | S3, data + privacy gate | deterministic insights; LLM only after approval | AI/Parser + Security |
| Every slice | — | review, privacy check, test matrix | Code Reviewer, Security/Privacy, QA |

Recommended order: L1 → L2/L3 → L4/L5 → S1 → S2 → S3 → L6 → S4; L7–L10 per original plan. S1 may start right after L1 if the owner wants it earlier (D1), since it does not touch the ledger.

Each slice: code + `:domain` unit tests + Robolectric DAO/migration tests + Compose tests where configured + green CI (`:domain:test :app:testDebugUnitTest :app:assembleDebug`). Do not claim test results without a CI link. Update `FEATURES.md` after each merged slice. No push to `main`, merge or release without owner approval.

---

## 8. Acceptance matrix
| ID | Scenario | Expected |
|---|---|---|
| AC01 | Create goal manually and by voice | Same validated command; explicit confirm |
| AC02 | 0, negative, decimal, > 100 tỷ, blank name | Rejected, no write |
| AC03 | Target 1tr, allocate 100k, release 40k | Net 60k, 6%, ledger unchanged |
| AC04 | Allocate 300k with no other data | Earmark 300k labelled self-reported; no balance claim |
| AC05 | Two concurrent releases of 300k from net 500k | Exactly one succeeds; net never negative |
| AC06 | Double tap / retry after process death; same key different payload | One row; conflict on mismatched payload |
| AC07 | Release > net; archive with net > 0 | Rejected; archive offers "release all" |
| AC08 | Reach target then raise target or release | Shows not reached; no duplicate badge |
| AC09 | Deadline today / tomorrow / 3 days / past / none / 29-02 | Daily/weekly/monthly correct, weekly & monthly ≤ remaining |
| AC10 | 30k allocation then reversal | That day recomputed to NOT_MET/PENDING |
| AC11 | NO_SPEND day with no records, no attestation | UNVERIFIED after close |
| AC12 | Spend in excluded category during NO_SPEND | Ignored per snapshot |
| AC13 | Expense edited: date/category/status change | Old and new days recomputed |
| AC14 | Cap exactly reached, then +1 ₫ | Within cap, then at risk; final after close |
| AC15 | Refund linked to earlier expense | **Deferred** (no refund link in ledger); INCOME never offsets |
| AC16 | One allocation counted by two challenges | Both progress; Tích lũy total counts once |
| AC17 | Midnight rollover, device zone change | Snapshot zone used; no duplicate or missing dates |
| AC18 | Pause/resume/quit | Dates extended correctly; history kept; no money moved |
| AC19 | Late ledger correction after completion | Deterministic corrected state and badge |
| AC20 | Unknown goal/enrolment ID | Rejected; no orphan rows |
| AC21 | Voice ambiguity, mic denied, no recogniser | Clarify or manual fallback; no false success |
| AC22 | Existing expense/income/transfer/report flows | Unchanged totals |
| AC23 | Upgrade from v1 (and each later shipped version) with data | All rows kept; migration test green |
| AC24 | Empty/large lists, save error, retry | No duplicate rows, no misleading amounts |
| AC25 | Insight says "could save 450k" | Never changes goal net |
| AC26 | Reminders off / feature hidden | Voice and ledger flows unaffected |
| AC27 | Uncategorised expense during cap and no-spend (new) | Counted for no-spend; shown as warning for cap |
| AC28 | Pause linked goal during SAVE_DAILY (new) | Prompt to pause or unlink challenge |
| AC29 | Selected category deleted mid-challenge (new) | Warning; entries treated as uncategorised |

## 9. Android-specific tests
| ID | Scenario | Expected |
|---|---|---|
| AND-01 | Migrate populated v1 DB | Uses committed `1.json`; rows, IDs and 11 categories preserved, no reseed |
| AND-02 | AmountVnd bounds; aggregate overflow | Bounds unchanged; `multiplyExact`/`addExact` used |
| AND-03 | App start; enter Tích lũy; Back; re-tap Tổng quan | Opens on Ghi voice; Tổng quan pill stays selected in Tích lũy; Back returns to Tổng quan |
| AND-04 | Mic denied / recogniser missing | Keyboard path works; no audio file |
| AND-05 | U01–U11 and new S01–S10 fixtures | U01–U11 unchanged; saving file routed correctly |
| AND-06 | Double tap confirm; process death mid-sheet | One write; same `operation_key` restored |
| AND-07 | DRAFT/EXCLUDED/DELETED and TRANSFER entries | Never counted |
| AND-08 | No bank data | No balance claim, no ledger rows created, no permission |
| AND-09 | Zone change; foreground after midnight | Snapshot zone respected; days close |
| AND-10 | Restart during pause; late edit | Rebuild deterministic; no duplicate awards |
| AND-11 | TalkBack, 200% font, small screen | Usable; contrast tests pass |
| AND-12 | CI | Existing jobs green; `room-schema` artifact contains new version |
| AND-13 | Manifest | `allowBackup=false` and extraction rules unchanged; no new permission before S4 |
| AND-14 | Licence | Hugeicons Pro licence confirmed or MIT swap done before store release |

### Fixtures
New file `fixtures/saving_utterances_vi.json` (same `schema_version` structure) with its own test, so `FixturesTest` and U01–U11 stay untouched: S01 "Tạo quỹ du lịch 20 triệu trong 6 tháng" ⇒ CREATE_GOAL; S02 "Bỏ 200 nghìn vào quỹ du lịch" ⇒ CREATE_ALLOCATION; S03 "Rút 50k từ quỹ du lịch" ⇒ CREATE_RELEASE; S04 "Tiết kiệm 200 nghìn" ⇒ CLARIFICATION; S05 "Mua cà phê 35k" ⇒ unchanged EXPENSE; S06 "Bỏ 100k vào quỹ du lịch và mua rau 30k" ⇒ mixed preview or CLARIFICATION; S07 "Tạo quỹ 0 đồng" ⇒ invalid; S08 two goals "Du lịch" ⇒ pick list; S09 "Tháng này đã dành riêng bao nhiêu?" ⇒ QUERY_SAVING; S10 "Tham gia thử thách 30 ngày" ⇒ JOIN_CHALLENGE review.

## 10. Metrics and privacy
There is no analytics SDK and no backend, and this spec adds none, so the North Star (weekly users with ≥ 1 confirmed allocation) **cannot be measured in-app** yet. Measure it in the Gate 3 closed beta by survey/interview, or decide later on privacy-safe local counters with explicit export (D6). Never log amounts, names or transcripts. Respect `allowBackup=false`. Do not claim deletion/export features that do not exist.

## 11. Open decisions for the owner
| # | Decision | Recommendation |
|---|---|---|
| D1 | Sequence vs MVP: build S1–S3 after L5 (recommended) or right after L1; accept pulling PRD-P1 items (category cap, voice queries) forward | After L5; Gate 2 never waits on this workstream |
| D2 | Navigation: nested Tích lũy under Tổng quan vs fifth tab | Nested (spec default) |
| D3 | NO_SPEND default exclusions | Groceries, fuel, tuition, electricity |
| D4 | Attestation UX: one tap per day in the grid vs end-of-day prompt | Tap in grid; no notification until S4 |
| D5 | Hugeicons Pro licence, now covering ~6 extra glyphs | Confirm before S1 merges or plan MIT swap |
| D6 | Metrics without analytics | Beta survey only |
| D7 | Merge the PR stack #1–#5 before S0 | Yes, in order |

## 12. Definition of done
Base SHA recorded; v1 schema committed; S1–S3 implemented on approved branches with green CI links; migrations tested; no regression in ledger/voice; no money moved and no ledger rows synthesised; limitations and deferred items (refunds, metrics, export) reported in `FEATURES.md`.

## 13. Claude Code execution prompt
Read the repo instructions, `docs/PRD.md`, `docs/FEATURES.md`, `docs/ARCHITECTURE.md` and this file. Verify §0 still holds at the current base (report differences). Do S0 (§0.2). Do not start S1 before L1 is merged and the owner has answered D1. Implement slices in §7 order on separate branches, one PR per slice, using the L1 pattern, the conventions in §6 and existing design components. Do not scaffold a new app, add a backend, wallet, accounts, sync, analytics or a new design system, and do not write ledger rows for earmarks. Run `./gradlew -PskipAndroid=true :domain:test` locally and rely on CI for `:app`; link the CI run. Export schemas, add migration tests, update `FEATURES.md` for merged slices only. Stop only blocked parts and report evidence. No merge, push to `main`, or release without owner approval. S4/S5 and any LLM use need separate approval.
