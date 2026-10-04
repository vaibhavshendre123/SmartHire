$base = "http://localhost:8080"
$sfx = Get-Random -Max 99999
$email = "probe$sfx@test.com"

function Call($method, $path, $body, $token) {
  $h = @{ Origin = "http://localhost:5173" }
  if ($token) { $h["Authorization"] = "Bearer $token" }
  $p = @{ Uri = "$base$path"; Method = $method; Headers = $h; UseBasicParsing = $true; TimeoutSec = 20 }
  if ($body) { $p["Body"] = ($body | ConvertTo-Json -Compress); $p["ContentType"] = "application/json" }
  try {
    $r = Invoke-WebRequest @p
    return @{ Code = [int]$r.StatusCode; Body = $r.Content }
  } catch {
    $resp = $_.Exception.Response; $code = 0; $body = ""
    if ($resp) { $code = [int]$resp.StatusCode
      try { $sr = New-Object System.IO.StreamReader($resp.GetResponseStream()); $body = $sr.ReadToEnd() } catch {} }
    return @{ Code = $code; Body = $body }
  }
}

Call POST "/api/v1/auth/register" @{ email=$email; password="Secret123!"; role="CANDIDATE" } $null | Out-Null
$login = Call POST "/api/v1/auth/login" @{ email=$email; password="Secret123!" } $null
$tok = ($login.Body | ConvertFrom-Json).token
Write-Output "login: $($login.Code)"

Write-Output "`n--- 1st POST /profile/candidate ---"
$r1 = Call POST "/api/v1/profile/candidate" @{ fullName="A"; skills="java"; experienceYears=1; resumeLink="https://x" } $tok
Write-Output "code=$($r1.Code)  body=$($r1.Body)"

Write-Output "`n--- 2nd POST /profile/candidate (same user) ---"
$r2 = Call POST "/api/v1/profile/candidate" @{ fullName="B"; skills="java,sql"; experienceYears=2; resumeLink="https://y" } $tok
Write-Output "code=$($r2.Code)  body=$($r2.Body)"

Write-Output "`n--- PUT /profile/candidate (update attempt) ---"
$r3 = Call PUT "/api/v1/profile/candidate" @{ fullName="C"; skills="java,sql,docker"; experienceYears=3; resumeLink="https://z" } $tok
Write-Output "code=$($r3.Code)  body=$($r3.Body)"

Write-Output "`n--- PUT /profile/recruiter twice ---"
$re = "probe-r$sfx@test.com"
Call POST "/api/v1/auth/register" @{ email=$re; password="Secret123!"; role="RECRUITER" } $null | Out-Null
$login2 = Call POST "/api/v1/auth/login" @{ email=$re; password="Secret123!" } $null
$tok2 = ($login2.Body | ConvertFrom-Json).token
$rr1 = Call POST "/api/v1/profile/recruiter" @{ companyName="A Co"; designation="A" } $tok2
Write-Output "1st POST  : $($rr1.Code)  $($rr1.Body)"
$rr2 = Call PUT "/api/v1/profile/recruiter" @{ companyName="B Co"; designation="B" } $tok2
Write-Output "PUT update: $($rr2.Code)  $($rr2.Body)"

Write-Output "`n--- register with EMPTY email (backend null-check only) ---"
$e1 = Call POST "/api/v1/auth/register" @{ email=""; password="Secret123!"; role="CANDIDATE" } $null
Write-Output "empty email 1st: $($e1.Code)  $($e1.Body)"
$e2 = Call POST "/api/v1/auth/register" @{ email=""; password="Secret123!"; role="CANDIDATE" } $null
Write-Output "empty email 2nd: $($e2.Code)  $($e2.Body)"
