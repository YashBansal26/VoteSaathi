# Starts VoteSaathi on Windows: .\start.ps1
# Reads OPENAI_API_KEY from your user environment (set once with: setx OPENAI_API_KEY "sk-...").
# The key is never written to any file. The ML service (ml/) is optional; start it separately on port 8001.
if (-not $env:OPENAI_API_KEY) {
    $env:OPENAI_API_KEY = [Environment]::GetEnvironmentVariable('OPENAI_API_KEY', 'User')
}
# Java cannot create its loopback socket in a temp folder whose path has a space (see README).
$tmp = 'C:\Users\Public\jtmp'
New-Item -ItemType Directory -Force $tmp | Out-Null
& "$PSScriptRoot\mvnw.cmd" spring-boot:run "-Dspring-boot.run.jvmArguments=-Djdk.net.unixdomain.tmpdir=$tmp"
