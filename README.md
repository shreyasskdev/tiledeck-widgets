# TileDeck Widgets

An unofficial Android app that signs in to your college's Etlab portal and shows
your attendance and timetable in home-screen widgets. It refreshes them in the
background. The app also has an attendance calendar, assignments and marks.

It lists 74 colleges. On an iPhone, you can get the widgets with a
[Scriptable script](#iphone-and-ipad).

Not affiliated with Etlab, Etuwa Concepts, or any institution.

## Screenshots
<img width="300" alt="Screenshot" src="https://github.com/user-attachments/assets/564b6582-9fdc-4bd4-9ba1-2e9e28e4a8a6" />

<img width="250" alt="Overview: overall attendance and each subject" src="docs/screenshots/overview.jpg" /> <img width="250" alt="Calendar: attended and missed periods for each day" src="docs/screenshots/calendar.jpg" />

<img width="250" alt="Two medium attendance widgets with a ring for each subject" src="docs/screenshots/widgets-rings.jpg" /> <img width="250" alt="Large attendance widget with a bar for each subject" src="docs/screenshots/widgets-bars.jpg" /> <img width="250" alt="Large timetable widget with the day's classes" src="docs/screenshots/widgets-day.jpg" />

The screenshots use sample data.

## Install
1. On a phone with Android 8.0 or newer, download the APK from the
   [latest release](https://github.com/shreyasskdev/tiledeck-widgets/releases/latest).
   If there are several, `arm64-v8a` is the one for most phones.
2. Open it. Android may ask you to allow installs from your browser first.
3. Follow the setup guide: add a widget, choose your college, then sign in with
   your Etlab username and password. You can skip the guide and sign in later.

The app checks GitHub for new versions and can download and install them.

## In the app
- **Overview**: attendance per subject, and how many classes you can skip or
  must attend. Duty leave counts as attended unless you
  turn that off.
- **Calendar**: every period of the month, attended or missed
- **Work**: assignments, plus sessional, internal and module test marks
- **Customize**: your own short names for subjects, in the app and widgets
- **Settings**: account, your name, attendance cutoffs, theme, wallpaper colors, refresh
  interval and updates

Several of these ideas come from [Retlab](https://github.com/dcdunkan/retlab)
(GPL-3.0).

## Widgets
The three original widgets:

- **Attendance**: per-subject and overall percentage
- **Total percentage**: the overall number on its own
- **Timetable**: today's classes, with present and absent marks

There are also 12 simpler designs in three sizes, which follow the phone's light
or dark theme:

- **Attendance**: Rings with advice, Rings, Subject list, Subject bars, Most urgent
- **Timetable**: Up next, Next classes, Day grid, Full day
- **Total**: Total ring, Total in color, Total and hours

The setup guide shows them all with an **Add** button. Later, find them in
**Settings → Add widgets**. The attendance designs adjust to how many subjects
you have. At their normal size, Subject list fits 8, Rings with advice 9, and Rings
and Subject bars 10. With more, they show the ones with the lowest attendance. Tapping a widget opens
the app.

## iPhone and iPad
There is no iOS app. [`ios/TileDeck.js`](ios/TileDeck.js) shows your attendance
and timetable in widgets through
[Scriptable](https://apps.apple.com/app/scriptable/id1405459188), a free App
Store app that runs small scripts.

1. Install Scriptable.
2. Open [`ios/TileDeck.js`](ios/TileDeck.js) on your iPhone and copy the whole
   file.
3. In Scriptable, tap **+**, paste, and name the script **TileDeck**.
4. Run it, choose your college and sign in with your Etlab username and password.
5. Hold an empty spot on the Home Screen, tap **Edit → Add Widget →
   Scriptable**, and pick a size.
6. Hold the new widget, tap **Edit Widget**, and set **Script** to **TileDeck**.

**Parameter**, on the same screen, picks the design. Leave it empty for the first
one in each row:

| Size | Parameter |
|---|---|
| Small | `total`, `next`, `urgent` |
| Medium | `rings`, `list`, `day` |
| Large | `bars`, `day` |

Your login stays in the device's keychain and goes only to your college's Etlab.
iOS decides when widgets refresh; the script asks for every 30 minutes. To get a
newer version, paste the file again. You stay signed in. Duty leave counts as
attended; to change that, set `DUTY_LEAVE` to `false` at the top of the script.

## How it works
- **Sign-in and data**: the app talks to your college's Etlab API directly. If
  that is unreachable or sends something unusable, it tries the API of Etlab's
  newer student app.
- **Storage**: your login and the last results are encrypted and kept on the
  phone. Your login is sent only to Etlab.
- **Refresh**: a background job fetches new data every hour. You can change that
  to 2, 4, 12 or 24 hours in Settings, or refresh in the app at any time.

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

## Build it yourself
Open the folder in a recent **Android Studio** (the project uses Android Gradle
Plugin 9.4), let it sync, and run the app on a device or emulator with
Android 8.0 or newer. The first sync downloads the dependencies.

Every pull request runs the unit tests and a release build. To run the same
checks yourself with JDK 21:

```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

## Project layout
```
app/src/main/java/.../
  data/     Etlab APIs, college list, encrypted storage, update check
  work/     Periodic background refresh (WorkManager)
  widget/   Glance widgets + widget receivers
  ui/       MainActivity, setup guide and the app's screens
ios/        Scriptable script for iPhone and iPad
licenses/   Font licenses (Google Sans Flex and Inter)
```

## Naming note
The project is **TileDeck Widgets** and the app is called **TileDeck** on the
phone. Etlab is referenced only as a compatibility target — never in the app
title, package name, or launcher label — to avoid trademark issues on the Play Store.

## License
[GPL-3.0](LICENSE). The bundled fonts have their own licenses in
[`licenses/`](licenses).
