# Annals: architecture

Annals is a private, offline journal and life-events manager for Android. Everything lives on the phone. There are no accounts, no cloud, no analytics and no ads. The only network code is the opt-in local Wi-Fi web access described below. Android cloud backup is switched off (`allowBackup=false`, data-extraction rules exclude everything), so the only way data leaves the device is an encrypted `.annals` backup or an export the user starts.

## Stack

| Layer | Choice |
|---|---|
| Language / UI | Kotlin, Jetpack Compose, Material 3 (dynamic-free custom palette, 7 accents, light/dark/system) |
| Navigation | navigation-compose, single activity (`MainActivity`, a `FragmentActivity` for BiometricPrompt) |
| Database | Room 2.7 on SQLCipher 4 (AES-256 page encryption), WAL, FTS4 search index |
| Files | Content-addressed encrypted blob store in app-private storage |
| Crypto | AES-256-GCM (JCA), Android Keystore for key wrapping, Argon2id (BouncyCastle) and PBKDF2-SHA256 |
| Background | AlarmManager exact alarms for reminders, WorkManager for scheduled backups |
| Settings | DataStore Preferences |
| Min / target SDK | 26 / 36 |

## Module layout (`app/src/main/java/com/sappa/annals`)

```
core/crypto     StreamCipher (chunked AES-GCM), PasswordKdf, BackupHeader
core/security   DeviceKeys (Keystore-wrapped DB and file keys), AppLock (PIN/password, biometrics, lockout)
core/text       RichText: Markdown-subset parser, inline styles, checklists, snippets, highlight ranges
core/query      EntryFilter -> SQL builder (FTS MATCH + filters), used by search, tag history and exports
core/time       Recurrence rules, date styles, searchable date strings
data/db         Entities, DAOs, AnnalsDatabase
data/files      AttachmentStore: import, dedup, encrypt, thumbnails, PDF renderer, temp decrypted copies
data/prefs      SettingsRepository (DataStore)
data/repo       JournalRepository: the single write path (keeps FTS, tags and blobs consistent), SampleData
reminders       ReminderScheduler, ReminderActions, ReminderReceiver, BootReceiver
backup          BackupManager (write / verify / restore), BackupWorker + BackupScheduler
export          Exporter: PDF, XLSX, CSV, ZIP with attachments, all-attachments ZIP
ui              AnnalsRoot (nav graph, lock overlay), MainViewModel, theme, components, screens
```

All dependencies are created once in `AppContainer` (`AnnalsApp.kt`); screens reach it through `LocalContainer`.

## Data model

| Table | Key columns |
|---|---|
| `entries` | id (UUID), title, body (Markdown), eventDate (epoch day), eventMinute (nullable), categoryId, location, customFields (JSON), isDraft, isFavorite, isPinned, isArchived, deletedAt (recycle bin), createdAt, updatedAt, lastOpenedAt |
| `categories` | id, name (unique), icon, color, sortOrder |
| `tags` | id, name, normName (unique, case/space-folded), color, createdAt |
| `entry_tags` | (entryId, tagId) many-to-many, cascades |
| `blobs` | hash (SHA-256 of plaintext), size, mime, refCount-free (garbage collected by reference scan) |
| `attachments` | id, entryId, blobHash, name, mime, size, isSensitive, sortOrder, addedAt |
| `reminders` | id, title, note, entryId (nullable), triggerAt, recurrence, snoozedUntil, isDone, isActive |
| `entry_fts` | FTS4: title, body, tags, category, attachment names, searchable date text |

Indices on eventDate, updatedAt, categoryId and the flags keep lists fast at 10,000+ entries. Lists load `EntrySummary` projections (no full body) and the timeline pages by month groups.

## Encryption at rest

1. On first launch the app creates two random 32-byte keys: the database key and the file key.
2. Both are wrapped with a non-exportable AES-GCM key in the Android Keystore and stored only in wrapped form.
3. SQLCipher opens the database with the database key. Attachments and thumbnails are written as `StreamCipher` files under the file key, so a copied phone backup or a rooted file dump shows only ciphertext.
4. Viewing a file in another app writes a temporary decrypted copy to the cache, shared through FileProvider with a read grant; temp files are wiped on launch and after an hour.
5. "Sensitive" attachments are blurred in lists and need an app-lock unlock to open.

## App lock vs backup password

These are two separate secrets, and the UI says so on both screens.

* **App lock** (PIN or password, optional biometrics) only gates the UI on this phone. It is stored as PBKDF2-SHA256 (150k iterations, random salt), with escalating lockout after failed attempts. Auto-lock after a chosen timeout, `FLAG_SECURE` hides content in recents and screenshots.
* **Backup password** protects `.annals` files. It is never stored in plain text: when scheduled backups need it, it is kept wrapped by the Keystore. Changing it re-encrypts future backups; old files keep their old password.

## Backup file format (`.annals`)

```
BackupHeader  magic "ANNALSBK", format version, KDF id, Argon2id params (64 MiB, t=3, p=1),
              16-byte random salt, createdAt, 32-byte HMAC key check
Body          StreamCipher: AES-256-GCM in 64 KiB segments. Nonce = 7 random bytes + 4-byte
              segment counter + last-segment flag. The header is AAD for every segment, so
              changing, truncating, reordering or appending anything fails authentication.
Plaintext     ZIP: manifest.json (counts, app version, checksums), data.ndjson (entries, tags,
              categories, links, attachments, reminders, portable settings), blobs/<sha256>
```

A wrong password is detected by the key check before any data is read. Restore first verifies the whole file (every segment and every blob hash), then shows what it contains, and only then offers **Merge** (keeps newer of each item) or **Replace** (asks for typed confirmation). Restoring on a new phone works because the backup carries everything and new device keys are generated locally.

Scheduled backups (daily, weekly, monthly) run in WorkManager, write to a user-picked folder (SAF tree, which covers SD cards and USB drives), use a `.part` file plus rename, and keep the last N files.

## Search

Every write goes through `JournalRepository`, which refreshes the entry's FTS row: title, body as plain text, tag names, category, attachment names and the date written several ways (`2024-03-15`, `15 March 2024`, `March 2024`). Queries are prefix-matched per term and combined with filters (date range, year/month, categories, tags with match-all or match-any, has attachments, recently modified, favourites, archived). Matches are highlighted in titles and snippets.

## Screens and journeys

Bottom navigation: **Home, Timeline, Tags, Calendar, Settings**.

* Home: today, quick add, pinned, recent, recently opened, upcoming reminders, frequent tags, search bar.
* Timeline: grouped by day, month or year, newest or oldest first, collapsible groups, full-screen mode.
* Tags: counts, colours, rename (merges on clash), delete; a tag opens its full consolidated history with descriptions and attachments in date order.
* Calendar: month grid with entry dots, day list.
* Entry detail, editor (autosave, drafts, formatting bar, checklists, attachments from files or camera, replace/rename/remove, custom fields, duplicate warning), attachment viewer (images with zoom, PDF pages, text), search with filters, reminders, backup and restore, security, appearance, export, statistics and storage, categories, data integrity and duplicates, recently deleted, archive, favourites, about.
* App shortcuts: Quick entry and Search from the launcher icon. Reminder notifications offer Done, Snooze and open, and can create an entry from the reminder.

## Web access (local Wi-Fi)

`web/` holds a NanoHTTPD server started by a foreground service only when the user turns it on (Settings → Web access).

* HTTPS only, with a per-device self-signed ECDSA P-256 certificate (BouncyCastle), stored in a PKCS#12 file whose password is derived from the Keystore-wrapped file key. The app shows the SHA-256 fingerprint.
* Clients must be on a private network range (Wi-Fi or hotspot). Others get 403.
* Pairing: a 6-digit code shown only in the app. It rotates after each successful pairing and after 5 wrong attempts (with a 60 s lockout per IP). A session token goes in an `HttpOnly; Secure; SameSite=Strict` cookie.
* Every API call must send `X-Annals: 1`, which a cross-site page cannot do without a CORS preflight the server never grants. Strict CSP, no inline script, `no-store` caching.
* Auto-stop after 5 to 60 idle minutes, from the notification, or from the app.
* The browser UI (`assets/web`) mirrors the app: timeline grouped by year and month with a day rail and category icons, On this day, upcoming reminders, year jump, filters, tag history, full editor with formatting bar, attachments upload/download, copy entry, yearly reminders, dark mode and keyboard shortcuts (/ search, N new, Esc close).

## Vault and Notes (two tabs since 1.5)

Both live in `vault_groups` → `vault_sections` → `vault_fields`, told apart by `vault_groups.space`
(`vault` or `note`, DB v5, `MIGRATION_4_5`). The Vault API never returns notes and the Notes API never returns
Vault groups.

### Vault
Three levels: **group** (e.g. "HDFC") → **sub-group** ("Current account", "Debit card") → **field** (label + value).
No predefined layouts: a new group starts empty and the person adds their own sub-groups and fields.

- **Second layer of encryption.** Each value is AES-256-GCM encrypted with its own Keystore-wrapped `vault_key`
  (`core/vault/VaultCipher`), with the field id as associated data, on top of SQLCipher.
- **Separate unlock.** The Vault tab needs the app PIN/password or biometrics even when the app is already open,
  locks after 3 idle minutes and whenever the app leaves the screen (`core/security/VaultSession`).
- **Field types** (text, password/PIN, number, card number, website, email, phone, date, note). Labels like
  password, PIN, CVV, MPIN, OTP are marked secret automatically. Secrets and card numbers are masked until revealed,
  revealed values hide again after 20 s, copies are marked sensitive and cleared after 30 s.
- **Search** covers group, sub-group and field names and document names, never values. "Clean up" removes blank
  fields and empty sub-groups. Password generator with strength meter.
- **Sub-groups are optional (1.7).** Fields and documents can sit straight in a group: they live in its unnamed
  "top" section (`name = ''`, `sortOrder = -1`), shown without a heading and never listed as a sub-group. A new group
  goes straight to its first field. Sub-groups are for groups with several parts.
- **Views (1.7.1).** The Vault list has a detailed and a compact view (names only), remembered in settings.
  Sub-groups start collapsed; one that is opened stays open across visits until collapsed (`vault_sections.isExpanded`).
- **Documents (1.7).** `FieldKind.FILE` fields: the label column holds the blob hash (so file clean-up and backups
  see it), the encrypted value holds `mime␟name␟size` (`core/vault/VaultDoc`). Files are stored encrypted and
  de-duplicated by `AttachmentStore`, open in the in-app viewer (`viewer/vf:<fieldId>`, PIN-gated for the Vault and
  locked notes) and can be sent or saved from there. Notes take documents too; photos still show as images.

### Notes
Simple notes in a Keep-style grid. The text is stored as the same small Markdown subset as journal entries
(`core/text/RichText`): checkboxes `- [ ]`, **bold**, _italic_, ~~strike~~, numbered and bullet lists, headings, quotes.
Since 1.7 the editor is line based (`core/text/NoteLines` + `ui/screens/NoteLinesEditor`): one text field per line with
a real checkbox, bullet or number beside it, so markers are never typed or seen. Enter continues a list (Enter on an
empty item ends it), Backspace at the start of an item turns it into text and then joins it to the line above, pasted
Markdown keeps its kinds. The toolbar changes the current line's kind or wraps the selection in bold/italic/strike.
Notes are always editable; ticking a checkbox is one tap.

- Pin, 12 paper colours (light and dark shades), labels, reminders (`ReminderEntity.note = "annals-note:<id>"`),
  archive, trash (emptied after 7 days), images, make a copy, send, copy text, remove ticked items, grid or list.
- Text is encrypted with `vault_key` (AAD `body:<id>`). A note can be **locked**: it then shows only its title, is
  left out of text search, and opening it needs the same unlock as the Vault.

### Moving from 1.4
1.4 had merged the Vault into Keep-style notes. `MIGRATION_4_5` sends every group that was not created as a 1.4
note back to the Vault (and out of any 1.4 trash or archive). `VaultRepository.convertLegacyNotes()` runs at start
and after a restore: a 1.4 note with headings and details moves to the Vault; any other 1.4 note has its checklist
items and details folded into its text. Nothing is deleted; images stay with their note.

### Backups and web
Both are in encrypted `.annals` backups (`vg`/`vs`/`vf`, with `sp` for the space). In the browser, Journal, Vault and
Notes are three views. Ordinary notes work right after pairing. The Vault and locked notes need "Allow Vault and locked
notes in the browser" (off every time web access starts) plus the app PIN (checked on the phone, 5 tries then a
5-minute lockout) and close again after 5 idle minutes. Secret values are fetched one at a time with
`POST /api/vault/fields/{id}/reveal`; saving a field without a value keeps the stored one.

## Typography

Inter (text) and Lora (titles) ship as static Regular, Medium, SemiBold and Bold files in `res/font`, cut from the
variable Google Fonts sources and subset to Latin, punctuation, currency and symbols. Before 1.6 every weight pointed
at the Regular file, so bold text and headings rendered at normal weight. Numbers in the Vault use tabular figures.

## On this day

`EntryQuery.onThisDay` finds finished entries with the same month and day in earlier years (29 Feb shows on 28 Feb in other years). The timeline shows them as a strip, a dedicated screen lets you step through days, and `MemoriesWorker` posts one private-by-default notification per day at a chosen time. "Remind me every year" on any entry creates a yearly reminder on its anniversary.

## Testing

* JVM unit tests (`app/src/test`): stream cipher round trip, tamper/truncation/wrong-password detection, KDF determinism, backup header parsing, rich-text parsing, query building, recurrence maths.
* CI (`.github/workflows/annals.yml`): builds the signed release APK, runs unit tests, installs on an API 34 emulator, loads sample data, walks every screen in light and dark mode and saves screenshots plus crash logs.
