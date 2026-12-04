/**
 * Browser test for the features the main smoke suite never covers:
 *   - /saved (SavedJobs page + SaveJobButton + useSavedJobs)
 *   - /jobs/:id match panel (MatchPanel)
 *   - /jobs/:id recommended
 *   - refresh-token session survival
 *
 * Run:  node scripts/newfeatures.test.mjs
 */
import puppeteer from 'puppeteer-core'

const BASE = process.env.SMOKE_BASE_URL || 'http://localhost:5173'
const API = process.env.SMOKE_API_URL || 'http://localhost:8080'
const BROWSER =
  process.env.SMOKE_BROWSER ||
  'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'

const results = []
const pass = (n) => results.push({ ok: true, n })
const fail = (n, d) => results.push({ ok: false, n, d })
const check = (n, c, d = '') => (c ? pass(n) : fail(n, d))
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

async function api(path, { method = 'GET', body, token } = {}) {
  const res = await fetch(API + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  })
  let data = null
  try { data = await res.json() } catch { /* 204 */ }
  return { ok: res.ok, status: res.status, data }
}

const stamp = Date.now()
const creds = {
  email: `newfeat${stamp}@example.com`,
  password: 'Passw0rd!123',
  role: 'CANDIDATE',
}

const browser = await puppeteer.launch({
  executablePath: BROWSER,
  headless: true,
  args: ['--disable-gpu', '--no-sandbox', '--hide-scrollbars'],
})

try {
  const page = await browser.newPage()
  await page.setViewport({ width: 1280, height: 900 })
  const consoleErrors = []
  page.on('console', (m) => { if (m.type() === 'error') consoleErrors.push(m.text()) })

  /* ---------------- seed data via API ---------------- */
  await api('/api/v1/auth/register', { method: 'POST', body: creds })
  const login = await api('/api/v1/auth/login', { method: 'POST', body: creds })
  check('register+login via API', login.ok, `status ${login.status}`)
  const token = login.data?.token

  const prof = await api('/api/v1/profile/candidate', {
    method: 'POST',
    token,
    body: {
      fullName: 'New Feature Tester',
      skills: 'Java, Spring Boot',
      experienceYears: 3,
      resumeLink: null,
    },
  })
  check('candidate profile created', prof.ok, `status ${prof.status}`)

  const jobs = await api('/api/v1/jobs?page=0&size=5')
  check('jobs seeded', jobs.ok && jobs.data?.content?.length > 0, 'no jobs')
  const jobId = jobs.data?.content?.[0]?.id

  /* ---------------- UI: login ---------------- */
  await page.goto(BASE + '/login', { waitUntil: 'domcontentloaded' })
  await page.waitForSelector('input[type="email"]', { timeout: 8000 })
  await page.type('input[type="email"]', creds.email)
  await page.type('input[type="password"]', creds.password)
  await Promise.all([
    page.waitForFunction(() => location.pathname.startsWith('/candidate'), { timeout: 15000 }),
    page.click('button[type="submit"]'),
  ])
  await sleep(1200)
  check('UI login lands on candidate dashboard',
    (await page.evaluate(() => location.pathname)).startsWith('/candidate'))

  /* ---------------- NEW: /saved page ---------------- */
  await page.goto(BASE + '/saved', { waitUntil: 'domcontentloaded' })
  await sleep(1500)
  const savedInfo = await page.evaluate(() => ({
    h1: document.querySelector('h1')?.textContent?.trim() || null,
    text: document.body.innerText.replace(/\s+/g, ' '),
    path: location.pathname,
  }))
  check('/saved renders an <h1>', !!savedInfo.h1, `no h1 (path ${savedInfo.path})`)
  check('/saved is not a 404', !/couldn't|not found|404/i.test(savedInfo.text),
    `looks like 404: ${savedInfo.text.slice(0, 120)}`)
  check('/saved shows empty state copy', /no saved|save jobs|bookmark/i.test(savedInfo.text),
    `no empty-state copy; got: ${savedInfo.text.slice(0, 160)}`)

  /* ---------------- NEW: save a job from the list, see it on /saved ---------------- */
  await page.goto(BASE + '/jobs', { waitUntil: 'domcontentloaded' })
  await sleep(1800)
  const saveButtons = await page.$$('button[aria-label*="save" i], button[aria-label*="bookmark" i], button[title*="save" i], button[title*="bookmark" i]')
  check('save/bookmark buttons exist on /jobs', saveButtons.length > 0, 'none found')
  if (saveButtons.length > 0) {
    await saveButtons[0].click()
    await sleep(900)
    await page.goto(BASE + '/saved', { waitUntil: 'domcontentloaded' })
    await sleep(1500)
    const after = await page.evaluate(() => document.body.innerText.replace(/\s+/g, ' '))
    check('saved job appears on /saved', !/no saved|you haven|bookmark jobs to/i.test(after),
      `still empty after saving: ${after.slice(0, 160)}`)
  }

  /* ---------------- NEW: match panel on /jobs/:id ---------------- */
  if (jobId) {
    await page.goto(`${BASE}/jobs/${jobId}`, { waitUntil: 'domcontentloaded' })
    await sleep(2000)
    const jd = await page.evaluate(() => document.body.innerText.replace(/\s+/g, ' '))
    check('/jobs/:id renders', jd.length > 0, 'page body empty')
    const hasMatch = /match|score|%|fit/i.test(jd)
    check('match panel / score visible on job details', hasMatch,
      `no match UI found; text: ${jd.slice(0, 200)}`)
  }

  /* ---------------- NEW: refresh token survives a page reload ---------------- */
  await page.goto(BASE + '/candidate/dashboard', { waitUntil: 'domcontentloaded' })
  await sleep(1200)
  const before = await page.evaluate(() => ({
    path: location.pathname,
    hasToken: !!localStorage.getItem('smarthire.token'),
    hasRefresh: !!localStorage.getItem('smarthire.refresh'),
  }))
  check('refresh token stored after login', before.hasRefresh,
    'smarthire.refresh missing from localStorage')
  await page.reload({ waitUntil: 'domcontentloaded' })
  await sleep(2000)
  const afterReload = await page.evaluate(() => ({
    path: location.pathname,
    stillLoggedIn: !!localStorage.getItem('smarthire.token'),
  }))
  check('session survives a full page reload', afterReload.stillLoggedIn && !afterReload.path.startsWith('/login'),
    `landed on ${afterReload.path} - session lost`)

  /* ---------------- console noise ---------------- */
  const real = consoleErrors.filter((e) => !/favicon|Download the React DevTools/i.test(e))
  check('no console errors', real.length === 0, real.slice(0, 3).join(' | '))

} catch (err) {
  fail('test harness crashed', err.message)
} finally {
  await browser.close()
}

const failed = results.filter((r) => !r.ok)
for (const r of results) console.log(`${r.ok ? '  PASS' : 'FAIL'}  ${r.n}${r.ok ? '' : ` -- ${r.d}`}`)
console.log(`\n${results.length - failed.length}/${results.length} checks passed`)
process.exit(failed.length ? 1 : 0)
