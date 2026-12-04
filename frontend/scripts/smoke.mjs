/**
 * End-to-end smoke test for the SmartHire frontend.
 *
 * Drives a real browser (Edge, headless) against the Vite dev server with the
 * Spring Boot backend running on :8080. It walks every route, checks that each
 * page actually renders (an <h1> + expected copy), exercises the auth flows,
 * the profile menu and the post-job wizard, and fails on:
 *   - uncaught page errors / unexpected console errors
 *   - horizontal overflow at 320px and 1920px
 *
 * Usage:  node scripts/smoke.mjs
 */
import puppeteer from 'puppeteer-core'
import { mkdirSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { ensureCompanyVerified } from './verify-company.mjs'

// Overridable via env so the same script runs on a developer machine (Edge on
// Windows) and in CI (Chrome on Linux). Defaults keep local behaviour identical.
const BASE = process.env.SMOKE_BASE_URL || 'http://localhost:5173'
const API = process.env.SMOKE_API_URL || 'http://localhost:8080'
const BROWSER =
    process.env.SMOKE_BROWSER ||
    'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'
const SHOTS =
    process.env.SMOKE_SHOTS || join(tmpdir(), 'smarthire-smoke')

mkdirSync(SHOTS, { recursive: true })

const results = []
const consoleIssues = []
let routeLabel = 'boot'

const pass = (name) => results.push({ ok: true, name })
const fail = (name, detail) => results.push({ ok: false, name, detail })
const check = (name, condition, detail = '') =>
  condition ? pass(name) : fail(name, detail)
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

/* ------------------------------- backend API ------------------------------ */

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
  try {
    data = await res.json()
  } catch {
    /* non-JSON body */
  }
  return { status: res.status, data }
}

async function waitForBackend(tries = 40) {
  for (let i = 0; i < tries; i++) {
    try {
      const r = await api('/api/v1/jobs?page=0&size=1')
      if (r.status < 500) return true
    } catch {
      /* not up yet */
    }
    await sleep(1000)
  }
  return false
}

/* --------------------------------- browser -------------------------------- */

function watch(page) {
  page.on('console', (m) => {
    const type = m.type()
    if (type !== 'error' && type !== 'warning') return
    const text = m.text()
    // Network noise from an unreachable asset is not a UI defect.
    if (/Failed to load resource|net::ERR_|favicon/i.test(text)) return
    consoleIssues.push({ route: routeLabel, type, text })
  })
  page.on('pageerror', (e) =>
    consoleIssues.push({
      route: routeLabel,
      type: 'pageerror',
      text: String((e && e.message) || e),
    }),
  )
}

async function visit(page, path, { h1 = true, contains = [], shot = null } = {}) {
  routeLabel = path
  await page.goto(BASE + path, { waitUntil: 'domcontentloaded', timeout: 20000 })
  await sleep(1300)

  const info = await page.evaluate(() => {
    const el = document.querySelector('h1')
    const doc = document.documentElement
    return {
      heading: el ? el.textContent.trim() : null,
      text: document.body.innerText.replace(/\s+/g, ' '),
      overflow: doc.scrollWidth - doc.clientWidth,
      path: location.pathname + location.search,
    }
  })

  if (h1) check(`h1 renders on ${path}`, !!info.heading, 'no <h1> element')
  for (const needle of contains) {
    check(
      `"${needle.slice(0, 32)}…" visible on ${path}`,
      info.text.includes(needle),
      `expected text not found; got: ${info.text.slice(0, 160)}`,
    )
  }
  if (shot) await page.screenshot({ path: `${SHOTS}/${shot}.png` })
  return info
}

async function checkOverflow(page, path, width) {
  await page.setViewport({ width, height: 900 })
  routeLabel = `${path} @${width}`
  await page.goto(BASE + path, { waitUntil: 'domcontentloaded', timeout: 20000 })
  await sleep(1000)
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  )
  check(`no horizontal overflow on ${path} @${width}px`, overflow <= 1, `overflows by ${overflow}px`)
}

/** Horizontal-overflow sweep: every route x width must fit the viewport. */
async function sweepResponsive(page, routes, widths) {
  for (const width of widths) {
    for (const path of routes) {
      await checkOverflow(page, path, width)
    }
  }
  await page.setViewport({ width: 1440, height: 900 })
}

async function uiLogin(page, creds) {
  routeLabel = '/login'
  await page.goto(BASE + '/login', { waitUntil: 'domcontentloaded' })
  await page.waitForSelector('input[type="email"]', { timeout: 8000 })
  await page.type('input[type="email"]', creds.email)
  await page.type('input[type="password"]', creds.password)
  await Promise.all([
    page.waitForFunction(
      () => location.pathname.startsWith('/candidate') || location.pathname.startsWith('/recruiter'),
      { timeout: 15000 },
    ),
    page.click('button[type="submit"]'),
  ])
  await sleep(1500)
  return page.evaluate(() => location.pathname)
}

async function uiLogout(page) {
  routeLabel = 'profile menu'
  await page.click('button[aria-controls="profile-menu"]')
  await page.waitForSelector('[role="menu"]', { visible: true, timeout: 4000 })
  const items = await page.$$('[role="menuitem"]')
  for (const item of items) {
    const text = await item.evaluate((el) => el.textContent)
    if (/log\s*out|sign\s*out/i.test(text)) {
      await item.click()
      break
    }
  }
  await page.waitForFunction(() => location.pathname === '/' || location.pathname === '/login', {
    timeout: 8000,
  })
  return page.evaluate(() => location.pathname)
}

/* ---------------------------------- main ---------------------------------- */

const backendUp = await waitForBackend()
check('backend reachable on :8080', backendUp, 'API never came up — UI checks ran without data')

const stamp = Date.now().toString().slice(-6)
const candidateCreds = {
  email: `smoke.candidate.${stamp}@smarthire.dev`,
  password: 'Passw0rd!123',
  role: 'CANDIDATE',
}
const recruiterCreds = {
  email: `smoke.recruiter.${stamp}@smarthire.dev`,
  password: 'Passw0rd!123',
  role: 'RECRUITER',
}

let candidateToken = null
let recruiterToken = null
let firstJobId = null
let smokeJobId = null
let smokeJobTitle = null

if (backendUp) {
  for (const [creds, setToken] of [
    [candidateCreds, (t) => (candidateToken = t)],
    [recruiterCreds, (t) => (recruiterToken = t)],
  ]) {
    await api('/api/v1/auth/register', { method: 'POST', body: creds })
    const login = await api('/api/v1/auth/login', { method: 'POST', body: creds })
    check(`register + login as ${creds.role.toLowerCase()}`, login.status === 200 && !!login.data?.token)
    setToken(login.data?.token)
  }

  // Real recruiter profile + job so the recruiter screens render real data.
  if (recruiterToken) {
    let profile = await api('/api/v1/profile/recruiter', { token: recruiterToken })
    if (profile.status === 404) {
      profile = await api('/api/v1/profile/recruiter', {
        method: 'POST',
        token: recruiterToken,
        body: { companyName: 'Northwind Labs', designation: 'Hiring Lead' },
      })
    }
    check('recruiter profile created', !!profile.data?.id, `status ${profile.status}`)

    const jobs = await api('/api/v1/jobs/recruiter/' + profile.data.id, {
      token: recruiterToken,
    })
    const own = Array.isArray(jobs.data) ? jobs.data : []
    if (own.length === 0) {
      const created = await api('/api/v1/jobs', {
        method: 'POST',
        token: recruiterToken,
        body: {
          title: 'Smoke Test Engineer',
          description: 'Temporary role created by the UI smoke test.',
          requiredSkills: 'JavaScript, React, Testing',
          experienceRequired: 2,
          location: 'Remote',
          salaryRange: '800000-1200000',
        },
      })
      smokeJobId = created.data?.id ?? null
      smokeJobTitle = created.data?.title ?? null
    } else {
      smokeJobId = own[0].id
      smokeJobTitle = own[0].title
    }
    check('recruiter has a job of their own', !!smokeJobId, 'no job to manage')

    /*
     * Only PUBLISHED jobs can be applied to (DRAFT answers 404) — and
     * publishing is gated on the recruiter's company being verified, so the
     * company has to be proved first, using a code read back out of MailHog.
     *
     * Where no mail catcher is reachable, nothing can be verified: the job
     * stays a draft, the script asserts that publishing is refused (the gate
     * working), and the apply step falls back to an already-public job so the
     * rest of the suite still runs.
     */
    if (smokeJobId) {
      const { verified, reason } = await ensureCompanyVerified(api, recruiterToken)
      const attempt = () =>
        api(`/api/v1/jobs/${smokeJobId}/status?status=PUBLISHED`, {
          method: 'PATCH',
          token: recruiterToken,
        })

      if (verified) {
        const pub = await attempt()
        check('recruiter publishes once the company is verified', pub.ok,
          `status ${pub.status} (${reason})`)
      } else {
        const refused = await attempt()
        check('publishing is refused while the company is unverified',
          refused.status === 403, `expected 403, got ${refused.status}`)
        check('company verification unavailable in this environment', true,
          `skipped publish path: ${reason}`)
        // Fall back to an already-public job for the apply steps.
        smokeJobId = null
        smokeJobTitle = null
      }
    }
  }

  const jobs = await api('/api/v1/jobs?page=0&size=1')
  firstJobId = Array.isArray(jobs.data) ? jobs.data[0]?.id : jobs.data?.content?.[0]?.id
  check('a job exists to open', !!firstJobId, 'jobs list is empty')
}

const browser = await puppeteer.launch({
  executablePath: BROWSER,
  headless: true,
  args: ['--disable-gpu', '--no-sandbox', '--hide-scrollbars'],
})

try {
  const page = await browser.newPage()
  watch(page)
  await page.setViewport({ width: 1440, height: 900 })

  /* ------------------------------ public routes ---------------------------- */
  await visit(page, '/', {
    contains: ['SmartHire'],
    shot: '01-landing',
  })
  await visit(page, '/jobs', { h1: true, contains: ['Jobs'], shot: '02-jobs' })
  await visit(page, '/login', { contains: ['Sign in', 'Email', 'Password'] })
  await visit(page, '/register', { contains: ['Create', 'Email'] })
  await visit(page, '/this-route-does-not-exist', { contains: ['404'] })
  if (firstJobId) {
    await visit(page, `/jobs/${firstJobId}`, { contains: ['Sign in to apply'], shot: '03-job-details' })
  }

  // Protected routes bounce to /login when signed out.
  for (const path of ['/candidate/dashboard', '/recruiter/dashboard']) {
    routeLabel = path
    await page.goto(BASE + path, { waitUntil: 'domcontentloaded' })
    await sleep(1200)
    const landed = await page.evaluate(() => location.pathname)
    check(`${path} redirects to /login when signed out`, landed === '/login', `landed on ${landed}`)
  }

  /* ---------------------------- login validation --------------------------- */
  routeLabel = '/login validation'
  await page.goto(BASE + '/login', { waitUntil: 'domcontentloaded' })
  await sleep(600)
  await page.click('button[type="submit"]')
  await sleep(600)
  const validationShown = await page.evaluate(
    () => document.body.innerText.toLowerCase().includes('required'),
  )
  check('empty login form shows validation', validationShown, 'no validation message')

  /* --------------------------- candidate session --------------------------- */
  if (candidateToken) {
    const landed = await uiLogin(page, candidateCreds)
    check('candidate login lands on candidate dashboard', landed.startsWith('/candidate'), `landed on ${landed}`)

    // Without a profile the backend refuses the application, so the panel must
    // steer the candidate to their profile first.
    if (firstJobId) {
      routeLabel = 'apply profile gate'
      await page.goto(BASE + `/jobs/${firstJobId}`, { waitUntil: 'domcontentloaded' })
      await sleep(1600)
      const gate = await page.evaluate(() => document.body.innerText)
      check(
        'apply is gated until a profile exists',
        /complete your profile/i.test(gate),
        gate.slice(0, 200),
      )
      await api('/api/v1/profile/candidate', {
        method: 'POST',
        token: candidateToken,
        body: {
          fullName: 'Smoke Candidate',
          skills: 'JavaScript, React, Java',
          experienceYears: 3,
        },
      })
    }

    await visit(page, '/candidate/dashboard', { shot: '04-candidate-dashboard' })
    await visit(page, '/candidate/applications', { contains: ['Applications'] })
    await visit(page, '/candidate/profile', { contains: ['Profile'] })

    // Edit mode on the profile page.
    routeLabel = '/candidate/profile edit'
    const hasEdit = await page.evaluate(() =>
      [...document.querySelectorAll('button')].some((b) => /edit/i.test(b.textContent)),
    )
    if (hasEdit) {
      await page.evaluate(() => {
        const b = [...document.querySelectorAll('button')].find((x) => /edit/i.test(x.textContent))
        b.click()
      })
      await sleep(700)
      const inputs = await page.evaluate(() => document.querySelectorAll('input, textarea').length)
      check('profile edit mode exposes fields', inputs > 0, 'no inputs in edit mode')
    }

    /* ----------------------------- profile menu ---------------------------- */
    routeLabel = 'profile menu behaviour'
    await page.goto(BASE + '/candidate/dashboard', { waitUntil: 'domcontentloaded' })
    await sleep(1000)
    const trigger = await page.$('button[aria-controls="profile-menu"]')
    check('profile menu trigger exists', !!trigger, 'no avatar button in navbar')

    if (trigger) {
      await trigger.click()
      await sleep(300)
      const opened = await page.evaluate(
        () => document.querySelector('button[aria-controls="profile-menu"]')?.getAttribute('aria-expanded') === 'true',
      )
      check('profile menu opens', opened, 'aria-expanded stayed false')

      await page.keyboard.press('Escape')
      await sleep(300)
      const closedByEsc = await page.evaluate(
        () => document.querySelector('button[aria-controls="profile-menu"]')?.getAttribute('aria-expanded') === 'false',
      )
      check('Escape closes profile menu', closedByEsc, 'menu still open after Escape')

      await trigger.click()
      await sleep(300)
      await page.mouse.click(20, 400)
      await sleep(300)
      const closedByOutside = await page.evaluate(
        () => document.querySelector('button[aria-controls="profile-menu"]')?.getAttribute('aria-expanded') === 'false',
      )
      check('click outside closes profile menu', closedByOutside, 'menu still open after outside click')
    }

    /* --------------------------- apply as candidate ------------------------- */
    const applyTarget = smokeJobId || firstJobId
    if (applyTarget) {
      routeLabel = '/jobs/:id apply'
      await page.goto(BASE + `/jobs/${applyTarget}`, { waitUntil: 'domcontentloaded' })
      await sleep(1400)
      const applyBtn = await page.evaluate(() => {
        const b = [...document.querySelectorAll('button')].find(
          (x) => /^apply/i.test(x.textContent.trim()) && !x.disabled,
        )
        if (b) b.click()
        return !!b
      })
      await sleep(1200)
      if (applyBtn) {
        const msg = await page.evaluate(() => document.body.innerText)
        check(
          'apply action gives feedback',
          /applied|already|status|toast|success/i.test(msg),
          'no feedback after applying',
        )
      }

      // The new application must show up on the candidate's own list.
      if (applyBtn && smokeJobTitle) {
        await visit(page, '/candidate/applications', { contains: [smokeJobTitle] })
      }
    }

    /* ------------------------------- responsive ---------------------------- */
    await sweepResponsive(
      page,
      ['/candidate/dashboard', '/candidate/applications', '/candidate/profile'],
      [320, 1920],
    )

    const afterLogout = await uiLogout(page)
    check(
      'logout clears the session',
      afterLogout === '/' || afterLogout === '/login',
      `landed on ${afterLogout}`,
    )

    /* ---------------------------- session expiry ---------------------------- */
    routeLabel = 'session expiry'
    await page.goto(BASE + '/', { waitUntil: 'domcontentloaded' })
    await page.evaluate(() => {
      localStorage.setItem('smarthire.token', 'not-a-real-token')
      localStorage.setItem(
        'smarthire.user',
        JSON.stringify({ email: 'stale@smarthire.dev', role: 'CANDIDATE' }),
      )
    })
    await page.goto(BASE + '/candidate/dashboard', { waitUntil: 'domcontentloaded' })
    await sleep(3000)
    const expired = await page.evaluate(() => ({
      path: location.pathname,
      text: document.body.innerText,
    }))
    check(
      'expired session lands on /login',
      expired.path === '/login',
      `landed on ${expired.path}`,
    )
    check(
      'expired session shows a friendly notice',
      /session has expired/i.test(expired.text),
      expired.text.slice(0, 200),
    )
    await page.screenshot({ path: `${SHOTS}/07-session-expired.png` })
    await page.evaluate(() => {
      localStorage.removeItem('smarthire.token')
      localStorage.removeItem('smarthire.user')
    })
  }

  /* ---------------------------- recruiter session -------------------------- */
  if (recruiterToken) {
    const landed = await uiLogin(page, recruiterCreds)
    check('recruiter login lands on recruiter dashboard', landed.startsWith('/recruiter'), `landed on ${landed}`)

    await visit(page, '/recruiter/dashboard', { contains: ['Dashboard'], shot: '05-recruiter-dashboard' })
    await visit(page, '/recruiter/jobs', { contains: ['Jobs'] })
    await visit(page, '/recruiter/applications', {
      contains: smokeJobTitle ? ['Applications', smokeJobTitle] : ['Applications'],
      shot: '08-recruiter-applications',
    })

    // Quick action on the row: shortlist, then confirm the stored status.
    routeLabel = 'shortlist action'
    const clickedShortlist = await page.evaluate(() => {
      const b = [...document.querySelectorAll('button')].find(
        (x) => x.textContent.trim() === 'Shortlist',
      )
      if (b) b.click()
      return !!b
    })
    await sleep(1600)
    if (clickedShortlist) {
      const status = await page.evaluate(
        () => document.querySelector('select[id^="app-status-"]')?.value,
      )
      check(
        'shortlist action updates the application',
        status === 'SHORTLISTED',
        `status is ${status}`,
      )
    }
    await visit(page, '/recruiter/profile', { contains: ['Company Profile'] })

    /* --------------------------- post job wizard --------------------------- */
    routeLabel = '/recruiter/jobs/new'
    await page.goto(BASE + '/recruiter/jobs/new', { waitUntil: 'domcontentloaded' })
    await sleep(1400)

    // Step 1 validation on an empty form.
    await page.click('button[type="submit"]')
    await sleep(500)
    const stepValidation = await page.evaluate(() => document.body.innerText)
    check('post job step 1 validates empty fields', /required/i.test(stepValidation), 'no validation shown')

    const fields = [
      ['post-title', 'Smoke Test Role'],
      ['post-description', 'Created by the smoke test to verify the two-step wizard.'],
      ['post-requiredSkills', 'JavaScript, React'],
      ['post-location', 'Remote'],
      ['post-salaryRange', '900000-1400000'],
    ]
    let filled = 0
    for (const [id, value] of fields) {
      try {
        await page.type(`#${id}`, value, { delay: 1 })
        filled++
      } catch {
        /* field missing — reported below */
      }
    }
    check('post job fields found', filled === fields.length, `${filled}/${fields.length} fields typed`)

    await page.click('button[type="submit"]')
    await sleep(900)
    const onReview = await page.evaluate(() => document.body.innerText)
    check(
      'wizard reaches review step',
      /step 2 of 2/i.test(onReview) && /preview job posting/i.test(onReview),
      `still on step 1: ${onReview.slice(0, 200)}`,
    )
    await page.screenshot({ path: `${SHOTS}/06-post-job-review.png` })

    // Do not publish — go back instead, so the test leaves no extra job behind.
    const backBtn = await page.evaluate(() => {
      const b = [...document.querySelectorAll('button')].find((x) => /^back$/i.test(x.textContent.trim()))
      if (b) b.click()
      return !!b
    })
    check('review step can go back', backBtn, 'no Back button on review step')
    await sleep(500)
  }

  /* ------------------------------- responsive ------------------------------ */
  const wideRoutes = ['/', '/jobs', '/login', '/register', '/this-route-does-not-exist']
  if (firstJobId) wideRoutes.push(`/jobs/${firstJobId}`)
  if (recruiterToken) {
    wideRoutes.push(
      '/recruiter/dashboard',
      '/recruiter/jobs',
      '/recruiter/jobs/new',
      '/recruiter/applications',
      '/recruiter/profile',
    )
  }
  for (const width of [320, 768, 1920]) {
    await sweepResponsive(page, wideRoutes, [width])
    routeLabel = `responsive @${width}`
    await page.goto(BASE + '/', { waitUntil: 'domcontentloaded' })
    await sleep(900)
    await page.screenshot({ path: `${SHOTS}/landing-${width}.png` })
  }
  await page.setViewport({ width: 375, height: 780 })
  routeLabel = 'mobile nav'
  await page.goto(BASE + '/jobs', { waitUntil: 'domcontentloaded' })
  await sleep(900)
  const burger = await page.$('button[aria-controls="mobile-menu"]')
  if (burger) {
    await burger.click()
    await sleep(500)
    const menuOpen = await page.evaluate(
      () => document.querySelector('button[aria-controls="mobile-menu"]')?.getAttribute('aria-expanded') === 'true',
    )
    check('mobile menu opens', menuOpen, 'burger did not open the menu')
    await page.screenshot({ path: `${SHOTS}/mobile-menu.png` })
    await page.keyboard.press('Escape')
    await sleep(400)
  } else {
    fail('mobile menu trigger exists', 'no burger button at 375px')
  }
} catch (err) {
  fail('smoke run finished without crashing', String((err && err.stack) || err))
} finally {
  await browser.close()
}

/* --------------------------------- report --------------------------------- */

const failed = results.filter((r) => !r.ok)
console.log(`\n${results.length - failed.length}/${results.length} checks passed`)
for (const f of failed) console.log(`  FAIL  ${f.name} — ${f.detail}`)

const realIssues = consoleIssues.filter(
  (c) => c.type === 'pageerror' || !/React DevTools|Download the React DevTools/i.test(c.text),
)
if (realIssues.length) {
  console.log(`\nConsole issues (${realIssues.length}):`)
  for (const c of realIssues.slice(0, 40)) console.log(`  [${c.type}] ${c.route}: ${c.text.slice(0, 220)}`)
}

console.log(`\nScreenshots: ${SHOTS}`)
process.exitCode = failed.length || realIssues.length ? 1 : 0
