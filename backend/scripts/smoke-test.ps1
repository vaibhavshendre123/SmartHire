$ErrorActionPreference = "Stop"
$base = "http://localhost:8080"

function Req($method, $path, $body, $token) {
    $headers = @{}
    if ($token) { $headers["Authorization"] = "Bearer $token" }
    $p = @{ Uri = "$base$path"; Method = $method; Headers = $headers; UseBasicParsing = $true }
    if ($body) {
        $p["Body"] = ($body | ConvertTo-Json -Compress)
        $p["ContentType"] = "application/json"
    }
    try {
        $res = Invoke-WebRequest @p
        return [pscustomobject]@{ StatusCode = [int]$res.StatusCode; Content = $res.Content }
    } catch {
        $resp = $_.Exception.Response
        $code = 0
        $msg = $_.Exception.Message
        if ($resp) {
            $code = [int]$resp.StatusCode
            try {
                $sr = New-Object System.IO.StreamReader($resp.GetResponseStream())
                $msg = $sr.ReadToEnd()
            } catch { }
        }
        return [pscustomobject]@{ StatusCode = $code; Content = $msg }
    }
}

function Show($label, $res) {
    $body = "$($res.Content)"
    if ($body.Length -gt 250) { $body = $body.Substring(0, 250) + "..." }
    Write-Output ("{0} => HTTP {1}`n    {2}" -f $label, $res.StatusCode, $body)
}

$suffix = Get-Random -Maximum 99999
$recruiterEmail = "recr$suffix@test.com"
$candidateEmail = "cand$suffix@test.com"
$pass = "Secret123!"

$r = Req POST "/api/v1/auth/register" @{ email = $recruiterEmail; password = $pass; role = "RECRUITER" } $null
Show "register recruiter" $r

$r = Req POST "/api/v1/auth/register" @{ email = $candidateEmail; password = $pass; role = "CANDIDATE" } $null
Show "register candidate" $r

$r = Req POST "/api/v1/auth/login" @{ email = $recruiterEmail; password = $pass } $null
Show "login recruiter" $r
$recruiterToken = ($r.Content | ConvertFrom-Json).token

$r = Req POST "/api/v1/auth/login" @{ email = $candidateEmail; password = $pass } $null
Show "login candidate" $r
$candidateToken = ($r.Content | ConvertFrom-Json).token

$r = Req POST "/api/v1/profile/recruiter" @{ companyName = "Acme"; designation = "Hiring Manager" } $recruiterToken
Show "create recruiter profile" $r
$recruiterId = ($r.Content | ConvertFrom-Json).id

$r = Req POST "/api/v1/profile/candidate" @{ fullName = "Jane Doe"; skills = "java, spring, sql"; experienceYears = 4; resumeLink = "http://cv" } $candidateToken
Show "create candidate profile" $r

$r = Req POST "/api/v1/jobs?recruiterId=$recruiterId" @{ title = "Backend Engineer $suffix"; description = "Build APIs"; requiredSkills = "java,spring"; experienceRequired = 3; location = "Pune"; salaryRange = "20-30 LPA" } $recruiterToken
Show "create job" $r
$jobId = ($r.Content | ConvertFrom-Json).id

$r = Req PATCH "/api/v1/jobs/$($jobId)/status?status=PUBLISHED" $null $recruiterToken
Show "publish job" $r

$r = Req GET "/api/v1/jobs?page=0&size=10" $null $null
Show "list jobs (public)" $r

$r = Req GET "/api/v1/jobs/search?skill=java" $null $null
Show "search jobs (public)" $r

$r = Req POST "/api/v1/applications/apply/$($jobId)?candidateEmail=$candidateEmail" $null $candidateToken
Show "apply to job" $r
$applicationId = ($r.Content | ConvertFrom-Json).id

$r = Req GET "/api/v1/applications/my?candidateEmail=$candidateEmail" $null $candidateToken
Show "my applications" $r

$r = Req PATCH "/api/v1/applications/$($applicationId)/status?status=SHORTLISTED" $null $recruiterToken
Show "shortlist application (recruiter)" $r

$r = Req PATCH "/api/v1/applications/$($applicationId)/status?status=SHORTLISTED" $null $candidateToken
Show "shortlist as CANDIDATE (expect 403)" $r

$r = Req POST "/api/v1/jobs?recruiterId=$recruiterId" @{ title = "x"; requiredSkills = "java"; location = "x" } $null
Show "create job without token (expect 401)" $r

$r = Req GET "/api/v1/applications/my?candidateEmail=$candidateEmail" $null $null
Show "my applications without token (expect 401)" $r

$r = Req POST "/api/v1/auth/register" @{ email = $recruiterEmail; password = $pass; role = "RECRUITER" } $null
Show "duplicate register (expect 409)" $r

$r = Req POST "/api/v1/auth/login" @{ email = $recruiterEmail; password = "wrong" } $null
Show "login wrong password (expect 401)" $r

$r = Req GET "/api/v1/jobs/999999" $null $null
Show "get missing job (expect 404)" $r

$r = Req GET "/api/v1/nonexistent" $null $null
Show "unknown route anonymous (expect 401)" $r

$r = Req DELETE "/api/v1/jobs/$jobId" $null $recruiterToken
Show "unsupported method (expect 405)" $r
