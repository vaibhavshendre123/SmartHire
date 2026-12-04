$ErrorActionPreference = "Continue"
$base = "http://localhost:8080"
$origin = @{ Origin = "http://localhost:5173"; Referer = "http://localhost:5173/" }
$passCount = 0; $failCount = 0

function Check($label, $actual, $expected) {
  if ("$actual" -eq "$expected") { Write-Output "  PASS  $label -> $actual"; $script:passCount++ }
  else { Write-Output "  FAIL  $label -> got '$actual', expected '$expected'"; $script:failCount++ }
}

function Call($method, $path, $body, $token) {
  $h = @{} + $origin
  if ($token) { $h["Authorization"] = "Bearer $token" }
  $p = @{ Uri = "$base$path"; Method = $method; Headers = $h; UseBasicParsing = $true; TimeoutSec = 20 }
  if ($body) { $p["Body"] = ($body | ConvertTo-Json -Compress); $p["ContentType"] = "application/json" }
  try {
    $res = Invoke-WebRequest @p
    return @{ Code = [int]$res.StatusCode; Data = try { $res.Content | ConvertFrom-Json } catch { $res.Content } }
  } catch {
    $resp = $_.Exception.Response
    $code = 0; $data = $null
    if ($resp) { $code = [int]$resp.StatusCode
      try { $sr = New-Object System.IO.StreamReader($resp.GetResponseStream()); $txt = $sr.ReadToEnd()
            $data = try { $txt | ConvertFrom-Json } catch { $txt } } catch {} }
    return @{ Code = $code; Data = $data }
  }
}

$sfx = Get-Random -Max 99999
$cEmail = "it-cand$sfx@test.com"
$rEmail = "it-recr$sfx@test.com"
$bEmail = "it-candB$sfx@test.com"
$r2Email = "it-recr2$sfx@test.com"
$pw = "Secret123!"

# ---------------------------------------------------------------------------
# Company verification - the gate in front of publishing.
#
# Publishing a job now requires the recruiter's company to be DOMAIN_VERIFIED,
# so the scripts drive the same path a real recruiter does: set a verification
# address, request a code, read it back out of MailHog, spend it.
#
# That needs notifications enabled and a mail catcher reachable. 'docker
# compose up' provides both; without them no code can arrive and this returns
# the reason instead of guessing, so the caller can fail with something
# actionable rather than a chain of confusing 403s.
# ---------------------------------------------------------------------------
function Enable-CompanyVerification($token) {
  $company = Call PUT "/api/v1/company" @{
    legalName = "Integration Test Labs Pvt Ltd"
    displayName = "Integration Test Labs"
    industry = "Software"
    employeeCountBand = "SMALL"
    verificationEmail = "verify-it-$sfx@acme.test"
  } $token
  if ($company.Code -ne 200) { return @{ Ok = $false; Why = "company setup returned $($company.Code)" } }

  $req = Call POST "/api/v1/company/verify/request" $null $token
  if ($req.Code -ne 200) {
    return @{ Ok = $false; Why = "verification request returned $($req.Code) - is NOTIFY_ENABLED=true and a mail catcher running?" }
  }

  # Poll rather than sleep once: the relay picks the row up on its own tick.
  $deadline = (Get-Date).AddSeconds(25)
  $code = $null
  while ((Get-Date) -lt $deadline -and -not $code) {
    try {
      $mail = Invoke-WebRequest "http://localhost:8025/api/v2/messages?limit=20" -UseBasicParsing -TimeoutSec 5 | ConvertFrom-Json
      foreach ($item in $mail.items) {
        $subject = ""
        if ($item.MIME.Headers.subject) { $subject = $item.MIME.Headers.subject[0] }
        if ($subject -notlike "*company verification code*") { continue }

        # MailHog returns the body base64-encoded in some versions and plain
        # in others; try decoding, fall back to the raw text.
        $body = ""
        try {
          $flat = ($item.Content.Body -replace "\s", "")
          $body = [System.Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($flat))
        } catch { $body = "$($item.Content.Body)" }

        $hit = [regex]::Match($body, "\b(\d{6})\b")
        if ($hit.Success) { $code = $hit.Groups[1].Value; break }
      }
    } catch { /* no mail catcher on this port */ }
    if (-not $code) { Start-Sleep -Seconds 2 }
  }

  if (-not $code) { return @{ Ok = $false; Why = "no verification email appeared in MailHog within 25s" } }

  $confirm = Call POST "/api/v1/company/verify/confirm" @{ code = $code } $token
  if ($confirm.Code -ne 200) { return @{ Ok = $false; Why = "code rejected with $($confirm.Code)" } }

  return @{ Ok = $true; Why = "domain verified ($($req.Data.sentTo))" }
}

# ---------------------------------------------------------------------------
# 1. AUTHENTICATION
# ---------------------------------------------------------------------------
Write-Output "`n=== 1. AUTHENTICATION ==="
$r = Call POST "/api/v1/auth/register" @{ email=$cEmail; password=$pw; role="CANDIDATE" } $null
Check "register candidate" $r.Code 201
$r = Call POST "/api/v1/auth/register" @{ email=$rEmail; password=$pw; role="RECRUITER" } $null
Check "register recruiter" $r.Code 201
$r = Call POST "/api/v1/auth/register" @{ email=$cEmail; password=$pw; role="CANDIDATE" } $null
Check "duplicate register -> 409" $r.Code 409

$r = Call POST "/api/v1/auth/register" @{ email=""; password=$pw; role="CANDIDATE" } $null
Check "blank email -> 400 (validated)" $r.Code 400

$r = Call POST "/api/v1/auth/register" @{ email="notanemail"; password=$pw; role="CANDIDATE" } $null
Check "malformed email -> 400 (validated)" $r.Code 400

$r = Call POST "/api/v1/auth/register" @{ email="short$x@test.com"; password="123"; role="CANDIDATE" } $null
Check "password < 6 chars -> 400 (validated)" $r.Code 400

# --- Phase 1 security: privilege escalation + password policy ---
$r = Call POST "/api/v1/auth/register" @{ email="escalate$sfx@test.com"; password=$pw; role="ADMIN" } $null
Check "self-registration as ADMIN -> 400" $r.Code 400

$r = Call POST "/api/v1/auth/register" @{ email="commonsfx$sfx@test.com"; password="password123"; role="CANDIDATE" } $null
Check "common password -> 400" $r.Code 400

$r = Call POST "/api/v1/auth/register" @{ email="Strap$sfx@Example.COM"; password=$pw; role="CANDIDATE" } $null
Check "mixed-case email registers" $r.Code 201

$r = Call POST "/api/v1/auth/login" @{ email="strap$sfx@example.com"; password=$pw } $null
Check "login with differently-cased email -> 200" $r.Code 200

$r = Call POST "/api/v1/auth/login" @{ email=$cEmail; password=$pw } $null
Check "login candidate" $r.Code 200
$cToken = $r.Data.token
Check "login returns role CANDIDATE" $r.Data.role "CANDIDATE"
Check "login returns token" ([bool]($cToken -and $cToken.Length -gt 20)) "True"

$r = Call POST "/api/v1/auth/login" @{ email=$rEmail; password=$pw } $null
Check "login recruiter" $r.Code 200
$rToken = $r.Data.token
Check "login returns role RECRUITER" $r.Data.role "RECRUITER"

$r = Call POST "/api/v1/auth/login" @{ email=$cEmail; password="wrong" } $null
Check "wrong password -> 401" $r.Code 401

$r = Call POST "/api/v1/auth/login" @{ email="ghost$sfx@test.com"; password=$pw } $null
Check "unknown user -> 401" $r.Code 401

# ---------------------------------------------------------------------------
# 2. PROFILE — create, then GET, then update (upsert)
# ---------------------------------------------------------------------------
Write-Output "`n=== 2. PROFILE (create / read / update) ==="
$r = Call POST "/api/v1/profile/candidate" @{ fullName="Integration Tester"; skills="java, spring, sql"; experienceYears=4; resumeLink="https://cv.example.com/x" } $cToken
Check "create candidate profile" $r.Code 200
$candProfileId = $r.Data.id
Check "candidate profile id returned" ([bool]$candProfileId) "True"

$r = Call GET "/api/v1/profile/candidate" $null $cToken
Check "GET candidate profile" $r.Code 200
Check "GET returns stored fullName" $r.Data.fullName "Integration Tester"

$r = Call GET "/api/v1/profile/candidate" $null $null
Check "GET profile w/o token -> 401" $r.Code 401

$r = Call POST "/api/v1/profile/candidate" @{ fullName="x"; skills="java" } $null
Check "profile w/o token -> 401" $r.Code 401

$r = Call POST "/api/v1/profile/candidate" @{ fullName=""; skills="" } $cToken
Check "blank profile fields -> 400 (validated)" $r.Code 400

$r = Call POST "/api/v1/profile/recruiter" @{ companyName="Integration Co"; designation="Hiring Manager" } $rToken
Check "create recruiter profile" $r.Code 200
$recruiterId = $r.Data.id
Check "recruiterId returned (needed for jobs)" ([bool]$recruiterId) "True"

$r = Call GET "/api/v1/profile/recruiter" $null $rToken
Check "GET recruiter profile" $r.Code 200
Check "GET returns stored companyName" $r.Data.companyName "Integration Co"

$r = Call POST "/api/v1/profile/recruiter" @{ companyName="x"; designation="y" } $rToken
Check "second POST -> 409 (create is create-only)" $r.Code 409

# ---------------------------------------------------------------------------
# 3. JOBS (recruiter)
# ---------------------------------------------------------------------------
Write-Output "`n=== 3. JOBS (recruiter) ==="
$r = Call POST "/api/v1/jobs?recruiterId=$recruiterId" @{ title="QA Engineer $sfx"; description="Test the system end to end."; requiredSkills="java,testing"; experienceRequired=2; location="Pune"; salaryRange="10-15 LPA" } $rToken
Check "create job (explicit recruiterId)" $r.Code 200
$jobId = $r.Data.id
Check "new job status = DRAFT" $r.Data.status "DRAFT"

$r = Call POST "/api/v1/jobs" @{ title="Hidden Draft $sfx"; description="Never published."; requiredSkills="java"; location="Delhi" } $rToken
Check "create job (recruiterId derived from JWT)" $r.Code 200
$draftId = $r.Data.id
Check "second job also DRAFT" $r.Data.status "DRAFT"

$r = Call POST "/api/v1/jobs" @{ title="x"; requiredSkills="java"; location="x" } $null
Check "create job w/o token -> 401" $r.Code 401

$r = Call POST "/api/v1/jobs" @{ title="nope"; requiredSkills="java"; location="x" } $cToken
Check "candidate creating job -> 403" $r.Code 403

$r = Call POST "/api/v1/jobs" @{ title=""; requiredSkills=""; location="" } $rToken
Check "blank job fields -> 400 (validated)" $r.Code 400

# Publish, which is gated on the company being verified. Everything after this
# point assumes a published job, so an unverifiable company is an environment
# problem worth stopping for rather than a cascade of confusing 403s.
$verification = Enable-CompanyVerification $rToken
Check "company verified through an emailed code" $verification.Ok $true
if (-not $verification.Ok) {
  Write-Output "`nCannot continue: publishing requires a verified company."
  Write-Output "  Reason: $($verification.Why)"
  Write-Output "  Run this with 'docker compose up', which starts MailHog on :8025."
  Write-Output "`nPassed: $passCount   Failed: $failCount"
  exit 1
}

$r = Call PATCH "/api/v1/jobs/$jobId/status?status=PUBLISHED" $null $rToken
Check "publish job" $r.Code 200
Check "status now PUBLISHED" $r.Data.status "PUBLISHED"

$r = Call GET "/api/v1/jobs/recruiter/$recruiterId" $null $rToken
Check "get jobs by recruiter" $r.Code 200
Check "my jobs contains new job" (@($r.Data | Where-Object { $_.id -eq $jobId }).Count) 1

$r = Call PATCH "/api/v1/jobs/$jobId/status?status=BOGUS" $null $rToken
Check "invalid status enum -> 400" $r.Code 400

# ---------------------------------------------------------------------------
# 4. JOBS (public)
# ---------------------------------------------------------------------------
Write-Output "`n=== 4. JOBS (public) ==="
$r = Call GET "/api/v1/jobs?page=0&size=50" $null $null
Check "list jobs (public)" $r.Code 200
Check "page has content array" ([bool]($r.Data.content -ne $null)) "True"
Check "DRAFT job is NOT in public list" (@($r.Data.content | Where-Object { $_.id -eq $draftId }).Count) 0
Check "published job IS in public list" (@($r.Data.content | Where-Object { $_.id -eq $jobId }).Count) 1

$r = Call GET "/api/v1/jobs/search?skill=java" $null $null
Check "search by skill (public)" $r.Code 200
Check "search returns our job" (@($r.Data.content | Where-Object { $_.id -eq $jobId }).Count) 1
Check "search excludes drafts" (@($r.Data.content | Where-Object { $_.id -eq $draftId }).Count) 0

$r = Call GET "/api/v1/jobs/search?location=Pune&skill=java" $null $null
Check "search skill+location" $r.Code 200

$r = Call GET "/api/v1/jobs/search?skill=zzzznotaskill" $null $null
Check "search no matches (still 200)" $r.Code 200
Check "search no matches -> empty" (@($r.Data.content).Count) 0

$r = Call GET "/api/v1/jobs/$jobId" $null $null
Check "get job by id (public)" $r.Code 200
Check "job title matches" $r.Data.title "QA Engineer $sfx"
Check "job exposes companyName" $r.Data.companyName "Integration Co"

$r = Call GET "/api/v1/jobs/$draftId" $null $null
Check "draft hidden from anonymous by id -> 404" $r.Code 404

$r = Call GET "/api/v1/jobs/$draftId" $null $rToken
Check "owner can still read their own draft by id" $r.Code 200
Check "owner draft keeps DRAFT status" $r.Data.status "DRAFT"

$r = Call GET "/api/v1/jobs/$draftId" $null $cToken
Check "candidate cannot read someone else's draft -> 404" $r.Code 404

$r = Call GET "/api/v1/jobs/999999" $null $null
Check "missing job -> 404" $r.Code 404

# ---------------------------------------------------------------------------
# 5. APPLICATIONS (candidate)
# ---------------------------------------------------------------------------
Write-Output "`n=== 5. APPLICATIONS (candidate) ==="
$r = Call POST "/api/v1/applications/apply/$jobId`?candidateEmail=$cEmail" $null $cToken
Check "apply to job (legacy email param, matches token)" $r.Code 200
Check "match score calculated" ($r.Data.matchScore -ne $null) "True"
$appId = $r.Data.id
Check "initial status APPLIED" $r.Data.status "APPLIED"
Check "application exposes jobId" $r.Data.jobId $jobId

$r = Call POST "/api/v1/applications/apply/$jobId" $null $cToken
Check "duplicate apply -> 409" $r.Code 409

$r = Call POST "/api/v1/applications/apply/$draftId" $null $cToken
Check "apply to DRAFT job -> 404" $r.Code 404

$r = Call POST "/api/v1/applications/apply/$jobId" $null $null
Check "apply w/o token -> 401" $r.Code 401

$r = Call GET "/api/v1/applications/my?candidateEmail=$cEmail" $null $cToken
Check "get my applications" $r.Code 200
Check "my applications has 1 row" (@($r.Data).Count) 1
Check "application has jobTitle" ([bool]$r.Data[0].jobTitle) "True"

$r = Call GET "/api/v1/applications/my" $null $cToken
Check "get my applications (no email param)" $r.Code 200

$r = Call GET "/api/v1/applications/my?candidateEmail=$cEmail" $null $null
Check "my applications w/o token -> 401" $r.Code 401

$r = Call GET "/api/v1/applications/job/$jobId" $null $rToken
Check "recruiter views job applications" $r.Code 200
Check "job has 1 application" (@($r.Data).Count) 1

$r = Call GET "/api/v1/applications/job/$jobId" $null $cToken
Check "candidate viewing job apps -> 403" $r.Code 403

# ---------------------------------------------------------------------------
# 6. AUTHORIZATION (IDOR)
# ---------------------------------------------------------------------------
Write-Output "`n=== 6. AUTHORIZATION / IDOR ==="
$r = Call POST "/api/v1/auth/register" @{ email=$bEmail; password=$pw; role="CANDIDATE" } $null
Check "register second candidate" $r.Code 201
$r = Call POST "/api/v1/auth/login" @{ email=$bEmail; password=$pw } $null
$bToken = $r.Data.token

$r = Call POST "/api/v1/applications/apply/$jobId`?candidateEmail=$cEmail" $null $bToken
Check "candidate B applying as candidate A -> 403" $r.Code 403

$r = Call GET "/api/v1/applications/my?candidateEmail=$cEmail" $null $bToken
Check "candidate B reading A's applications -> 403" $r.Code 403

$r = Call POST "/api/v1/auth/register" @{ email=$r2Email; password=$pw; role="RECRUITER" } $null
Check "register second recruiter" $r.Code 201
$r = Call POST "/api/v1/auth/login" @{ email=$r2Email; password=$pw } $null
$r2Token = $r.Data.token
$r = Call POST "/api/v1/profile/recruiter" @{ companyName="Rival Corp"; designation="Recruiter" } $r2Token
Check "create second recruiter profile" $r.Code 200
$r2Id = $r.Data.id

$r = Call GET "/api/v1/jobs/recruiter/$r2Id" $null $rToken
Check "recruiter 1 reading recruiter 2's jobs -> 403" $r.Code 403

$r = Call POST "/api/v1/jobs?recruiterId=$r2Id" @{ title="Planted"; description="Trying to post under another recruiter."; requiredSkills="java"; location="x" } $rToken
Check "recruiter 1 posting under recruiter 2's id -> 403" $r.Code 403

$r = Call GET "/api/v1/applications/job/$jobId" $null $r2Token
Check "recruiter 2 reading recruiter 1's applicants -> 403" $r.Code 403

$r = Call PATCH "/api/v1/applications/$appId/status?status=REJECTED" $null $r2Token
Check "recruiter 2 changing recruiter 1's application -> 403" $r.Code 403

$r = Call PATCH "/api/v1/jobs/$jobId/status?status=CLOSED" $null $r2Token
Check "recruiter 2 closing recruiter 1's job -> 403" $r.Code 403

# ---------------------------------------------------------------------------
# 7. APPLICATION STATUS (recruiter)
# ---------------------------------------------------------------------------
Write-Output "`n=== 7. APPLICATION STATUS (recruiter) ==="
$r = Call PATCH "/api/v1/applications/$appId/status?status=SHORTLISTED" $null $rToken
Check "shortlist application" $r.Code 200
Check "status SHORTLISTED" $r.Data.status "SHORTLISTED"

$r = Call PATCH "/api/v1/applications/$appId/status?status=OFFERED" $null $rToken
Check "offer application" $r.Code 200
Check "status OFFERED" $r.Data.status "OFFERED"

$r = Call PATCH "/api/v1/applications/$appId/status?status=REJECTED" $null $cToken
Check "candidate changing status -> 403" $r.Code 403

$r = Call PATCH "/api/v1/applications/$appId/status?status=BOGUS" $null $rToken
Check "invalid status enum -> 400" $r.Code 400

# --- Phase 1 security: application status state machine ---
$r = Call PATCH "/api/v1/applications/$appId/status?status=APPLIED" $null $rToken
Check "illegal transition OFFERED -> APPLIED -> 400" $r.Code 400

$r = Call GET "/api/v1/applications/my" $null $cToken
Check "status unchanged after illegal transition" @($r.Data)[0].status "OFFERED"

# ---------------------------------------------------------------------------
# 8. PROFILE UPDATE (the previously broken upsert)
# ---------------------------------------------------------------------------
Write-Output "`n=== 8. PROFILE UPDATE (upsert) ==="
$r = Call PUT "/api/v1/profile/candidate" @{ fullName="Integration Tester II"; skills="java, spring, sql, docker"; experienceYears=5; resumeLink="https://cv.example.com/y" } $cToken
Check "update candidate profile (PUT)" $r.Code 200
Check "update reflected" $r.Data.fullName "Integration Tester II"
Check "same profile id after update" $r.Data.id $candProfileId

$r = Call GET "/api/v1/profile/candidate" $null $cToken
Check "update persisted and readable" $r.Data.fullName "Integration Tester II"

$r = Call PUT "/api/v1/profile/recruiter" @{ companyName="Integration Co Ltd"; designation="Lead Recruiter" } $rToken
Check "update recruiter profile (PUT)" $r.Code 200
Check "recruiter update reflected" $r.Data.companyName "Integration Co Ltd"
Check "recruiter id unchanged" $r.Data.id $recruiterId

# Company name must flow into the job DTOs after the profile change.
$r = Call GET "/api/v1/jobs/$jobId" $null $null
Check "job companyName follows profile update" $r.Data.companyName "Integration Co Ltd"

# ---------------------------------------------------------------------------
# 9. ERROR HANDLING / NO INTERNAL LEAKAGE
# ---------------------------------------------------------------------------
Write-Output "`n=== 9. ERROR HANDLING ==="
$r = Call GET "/api/v1/nonexistent" $null $null
Check "unknown route anonymous -> 401" $r.Code 401

$r = Call GET "/api/v1/jobs/$jobId" $null $null
Check "job DTO has every field" (@("id","title","description","requiredSkills","experienceRequired","location","salaryRange","status","createdAt","companyName" | Where-Object { $r.Data.$_ -eq $null }).Count) 0

$r = Call GET "/api/v1/jobs/abc" $null $null
Check "non-numeric job id handled (4xx/5xx)" (@(400,404,500) -contains $r.Code) "True"

# Raw ORM/SQL text must never reach the client.
$r = Call POST "/api/v1/profile/candidate" @{ fullName="x"; skills="java"; experienceYears=1; resumeLink="https://z" } $cToken
Check "duplicate profile -> 409 not 400" $r.Code 409
Check "no SQL/constraint text in error body" ([bool]($r.Data.message -notmatch 'Duplicate entry|insert into|could not execute|constraint \[')) "True"

$r = Call POST "/api/v1/auth/register" @{ email=$cEmail; password=$pw; role="CANDIDATE" } $null
Check "duplicate email error has no SQL text" ([bool]($r.Data -notmatch 'Duplicate entry|insert into')) "True"

# Every error body uses the documented envelope.
$r = Call GET "/api/v1/jobs/999999" $null $null
Check "error envelope has status field" $r.Data.status 404
Check "error envelope has message field" ([bool]$r.Data.message) "True"
Check "error envelope has timestamp" ([bool]$r.Data.timestamp) "True"

# ---------------------------------------------------------------------------
# 10. CORS
# ---------------------------------------------------------------------------
Write-Output "`n=== 10. CORS ==="
# curl dumps response headers verbatim, which is the only reliable way to see
# whether Spring granted CORS (browsers enforce it; HTTP clients do not).
$blocked = curl.exe -s -D - -o NUL -H "Origin: https://evil.example" "$base/api/v1/jobs?page=0&size=1"
$blockedStatus = ($blocked | Select-String -Pattern '^HTTP/[\d\.]+ (\d+)' | Select-Object -First 1).Matches[0].Groups[1].Value
Check "disallowed origin is refused" $blockedStatus "403"
Check "disallowed origin gets no CORS grant" ([bool](-not ($blocked -match 'access-control-allow-origin'))) "True"

$allowed = curl.exe -s -D - -o NUL -H "Origin: http://localhost:5173" "$base/api/v1/jobs?page=0&size=1"
$allowedStatus = ($allowed | Select-String -Pattern '^HTTP/[\d\.]+ (\d+)' | Select-Object -First 1).Matches[0].Groups[1].Value
Check "localhost:5173 is allowed" $allowedStatus "200"
Check "localhost:5173 CORS grant" ([bool]($allowed -match 'access-control-allow-origin: http://localhost:5173')) "True"

Write-Output ("`n========================================")
Write-Output ("PASSED: {0}   FAILED: {1}" -f $passCount, $failCount)
Write-Output ("========================================")
if ($failCount -gt 0) { exit 1 }
