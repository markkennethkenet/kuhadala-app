<#
.SYNOPSIS
  Starts a project-local PostgreSQL server for development (no Docker needed).

.DESCRIPTION
  Uses an installed PostgreSQL (C:\Program Files\PostgreSQL\<version>\bin) to create
  a separate database cluster in .devdb\ on port 5433, so it never touches the
  system PostgreSQL service on 5432. Creates the "kuhadala" and "kuhadala_test"
  databases owned by the "kuhadala" user (password: kuhadala_dev, development only).

  Usage:  .\scripts\dev-db.ps1          # init (first run) and start
          .\scripts\dev-db.ps1 -Stop    # stop the server
#>
param(
  [switch]$Stop,
  [int]$Port = 5433
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$dataDir = Join-Path $root '.devdb\data'
$logFile = Join-Path $root '.devdb\postgres.log'

$pgRoot = 'C:\Program Files\PostgreSQL'
if (-not (Test-Path $pgRoot)) { throw "PostgreSQL is not installed under $pgRoot. Install it or use Docker Compose." }
$version = Get-ChildItem $pgRoot -Directory | Where-Object { Test-Path (Join-Path $_.FullName 'bin\pg_ctl.exe') } |
  Sort-Object { [int]($_.Name -replace '\D', '') } -Descending | Select-Object -First 1
if (-not $version) { throw "No PostgreSQL bin folder found under $pgRoot" }
$bin = Join-Path $version.FullName 'bin'

if ($Stop) {
  & "$bin\pg_ctl.exe" -D $dataDir stop -m fast
  exit $LASTEXITCODE
}

if (-not (Test-Path (Join-Path $dataDir 'PG_VERSION'))) {
  Write-Host "Initializing development cluster in $dataDir (PostgreSQL $($version.Name))"
  New-Item -ItemType Directory -Force -Path $dataDir | Out-Null
  $pwFile = New-TemporaryFile
  try {
    Set-Content -Path $pwFile -Value 'kuhadala_dev' -NoNewline -Encoding ascii
    & "$bin\initdb.exe" -D $dataDir -U kuhadala --pwfile=$pwFile -E UTF8 --no-locale --auth-local=scram-sha-256 --auth-host=scram-sha-256 | Out-Host
    if ($LASTEXITCODE -ne 0) { throw 'initdb failed' }
  } finally {
    Remove-Item $pwFile -Force
  }
}

& "$bin\pg_ctl.exe" -D $dataDir status *> $null
if ($LASTEXITCODE -ne 0) {
  # Started in its own hidden console so the server neither holds this shell's output pipe open
  # nor breaks when this terminal is closed.
  $pgArgs = @('-D', "`"$dataDir`"", '-l', "`"$logFile`"", '-o', "`"-p $Port -c listen_addresses=localhost`"", '-w', 'start')
  $proc = Start-Process -FilePath "$bin\pg_ctl.exe" -ArgumentList $pgArgs -WindowStyle Hidden -PassThru
  $proc.WaitForExit()
  if ($proc.ExitCode -ne 0) { throw "PostgreSQL failed to start; see $logFile" }
}

$env:PGPASSWORD = 'kuhadala_dev'
foreach ($db in @('kuhadala', 'kuhadala_test')) {
  $exists = & "$bin\psql.exe" -h localhost -p $Port -U kuhadala -d postgres -tAc "SELECT 1 FROM pg_database WHERE datname = '$db'"
  if ($exists -ne '1') {
    & "$bin\createdb.exe" -h localhost -p $Port -U kuhadala $db
    Write-Host "Created database $db"
  }
}
Remove-Item Env:PGPASSWORD
Write-Host "PostgreSQL is running on localhost:$Port (databases: kuhadala, kuhadala_test)"
