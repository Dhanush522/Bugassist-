# BugAssist end-to-end API test (Windows PowerShell).
# Run the backend first (mvn spring-boot:run), then:  .\test-api.ps1
# Exercises: OTP login (2FA), role scoping, missing-info gate, create + quality +
# priority + auto-assign, triage (de-inflation, contrastive), interview, summary,
# assistant chatbot, and CSV export.

$ErrorActionPreference = 'Stop'
$base = 'http://localhost:8080/api'
function J($o) { $o | ConvertTo-Json -Depth 8 }
function Post($url, $body, $headers) {
  Invoke-RestMethod -Method Post -Uri "$base$url" -ContentType 'application/json' -Body ($body | ConvertTo-Json) -Headers $headers
}
function Get2($url, $headers) { Invoke-RestMethod -Method Get -Uri "$base$url" -Headers $headers }

Write-Host "`n== 1. Login as ADMIN (password -> 2FA OTP) ==" -ForegroundColor Cyan
$step1 = Post '/auth/login' @{ email = 'admin@bugassist.dev'; password = 'admin123' } @{}
Write-Host "  status=$($step1.status)  dev OTP=$($step1.devCode)"   # devCode is shown because email is off (dev mode)
$auth  = Post '/auth/login/verify' @{ email = $step1.email; code = $step1.devCode } @{}
$H = @{ Authorization = "Bearer $($auth.token)" }
Write-Host "  logged in as $($auth.user.name) [$($auth.user.role)]" -ForegroundColor Green

Write-Host "`n== 2. Projects + existing bugs ==" -ForegroundColor Cyan
$projects = Get2 '/projects' $H
$project  = $projects[0]
Write-Host "  $($projects.Count) projects; using $($project.projectKey)"
Write-Host "  $((Get2 '/bugs' $H).Count) bugs currently visible"

Write-Host "`n== 3. Missing-info gate (expect HTTP 422) ==" -ForegroundColor Cyan
try { Post '/bugs' @{ projectId = $project.id; title = 'only a title' } $H | Out-Null }
catch { Write-Host "  blocked as expected: HTTP $($_.Exception.Response.StatusCode.value__)" -ForegroundColor Green }

Write-Host "`n== 4. Create a complete bug (quality + priority + auto-assign) ==" -ForegroundColor Cyan
$bug = Post '/bugs' @{
  projectId   = $project.id
  title       = 'Search returns no results for valid query'
  description = 'Searching an existing product name returns an empty list on the storefront every time.'
  steps       = "1. Open storefront`n2. Search a known product`n3. See empty results"
  expected    = 'Matching products appear'; actual = 'Empty results list'
  category    = 'API/Backend'; severity = 'MAJOR'; frequency = 'ALWAYS'
  browser     = 'Chrome'; device = 'Desktop'; reportMode = 'TECHNICAL'
} $H
Write-Host "  created $($bug.reference): quality=$($bug.quality)/100 priority=$($bug.priority) assignee=$($bug.assignee.name)" -ForegroundColor Green

Write-Host "`n== 5. Triage panel (priority reasons, de-inflation, contrastive duplicates) ==" -ForegroundColor Cyan
$triage = Get2 "/bugs/$($bug.id)/triage" $H
Write-Host "  priority=$($triage.priority.level) reasons: $($triage.priority.reasons -join '; ')"
Write-Host "  de-inflation: inflated=$($triage.deinflation.inflated) - $($triage.deinflation.note)"
Write-Host "  routing: routeToTriage=$($triage.routing.routeToTriage) - $($triage.routing.reason)"
Write-Host "  contrasts found: $($triage.contrasts.Count)"
if ($triage.contrasts.Count -gt 0) {
  $c = $triage.contrasts[0]
  Write-Host "    vs '$($c.other.title)' -> $($c.recommendation) ($($c.confidence)%): $($c.recommendationReason)"
}

Write-Host "`n== 6. Adaptive interview ==" -ForegroundColor Cyan
$iv = Get2 "/bugs/$($bug.id)/interview" $H
Write-Host "  category=$($iv.category); questions:"
$iv.questions | ForEach-Object { Write-Host "    - $($_.question)" }

Write-Host "`n== 7. Grounded summary ==" -ForegroundColor Cyan
$sum = Get2 "/bugs/$($bug.id)/summary" $H
Write-Host "  aiGenerated=$($sum.aiGenerated): $($sum.summary)"

Write-Host "`n== 8. Bug Report Helper chatbot ==" -ForegroundColor Cyan
$help = Post '/assistant/help' @{ question = 'how do I write good steps to reproduce?' } $H
Write-Host "  aiGenerated=$($help.aiGenerated): $($help.answer)"

Write-Host "`n== 9. CSV export ==" -ForegroundColor Cyan
Invoke-RestMethod -Uri "$base/bugs/export.csv" -Headers $H -OutFile "$PSScriptRoot\bugs.csv"
Write-Host "  saved bugs.csv ($((Get-Content "$PSScriptRoot\bugs.csv").Count) rows)" -ForegroundColor Green

Write-Host "`n== 10. Role scoping: reporter cannot create a project (expect 403) ==" -ForegroundColor Cyan
$r1 = Post '/auth/login' @{ email = 'priya@bugassist.dev'; password = 'rep123' } @{}
$rAuth = Post '/auth/login/verify' @{ email = $r1.email; code = $r1.devCode } @{}
$RH = @{ Authorization = "Bearer $($rAuth.token)" }
try { Post '/projects' @{ projectKey = 'TEST'; name = 'x'; description = 'y' } $RH | Out-Null }
catch { Write-Host "  reporter blocked: HTTP $($_.Exception.Response.StatusCode.value__)" -ForegroundColor Green }

Write-Host "`nAll checks done." -ForegroundColor Cyan
Write-Host "Tip: if summary/chatbot show aiGenerated=False, the LLM is off — set GROK_API_KEY + spring.ai.model.chat=openai + bugassist.ai.enabled=true." -ForegroundColor Yellow
