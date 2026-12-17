# Software Requirements Specification (SRS)
## Noticifai — Private Offline Notification Vault & Insights (`com.noticifia.app`)

---

## 1. Introduction

### 1.1 Purpose
**Noticifai** is a privacy-first, completely offline Android application that captures, encrypts, classifies, searches, and analyzes device notifications locally. Operating via `NotificationListenerService` with zero `INTERNET` permission, it offers per-app capture rules, keyword exclusions, quiet hours, 1-tap OTP extraction, AES-256-GCM at-rest encryption, PIN/biometric app lock, on-device insights, and CSV/JSON export via Android's Storage Access Framework (SAF).

### 1.2 Scope
- **In scope**: Local notification capture (API 26+), AES-256-GCM database encryption, deterministic offline classification & OTP extraction, 4-tab Jetpack Compose UI (`History`, `Apps`, `Insights`, `Settings`), mandatory first-run privacy disclosure, PIN/biometric lock gate with brute-force lockout, SAF export (CSV/JSON).
- **Out of scope**: Network calls, cloud sync, analytics SDKs, inline `RemoteInput` reply execution, media binary gallery storage.

### 1.3 Definitions
| Term | Meaning |
|---|---|
| `TrackMode` | Per-app rule: `ALWAYS` \| `UNREAD_ONLY` \| `NEVER` (default: `ALWAYS`) |
| `SignalKind` | Offline classification: `SECURITY` \| `MESSAGE` \| `PROMO` \| `GENERAL` |
| `NotificationRecord` | Flattened notification entity stored in `VaultDb` |
| `VaultCrypto` | AES-256-GCM field encryptor backed by `AndroidKeyStore` |
| `CaptureBus` | In-process `StateFlow` bus tracking listener connectivity and session capture count |

---

## 2. Functional Requirements

### 2.1 Capture Pipeline
| ID | Requirement | Priority |
|---|---|---|
| FR-CAP-01 | Capture posted notifications across all apps except `com.noticifia.app` | P0 |
| FR-CAP-02 | Skip `FLAG_GROUP_SUMMARY` alerts and ongoing in-flight progress updates (`EXTRA_PROGRESS_MAX > 0`) | P0 |
| FR-CAP-03 | Extract `BIG_TEXT`, `TEXT`, `TEXT_LINES`, `TITLE`/`TITLE_BIG`, and fallback `MessagingStyle` sender/conversation/lines (`SDK_INT >= R` guarded) | P0 |
| FR-CAP-04 | Apply `TrackMode` (`ALWAYS`, `UNREAD_ONLY`, `NEVER`), `ignoreKeywords`, and quiet-hours tagging | P0 |
| FR-CAP-05 | Suppress identical content re-posts via bounded `seenContent` cache while preserving real edits | P1 |
| FR-CAP-06 | Update `is_read = 1` on `REASON_CLICK`, `REASON_APP_CANCEL`, `REASON_APP_CANCEL_ALL`; keep swipes/timeouts unread | P0 |

### 2.2 Storage & Encryption
| ID | Requirement | Priority |
|---|---|---|
| FR-STO-01 | Store records in SQLite table `notifications` (`sbn_key` unique upsert) | P0 |
| FR-STO-02 | Encrypt `title`, `body`, `sub_text`, `sender`, and `conversation` with AES-256-GCM (`enc:v1:`) before DB write | P0 |
| FR-STO-03 | Transparently migrate any legacy unencrypted rows on startup (`migratePlaintextToEncrypted`) | P1 |
| FR-STO-04 | Execute `queryAndCount()` so filtered/search reads decrypt matching rows in a single pass | P0 |
| FR-STO-05 | Support `markAllRead()`, `setStarred()`, `setRead()`, `delete()`, `deleteAll()`, and retention `sweep()` | P0 |

### 2.3 Intelligence, State & UI
| ID | Requirement | Priority |
|---|---|---|
| FR-UI-01 | Show a non-dismissible `WelcomeDialog` privacy disclosure on first launch (`hasSeenWelcome`) | P0 |
| FR-UI-02 | Provide 4 bottom-navigation tabs (`History`, `Apps`, `Insights`, `Settings`) plus full-screen `LockScreen` gate | P0 |
| FR-UI-03 | Provide 200 ms debounced search, `OTP / Security` & `Messages` signal chips, date/app/unread/starred/quiet filters, and day section headers | P0 |
| FR-UI-04 | Provide 1-tap `Copy <otp>` chips on notification rows and *Signal vs noise* stats in Insights | P1 |
| FR-UI-05 | Enforce 4–8 digit PIN (PBKDF2 120k iter) + biometric unlock with 5-attempt 30 s lockout on both `LockScreen` and `VerifyCurrentPinDialog` | P0 |
| FR-UI-06 | Export filtered records to CSV or JSON using SAF `ActivityResultContracts.CreateDocument` | P1 |

### 2.4 Permissions & Manifest
| ID | Requirement | Priority |
|---|---|---|
| FR-PER-01 | Declare `BIND_NOTIFICATION_LISTENER_SERVICE` on `NotificationCaptureService` | P0 |
| FR-PER-02 | Declare `<queries>` for `MAIN` + `LAUNCHER` apps only (Play-compliant app icons/labels) | P0 |
| FR-PER-03 | Declare **no `INTERNET` permission** and **no storage permissions** | P0 |
| FR-PER-04 | Set `android:allowBackup="false"` and `android:fullBackupContent="false"` | P0 |

---

## 3. Non-Functional Requirements

| ID | Requirement | Target |
|---|---|---|
| NFR-SEC-01 | DB sensitive columns encrypted via AES-256-GCM + `AndroidKeyStore` (`noticifai_vault_aes256_v1`) | Required |
| NFR-SEC-02 | PIN KDF: PBKDF2-HMAC-SHA256, `120,000` iterations, 16-byte salt, constant-time compare | Required |
| NFR-SEC-03 | Zero network capability enforced by manifest absence of `INTERNET` | Required |
| NFR-REL-01 | Retention sweep executes on startup and at most hourly on capture | Required |
| NFR-CMP-01 | `compileSdk = 37`, `minSdk = 26`, `targetSdk = 37`, R8 enabled on `release` | Required |

---

## 4. Acceptance Criteria
1. `./gradlew assembleDebug assembleRelease testDebugUnitTest lintDebug` succeeds cleanly.
2. First run shows the Noticifai data-handling disclosure dialog (`WelcomeDialog`) and Notification Access banner until granted.
3. Incoming notifications appear in History, store `enc:v1:` ciphertext in raw SQLite, extract OTPs where applicable, and obey per-app `TrackMode` / keyword / quiet-hours rules.
4. App Lock blocks access on cold start / backgrounding (>2 min external-flow grace) and enforces 30 s lockout after 5 wrong PIN attempts in both LockScreen and Settings PIN confirmation.
5. Filtered CSV/JSON export produces valid decrypted files via SAF.
