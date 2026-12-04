/**
 * Recruiter-side browser test for pages the main smoke suite doesn't cover
 * in depth after the merge (Applications list, dashboard stats).
 * Run: node scripts/recruiter.test.mjs
 */
import puppeteer from 'puppeteer-core'
import { ensureCompanyVerified } from './verify-company.mjs'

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
const creds = { email: `rec${stamp}@example.com`, password: 'Passw0rd!123', role: 'RECRUITER' }

const browser = await puppeteer.launch({
  executablePath: BROWSER,
  headless: true,
  args: ['--disable-gpu', '--no-sandbox', '--hide-scrollbars'],
})

try {
  const page = await browser.newPage()
  await page.setViewport({ width: 1280, height: 900 })
  const errs = []
  page.on('console', (m) => { if (m.type() === 'error') errs.push(m.text()) })

  await api('/api/v1/auth/register', { method: 'POST', body: creds })
  const login = await api('/api/v1/auth/login', { method: 'POST', body: creds })
  check('recruiter register+login', login.ok, `status ${login.status}`)
  const token = login.data?.token

  const prof = await api('/api/v1/profile/recruiter', {
    method: 'POST', token,
    body: { companyName: 'NewFeat Co', designation: 'Hiring Manager' },
  })
  check('recruiter profile created', prof.ok, `status ${prof.status} ${JSON.stringify(prof.data)}`)

  const job = await api('/api/v1/jobs', {
    method: 'POST', token,
    body: {
      title: 'New Feature Role',
      description: 'Testing the merged frontend recruiter flow.',
      requiredSkills: 'Java, Spring',
      experienceRequired: 1,
      location: 'Delhi',
      salaryRange: '5-12 LPA',
    },
  })
  check('recruiter posts a job', job.ok, `status ${job.status} ${JSON.stringify(job.data)}`)
  const realJobId = job.data?.id

  /* UI login */
  await page.goto(BASE + '/login', { waitUntil: 'domcontentloaded' })
  await page.waitForSelector('input[type="email"]', { timeout: 8000 })
  await page.type('input[type="email"]', creds.email)
  await page.type('input[type="password"]', creds.password)
  await Promise.all([
    page.waitForFunction(() => location.pathname.startsWith('/recruiter'), { timeout: 15000 }),
    page.click('button[type="submit"]'),
  ])
  await sleep(1200)
  check('UI login -> recruiter dashboard',
    (await page.evaluate(() => location.pathname)).startsWith('/recruiter'))

  for (const [path, needle] of [
    ['/recruiter/dashboard', null],
    ['/recruiter/jobs', 'New Feature Role'],
    ['/recruiter/applications', null],
    ['/recruiter/profile', null],
  ]) {
    await page.goto(BASE + path, { waitUntil: 'domcontentloaded' })
    await sleep(1800)
    const info = await page.evaluate(() => ({
      h1: document.querySelector('h1')?.textContent?.trim() || null,
      text: document.body.innerText.replace(/\s+/g, ' '),
      // form values are NOT part of innerText - read them explicitly
      values: [...document.querySelectorAll('input')].map((i) => i.value).join(' '),
    }))
    check(`${path} renders <h1>`, !!info.h1, `no h1; text: ${info.text.slice(0, 120)}`)
    check(`${path} not a 404`, !/couldn't|not found/i.test(info.text), info.text.slice(0, 120))
    if (needle) {
      check(`${path} shows "${needle}"`, info.text.includes(needle),
        `missing; text: ${info.text.slice(0, 200)}`)
    }
  }

  /* the profile form must be pre-filled with the company name (an input value) */
  await page.goto(BASE + '/recruiter/profile', { waitUntil: 'domcontentloaded' })
  await sleep(2200)
  const profForm = await page.evaluate(() =>
    [...document.querySelectorAll('input')].map((i) => i.value).join(' '),
  )
  check('profile form pre-filled with company name', profForm.includes('NewFeat'),
    `inputs held: ${profForm}`)

  /*
   * jobs start as DRAFT by design.
   *
   * Publishing is now gated on the company being verified, so the flow is:
   * prove the company (emailed code, read from MailHog), then publish. When
   * no mail catcher is reachable the helper resolves `verified: false`, and
   * the correct expectation flips to "publishing is refused" — an unverified
   * company must not be able to go public. Either way the gate is asserted.
   */
  if (realJobId) {
    const hidden = await api(`/api/v1/jobs/${realJobId}`)
    check('new job starts as DRAFT (not public yet)', hidden.status === 404,
      `status ${hidden.status}`)

    const { verified, reason } = await ensureCompanyVerified(api, token)
    if (verified) {
      check('company verified through an emailed code', true, reason)

      const pub = await api(`/api/v1/jobs/${realJobId}/status?status=PUBLISHED`, {
        method: 'PATCH',
        token,
      })
      check('verified company can publish', pub.ok, `status ${pub.status} ${reason}`)

      const visible = await api(`/api/v1/jobs/${realJobId}`)
      check('published job publicly readable', visible.ok, `status ${visible.status}`)
    } else {
      check('company verification unavailable in this environment', true,
        `skipped publish path: ${reason}`)

      const pub = await api(`/api/v1/jobs/${realJobId}/status?status=PUBLISHED`, {
        method: 'PATCH',
        token,
      })
      check('unverified company CANNOT publish', pub.status === 403,
        `expected 403, got ${pub.status}`)
    }
  }

  const real = errs.filter(
    (e) =>
      !/favicon|Download the React DevTools/i.test(e) &&
      // profile-not-created yet => the app probes and gets 404; that's handled
      !/Failed to load resource.*404/i.test(e),
  )
  check('no console errors', real.length === 0, real.slice(0, 3).join(' | '))
} catch (err) {
  fail('harness crashed', err.message)
} finally {
  await browser.close()
}

const failed = results.filter((r) => !r.ok)
for (const r of results) console.log(`${r.ok ? '  PASS' : 'FAIL'}  ${r.n}${r.ok ? '' : ` -- ${r.d}`}`)
console.log(`\n${results.length - failed.length}/${results.length} checks passed`)
process.exit(failed.length ? 1 : 0)
