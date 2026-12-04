/**
 * Company domain verification for the browser/API test scripts.
 *
 * Why this exists
 * ---------------
 * Publishing a job now requires the recruiter's company to be DOMAIN_VERIFIED
 * or better — an unverified company can only draft. The test scripts register
 * a throwaway recruiter, so without this they would fail at the first publish
 * step, and asserting "publishing is refused" instead would leave the publish
 * path itself untested.
 *
 * So each script proves a company the same way a real one would: put a
 * verification address on the company, ask for a code, read the code out of
 * MailHog, and spend it.
 *
 * When it cannot work
 * -------------------
 * It needs notifications to be switched on (NOTIFY_ENABLED=true) and a mail
 * catcher reachable at MAILHOG_URL. `docker compose up` provides both. Where
 * they are missing the helper resolves `{ verified: false }` rather than
 * throwing — the caller then asserts that publishing is *refused*, which is
 * the correct expectation for an unverified company, and the script still
 * tells the truth about what it ran.
 */

const MAILHOG = process.env.MAILHOG_URL || 'http://localhost:8025'

const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

/** The six digits, wherever they appear in the email body. */
function extractCode(text) {
  return /\b(\d{6})\b/.exec(text || '')?.[1] || null
}

/**
 * MailHog returns the body either plainly or base64-encoded, depending on
 * version. Trying both is cheaper than knowing which one is installed.
 */
function bodyOf(item) {
  const raw = item?.Content?.Body ?? item?.MIME?.Parts?.[0]?.Body ?? ''
  if (!raw) return ''
  if (/^[A-Za-z0-9+/=\r\n]+$/.test(raw) && raw.replace(/\s/g, '').length > 24) {
    try {
      return atob(raw.replace(/\s/g, ''))
    } catch {
      /* not base64 after all */
    }
  }
  return raw
}

/** Newest matching code in the mailbox, or null. */
async function newestCode(subjectContains) {
  try {
    const res = await fetch(`${MAILHOG}/api/v2/messages?limit=20`)
    if (!res.ok) return null
    const { items = [] } = await res.json()
    for (const item of items) {
      const subject = item?.MIME?.Headers?.subject?.[0] ?? item?.Subject ?? ''
      if (!subject.includes(subjectContains)) continue
      const code = extractCode(bodyOf(item))
      if (code) return code
    }
    return null
  } catch {
    // No mail catcher on this port — the usual case outside compose.
    return null
  }
}

/**
 * Drives a fresh recruiter's company from "not set up" to DOMAIN_VERIFIED.
 *
 * @param {(path: string, opts: object) => Promise<{ok: boolean, status: number, data: any}>} api
 *        the calling script's API helper
 * @param {string} token the recruiter's access token
 * @param {object} [opts]
 * @param {string} [opts.email] verification address; defaults to a
 *        `verify.<recruiter>` address so the mailbox has one owner per run
 * @returns {Promise<{verified: boolean, reason: string}>}
 */
export async function ensureCompanyVerified(api, token, opts = {}) {
  const verificationEmail = opts.email || `verify.${Date.now()}@acme.test`

  const company = await api('/api/v1/company', {
    method: 'PUT',
    token,
    body: {
      legalName: 'Acme Test Labs Pvt Ltd',
      displayName: 'Acme Test Labs',
      industry: 'Software',
      employeeCountBand: 'SMALL',
      verificationEmail,
      locations: [{ city: 'Pune', country: 'India', headQuarters: true }],
      services: ['Testing'],
    },
  })
  if (!company.ok) {
    return { verified: false, reason: `company setup failed: ${company.status}` }
  }

  const requested = await api('/api/v1/company/verify/request', {
    method: 'POST',
    token,
  })
  if (!requested.ok) {
    // 409 here means notifications are off, or there is no mail transport —
    // both mean no code can ever arrive on this machine.
    return {
      verified: false,
      reason: `verification request refused: ${requested.status} ` +
        `${requested.data?.detail || requested.data?.message || ''}`.trim() +
        ' (is NOTIFY_ENABLED=true and a mail catcher running?)',
    }
  }

  const code = await waitForCode()
  if (!code) {
    return {
      verified: false,
      reason: `no verification email appeared in ${MAILHOG} within 20s`,
    }
  }

  const confirmed = await api('/api/v1/company/verify/confirm', {
    method: 'POST',
    token,
    body: { code },
  })
  if (!confirmed.ok) {
    return {
      verified: false,
      reason: `code rejected: ${confirmed.status} ` +
        `${confirmed.data?.detail || ''}`.trim(),
    }
  }

  return confirmed.data?.verified === true
    ? { verified: true, reason: `domain verified (${requested.data?.sentTo})` }
    : { verified: false, reason: `unexpected state: ${JSON.stringify(confirmed.data)}` }
}

/** Polls the mailbox rather than sleeping once and hoping. */
async function waitForCode(timeoutMs = 20000) {
  const deadline = Date.now() + timeoutMs
  while (Date.now() < deadline) {
    const code = await newestCode('company verification code')
    if (code) return code
    await sleep(1000)
  }
  return null
}
