# VocaMoney — Saving & Challenge Integration
## Android implementation specification for Claude Code | v2.0 | 03/12/2026

**Status:** Proposed extension to existing PRD; source-derived baseline from FEATURES.md dated 03/12/2026, not a source-code or APK audit. Supersedes Saving & Challenge Implementation v1.0 for this workstream. Do not overwrite original PRD or FEATURES.md without verifying actual implementation. Vietnamese UI, English code identifiers.

## 0. Source baseline and mandatory audit
Sources: `FEATURES.md` (03/12/2026), previous `VocaMoney_Saving_Challenge_Implementation.md` v1.0, concept reference https://dribbble.com/shots/27782282-Smart-Kids-Money-Saving-Challenge-App (not verified screen by screen), https://github.com/Andytran03/vocamoney/pull/4. The supplied main ZIP contained README only; no actual Kotlin source inspected. FEATURES.md states PRs remain open and unmerged. PR #4 head `claude/project-thread-a2cshc` includes PR #3 `claude/project-thread-i1eeey` atop PR #2 `feat/L0-scaffold`; PR #1 `docs/readme` contains README/PRD. Do not implement on README-only main. Inspect actual local branch and authorized PR metadata, record SHA; do not automatically merge/rebase or alter unrelated changes. If code unavailable, stop code implementation and report blocker.

### AS-IS (documented, not runtime verified)
- Kotlin + Jetpack Compose Android 0.1.0; minSdk 26, targetSdk 35. Four floating pill tabs Tổng quan, Lịch sử, Ghi voice, Cài đặt. Opens Ghi voice, edge-to-edge, dark-only.
- Voice UI mic disabled, 3 examples; 14 states declared but actual listening/parser/preview/save absent. Home placeholder 0đ, bank inbox optional Sprint 3, category chart planned L5. History empty, settings micro not requested and reads 11 categories from DB. Web artifact v6 is a prototype, not Android implementation.
- Room v1: ledger_entries, voice_sessions, categories; Long VND; unique voice session idempotency key; category FK; only CONFIRMED included in reports; declared expense/income/TRANSFER, draft/confirmed/excluded/deleted, cash/bank/other/unknown, voice/bank/manual source. AmountVnd accepts 1..100 billion VND, invalid returns empty; format 35.000 ₫.
- Eleven categories: Bữa sáng, Cà phê, Bữa trưa, Đi chợ, Xăng xe, Đi lại khác, Học phí, Tiền điện, Mua sắm khác, Tiền lương, Chưa phân loại. Use real category IDs/codes, no invented COFFEE constant until audit.
- Dark neon #2BEA7A, amber pending/bank, Plus Jakarta Sans, glass cards, glow, header, neon button, mic, status labels, empty state, list rows, icon badge; 42 Hugeicons Duotone, AA contrast test. Verify Pro license per third_party/hugeicons/NOTICE.md; approved free alternative if necessary.
- No permissions yet, no raw audio stored; allowBackup=false and data transfer exclusions. Preserve local-first. fixtures/utterances_vi.json U01–U11; domain and Robolectric tests, icon/contrast tests; GitHub Actions debug APK artifact vocamoney-debug-apk and Room schema.
- Existing plan: L1 single expense with fake recognition/parser/preview/save/history; L2 multi-entry; L3 SpeechRecognizer vi-VN; L4 edits/deletes/undo; L5 reports; L6 onboarding/privacy; L7 bank simulation; L8 matching; L9 real bank subject to Gate 1; L10 hardening/Gate 2; Sprint 2 difficult utterances via Haiku proxy. Preserve actual PRD gates.

### Required audit output
Create docs/saving-challenge/audit.md with actual file paths/symbols, commit SHA, repo module map, navigation, schema/DAO and transaction boundaries, AmountVnd API, category IDs, voice state machine and fixture format, existing PRD requirements, build/test commands and baseline results. Map each proposed feature to reuse/extend/new/deferred. Verify current schema version before migration. Do not invent packages or treat web prototype code as Android implementation. If source contradicts FEATURES.md, report exact evidence and reconcile with owner before changing accounting/privacy or navigation. Continue safe independent work. No secrets, force push, merge, deploy or real bank transfers.

## 1. Product objective
Evolve from recording money to acting on money: **Speak → Track → Save → Grow**. Preserve the low-friction voice capture flow; saving and challenges must be optional and accessible manually. Target adults managing personal finances; use light gamification rather than children's UI. No real money custody or bank transfer initiation in MVP. A saving allocation is a record of earmarked money, not proof of a bank transfer. Label estimates clearly.

### Scope
| Priority | Capability | Delivery |
|---|---|---|
| P0 | Goal CRUD, planning, contribution/withdrawal, history, voice intents | S1/S2 |
| P0 | Challenge catalogue, join, progress, daily calendar, pause/quit, three rule types | S3 |
| P0 | Home summary, Grow hub, data correctness, local isolation, tests | S1–S3 |
| P1 | Milestones/badges, configurable reminders, AI suggestions from sufficient history | S4/S5 |
| P2 | Shared goals, family, advanced personalization | Out of MVP |

Do not implement social leaderboards, cash prizes, automatic bank transfers, randomized rewards, or automatic reading of banking notifications as part of this change. Reuse existing supported transaction ingestion if any.

## 2. UX / information architecture
Retain floating four-tab pill: Tổng quan, Lịch sử, Ghi voice, Cài đặt; app opens on Ghi voice. MVP Grow is a destination accessible from Tổng quan via one compact Tích lũy card, with nested Mục tiêu/Thử thách tabs and optional Thành tựu later. Back returns to Tổng quan; preserve selected tab and navigation state. A fifth bottom tab is a later UX decision, not part of MVP. Keep the primary voice action accessible. Home shows at most one compact active goal card and one challenge card; hide empty widgets or use one lightweight CTA. Do not interrupt every expense with a challenge popup.

| Screen | Elements / actions | States |
|---|---|---|
| Grow overview | Confirmed allocated total, goals/challenges tabs, create CTA | loading, empty, error, offline, populated |
| Goal list | Icon, name, saved/target, progress, deadline, priority | active, paused, reached, archived |
| Create/edit goal | Name, amount, optional deadline, optional note, suggested plan, confirm | invalid amount/date, duplicate name ambiguity, submit error |
| Goal detail | Progress, remaining amount, plan, add/withdraw, history, edit/pause/archive | overdue, reached, release exceeds allocation, empty history |
| Contribution sheet | Amount, optional note, effective date, note, preview and confirm | pending, success, failure, retry |
| Challenge catalogue | Three templates, duration, exclusions, rules, required data | unavailable, empty, already joined |
| Challenge detail | Explicit target, day grid, actual/estimated progress, pause/quit, confirm daily record | active, paused, completed, not met, unverified |
| Achievements (P1) | Milestone list, earned dates | locked/unlocked/revoked |
| Voice confirmation | Parsed intent, editable amount/goal/date, confirm/cancel | ambiguity, no speech, denied mic, network error |

Use existing Dark Neon tokens, #2BEA7A, Plus Jakarta Sans, glass cards, glow background, amber pending state and licensed Duotone icons; no mint redesign. Accessible contrast, text labels in addition to colors, large touch targets, screen reader progress labels, localized VND and dates. No decorative reward modal blocking ordinary transaction capture. Provide manual alternative for all voice actions.

### User flows
```mermaid
flowchart TD
 A[Home or Grow] --> B[Create goal manually or voice]
 B --> C[Validate and preview plan]
 C --> D{Confirm?}
 D -->|No| B
 D -->|Yes| E[Goal detail]
 E --> F[Add or withdraw allocation]
 F --> G[Validate amount and allocation]
 G --> H[Atomic commit and progress refresh]
 H --> E
 A --> I[Challenge catalogue]
 I --> J[Review rules and join]
 J --> K[Daily progress]
 K --> L[Transaction or confirmed saving event]
 L --> M[Recompute relevant challenge]
 M --> K
```

## 3. Saving functional requirements
- SAV-01 Create goal: nonblank name, positive integer amount in VND, optional deadline not before local current date at creation. VND only for this MVP. Use AmountVnd validation; no currency selector. Allow same names but disambiguate by ID; suggest distinct names.
- SAV-02 Edit name, target, priority, deadline. Existing contributions remain unchanged. If lowering target below saved amount, mark reached; if increasing it above saved, reopen. Confirm changes affecting plan.
- SAV-03 Contributions: positive amount, optional note, effective date, user confirmation. Withdrawals cannot exceed goal allocation. Record reversal instead of destructive deletion where existing ledger permits. Pause blocks new contributions until resumed; withdrawal remains available. Archive only when allocation is zero, or require explicit release/transfer first. No hard delete of goals with history.
- SAV-04 Progress = sum of valid allocations minus releases; display actual amount even above 100%, cap visual bar only. Remaining = max(0,target − net saved). `reached` is derived from current net balance and target, not an irreversible event. Overdue is a derived flag, not forfeiture.
- SAV-05 Planner: if remaining > 0 and deadline future, divide remaining by inclusive eligible days from local today through deadline (explicit UI convention); round up to whole VND. Weekly estimate = ceil(remaining * 7 / days); monthly estimate = ceil(remaining * 30 / days), labelled approximate. On deadline day use one day; past deadline show revise plan; no deadline shows no scheduled rate. Do not promise feasibility without income/expense evidence.
- SAV-06 Allocation accounting: MVP records self-reported earmarks separately from ledger; no wallet creation, no verified available balance, no synthetic ledger entries. Label amounts as user-confirmed records, not bank-verified balances. Future wallet integration requires separate approval and reconciliation.
- SAV-07 History shows amount, type, optional note, effective time, status and reversals. Local device/profile isolation applies; do not introduce account authentication. Goal/archive actions must not remove financial records.

## 4. Challenge functional requirements
### Templates (proposed configurable defaults)
| Code | Type | Duration | Success | Evidence |
|---|---|---|---|---|
| SAVE_DAILY | DAILY_ALLOCATION | 30 days | Net eligible allocations >= configured daily target on every eligible day | confirmed allocations |
| NO_SPEND | NO_DISCRETIONARY_SPEND | 7 days | No net discretionary spending on each eligible day, with data confirmation | transactions + user confirmation |
| COFFEE_LIMIT | CATEGORY_SPEND_LIMIT | 14 days | Total eligible net spending <= user-defined cap and data confirmed for window | categorized transactions + confirmation |

Defaults: daily target 30,000 VND only as editable suggestion; no-spend excludes essential categories explicitly chosen at enrollment; coffee cap must be entered/accepted by user. Use the existing Cà phê category ID resolved from seeded categories; if missing, require category selection, do not invent taxonomy. No challenge may restrict essential living needs. Users can link one optional saving goal, but a challenge itself does not create or move money.

### Rules
- Snapshot template version, currency, selected categories, amount cap, time zone and local start/end dates at enrollment. Use inclusive date boundaries with existing timestamp storage convention (prefer UTC instants) and IANA timezone conversion. Default start today; show exact dates before confirm. One active enrollment per identical template per user (proposed MVP constraint), other templates can run together.
- Daily state `pending`, `met`, `not_met`, `unverified`, `paused`. No transactions != no spending. Require explicit self-attestation for each no-spend day and data coverage confirmation for category cap. Label self-reported results honestly. Future days stay pending. No fake automatic saving from a skipped purchase.
- Daily saving uses net eligible allocation on that date; a reversal invalidates original contribution's eligible value, while a later ordinary withdrawal is an outflow on its effective date. Count only linked-goal allocations if goal selected, otherwise eligible allocations across user goals. Challenge counts can overlap, financial totals cannot. No carry-over between daily targets in MVP.
- Category spending includes eligible posted expenses minus linked refunds, attributed to original expense date/category for evaluation. Cap at zero per original expense for challenge accounting; unmatched refunds require review. Internal transfers and earmarking excluded. Use existing confirmed expense semantics; never classify missing data as zero with certainty.
- Recompute from authoritative data on creation, edit, delete/reversal, category/date changes, supported refund corrections, timezone-related corrections and ledger changes. Evaluate both old and new affected dates/categories. Use idempotent upserts, no increment-only counters. Completed status can be corrected after late data changes; show explanation, update achievements without duplicate awards. No hidden financial penalty.
- Pause freezes eligible day schedule; resume extends deadline by paused local days, pause effective next local day (proposed convention). Current day remains evaluated. Quit ends enrollment, keeps history and allocations. No automatic challenge re-enrollment/restart. Completion occurs after final eligible day closes and evidence is sufficient; missing evidence yields `unverified` until user confirms or quits. A limit exceeded mid-challenge is an at-risk indicator, not final irreversible failure.
- Streak = consecutive eligible closed days met (skip paused days; unverified breaks streak); distinguish current and best streak. For cumulative cap use period spending progress, not a misleading daily streak. Badge milestones 25/50/75/100% are informational; P1 award keys unique by user + entity + milestone; recompute entitlement if data changes.

## 5. Voice and AI behavior
Extend the Kotlin parser introduced in L1/L2 and real speech adapter in L3; neither is implemented at the documented L0 baseline. All mutations in new modules require confirmation in MVP. AI returns structured proposals, never writes directly. Validate with deterministic domain code, reject nonexistent or invalid IDs and unsupported currencies, distinguish missing fields from defaults. Use existing manual input when voice unavailable. Do not send full financial history to an LLM unnecessarily; redact identifiers and respect current privacy controls.

| Example utterance | Intent | Required slots |
|---|---|---|
| Tôi muốn tiết kiệm 20 triệu đi Nhật trong 6 tháng | CREATE_GOAL | name, target_amount; resolve deadline |
| Bỏ 200 nghìn vào quỹ du lịch | ADD_SAVING | goal_id, amount, optional note |
| Rút 500 nghìn từ quỹ dự phòng | WITHDRAW_SAVING | goal_id, amount |
| Tháng này tôi tiết kiệm được bao nhiêu? | QUERY_SAVING | period, distinction net allocation vs estimated underspend |
| Cho tôi thử thách tiết kiệm | SUGGEST_CHALLENGE | user preferences or generic catalogue |
| Tham gia thử thách 30 ngày | JOIN_CHALLENGE | template_id, rules, start date, confirmation |
| Tôi còn bao lâu đủ tiền mua MacBook? | QUERY_GOAL_FORECAST | goal_id, confirmed savings rate or no estimate |
| Tạm dừng thử thách cà phê | PAUSE_CHALLENGE | enrollment_id |

Vietnamese money normalization: `200 nghìn`=200000, `1 triệu 2` may mean 1200000 but confirm ambiguity, `2,5 triệu`=2500000. Never silently treat ambiguous units or multiple amounts as certain. Preserve existing expense/income intents and regression test mixed utterances. Clarify whether “tiết kiệm 200 nghìn” means create a target or contribute when context insufficient. Date calculations use actual calendar months, not fixed 180 days for six-month deadlines.

P1 AI Coach: use comparable, complete periods; e.g. verified coffee spend 1,500,000/month, proposed 30% reduction => estimated 450,000/month, proposed cap 1,050,000. Explain evidence and assumptions; no affordability claims from partial records. No auto-enrollment or auto-allocation. Limit reminders, allow opt-out, avoid shame; notify only actionable changes. Keep notification payloads privacy-safe.

## 6. Android implementation contracts (proposed; map to actual packages)
Use Kotlin, Jetpack Compose, Room and existing dependency injection/state conventions. No new backend, REST service, account system, wallet subsystem, event broker, cloud sync or framework for this scope. Preserve minSdk 26 and targetSdk 35 unless independently approved. Local-only, single device/profile unless source proves otherwise. Reuse AmountVnd (1..100,000,000,000 VND) for individual amounts; use checked Long arithmetic for aggregates and ceiling division without overflow. Do not add owner_id or wallet_id foreign keys to nonexistent tables. Use existing ID and timestamp conventions.

### Proposed Room schema v2 (or next available version after audit)
| Table | Fields / constraints |
|---|---|
| saving_goals | id PK, name, target_vnd Long, deadline_local nullable, priority, lifecycle ACTIVE/PAUSED/ARCHIVED, created_at, updated_at, version |
| saving_entries | id PK, goal_id FK RESTRICT, kind ALLOCATE/RELEASE, amount_vnd Long, effective_at, local_date, timezone, operation_key UNIQUE, reversal_of nullable FK UNIQUE, created_at; append-only correction |
| challenge_enrollments | id PK, template_code, template_version, rule_snapshot, start_local, end_local, timezone, goal_id nullable FK RESTRICT, lifecycle, version |
| challenge_days | enrollment_id FK, local_date, state, measured_vnd, attested_at nullable, evidence_fingerprint, evaluated_at; composite PK |
| challenge_pauses | id PK, enrollment_id FK, start_local, end_local nullable |
| achievement_records (P1) | id PK, entity_id, code, earned_at, revoked_at nullable; unique entity+code |

Templates may be versioned Kotlin definitions, not a mandatory table. Split migrations into consecutive versions if delivery is staged; never reuse an already shipped version number. Export Room schemas and test migration from v1 and every shipped intermediate version. Preserve ledger_entries, voice_sessions, categories, 11 seeded categories and their IDs. No destructive migration or fallbackToDestructiveMigration. Add indices for goal/date, enrollment/date, and FK columns; enforce positive amount and lifecycle rules in domain plus supported DB constraints. No real user data seeding. Reversal is a compensating entry of opposite kind with original link; apply once, block reversal that would yield negative net allocation. Daily evaluator treats reversal as invalidating original event, not a new contribution. Ordinary release remains a separate dated event.

### Local contracts (illustrative Kotlin symbols, not verified paths)
- SavingRepository: observeGoals(), observeGoal(id), observeEntries(id), createGoal(command), updateGoal(command), recordAllocation(command), recordRelease(command), reverseEntry(command), pause/resume/archive(id).
- ChallengeRepository: observeCatalogue(), observeEnrollments(), observeDays(id), enroll(command), attestDay(command), pause/resume/quit(command), evaluateAffected(changeSet).
- SavingPlanner, SavingAmountValidator, ChallengeEvaluator: pure domain functions, no Compose or Android dependencies; inject clock/timezone using existing conventions.
- ViewModels expose immutable UI state via existing Flow/state pattern and one-shot effects via existing mechanism; Compose must not write DAO directly. Persist only after explicit confirmation, prevent double taps and restore pending UI safely after process death.
- Atomic Room transaction: check operation key and payload, validate current allocation, insert entry and update affected derived progress (or persist a dirty marker and deterministically rebuild before displaying final progress). A retry with same key/payload returns original result; mismatched payload returns conflict. Use DB transaction rather than in-memory mutex alone.
- Ledger mutation hooks in L1/L4/L8 must capture old and new effective dates/categories/status; recompute from CONFIRMED entries only. Internal TRANSFER never counts as spending. For refund behavior inspect actual ledger model; if no explicit refund linkage exists, do not infer refunds from income or invent unsupported semantics; mark refund automation deferred until a validated linkage is added.
- Recompute active challenges on relevant mutations, app foreground and local-day rollover; no mandatory background scheduler. Optional reminders later, with explicit permission and local privacy-safe text. Do not require Internet or bank access for Saving/Challenge.
- No verified wallet balance in FEATURES.md. MVP records user-confirmed earmarks separately from ledger, never writes EXPENSE/INCOME/TRANSFER just for earmarking, never displays verified available-to-spend or total assets. Release cannot exceed goal net. If future wallet support is approved, add an explicit reservation/transfer adapter and reconcile without double counting.

## 7. Delivery roadmap and gates
Preserve original L0–L10 and Sprint 2 plan; names S0–S5 are an additive workstream, not replacements or renumbering. Existing bank gates remain unchanged; no dependency on real bank integration for saving MVP.
| Step | Dependency / exit gate | Deliverable |
|---|---|---|
| S0 Audit | Actual PR #4 head and baseline build/tests | audit.md, source map, branch SHA, design token map, Room migration plan, conflicts |
| L1 (existing) | L0 | typed/simulated recognition -> parser -> editable preview -> atomic save -> history; simulated recognizer clearly marked, debug/test only |
| L2/L3 (existing) | L1 | multi-entry parser; real vi-VN voice, just-in-time mic permission, keyboard fallback; no raw audio persistence |
| L4/L5 (existing) | L1–L3 as applicable | edit/delete/undo, confirmed-only reports, transfer exclusion; reliable old/new mutation hooks |
| S1 Manual Saving | L1 ledger works; audit confirms schema | goal CRUD, planner, allocation/release and history; Room migration; no wallet assumption |
| S2 Voice Saving + Home | S1 + L2/L3/L5 | extend local parser, confirm screen, saving summary; preserve voice landing |
| S3 Challenge MVP | S1 + L4/L5 | three templates, snapshot rules, attestation, deterministic re-evaluation, calendar, lifecycle |
| S4 Polish | S2/S3 + L6 privacy/onboarding | milestones, optional reminders, accessibility, offline/restart checks |
| S5 Coach | S3 + sufficient data and privacy gate | deterministic insights first; optional Haiku proxy only after explicit approved original Sprint 2 privacy gate |
| Existing L7–L10 | original plan/gates | bank simulation/matching/real bank/hardening; re-evaluate challenge on deduplicated confirmed ledger changes |

Do not skip L1 to implement a polished mock dashboard. Claude may prepare S0 immediately; complete missing prerequisites in reviewable slices before dependent work. Keep original requirements and gates from repo PRD; if conflict, report rather than silently override. Each slice: code + unit tests + Room migration tests where applicable + Compose tests + existing CI build + documented real/placeholder states. Use actual Gradle tasks discovered in repo; typical candidates testDebugUnitTest, assembleDebug, lintDebug, connectedDebugAndroidTest only if configured and device available. Do not claim tests run without evidence. Update FEATURES.md after each verified slice with commit, real vs placeholder functionality and remaining gaps. No push/merge/deploy without approval.

## 8. Acceptance and regression matrix
| ID | Scenario | Expected |
|---|---|---|
| AC01 | Create goal by manual and voice | Same validated payload; explicit confirm |
| AC02 | 0, negative, decimal VND, overflow, empty name | Rejected; no mutation |
| AC03 | Target 1m, allocate 100k, release 40k | Net 60k, progress 6%, no external expense/income |
| AC04 | No wallet/balance data, allocate 300k | Self-reported earmark 300k; ledger unchanged; no available balance claim |
| AC05 | Two concurrent releases of 300k from goal with 500k | At most one succeeds; net never negative |
| AC06 | Duplicate network retry; same key different payload | No duplicate; conflicting payload rejected |
| AC07 | Release over earmark, archive nonzero goal | Rejected or explicit release flow |
| AC08 | Reach target, increase target or withdraw | Reopen when net below target; no duplicate badge |
| AC09 | Deadline today/past/no deadline/leap day | Correct plan and safe empty/overdue state |
| AC10 | 30k daily allocation then reversal | Affected day recomputed; no stale completion |
| AC11 | No transaction records, no attestation | Unverified after day closes, not met automatically |
| AC12 | Essential spend in no-spend challenge | Excluded according to snapshot |
| AC13 | Discretionary spend or category edit | Recompute affected old/new rule windows |
| AC14 | Coffee cap exactly equal then +1 VND | Within cap then over cap; final after close |
| AC15 | Refund linked to earlier expense | Original challenge day/period recomputed |
| AC16 | Two challenges share one contribution | Both may progress; financial total counts once |
| AC17 | Midnight, DST if supported, timezone change | Snapshot boundaries preserved; no duplicate dates |
| AC18 | Pause/resume/quit | Eligible dates and history preserved; no movement of funds |
| AC19 | Late ledger correction after completion | Deterministic corrected progress and badge state |
| AC20 | Unknown goal/enrollment ID, invalid FK | Reject operation; no orphan records; no new account system |
| AC21 | Voice ambiguity, permission denied, offline | Clarification/manual fallback; no false success |
| AC22 | Existing expense, income, transfer, delete, report | Baseline behaviors and totals preserved |
| AC23 | Migration on existing user data | Data retained, new defaults valid; rollback documented |
| AC24 | Empty/large lists, loading, persistence error, retry | Stable UX, no duplicated rows or misleading amounts |
| AC25 | AI estimated 450k saving | Never increments confirmed goal balance automatically |
| AC26 | Disable notification and feature flag | Existing voice/transaction flows unaffected |

## 9. Metrics and privacy
North Star proposal: weekly active users with at least one confirmed allocation action (deduplicate reversals and retries). Track goal creation, first contribution, challenge join/completion (separate unverified), voice acceptance/correction, retention, and notification opt-out. Avoid recording raw voice, exact financial amounts or transaction descriptions in analytics by default. Respect local-first and existing no-backup settings; if deletion/export or consent mechanisms are absent, document as not implemented, do not imply they exist. No remote analytics in MVP. Do not claim causal improvement without baseline/cohort comparison.

## 10. Open decisions / definition of done
Confirm with owner: actual branch/commit and migration sequence; whether to retain MVP four-tab navigation; attestation UX; pause convention; category exclusions; optional reminders and P1 scope. Android/VND/local-first are documented baseline or proposed fixed MVP defaults; no wallet assumption. Proposed defaults above are reversible product decisions, not verified existing behavior. If an unresolved decision prevents safe implementation, stop that portion and document alternatives; continue independent safe work.

Done means actual codebase audited, requirements mapped, S1–S3 functionality implemented on approved branch, tests and build verified, no regressions in existing accounting/voice flows, no real money moved, migration and rollback documented, and limitations explicitly reported. If only README is available, done for this handoff is a preflight blocker report — not a claim of completed implementation.


## 11. Android screen-level additions and UI acceptance
| Screen | Compose behavior / interaction |
|---|---|
| Tổng quan | One Tích lũy entry card, real confirmed earmark total or truthful empty CTA. No hard-coded 0 when data unavailable. Existing voice CTA stays prominent. |
| Tích lũy | Existing glass card style; dark surface, neon progress, nested Mục tiêu / Thử thách. Use back navigation and preserve screen state. |
| Goal editor | Name, target VND, optional deadline, priority; input keyboard and accessible errors; confirm CTA disabled until valid; no wallet selector. |
| Goal detail | Net amount, target, remaining, forecast plan, add/release, history; reached/paused/overdue/archived text labels. |
| Challenge catalogue | 3 versioned cards: 30-day allocation, 7-day no discretionary spend, 14-day coffee cap. Review dates, exclusions, amount and evidence before join. |
| Challenge detail | Day grid, legend, attestation, measured vs limit, at-risk state, pause/resume/quit; no misleading completion before evidence. |
| Ghi voice | Existing mic/state machine with contextual examples; preview routes to goal/entry confirmation; unknown intent clarifies; no direct financial write. |
| Cài đặt | Extend local privacy explanation; reminder setting only when functional; no cloud/bank claims. |

UI requirements: reuse existing Compose tokens/components and icon mappings. No new fonts or parallel design system. Support font scaling, TalkBack labels for all icon-only controls, semantic progress, minimum 48dp touch targets, keyboard/IME and edge-to-edge insets. Empty/loading/error/permission denied and process recreation must be handled. No fake production financial values. Screenshots in debug/tests may use fixtures labelled sample; production starts empty. Keep existing dark theme, no mandatory light theme.

## 12. Additional test matrix specific to Android baseline
| ID | Scenario | Expected |
|---|---|---|
| AND-01 | Upgrade Room v1 populated ledger/voice/categories | All existing rows and IDs preserved; 11 categories not reseeded as duplicates; schema migration validated |
| AND-02 | AmountVnd 1, 100 billion, 0, max+1, decimals | Existing accepted bounds preserved; invalid rejected; checked aggregate arithmetic |
| AND-03 | App start and back from Grow | Ghi voice default; original four tabs remain; correct back stack |
| AND-04 | No mic permission, unavailable recognition, offline | Keyboard works; no false saved state; no raw audio file |
| AND-05 | Existing U01–U11 fixture and new saving fixture | Existing outputs unchanged; new goal/allocate/release and ambiguous phrases correctly routed |
| AND-06 | Double tap confirm / process recreation | Single durable write, stable operation key, UI reflects DB |
| AND-07 | Draft/excluded/deleted ledger changes | Never count as confirmed spending; old/new day recalculated |
| AND-08 | No bank/wallet data | No verified balance, no synthetic transfers, no permission request |
| AND-09 | Timezone change and midnight app foreground | Enrollment timezone snapshot remains; pending days close correctly |
| AND-10 | Pause/resume, app restart, late edit | Deterministic rebuild of challenge days; no duplicate awards |
| AND-11 | TalkBack, large font, contrast, small screen | Labels, touch targets and navigation usable; existing AA tests pass |
| AND-12 | Debug APK CI | Existing test/build/schema artifact workflow remains functional; actual result recorded |
| AND-13 | Backup and notification permissions | Existing allowBackup/data extraction exclusions retained; no new permission in S1/S3 |
| AND-14 | License check | Document Hugeicons Pro authorization or approved replacement before store release |

### Fixture additions (proposed, adapt actual JSON schema)
S01 “Tạo quỹ du lịch 20 triệu trong 6 tháng” -> CREATE_GOAL draft; S02 “Bỏ 200 nghìn vào quỹ du lịch” -> ADD_SAVING draft; S03 “Rút 50k từ quỹ du lịch” -> WITHDRAW_SAVING draft; S04 “Tiết kiệm 200 nghìn” -> clarification; S05 “Mua cà phê 35k” -> existing expense unchanged; S06 “Bỏ 100k vào quỹ du lịch và mua rau 30k” -> mixed intent explicitly preview all, or reject/clarify if mixed atomic operation unsupported; no partial hidden save. S07 “Tạo quỹ 0 đồng” -> invalid; S08 duplicate goal names -> disambiguate by goal ID; S09 “Tháng này đã dành riêng bao nhiêu?” -> read-only net allocation query; S10 “Tham gia thử thách 30 ngày” -> review template rules, no auto-enroll.

## 13. Claude Code execution prompt
Read repository instructions, existing PRD, FEATURES.md and this file. Begin S0 on the actual PR #4 head or approved descendant. Verify source and baseline tests, output docs/saving-challenge/audit.md and a task plan with real paths. Preserve original L0–L10; implement L1 first if missing, then dependency-ordered S1–S3 and related L2–L5 prerequisites. Do not scaffold a replacement app, invent a backend, change design system, add a wallet/account system, introduce cloud sync, or fake production data. Keep local Room transactions, AmountVnd and voice-first UX. Execute tests per slice, export schemas and report migration and rollback (do not downgrade destructively). Update FEATURES.md only for verified implemented features. Stop only blocked portions and document exact evidence. Do not push/merge/deploy without owner authorization. Deliver actual changed files, test commands/results, screenshot or manual smoke checklist, requirement traceability and remaining decisions. Optional S4/S5 and bank/Haiku gates require separate scope approval.
