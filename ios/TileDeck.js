// TileDeck for iPhone and iPad. Runs in Scriptable: https://scriptable.app
//
// 1. Copy this whole file into a new Scriptable script and name it TileDeck.
// 2. Tap Run, choose your college and sign in with your Etlab username and password.
// 3. Hold an empty spot on the Home Screen, tap Edit > Add Widget > Scriptable, pick a size.
// 4. Hold the new widget, tap Edit Widget, set Script to TileDeck.
//    Parameter picks what it shows. Leave it empty for the first one of each size.
//      small:  total, next, urgent      medium: rings, list, day      large: bars, day
//
// Your login is kept in this device's keychain and is sent only to your college's Etlab.

const SAFE = 75 // the percentage you need
const DUTY_LEAVE = true // count duty leave as attended, when Etlab sends it
const MINUTES = 30 // how long to keep results before asking Etlab again
// Your own short names, by course code: { PCCST501: "CN" }
const SHORT_NAMES = {}

// id | name | domain, the same list as in the Android app (data/College.kt)
const COLLEGES = `
asiet|Adi Shankara Institute of Engineering and Technology, Kalady|app
awh|AWH Engineering College, Kozhikode|app
baselius|Baselius College, Kottayam|in
carmelcet|Carmel College of Engineering and Technology|app
christ|Christ College of Engineering, Irinjalakuda|app
cempunnapra|College of Engineering and Management, Punnapra|app
cetp|College of Engineering and Technology, Payyanur|in
cek|College of Engineering Kidangoor, Kottayam|in
cep|College of Engineering Perumon, Kollam|in
coet|College of Engineering Thalassery|in
cetkr|College of Engineering Trikaripur|in
cet|College of Engineering Trivandrum|in
cev|College of Engineering Vadakara|in
con|College of Nursing|in
cop|College of Pharmacy, Anjarakandy|in
gcek|Government College of Engineering, Kannur|in
gecb|Government Engineering College Barton Hill, Thiruvananthapuram|in
geci|Government Engineering College Idukki|in
geckkd|Government Engineering College, Kozhikode|in
gecskp|Government Engineering College, Sreekrishnapuram|in
gectcr|Government Engineering College, Thrissur|in
gecwyd|Government Engineering College, Wayanad|in
git|Gregorian Institute of Technology|app
iccs|ICCS College of Engineering and Management|in
iesca|IES College of Architecture|app
iesce|IES College of Engineering, Chittilappilly|app
icet|Ilahia College of Engineering and Technology|in
iipe|Indira Gandhi Institute of Polytechnic and Engineering|in
ipms|Institute of Paramedical Sciences|in
jcmcsiit|John Cox Memorial CSI Institute of Technology, Trivandrum|in
jecc|Jyothi Engineering College, Cheruthuruthy|in
kdc|Kannur Dental College|in
kmctce|KMCT Engineering College, Kozhikode|app
kmctcew|KMCT Women's Engineering College, Kozhikode|in
kmeacoa|KMEA College of Architecture, Aluva|in
kmeaarts|KMEA College of Arts and Science|in
kmea|KMEA Engineering College, Aluva|in
lbscek|LBS College of Engineering, Kasaragod|app
lbsitw|LBS Institute of Technology for Women, Thiruvananthapuram|app
lead|LEAD College of Management, Dhoni|app
mdit|M. Dasan Institute of Technology, Kozhikode|in
mgc|Mahatma Gandhi College|in
mitkannur|Malabar Institute of Technology, Anjarakandy|in
mace|Mar Athanasius College of Engineering, Kothamangalam|in
mbits|Mar Baselios Institute of Technology and Science, Kothamangalam|app
marian|Marian Engineering College, Thiruvananthapuram|in
mea|MEA Engineering College, Perinthalmanna|app
mesitam|MES Institute of Technology and Management, Kollam|in
metscas|MET'S Arts and Science College|app
metsengg|MET'S School of Engineering|app
mcet|Mohandas College of Engineering and Technology, Thiruvananthapuram|in
mbs|Muthoot Business School|app
mits|Muthoot Institute of Technology and Science, Kochin|app
naher|Naher Arts and Science College|in
nssce|NSS College of Engineering, Palakkad|in
rit|Rajiv Gandhi Institute of Technology, Kottayam|in
sahrdaya|Sahrdaya College of Engineering and Technology, Kodakara|in
sbce|Sree Buddha College of Engineering, Pattoor|app
sctce|Sree Chitra Thirunal College of Engineering, Thiruvananthapuram|in
snckannur|Sree Narayana College, Kannur|in
sngcas|Sree Narayana Guru College of Advanced Studies|in
sngcet|Sree Narayana Guru College of Engineering and Technology, Payyanur|app
sngce|Sree Narayana Gurukulam College of Engineering, Ernakulam|in
sjcetpalai|St. Joseph's College of Engineering and Technology, Palai|in
stpius|St. Pius X College|in
thejus|Thejus Engineering College|app
tkmce|TKM College of Engineering, Kollam|in
tkmim|TKM Institute of Management, Kollam|in
tkmit|TKM Institute of Technology, Kollam|in
tkmsa|TKM School of Architecture, Kollam|in
ukfcet|UKF College of Engineering and Technology|app
vjec|Vimal Jyothi Engineering College, Chemperi|app
vjim|Vimal Jyothi Institute of Management and Research|app
vjcet|Viswajyothi College of Engineering and Technology, Vazhakulam|in
`.trim().split("\n").map(line => {
  const [id, name, domain] = line.split("|")
  return { id, name, url: `https://${id}.etlab.${domain}` }
})

// LBSCEK's periods. Etlab doesn't say when classes start, so other colleges see period numbers.
const TIMES = { lbscek: [["9:30", "10:20"], ["10:30", "11:20"], ["11:30", "12:20"], ["13:30", "14:20"], ["14:30", "15:20"], ["15:30", "16:20"]] }

const dynamic = (light, dark) => Color.dynamic(new Color(light), new Color(dark))
const CARD = dynamic("#ffffff", "#1c1c1e"), INK = dynamic("#000000", "#ffffff"), DIM = dynamic("#75757a", "#98989f")
const TRACK = dynamic("#e9e9ee", "#39393d"), GREEN = dynamic("#34c759", "#30d158"), RED = dynamic("#ff3b30", "#ff453a")
const GREEN_TEXT = dynamic("#248a3d", "#30d158"), RED_TEXT = dynamic("#d70015", "#ff6961")
const SUBJECT_COLORS = [["#007aff", "#0a84ff"], ["#ff9500", "#ff9f0a"], ["#30b0c7", "#40c8e0"], ["#5856d6", "#7d7aff"], ["#34c759", "#30d158"], ["#ff2d55", "#ff375f"], ["#a2845e", "#ac8e68"], ["#af52de", "#bf5af2"]].map(c => dynamic(...c))

// ───────────────────────────── Etlab ─────────────────────────────

const KEY = "tiledeck.account"
const files = FileManager.local()
const CACHE = files.joinPath(files.documentsDirectory(), "tiledeck.json")

const getAccount = () => Keychain.contains(KEY) ? JSON.parse(Keychain.get(KEY)) : null
const saveAccount = account => Keychain.set(KEY, JSON.stringify(account))
const readCache = () => { try { return JSON.parse(files.readString(CACHE)) } catch { return null } }
const deleteCache = () => { if (files.fileExists(CACHE)) files.remove(CACHE) }

class Expired extends Error {}
class Rejected extends Error {}

async function post(account, endpoint, body = {}) {
  const college = COLLEGES.find(c => c.id === account.college)
  const request = new Request(`${college.url}/androidapp/app/${endpoint}`)
  request.method = "POST"
  request.timeoutInterval = 15
  request.headers = {
    "Content-Type": "application/json",
    "User-Agent": "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36",
    ...(endpoint === "login" ? {} : { Authorization: `Bearer ${account.token}` }),
  }
  request.body = JSON.stringify(body)
  const text = await request.loadString()
  if (endpoint !== "login" && request.response.statusCode === 401) throw new Expired()
  let json
  try { json = JSON.parse(text) } catch { throw new Error("Etlab isn't working right now. Try again later.") }
  if (endpoint !== "login" && json.login === false) throw new Expired()
  return json
}

async function login(account) {
  const answer = await post(account, "login", { username: account.username, password: account.password })
  if (!answer.login || !answer.access_token) {
    const reason = answer.error || "Wrong username or password."
    // Such a message is about Etlab, not about this login.
    if (/update|upgrade|discontinu|maintenance|version/i.test(reason)) throw new Error(reason)
    throw new Rejected(reason)
  }
  return { ...account, token: answer.access_token, semester: String(answer.sem_id || ""), rejected: false }
}

const pad = n => String(n).padStart(2, "0")
const isoDate = d => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
const dayKey = d => [null, "M", "T", "W", "Th", "F", null][d.getDay()]

async function fetchAll(account) {
  if (!account.semester) account.semester = String((await post(account, "profile")).sem_id || "")
  const today = isoDate(new Date())
  const optional = promise => promise.catch(() => null)
  const [attendance, timetable, marks] = await Promise.all([
    post(account, "attendancebysubject", { sem_id: account.semester }),
    optional(post(account, "timetable")),
    optional(post(account, "attendancebydaydate", { date: today, semester: account.semester })),
  ])
  if (!Array.isArray(attendance.subjects)) throw new Error("Etlab sent no subjects.")
  const number = text => parseFloat(String(text || "").replace("%", ""))
  let adjusted = false // with duty leave counted, Etlab's own percentages no longer match
  const subjects = attendance.subjects.filter(s => s.code).map(s => {
    const duty = DUTY_LEAVE && /^\s*\d+\s*\/\s*\d+\s*$/.test(s.total_dutyleave || "")
    if (duty) adjusted = true
    const [present, total] = String((duty ? s.total_dutyleave : s.total_subject) || "").split("/").map(n => parseInt(n) || 0)
    const percent = duty ? NaN : number(s.percentage_subject)
    return { code: s.code.trim().toUpperCase(), name: readable(s.subject || s.code), present, total: total || 0, percent: isNaN(percent) ? share(present, total) : percent }
  })
  const present = sum(subjects, "present"), total = sum(subjects, "total"), percent = adjusted ? NaN : number(attendance.total_percent)
  return {
    owner: owner(account), at: Date.now(), date: today, subjects, present, total,
    percent: isNaN(percent) ? share(present, total) : percent,
    timetable: timetable && timetable.timetable || null,
    marks: Object.fromEntries((marks && marks.attends || []).map(m => [m.hour, m.attendance])),
  }
}

const owner = account => `${account.college}/${account.username}`
const sum = (list, key) => list.reduce((all, item) => all + item[key], 0)
const share = (present, total) => total > 0 ? present * 100 / total : 0

/** Saved results while they are fresh, new ones otherwise, and the old ones again if Etlab can't be reached. */
async function load(force = false) {
  let account = getAccount()
  if (!account) return { message: "Open Scriptable and run TileDeck to sign in." }
  let saved = readCache()
  if (saved && saved.owner !== owner(account)) saved = null
  if (saved && !force && Date.now() - saved.at < MINUTES * 60000) return { data: saved }
  // Etlab blocks people who keep sending a wrong password, so wait for a new sign-in.
  if (account.rejected) return saved ? { data: saved, stale: true } : { message: "Etlab didn't accept your login. Run TileDeck to sign in again." }
  try {
    const fresh = !account.token
    if (fresh) account = await login(account)
    let data
    try { data = await fetchAll(account) } catch (error) {
      if (!(error instanceof Expired) || fresh) throw error
      account = await login(account)
      data = await fetchAll(account)
    }
    saveAccount(account)
    files.writeString(CACHE, JSON.stringify(data))
    return { data }
  } catch (error) {
    if (error instanceof Rejected) saveAccount({ ...account, token: null, rejected: true })
    return saved ? { data: saved, stale: true } : { message: error instanceof Expired ? "Etlab signed you out. Run TileDeck again." : error.message }
  }
}

// ───────────────────────────── Facts to show ─────────────────────────────

const SMALL_WORDS = ["and", "of", "the", "for", "to", "in", "on", "with", "a", "an"]

/** Etlab writes names in capitals, which are hard to read. */
function readable(name) {
  name = name.trim()
  if (/[a-z]/.test(name)) return name
  return name.split(/\s+/).map((word, i) => {
    const lower = word.toLowerCase()
    if (i > 0 && SMALL_WORDS.includes(lower)) return lower
    return /^[IVX]+$|\d/.test(word) ? word : lower[0].toUpperCase() + lower.slice(1)
  }).join(" ")
}

function shortName(name, code) {
  if (SHORT_NAMES[code]) return SHORT_NAMES[code]
  const isLab = /\blab(oratory)?\b/i.test(name)
  const words = name.replace(/\blab(oratory)?\b/ig, " ").split(/\s+/).filter((w, i) => w && (i === 0 || !SMALL_WORDS.includes(w.toLowerCase())))
  const short = words.length === 1 ? words[0].slice(0, 3) : words.map(w => w[0]).join("").slice(0, 5)
  return (short.toUpperCase() + (isLab ? " LAB" : "")).trim()
}

const needed = s => Math.max(0, Math.ceil((SAFE * s.total - 100 * s.present) / (100 - SAFE)))
const canSkip = s => Math.max(0, Math.floor((100 * s.present - SAFE * s.total) / SAFE))
const isLow = s => s.total > 0 && needed(s) > 0
const advice = s => s.total === 0 ? "No classes" : isLow(s) ? `Attend ${needed(s)}` : `Skip ${canSkip(s)}`
const longAdvice = s => s.total === 0 ? "No classes yet" : isLow(s) ? `Attend the next ${needed(s)}` : canSkip(s) ? `You can skip ${canSkip(s)}` : "Don't skip the next"
const tone = s => s.total === 0 ? DIM : isLow(s) ? RED : GREEN
const textTone = s => s.total === 0 ? DIM : isLow(s) ? RED_TEXT : GREEN_TEXT

/** Up to `max`, in Etlab's order. With more, the ones with the best attendance are left out. */
function shownSubjects(data, max) {
  const rank = s => s.total ? s.percent : 1000
  const keep = [...data.subjects].sort((a, b) => rank(a) - rank(b)).slice(0, max)
  return data.subjects.filter(s => keep.includes(s))
}

function today(data, now = new Date()) {
  const college = data.owner.split("/")[0], times = TIMES[college]
  const days = data.timetable || []
  const clean = text => String(text || "").split("[")[0].replace(/^[A-Za-z0-9 ]{1,14} - /, "").trim()
  const week = [...new Set(days.flatMap(d => (d.sub || []).map(s => clean(s.subject))))].filter(Boolean)
  const row = days.find(d => d.day === dayKey(now))
  if (!dayKey(now)) return { classes: [], left: [], message: "No classes today" }
  if (!row) return { classes: [], left: [], message: "Timetable unavailable" }
  const minutes = now.getHours() * 60 + now.getMinutes()
  const at = clock => { const [h, m] = clock.split(":").map(Number); return h * 60 + m }
  const twelve = clock => clock.replace(/^\d+/, h => h > 12 ? h - 12 : h)
  const classes = (row.sub || []).filter(s => clean(s.subject) && !/^free/i.test(clean(s.subject)) && (!times || s.hour <= times.length))
    .sort((a, b) => a.hour - b.hour).map(s => {
      const name = readable(clean(s.subject)), time = times && times[s.hour - 1]
      const code = String(s.subject).split(" - ")[0].trim().toUpperCase()
      // Marks belong to the day they were fetched on.
      const mark = data.date === isoDate(now) ? String(data.marks[s.hour] || "").toLowerCase() : ""
      return {
        name, short: shortName(name, code), color: SUBJECT_COLORS[week.indexOf(clean(s.subject)) % SUBJECT_COLORS.length],
        start: time ? twelve(time[0]) : `P${s.hour}`, time: time ? `${twelve(time[0])} – ${twelve(time[1])}` : `Period ${s.hour}`,
        present: mark === "present", absent: mark.includes("absent"),
        over: time ? minutes > at(time[1]) : Boolean(mark), now: Boolean(time) && minutes >= at(time[0]) && minutes <= at(time[1]),
        end: time ? twelve(time[1]) : null,
      }
    })
  const left = classes.filter(c => !c.over)
  return { classes, left, message: classes.length ? left.length ? null : "No more classes today" : "No classes today", end: classes.length ? classes[classes.length - 1].end : null }
}

// ───────────────────────────── Widget parts ─────────────────────────────

function text(parent, value, size, color = INK, weight = "regular") {
  const item = parent.addText(String(value))
  item.font = Font[`${weight}SystemFont`] ? Font[`${weight}SystemFont`](size) : Font.systemFont(size)
  item.textColor = color
  item.lineLimit = 1
  item.minimumScaleFactor = 0.75
  return item
}

function row(parent, spacing = 0) {
  const stack = parent.addStack()
  stack.centerAlignContent()
  stack.spacing = spacing
  return stack
}

function column(parent, spacing = 0) {
  const stack = parent.addStack()
  stack.layoutVertically()
  stack.spacing = spacing
  return stack
}

function ring(parent, percent, color, size, thickness) {
  const stack = parent.addProgress(percent, { style: "circular", progressColor: color, trackColor: TRACK, thickness })
  stack.size = new Size(size, size)
  return stack
}

function bar(parent, percent, color, width) {
  const stack = parent.addProgress(percent, { style: "linear", progressColor: color, trackColor: TRACK, thickness: 6 })
  stack.size = new Size(width, 6)
}

/** Room inside a medium or large widget. It is about 85% of the screen width, less the margins. */
function innerWidth() {
  const screen = Device.screenSize()
  return Math.round(Math.min(screen.width, screen.height, 430) * 0.845) - 32
}

function dateHeader(parent, now = new Date()) {
  text(parent, now.toLocaleDateString("en", { weekday: "long" }).toUpperCase(), 11, RED_TEXT, "semibold")
  text(parent, now.getDate(), 34)
}

function event(parent, item) {
  const line = row(parent, 8)
  const stripe = line.addStack()
  stripe.size = new Size(4, 30)
  stripe.cornerRadius = 2
  stripe.backgroundColor = item.color
  const words = column(line, 1)
  text(words, item.name, 13, INK, "semibold")
  text(words, item.now ? `Now, until ${item.end}` : item.time, 12, DIM)
}

function mark(parent, item) {
  const [name, color, size] = item.present ? ["checkmark.circle.fill", GREEN, 16] : item.absent ? ["xmark.circle.fill", RED, 16] : ["circle", DIM, 16]
  const image = parent.addImage(SFSymbol.named(name).image)
  image.imageSize = new Size(size, size)
  image.tintColor = color
}

// ───────────────────────────── Designs ─────────────────────────────

// One decimal, like the Android app: 92.9, or 100 without decimals.
const percentText = n => n.toFixed(1).replace("100.0", "100")

const DESIGNS = {
  small: {
    total(w, data) {
      const all = { present: data.present, total: data.total }
      w.addSpacer()
      const line = row(w)
      line.addSpacer()
      const inside = column(ring(line, data.percent, tone(all), 122, 13))
      for (const [value, size, color, weight] of [[percentText(data.percent), 28, INK, "semibold"], [isLow(all) ? "Low" : "percent", 11, isLow(all) ? RED_TEXT : DIM, "regular"]]) {
        const centred = inside.addStack()
        centred.addSpacer()
        text(centred, value, size, color, weight)
        centred.addSpacer()
      }
      line.addSpacer()
      w.addSpacer()
    },
    next(w, data) {
      const day = today(data)
      dateHeader(w)
      w.addSpacer()
      if (day.message) return void text(w, day.message, 13, DIM)
      day.left.slice(0, 2).forEach((item, i) => { if (i) w.addSpacer(6); event(w, item) })
    },
    urgent(w, data) {
      const lowest = data.subjects.filter(s => s.total).sort((a, b) => a.percent - b.percent)[0]
      if (!lowest) return void text(w, "No classes yet", 13, DIM)
      text(w, isLow(lowest) ? "Needs classes" : "Lowest subject", 13, textTone(lowest), "semibold")
      w.addSpacer()
      text(w, lowest.name, 16, INK, "semibold").lineLimit = 2
      text(w, `${percentText(lowest.percent)}%`, 40, INK, "light")
      text(w, longAdvice(lowest), 12, DIM)
    },
  },
  medium: {
    rings(w, data) {
      const list = shownSubjects(data, 9), cell = Math.floor(innerWidth() / 3)
      const [size, height, name] = list.length > 6 ? [32, 36, 13] : [40, 52, 14]
      for (let i = 0; i < list.length; i += 3) {
        w.addSpacer()
        const line = row(w)
        for (const s of list.slice(i, i + 3)) {
          const item = row(line, 6)
          item.size = new Size(cell, height)
          text(ring(item, s.percent, tone(s), size, size / 8), percentText(s.percent), size > 32 ? 12 : 10, INK, "semibold")
          const words = column(item, 1)
          text(words, shortName(s.name, s.code), name, INK, "semibold")
          text(words, advice(s), 11, DIM)
          item.addSpacer()
        }
        line.addSpacer()
      }
      w.addSpacer()
    },
    list(w, data) {
      const list = shownSubjects(data, 8), size = list.length > 6 ? 12 : 13
      for (const s of list) {
        w.addSpacer()
        const line = row(w, 8)
        text(line, s.name, size, INK, "medium")
        line.addSpacer()
        text(line, advice(s), 11, DIM)
        text(line, `${percentText(s.percent)}%`, size, textTone(s), "semibold")
      }
      w.addSpacer()
    },
    day(w, data) {
      const day = today(data), line = w.addStack()
      const left = column(line)
      left.size = new Size(112, 0)
      dateHeader(left)
      left.addSpacer()
      if (day.message) return void text(left, day.message, 12, DIM)
      text(left, day.left.length === 1 ? "1 class left" : `${day.left.length} classes left`, 12, DIM)
      if (day.end) text(left, `Done at ${day.end}`, 12, DIM)
      const right = column(line)
      day.left.slice(0, 3).forEach((item, i) => { if (i) right.addSpacer(); event(right, item) })
      line.addSpacer()
    },
  },
  large: {
    bars(w, data) {
      const all = { present: data.present, total: data.total }
      const top = row(w)
      const words = column(top)
      text(words, isLow(all) ? "Low attendance" : "Attendance", 13, isLow(all) ? RED_TEXT : DIM, "semibold")
      text(words, `${percentText(data.percent)}%`, 44, INK, "light")
      top.addSpacer()
      ring(top, data.percent, tone(all), 58, 8)
      // With many subjects the advice moves up, next to the percentage.
      const list = shownSubjects(data, 10), compact = list.length > 6, size = list.length > 8 ? 12 : 13
      for (const s of list) {
        w.addSpacer()
        const line = row(w, compact ? 8 : 0)
        text(line, s.name, size, INK, "medium")
        line.addSpacer()
        if (compact) text(line, advice(s), 11, DIM)
        text(line, `${percentText(s.percent)}%`, size, INK, "semibold")
        w.addSpacer(list.length > 8 ? 2 : 4)
        const below = row(w)
        if (compact) {
          bar(below, s.percent, tone(s), innerWidth())
          continue
        }
        bar(below, s.percent, tone(s), innerWidth() - 74)
        below.addSpacer()
        text(below, advice(s), 11, DIM)
      }
      w.addSpacer()
    },
    day(w, data) {
      const day = today(data), top = row(w)
      dateHeader(column(top))
      top.addSpacer()
      const attended = day.classes.filter(c => c.present).length
      if (day.classes.length) text(top, `${attended} of ${day.classes.length} attended`, 12, DIM)
      if (!day.classes.length) { w.addSpacer(); return void text(w, day.message, 13, DIM) }
      for (const item of day.classes.slice(0, 8)) {
        w.addSpacer()
        const line = row(w)
        event(line, item)
        line.addSpacer()
        mark(line, item)
      }
      w.addSpacer()
    },
  },
}

function build(size, parameter, { data, message, stale }) {
  const w = new ListWidget()
  w.backgroundColor = CARD
  w.setPadding(16, 16, 16, 16)
  w.refreshAfterDate = new Date(Date.now() + MINUTES * 60000)
  // Older versions of Scriptable can't draw rings and bars.
  if (!w.addProgress) message = "Update Scriptable in the App Store to see your attendance."
  if (message) {
    text(w, "TileDeck", 15, INK, "semibold")
    w.addSpacer(4)
    text(w, message, 13, DIM).lineLimit = 5
    return w
  }
  const designs = DESIGNS[size] || DESIGNS.small
  const draw = designs[String(parameter || "").trim().toLowerCase()] || Object.values(designs)[0]
  draw(w, data)
  // Old numbers without a date would look current.
  if (stale || Date.now() - data.at > 6 * 3600000) {
    w.addSpacer(2)
    text(w, `From ${new Date(data.at).toLocaleString("en", { day: "numeric", month: "short", hour: "numeric", minute: "2-digit" })}`, 11, DIM)
  }
  return w
}

// ───────────────────────────── In the app ─────────────────────────────

async function say(title, message) {
  const alert = new Alert()
  alert.title = title
  if (message) alert.message = message
  alert.addAction("OK")
  await alert.presentAlert()
}

async function chooseCollege() {
  const table = new UITable()
  table.showSeparators = true
  let chosen = null
  const header = new UITableRow()
  header.isHeader = true
  header.addText("Choose your college")
  table.addRow(header)
  for (const college of [...COLLEGES].sort((a, b) => a.name.localeCompare(b.name))) {
    const line = new UITableRow()
    line.height = 56
    line.addText(college.name, college.url.replace("https://", ""))
    line.onSelect = () => { chosen = college }
    table.addRow(line)
  }
  await table.present()
  return chosen
}

async function signIn() {
  const college = await chooseCollege()
  if (!college) return false
  const alert = new Alert()
  alert.title = "Sign in to Etlab"
  alert.message = `${college.name}\n\nYour login is kept in this device's keychain and sent only to your college's Etlab.`
  alert.addTextField("Username", "")
  alert.addSecureTextField("Password", "")
  alert.addAction("Sign in")
  alert.addCancelAction("Cancel")
  if (await alert.presentAlert() === -1) return false
  const account = { college: college.id, username: alert.textFieldValue(0).trim(), password: alert.textFieldValue(1) }
  if (!account.username || !account.password) { await say("Enter your username and password"); return false }
  try {
    const signedIn = await login(account)
    const data = await fetchAll(signedIn)
    saveAccount(signedIn)
    files.writeString(CACHE, JSON.stringify(data))
    await say(`Signed in: ${percentText(data.percent)}%`, "Now add a Scriptable widget to your Home Screen, hold it, tap Edit Widget and set Script to TileDeck.")
    return true
  } catch (error) {
    await say("Couldn't sign in", error instanceof Expired ? "Etlab ended the session. Try again." : error.message)
    return false
  }
}

async function menu() {
  if (!getAccount() && !await signIn()) return
  while (getAccount()) {
    const alert = new Alert()
    alert.title = "TileDeck"
    const actions = []
    const add = (title, run) => { alert.addAction(title); actions.push(run) }
    for (const [size, designs] of Object.entries(DESIGNS)) {
      for (const name of Object.keys(designs)) {
        add(`Preview ${size}: ${name}`, async () => {
          await build(size, name, await load())[`present${size[0].toUpperCase()}${size.slice(1)}`]()
        })
      }
    }
    add("Refresh now", async () => {
      const { data, message, stale } = await load(true)
      await say(message || (stale ? "Couldn't reach Etlab" : `Updated: ${percentText(data.percent)}%`), stale ? "Your widgets keep showing the last numbers." : null)
    })
    add("Change account", signIn)
    alert.addDestructiveAction("Sign out")
    actions.push(async () => { Keychain.remove(KEY); deleteCache() })
    alert.addCancelAction("Close")
    const picked = await alert.presentSheet()
    if (picked === -1) return
    await actions[picked]()
  }
}

if (config.runsInWidget) {
  Script.setWidget(build(config.widgetFamily, args.widgetParameter, await load()))
} else {
  await menu()
}
Script.complete()
