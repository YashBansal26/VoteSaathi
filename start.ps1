# Starts VoteSaathi on Windows: .\start.ps1
# Reads the AI keys from your user environment, set once with:
#   setx GEMINI_API_KEY "your-key"     (free, from aistudio.google.com/apikey; tried first)
#   setx OPENAI_API_KEY "sk-..."       (optional, used if Gemini is not set or fails)
# Keys are never written to any file. The ML service (ml/) is optional; start it separately on port 8001.
foreach ($name in 'GEMINI_API_KEY', 'OPENAI_API_KEY') {
    if (-not [Environment]::GetEnvironmentVariable($name, 'Process')) {
        $value = [Environment]::GetEnvironmentVariable($name, 'User')
        if ($value) { [Environment]::SetEnvironmentVariable($name, $value, 'Process') }
    }
}
# Java cannot create its loopback socket in a temp folder whose path has a space (see README).
$tmp = 'C:\Users\Public\jtmp'
New-Item -ItemType Directory -Force $tmp | Out-Null
& "$PSScriptRoot\mvnw.cmd" spring-boot:run "-Dspring-boot.run.jvmArguments=-Djdk.net.unixdomain.tmpdir=$tmp"
