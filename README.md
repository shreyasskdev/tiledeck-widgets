# TileDeck Widgets

An unofficial Android app that logs into your college's Etlab portal
(74 colleges are listed, such as `lbscek.etlab.app`) and shows your attendance in home-screen widgets,
refreshed automatically in the background. The app itself also has a calendar,
assignments and marks.

Not affiliated with Etlab, Etuwa Concepts, or any institution.

## Screenshots
<img width="300" alt="Screenshot" src="https://github.com/user-attachments/assets/564b6582-9fdc-4bd4-9ba1-2e9e28e4a8a6" />


## How it works
- **Login**: authenticates against Etlab's mobile/app API using your
  username/password (no HTML form replay).
- **Fetch**: calls Etlab's app API endpoints directly for attendance data
  (no HTML scraping).
- **Storage**: credentials + last fetched results are kept in
  `EncryptedSharedPreferences`, on-device only.
- **Refresh**: a WorkManager job re-fetches periodically; you can also tap
  **Refresh now** on the widget.
- **Widget**: built with Jetpack Glance (Compose for App Widgets), tile-based
  layouts sized for the home screen.

## In the app
- **Overview**: attendance per subject, and how many classes you can skip or
  must attend
- **Calendar**: every period of the month, attended or missed
- **Work**: assignments, plus sessional, internal and module test marks
- **Settings**: your name, attendance cutoffs and the app theme

Several of these ideas come from [Retlab](https://github.com/dcdunkan/retlab)
(GPL-3.0).

## Widgets
Each widget shows one slice of your data at a glance. Currently shipped:

- **Attendance**: per-subject and overall percentage
- **Total percentage**: the overall number on its own
- **Timetable**: today's classes, with present and absent marks

## Colleges
The list is in `data/College.kt` and comes from Etlab's own student site. To add
one, copy its id from `api2.students.etlab.app/api/v1/institutes` and check
whether its address ends in `etlab.in` or `etlab.app`.

Etlab doesn't say when classes start. The timetable widget knows LBSCEK's times;
for other colleges it shows period numbers instead.

## Todo
Planned tile types (implementation would follow the same pattern: a Glance
widget + a matching data source in the repository layer):

- [ ] **Marks** — internal / series exam marks
- [ ] **Overview** — a compact combined tile

## Setup
1. Open this folder in **Android Studio** (Giraffe or newer). It will
   generate the Gradle wrapper automatically on first sync.
2. Let Gradle sync — it needs internet access to `google()` and
   `mavenCentral()` the first time, to pull dependencies.
3. Run the app on a device/emulator (min SDK 26).
4. Choose your college, enter your Etlab username and password, then tap
   **Save & fetch attendance**.
5. Long-press your home screen → Widgets → **TileDeck** → drag the
   Attendance widget on.

## Project layout
```
app/src/main/java/.../
  data/     EtlabRepository (login + API fetch), encrypted prefs, models
  work/     Periodic background refresh (WorkManager)
  widget/   Glance widgets + widget receivers
  ui/       MainActivity (setup / credentials screen)
```

## Naming note
The app title is **TileDeck Widgets**. Etlab is referenced only as a
compatibility target — never in the app title, package name, or launcher
label — to avoid trademark issues on the Play Store.
