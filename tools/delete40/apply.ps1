[CmdletBinding()]
param([switch]$Check,[switch]$Remove)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$backup = Join-Path $root '.delete-manager40-backup'
$utf8 = [Text.UTF8Encoding]::new($false,$true)
$base = 'app/src/main/java/com/example'
$allowed = @("$base/data/FileRepository.kt","$base/nextgen/SafeFileEngine.kt",
  "$base/data/index/FileIndexDatabase.kt","$base/data/index/FileIndexRepository.kt",
  "$base/viewmodel/FileManagerViewModel.kt")
$test = 'app/src/test/java/com/example/DeleteManager40Test.kt'
$all = @($allowed) + @($test)
function Digest([byte[]]$b) {
  $sha = [Security.Cryptography.SHA256]::Create()
  try { [BitConverter]::ToString($sha.ComputeHash($b)).Replace('-','').ToLowerInvariant() }
  finally { $sha.Dispose() }
}
function WriteBytes([string]$p,[byte[]]$b) {
  [void][IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($p))
  [IO.File]::WriteAllBytes($p,$b)
}
function ReadSource([string]$relative) {
  [byte[]]$b=[IO.File]::ReadAllBytes((Join-Path $root $relative))
  $bom=$b.Length -ge 3 -and $b[0] -eq 239 -and $b[1] -eq 187 -and $b[2] -eq 191
  $offset=0
  if($bom){$offset=3}
  $s=$utf8.GetString($b,$offset,$b.Length-$offset)
  $crlf=$s.Contains("`r`n")
  if($crlf -and $s.Replace("`r`n",'').Contains("`n")){throw "Mixed newlines: $relative"}
  if($s.Replace("`r`n",'').Contains("`r")){throw "Unsupported newlines: $relative"}
  [pscustomobject]@{Relative=$relative;Before=$b;Text=$s.Replace("`r`n","`n");Bom=$bom;CrLf=$crlf}
}
# Windows PowerShell 5.1 can emit a root JSON array as ONE pipeline object.
# Parse through a named property, then explicitly emit each item. Preserve the
# original rules.json and backup manifest array formats (including old backups).
function ReadJsonArray([string]$path) {
  $raw=[IO.File]::ReadAllText($path,$utf8)
  $document=ConvertFrom-Json -InputObject ('{"items":'+$raw+'}')
  if($null -eq $document.items -or $document.items -isnot [System.Array]){
    throw "Expected a JSON array in $path"
  }
  foreach($item in $document.items){
    if($null -eq $item){throw "Unexpected null JSON item in $path"}
    Write-Output -NoEnumerate $item
  }
}
function Transform($source,$rule) {
  if($rule.marker -and $source.Text.Contains([string]$rule.marker)){throw "Already patched or conflicting: $($source.Relative)"}
  $candidates=@()
  foreach($variant in @($rule.variants)){
    $s=$source.Text
    $valid=$true
    foreach($hunk in @($variant.hunks)){
      $before=[string]$hunk.before
      if(!$before.Length){throw 'Empty source anchor'}
      $i=$s.IndexOf($before,[StringComparison]::Ordinal)
      if($i -lt 0 -or $s.IndexOf($before,$i+$before.Length,[StringComparison]::Ordinal) -ge 0){$valid=$false;break}
      $s=$s.Substring(0,$i)+[string]$hunk.after+$s.Substring($i+$before.Length)
    }
    if($valid){$candidates += [pscustomobject]@{Name=$variant.name;Text=$s}}
  }
  if($candidates.Count -ne 1){throw "Source not recognized or ambiguous: $($source.Relative). No changes written."}
  $s=[string]$candidates[0].Text
  if($source.CrLf){$s=$s.Replace("`n","`r`n")}
  [byte[]]$out=$utf8.GetBytes($s)
  if($source.Bom){[byte[]]$out=@([byte]239,[byte]187,[byte]191)+$out}
  [pscustomobject]@{Relative=$source.Relative;Before=$source.Before;After=$out;IsNew=$false;Variant=$candidates[0].Name}
}
try {
  if($Remove){
    $manifest=@(ReadJsonArray (Join-Path $backup 'manifest.json'))
    if($manifest.Count -ne $all.Count){throw "Invalid backup manifest: expected $($all.Count) entries, found $($manifest.Count)."}
    $current=@()
    foreach($relative in $all){
      $entry=@($manifest|Where-Object {$_.relative -ceq $relative})
      if($entry.Count -ne 1){throw 'Backup manifest path not recognized'}
      $entry=$entry[0]
      [byte[]]$now=[IO.File]::ReadAllBytes((Join-Path $root $relative))
      if((Digest $now) -cne $entry.after){throw "Source changed after patch: $relative. Refusing rollback."}
      $old=$null
      if(!$entry.isNew){
        [byte[]]$old=[IO.File]::ReadAllBytes((Join-Path $backup $relative))
        if((Digest $old) -cne $entry.before){throw "Backup damaged: $relative"}
      }
      if([bool]$entry.isNew -ne ($relative -ceq $test)){throw 'Unexpected new-file marker'}
      $current += [pscustomobject]@{Relative=$relative;Now=$now;Old=$old;IsNew=[bool]$entry.isNew}
    }
    if(!$Check){
      $attempted=@()
      try{
        foreach($c in $current){
          $attempted += $c
          $p=Join-Path $root $c.Relative
          if($c.IsNew){[IO.File]::Delete($p)}else{WriteBytes $p $c.Old}
        }
      }catch{
        foreach($c in $attempted){WriteBytes (Join-Path $root $c.Relative) $c.Now}
        throw 'Rollback write failed; attempted changes reverted. Backup retained.'
      }
      Remove-Item -LiteralPath $backup -Recurse -Force
    }
    Write-Host 'PASS: Delete Manager 4.0 rollback check/restore (installer R2).'
    exit 0
  }
  if(Test-Path -LiteralPath $backup){throw 'Existing Delete Manager 4.0 backup. Do not apply twice.'}
  $rules=@(ReadJsonArray (Join-Path $PSScriptRoot 'rules.json'))
  if($rules.Count -ne $allowed.Count){throw "Invalid patch rule count: expected $($allowed.Count), found $($rules.Count)."}
  $changes=@()
  foreach($relative in $allowed){
    $r=@($rules|Where-Object {$_.relative -ceq $relative})
    if($r.Count -ne 1){throw "Missing rule: $relative"}
    $changes += Transform (ReadSource $relative) $r[0]
  }
  if(Test-Path -LiteralPath (Join-Path $root $test)){throw "Refusing to overwrite $test"}
  $changes += [pscustomobject]@{Relative=$test;Before=$null;After=[IO.File]::ReadAllBytes((Join-Path $PSScriptRoot 'DeleteManager40Test.kt'));IsNew=$true;Variant='new'}
  if($Check){Write-Host "PASS: installer R2 recognized $($changes[0].Variant). Nothing written.";exit 0}
  [void][IO.Directory]::CreateDirectory($backup)
  $manifest=@()
  foreach($c in $changes){
    $hash=$null
    if(!$c.IsNew){WriteBytes (Join-Path $backup $c.Relative) $c.Before;$hash=Digest $c.Before}
    $manifest += [pscustomobject]@{relative=$c.Relative;isNew=$c.IsNew;before=$hash;after=(Digest $c.After)}
  }
  [IO.File]::WriteAllText((Join-Path $backup 'manifest.json'),(ConvertTo-Json -InputObject $manifest -Depth 4),$utf8)
  $attempted=@()
  try{
    foreach($c in $changes){
      # Verify that no source changed between the preflight and write.
      $path=Join-Path $root $c.Relative
      if($c.IsNew){if(Test-Path -LiteralPath $path){throw "New file appeared: $path"}}
      else{if((Digest ([IO.File]::ReadAllBytes($path))) -cne (Digest $c.Before)){throw "Source changed during apply: $path"}}
      $attempted += $c
      WriteBytes $path $c.After
      if((Digest ([IO.File]::ReadAllBytes($path))) -cne (Digest $c.After)){throw "Write verification failed: $path"}
    }
  }catch{
    foreach($c in $attempted){
      $p=Join-Path $root $c.Relative
      if($c.IsNew){[IO.File]::Delete($p)}else{WriteBytes $p $c.Before}
    }
    throw 'Apply write failed; attempted files restored. Backup retained.'
  }
  Write-Host "PASS: Delete Manager 4.0 applied (installer R2) ($($changes[0].Variant)). Keep .delete-manager40-backup locally."
  exit 0
}catch{
  Write-Host ('STOP: '+$_.Exception.Message) -ForegroundColor Red
  exit 1
}
