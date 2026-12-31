$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$base=Join-Path $root 'app/src/main/java/com/example'
$backup=Join-Path $root '.diagnostic32-backup'
$utf=[Text.UTF8Encoding]::new($false)
$expected=Get-Content (Join-Path $PSScriptRoot 'expected.json') -Raw | ConvertFrom-Json
$map=@{'MediaDeleteDiagnostics.kt'='util';'MediaDeleteDiagnosticSettings.kt'='ui/components';'MediaDeleteCompatibilitySettings.kt'='ui/components'}
function Digest($s) { $sha=[Security.Cryptography.SHA256]::Create(); try { [BitConverter]::ToString($sha.ComputeHash($utf.GetBytes($s.Replace("`r`n","`n")))).Replace('-','').ToLowerInvariant() } finally {$sha.Dispose()} }
try {
 if(Test-Path $backup){throw 'Backup already exists; do not reapply.'}
 foreach($n in $map.Keys){
  $dest=Join-Path (Join-Path $base $map[$n]) $n
  if($n -eq 'MediaDeleteCompatibilitySettings.kt'){if(Test-Path $dest){throw '3.2 file already exists'}}
  else {if(!(Test-Path $dest)){throw "Missing Diagnostic 3.1: $n"}; if((Digest ([IO.File]::ReadAllText($dest))) -ne $expected.$n){throw "Unexpected source: $n"}}
 }
 New-Item -ItemType Directory -Path $backup | Out-Null
 foreach($n in $map.Keys){$dest=Join-Path (Join-Path $base $map[$n]) $n; if(Test-Path $dest){Copy-Item $dest (Join-Path $backup $n)}}
 try {foreach($n in $map.Keys){Copy-Item (Join-Path $PSScriptRoot $n) (Join-Path (Join-Path $base $map[$n]) $n) -Force}}
 catch {foreach($n in $map.Keys){$dest=Join-Path (Join-Path $base $map[$n]) $n; $old=Join-Path $backup $n; if(Test-Path $old){Copy-Item $old $dest -Force}else{Remove-Item $dest -ErrorAction SilentlyContinue}}; throw}
 Write-Host 'PASS: Diagnostic compatibility 3.2 preview applied.'
} catch {Write-Host "STOP: $_"; exit 1}
