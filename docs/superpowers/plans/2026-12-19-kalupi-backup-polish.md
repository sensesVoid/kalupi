# Kalupi Plan 5: Encrypted Backup and Polish (M11–M12)

> **For the implementing agent:** the tasks are ordered by dependency and each is reviewable alone.
> Read the whole task before starting. Run `.\gradlew.bat assembleDebug test detekt` before reporting done.

**Goal:** an encrypted backup the user can actually rely on after a device change, then the polish
pass that makes the app feel finished: Taglish microcopy, empty states, accessibility and the
100k-transaction performance check.

**Architecture:** the archive codec (KDF, AES-GCM, header, checksum) and the table
serializer/restorer live in `core:data`; the passphrase and SAF screens live in `feature:settings`;
nothing here touches the money engine.

**Tech stack:** Kotlin 2.0.21, Compose (BOM 2025.11.01), Room 2.6.1, manual DI in `:app`, JDK
`PBKDF2WithHmacSHA256` and platform `org.json` - no new dependency.

**Spec:** `docs/product/SPEC.md` §14 (backup), §12 (design system), §16 (testing);
`PRD.md` §10.3 (data safety), §14.5 (edge cases) and §8.3 (design non-negotiables).

**Standing constraints:** money is `Long` centavos; no Hilt; features never import `core:database`
in production; Kanto Warm via `MaterialTheme`; TDD for every task; the passphrase is never stored
and never logged; a failed restore leaves current data exactly as it was.

**BASE:** the merge of the listener/insights plan on `main`.

---

### Task 1: The archive codec

**Files:**
- Create: `core/data/src/main/kotlin/id/kalupi/data/backup/BackupCodec.kt`
- Test: `core/data/src/test/kotlin/id/kalupi/data/backup/BackupCodecTest.kt`

**Interfaces:**
- Produces: `object BackupCodec { fun encrypt(payload: ByteArray, passphrase: CharArray, salt: ByteArray = random(), iv: ByteArray = random()): ByteArray; fun decrypt(archive: ByteArray, passphrase: CharArray): ByteArray }`.
- Archive layout: magic `KALUPI1`, format version (int), salt, IV, ciphertext (AES-GCM, 128-bit tag), and a SHA-256 checksum of the plaintext payload in the header.
- KDF: `PBKDF2WithHmacSHA256`, 210,000 iterations, 256-bit key (`Spec §14`). Ruling: PBKDF2 from the JDK, not Argon2id, to avoid a new dependency.

**Behaviour:** a wrong passphrase fails with a typed `BackupException` (GCM authentication);
a truncated or tampered archive fails the same way; a payload whose checksum does not match is
rejected after decryption; the passphrase is zeroed in place where the caller owns the array.

**Tests:** a payload round-trips; a wrong passphrase fails; one flipped ciphertext byte fails; a
wrong checksum fails; a truncated archive fails with a readable message; two encryptions of the
same payload differ (random salt/IV).

### Task 2: Payload serialization and validation

**Files:**
- Create: `core/data/src/main/kotlin/id/kalupi/data/backup/BackupPayload.kt`, `BackupRepository.kt`
- Modify: `core/data/src/main/kotlin/id/kalupi/data/mapper/Mappers.kt` if needed
- Test: `core/data/src/test/kotlin/id/kalupi/data/backup/BackupRepositoryTest.kt` (real in-memory Room)

**Interfaces:**
- Produces: `BackupRepository(db, clock)` with `suspend fun export(): ByteArray` (a JSON document: schema version, exportedAt, every table with its rows) and `suspend fun restore(payload: ByteArray)`.
- JSON via platform `org.json` (already available to Android modules); the payload carries the Room schema version.
- `restore` validates the schema version (equal to the running schema, else `BackupException`), parses every table, checks referential integrity with Room's foreign keys, and applies the whole document in one Room transaction (delete-all then insert) - atomic, so a failure leaves the data exactly as it was.

**Behaviour:** every table is covered (accounts, categories, transactions, allocations, periods,
debts, debt payments, goals, import batches, market tables, quarantine, merchant rules); money
stays `Long`; dates keep their stored representation; the export is deterministic for equal data.

**Tests:** export→restore round-trips every table's row counts and a sampled row; restore of a
different schema version fails; restore of a payload referencing a missing account fails and the
row counts are unchanged afterward; restore replaces rather than merges; an empty database
round-trips.

### Task 3: Backup and restore screens

**Files:**
- Create: `feature/settings/src/main/kotlin/id/kalupi/settings/BackupViewModel.kt`, `BackupScreen.kt`
- Modify: settings hub, `app` navigation and `AppContainer`
- Test: `feature/settings/src/test/kotlin/id/kalupi/settings/BackupViewModelTest.kt`

**Interfaces:** `BackupViewModel(backupRepository, contentResolver, clock, scope)` with
`state: BackupState(idle/working/exported(uri)/error(message))`, `fun export(passphrase, confirm, uri)`,
`fun restore(passphrase, uri)`, and a SAF launcher pair (`CreateDocument`, `OpenDocument`) in the route.

**Behaviour:** passphrase entry with confirmation on export and a one-time warning that losing it
loses the backup (no recovery); restore is replace-only behind an explicit confirmation dialog
("This replaces everything on this device"); progress is visible; errors are readable and never
contain the passphrase or decrypted content.

**Tests:** mismatched confirmation is rejected before touching SAF; a successful export reports the
URI; a restore with a wrong passphrase surfaces the error and leaves the repository untouched; the
replace confirmation is required.

### Task 4: Taglish microcopy and empty states

**Files:**
- Modify: strings/microcopy across `feature/*` screens (English labels with light Taglish helper lines, per the established voice)
- Test: the copy smoke test if one exists; otherwise a small test asserting key screens have non-blank helper text

**Behaviour:** every list screen has a calm empty state that says what will appear and the next action
(e.g. "Wala pang naka-queue. Notifications will show up here for review."); error states say what
happened and what to do; all money text uses the same formatter. No lorem, no shouting.

**Tests:** the empty-state composables render for the main lists (Activity, Plan, Goals, Debts,
Insights, Quarantine, Market).

### Task 5: Accessibility pass

**Files:** modify screens in `feature/*` and `core:designsystem` as needed.

**Behaviour:** every icon-only button has a content description; charts expose a text alternative;
amounts are announced with sign and label (never colour alone); touch targets are ≥48dp; headings
are marked; the add sheet and dialogs are focus-trapped by Compose defaults. Contrast of the ink
tokens on canvas/surface meets WCAG AA.

**Tests:** a semantics assertion per critical flow (add transaction, assign money, confirm quarantine,
restore) using Compose test semantics where the module already has them; a token contrast test in `core:designsystem`.

### Task 6: 100k performance check

**Files:**
- Create: `core/data/src/test/kotlin/id/kalupi/data/PerformanceTest.kt` (JVM, in-memory Room)
- Modify: indexes in the Room entities if a query misses the bar.

**Behaviour:** generate 100k transactions plus allocations and measure the Home/Activity/Plan queries and the Insights snapshot build. Bar: queries < 300 ms, the snapshot/charts < 500 ms (`Spec §16`). The test is tagged slow and prints the measured numbers; it fails only past the bar.

**Tests:** the generated dataset actually has 100k rows; the measured query is under the bar on the CI machine (generous margin to avoid flakiness).

### Task 7: Close

- Whole-branch review, emulator pass (export to a SAF folder, wipe, restore, verify the numbers), merge.
- README/SPEC sync if any user-facing behaviour changed; the final ledger update.

---

## What this plan does not do

- No cloud backup or auto-upload: SAF to a folder the user chooses.
- No merge-restore or multi-device sync.
- No Argon2id (PBKDF2 from the JDK is enough and needs no dependency).
- No dark mode or tablet layout (designed separately, deferred).
