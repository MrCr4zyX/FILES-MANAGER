[CmdletBinding()]
param([switch]$Check,[switch]$Remove)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$backup = Join-Path $root '.diagnostic31-backup-windows'
$base = 'app/src/main/java/com/example'
$repo = "$base/data/FileRepository.kt"
$media = "$base/util/MediaMutationSync.kt"
$ui = "$base/ui/components/DialogsAndSheets.kt"
$newFiles = [ordered]@{
    "$base/util/MediaDeleteDiagnostics.kt" = 'MediaDeleteDiagnostics.kt'
    "$base/ui/components/MediaDeleteDiagnosticSettings.kt" = 'MediaDeleteDiagnosticSettings.kt'
    'app/src/test/java/com/example/MediaDeleteDiagnosticsTest.kt' = 'MediaDeleteDiagnosticsTest.kt'
}
$utf8 = [Text.UTF8Encoding]::new($false,$true)

function Get-Digest([byte[]]$Bytes) {
    $sha = [Security.Cryptography.SHA256]::Create()
    try { return [BitConverter]::ToString($sha.ComputeHash($Bytes)).Replace('-','').ToLowerInvariant() }
    finally { $sha.Dispose() }
}
function Read-Source([string]$Relative) {
    [byte[]]$bytes = [IO.File]::ReadAllBytes((Join-Path $root $Relative))
    $bom = $bytes.Length -ge 3 -and $bytes[0] -eq 239 -and $bytes[1] -eq 187 -and $bytes[2] -eq 191
    $offset = 0
    if ($bom) { $offset = 3 }
    $text = $utf8.GetString($bytes,$offset,$bytes.Length-$offset)
    $crlf = $text.Contains("`r`n")
    if ($crlf -and $text.Replace("`r`n",'').Contains("`n")) { throw "Mixed newline styles: $Relative" }
    $text = $text.Replace("`r`n","`n")
    return [pscustomobject]@{Relative=$Relative; Before=$bytes; Text=$text; Bom=$bom; CrLf=$crlf}
}
function Transform($Source,$Rules) {
    $text = $Source.Text
    if ($text.Contains('MediaDeleteDiagnostics') -or $text.Contains('MediaDeleteDiagnosticSettings()')) {
        throw "Diagnostic 3.1 already present or conflicting: $($Source.Relative)"
    }
    foreach ($hunk in @($Rules)) {
        $before = [string]$hunk.before
        $after = [string]$hunk.after
        if ([string]::IsNullOrEmpty($before)) { throw 'Invalid empty anchor' }
        $i = $text.IndexOf($before,[StringComparison]::Ordinal)
        if ($i -lt 0 -or $text.IndexOf($before,$i+$before.Length,[StringComparison]::Ordinal) -ge 0) {
            throw "Missing or ambiguous source anchor: $($Source.Relative); no changes written."
        }
        $text = $text.Substring(0,$i) + $after + $text.Substring($i+$before.Length)
    }
    if ($Source.CrLf) { $text = $text.Replace("`n","`r`n") }
    [byte[]]$bytes = $utf8.GetBytes($text)
    if ($Source.Bom) { [byte[]]$bytes = @([byte]239,[byte]187,[byte]191) + $bytes }
    return [pscustomobject]@{Relative=$Source.Relative; Before=$Source.Before; After=$bytes; IsNew=$false}
}
function Write-Bytes([string]$Path,[byte[]]$Bytes) {
    [void][IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($Path))
    [IO.File]::WriteAllBytes($Path,$Bytes)
}

try {
    $allowed = @($repo,$media,$ui) + @($newFiles.Keys)
    if ($Remove) {
        $manifest = [IO.File]::ReadAllText((Join-Path $backup 'manifest.json')) | ConvertFrom-Json
        $manifest = @($manifest)
        if ($manifest.Count -ne $allowed.Count) { throw 'Invalid backup manifest' }
        foreach ($relative in $allowed) {
            $entry = @($manifest | Where-Object { $_.relative -ceq $relative })
            if ($entry.Count -ne 1) { throw 'Invalid backup manifest path' }
            $entry = $entry[0]
            if ((Get-Digest ([IO.File]::ReadAllBytes((Join-Path $root $relative)))) -cne $entry.after) {
                throw "File changed since patch: $relative. Refusing rollback."
            }
            if (-not $entry.isNew -and (Get-Digest ([IO.File]::ReadAllBytes((Join-Path $backup $relative)))) -cne $entry.before) {
                throw "Backup damaged: $relative"
            }
        }
        if (-not $Check) {
            foreach ($entry in $manifest) {
                if ($entry.isNew) { [IO.File]::Delete((Join-Path $root $entry.relative)) }
                else { Write-Bytes (Join-Path $root $entry.relative) ([IO.File]::ReadAllBytes((Join-Path $backup $entry.relative))) }
            }
            Remove-Item -LiteralPath $backup -Recurse -Force
        }
        Write-Host 'PASS: rollback check or restore complete.'
        exit 0
    }
    if ((Test-Path -LiteralPath $backup) -or (Test-Path -LiteralPath (Join-Path $root '.diagnostic31-backup'))) {
        throw 'Previous Diagnostic 3.1 backup exists. Do not apply twice.'
    }
    $rules = [IO.File]::ReadAllText((Join-Path $PSScriptRoot 'diagnostic31_rules.json'),$utf8) | ConvertFrom-Json
    $r = Read-Source $repo
    $m = Read-Source $media
    $u = Read-Source $ui
    $variant = 'rollback'
    if ($r.Text.Contains('MediaMutationSync.notifyRemoval(context, oldMedia)')) { $variant = 'compat' }
    $mediaVariant = 'rollback'
    if ($m.Text.Contains('fun notifyRemoval(context: Context, paths: Collection<String>)')) { $mediaVariant = 'compat' }
    if ($variant -eq 'compat' -and $mediaVariant -ne 'compat') { throw 'Repository and MediaMutationSync baselines differ.' }
    if ($r.Text.Contains('MEDIA_DELETE_TRACE_3_0')) { $variant += '-trace' }
    $repoRules = $rules.repo.PSObject.Properties[$variant].Value
    $mediaRules = $rules.media.PSObject.Properties[$mediaVariant].Value
    $changes = @(
        (Transform $r $repoRules)
        (Transform $m $mediaRules)
        (Transform $u $rules.ui)
    )
    foreach ($relative in $newFiles.Keys) {
        if (Test-Path -LiteralPath (Join-Path $root $relative)) { throw "Refusing to overwrite $relative" }
        $changes += [pscustomobject]@{
            Relative=$relative; Before=$null; IsNew=$true
            After=[IO.File]::ReadAllBytes((Join-Path (Join-Path $PSScriptRoot 'diagnostic31_payload') $newFiles[$relative]))
        }
    }
    # Reject any unknown/leftover 3.0 marker before writing.
    if ($utf8.GetString($changes[0].After).Contains('MEDIA_DELETE_TRACE_3_0')) { throw 'Unknown remaining 3.0 trace markers.' }
    if ($Check) { Write-Host "PASS: $variant source compatible; nothing changed."; exit 0 }
    [void][IO.Directory]::CreateDirectory($backup)
    $manifest = @()
    foreach ($change in $changes) {
        $beforeHash = $null
        if (-not $change.IsNew) {
            Write-Bytes (Join-Path $backup $change.Relative) $change.Before
            $beforeHash = Get-Digest $change.Before
        }
        $manifest += [pscustomobject]@{relative=$change.Relative;isNew=$change.IsNew;before=$beforeHash;after=(Get-Digest $change.After)}
    }
    [IO.File]::WriteAllText((Join-Path $backup 'manifest.json'),(ConvertTo-Json -InputObject $manifest -Depth 4),$utf8)
    $attempted = @()
    try {
        foreach ($change in $changes) {
            $attempted += $change
            Write-Bytes (Join-Path $root $change.Relative) $change.After
        }
        foreach ($entry in $manifest) {
            if ((Get-Digest ([IO.File]::ReadAllBytes((Join-Path $root $entry.relative)))) -cne $entry.after) {
                throw "Written file hash mismatch: $($entry.relative)"
            }
        }
    } catch {
        foreach ($change in $attempted) {
            $path = Join-Path $root $change.Relative
            if ($change.IsNew) { [IO.File]::Delete($path) }
            else { Write-Bytes $path $change.Before }
        }
        throw 'Write failed; attempted files restored. Backup retained for review.'
    }
    Write-Host "PASS: Diagnostic 3.1 applied ($variant). Keep .diagnostic31-backup-windows locally."
    exit 0
} catch {
    Write-Host ('STOP: ' + $_.Exception.Message) -ForegroundColor Red
    exit 1
}
