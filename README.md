<h3 align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/readme/hero-dark.webp"><img alt="TileDeck. Know before you skip. Three phones show the attendance calendar, the overview at 80.3%, and assignments and marks." src="docs/readme/hero-light.webp" width="100%"></picture>
</h3>

<p align="center">
  TileDeck is an Android client for Etlab, built because we were bored of the usual one.<br>
  Attendance, classes, assignments and marks. Fast to open, easy to read.
</p>

<p align="center">
  <a href="https://github.com/shreyasskdev/tiledeck-widgets/releases/latest"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/readme/button-dark.webp"><img alt="Download for Android" src="docs/readme/button-light.webp" width="300"></picture></a>
</p>

<p align="center">
  <sub>Android 8.0 or newer &nbsp;·&nbsp; 74 colleges &nbsp;·&nbsp; Free and open source &nbsp;·&nbsp; <a href="#iphone-and-ipad">On an iPhone?</a></sub>
</p>

<br>

<picture><source media="(prefers-color-scheme: dark)" srcset="docs/readme/panel-skip-dark.webp"><img alt="Can I skip this one? A recording scrolls through subjects and taps one at 66%. It says: attend the next 14 classes in a row to get back to 75%." src="docs/readme/panel-skip-light.webp" width="100%"></picture>

### The maths is done

93% in Computer Networks means you can skip 10. 66% in Microcontrollers means you should attend the next 14. TileDeck works this out for every subject, using cutoffs you choose. Duty leave counts as attended, and you can switch that off.

Thinking of taking tomorrow off? The overview shows where your attendance would end up if you missed every class, and which subjects would drop below your cutoff. For a longer break, tap **Plan more days** and pick them in a calendar.

If you turn on notifications in Settings, TileDeck tells you when you're marked absent and when a subject falls below your cutoff.

You can also give subjects your own short names, in the app and in the widgets.

<br>

<picture><source media="(prefers-color-scheme: dark)" srcset="docs/readme/panel-calendar-dark.webp"><img alt="When did I miss that? A recording taps 16 December in the calendar and opens the list of that day’s periods, with present and absent marks and topics." src="docs/readme/panel-calendar-light.webp" width="100%"></picture>

### Every period, on one page

Filled dots are classes you attended, hollow ones are classes you missed. Tap a day to see which subjects they were and what was taught, so you know whose notes to borrow.

<br>

<picture><source media="(prefers-color-scheme: dark)" srcset="docs/readme/panel-widgets-dark.webp"><img alt="Or don’t open the app at all. Five TileDeck widgets: attendance bars, subject rings, a total ring, the next classes and the full day." src="docs/readme/panel-widgets-light.webp" width="100%"></picture>

### Your home screen already knows

Fifteen widgets in three sizes. They refresh in the background, so your next class and your attendance are there when you unlock your phone.

<details>
<summary>See all the widgets</summary>

<br>

- **Attendance:** Most urgent (small), Rings with advice, Rings and Subject list (medium), Subject bars (large)
- **Timetable:** Up next (small), Next classes and Day grid (medium), Full day (large)
- **Total:** Total ring, Total in color, Total and hours (all small)

Those 12 follow your phone's light or dark theme. There are also three original widgets, for attendance, timetable and total, which take their colors from your wallpaper.

Add them from the setup guide, or later from **Settings → Add widgets**. The attendance designs adjust to how many subjects you have. At their normal size, Subject list fits 8, Rings with advice 9, and Rings and Subject bars 10. Past that, they show the ones with the lowest attendance. Tap a widget to open the app.

</details>

<br>

<picture><source media="(prefers-color-scheme: dark)" srcset="docs/readme/panel-work-dark.webp"><img alt="What’s due? How’d it go? A recording opens an assignment due today, then switches between two sessional exams." src="docs/readme/panel-work-light.webp" width="100%"></picture>

### Deadlines and marks, together

See what's due and open the question. Sessional, internal and module test marks are right below, so you don't have to remember which menu they were in. Pick an earlier semester to see its attendance and marks. You can also get a reminder at 6 pm the day before an assignment is due.

<br>

<picture><source media="(prefers-color-scheme: dark)" srcset="docs/readme/panel-theme-dark.webp"><img alt="Your colors, or none. A recording switches the app between dark and light, and between wallpaper colors and black and white." src="docs/readme/panel-theme-light.webp" width="100%"></picture>

### Dressed for your phone

On Android 12 and newer, TileDeck picks up your wallpaper's colors. Turn that off and it goes black and white, and keeps green and red for the numbers that need them. Light and dark both work.

<br>

## Why we made it

TileDeck started out of boredom. We were tired of signing in to a portal and digging through pages to find one number, then doing the maths ourselves.

Checking your attendance shouldn't take longer than walking to class. So we made the app we wanted to open: it does the sums, remembers your timetable, and mostly stays out of the way.

## Get TileDeck

[tiledeck.github.io](https://tiledeck.github.io) shows these steps with pictures. It's also the easiest link to send to friends.

1. On a phone with Android 8.0 or newer, download the APK from the [latest release](https://github.com/shreyasskdev/tiledeck-widgets/releases/latest). For most phones that is the `arm64-v8a` one.
2. Open it. Android may ask you to allow installs from your browser first.
3. Follow the setup guide: add a widget, choose your college, then sign in with your Etlab username and password. You can skip the guide and sign in later.

When there's a new version, TileDeck tells you and can download and install it.

## Colleges

TileDeck lists **74 colleges** that use Etlab, taken from Etlab's own student site. We could only try real logins at LBSCEK. If yours doesn't work, [open an issue](https://github.com/shreyasskdev/tiledeck-widgets/issues) and name your college.

Etlab doesn't say when classes start. TileDeck knows LBSCEK's timings; everywhere else, the timetable shows period numbers.

## Privacy

Your login and last results are encrypted and kept on your phone. The login goes only to Etlab: your college's own server, or the one behind Etlab's newer student app if the first can't be reached or sends something unusable.

The app has no ads and no analytics. Besides Etlab, it contacts GitHub to check for updates and to load the contributor list. It asks for four permissions: internet, network state, installing its own updates, and notifications, which are off until you turn them on.

## iPhone and iPad

The quickest way is [`ios/TileDeck.js`](ios/TileDeck.js), which shows your attendance and timetable in widgets. It runs in [Scriptable](https://apps.apple.com/app/scriptable/id1405459188), a free App Store app for small scripts, and has been tried on two iPhones.

There is also an app in [`ios/TileDeck`](ios/TileDeck), for iOS 17 or newer. It has the overview, calendar, assignments and marks, earlier semesters, optional notifications, and its own widgets for the home and lock screen. It isn't on the App Store and there is no download yet, so you have to build it yourself.

<details>
<summary>Set up the script</summary>

1. Install Scriptable.
2. Open [`ios/TileDeck.js`](ios/TileDeck.js) on your iPhone and copy the whole file.
3. In Scriptable, tap **+**, paste, and name the script **TileDeck**.
4. Run it, choose your college and sign in with your Etlab username and password.
5. Hold an empty spot on the Home Screen, tap **Edit → Add Widget → Scriptable**, and pick a size.
6. Hold the new widget, tap **Edit Widget**, and set **Script** to **TileDeck**.

**Parameter**, on the same screen, picks the design. Leave it empty for the first one in each row:

| Size | Parameter |
|---|---|
| Small | `total`, `next`, `urgent` |
| Medium | `rings`, `list`, `day` |
| Large | `bars`, `day` |

Your login stays in the device's keychain and goes only to your college's Etlab. iOS decides when widgets refresh; the script asks for every 30 minutes. To get a newer version, paste the file again. You stay signed in. Duty leave counts as attended; to change that, set `DUTY_LEAVE` to `false` at the top of the script.

</details>

## Under the hood

- **Sign-in and data:** the app talks to your college's Etlab API directly. If that is unreachable or sends something unusable, it tries the API of Etlab's newer student app.
- **Refresh:** a background job fetches new data every hour. You can change that to 2, 4, 12 or 24 hours in Settings. Between 11 pm and 6 am it pauses if it already has data from that evening. Opening the app also refreshes when the data is more than 15 minutes old. After three failed logins the background job stops and the widgets ask you to sign in again, so an old password isn't sent over and over.
- **Notifications:** your phone makes them itself. After each background refresh it compares the new numbers with the last ones, so an absence can show up an hour or more after it is marked. Assignment reminders use the list already saved on the phone.
- **Built with** Kotlin, Jetpack Compose and Material 3, Glance for the widgets, WorkManager for the background job, and Retrofit with OkHttp for the network.

<details>
<summary>Build it yourself</summary>

<br>

Open the folder in a recent **Android Studio** (the project uses Android Gradle Plugin 9.4), let it sync, and run the app on a device or emulator with Android 8.0 or newer. The first sync downloads the dependencies.

Every pull request runs the unit tests and a release build. To run the same checks yourself with JDK 21:

```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

The iPhone app is a Swift package built with [xtool](https://github.com/xtool-org/xtool), which runs on macOS and Linux. Run `xtool dev` in `ios/TileDeck` with your iPhone connected. To run its tests, open that folder in Xcode and press **⌘U** with an iPhone simulator selected.

```
app/src/main/java/.../
  data/     Etlab APIs, college list, encrypted storage, update check
  work/     Background refresh and notifications (WorkManager)
  widget/   Glance widgets + widget receivers
  ui/       MainActivity, setup guide and the app's screens
ios/        Scriptable script and the SwiftUI app for iPhone and iPad
licenses/   Font licenses (Google Sans Flex and Inter)
```

</details>

## Help out

Bug reports and pull requests are welcome. Keep a pull request to one change, and run the checks above before you send it.

Two widgets are still on the list: one for **marks**, and a small **overview** that combines everything. Both would follow the same pattern as the others, a Glance widget plus a data source in the repository layer.

**Missing a college?** The list is in `data/College.kt`. Copy the college's id from `api2.students.etlab.app/api/v1/institutes` and check whether its address ends in `etlab.in` or `etlab.app`.

## Credits

Made by [shreyasskdev](https://github.com/shreyasskdev), who started it, [idklevi](https://github.com/idklevi) and [Nivedck](https://github.com/Nivedck).

[GPL-3.0](LICENSE). The bundled fonts have their own licenses in [`licenses/`](licenses).

<sub>TileDeck is an unofficial client. It is not affiliated with Etlab, Etuwa Concepts, or any institution. The project is called **TileDeck Widgets** and the app is **TileDeck**. Etlab is named here only to say what the app works with, and never in the app's title, package name or launcher label. Every screenshot and recording is the real app, filled with sample data.</sub>
