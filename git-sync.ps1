param([switch]$FunctionsOnly, [switch]$Rollback, [int]$CommitIndex = 0)

# ── MaMa-AI(스마트앱) 공유 저장소 설정 ───────────────────────────
# 이 스크립트는 아래 저장소를 "공유 폴더"로 쓴다.
$RepoUrl = 'https://github.com/mamanim123/test123.git'
$RepoName = 'MaMa-AI (스마트앱) 공유 저장소'
$DefaultRemoteBranch = 'main'

$ErrorActionPreference = 'Continue'
$Utf8Encoding = New-Object System.Text.UTF8Encoding($false)
[Console]::InputEncoding = $Utf8Encoding
[Console]::OutputEncoding = $Utf8Encoding
$OutputEncoding = $Utf8Encoding
if (-not $FunctionsOnly) { Set-Location -LiteralPath $PSScriptRoot }

function Wait-ForMenu {
    Write-Host ''
    # RB-TEST: 입력이 없는 환경에서 Read-Host 가 예외를 던지지 않게 감싼다.
    try { [void](Read-Host '계속하려면 Enter 키를 누르세요') } catch { }
}

function Test-GitReady {
    if (-not (Get-Command git -ErrorAction SilentlyContinue)) {
        Write-Host '[오류] Git이 설치되어 있지 않거나 PATH에 등록되지 않았습니다.' -ForegroundColor Red
        return $false
    }
    $result = Invoke-GitCommand -Arguments @('rev-parse', '--is-inside-work-tree')
    if ($result.ExitCode -ne 0) {
        Write-Host '[오류] 이 파일이 있는 폴더는 Git 저장소가 아닙니다.' -ForegroundColor Red
        return $false
    }
    return $true
}

function Test-Origin {
    $result = Invoke-GitCommand -Arguments @('remote', 'get-url', 'origin')
    if ($result.ExitCode -eq 0) {
        $current = $result.Output.Trim()
        if ($current -ne $RepoUrl) {
            Write-Host "[안내] origin 주소를 공유 저장소로 맞춥니다." -ForegroundColor Yellow
            Write-Host "       $current  ->  $RepoUrl" -ForegroundColor DarkGray
            [void](Invoke-GitCommand -Arguments @('remote', 'set-url', 'origin', $RepoUrl))
        }
        return $true
    }
    Write-Host ''
    Write-Host "[안내] origin 이 없어 공유 저장소를 자동으로 등록합니다: $RepoUrl" -ForegroundColor Cyan
    $add = Invoke-GitCommand -Arguments @('remote', 'add', 'origin', $RepoUrl)
    if ($add.ExitCode -eq 0) { return $true }
    Write-Host ''
    Write-Host '[오류] origin 원격 저장소를 등록하지 못했습니다.' -ForegroundColor Red
    Write-Host "등록 명령: git remote add origin $RepoUrl" -ForegroundColor Yellow
    return $false
}

function Test-Upstream {
    $result = Invoke-GitCommand -Arguments @('rev-parse', '--abbrev-ref', '--symbolic-full-name', '@{u}')
    return ($result.ExitCode -eq 0)
}

function Confirm-Upstream([string]$BranchName) {
    if ([string]::IsNullOrWhiteSpace($BranchName)) { return $false }
    if (Test-Upstream) { return $true }
    $same = Invoke-GitCommand -Arguments @('rev-parse', '--verify', "refs/remotes/origin/$BranchName")
    if ($same.ExitCode -eq 0) {
        Write-Host "[안내] '$BranchName' 브랜치를 origin/$BranchName 과 연결합니다." -ForegroundColor Cyan
        [void](Invoke-GitCommand -Arguments @('branch', '--set-upstream-to', "origin/$BranchName", $BranchName))
        return $true
    }
    $fallback = Invoke-GitCommand -Arguments @('rev-parse', '--verify', "refs/remotes/origin/$DefaultRemoteBranch")
    if ($fallback.ExitCode -eq 0) {
        Write-Host "[안내] GitHub에 '$BranchName' 브랜치가 없어 origin/$DefaultRemoteBranch 와 연결합니다." -ForegroundColor Yellow
        [void](Invoke-GitCommand -Arguments @('branch', '--set-upstream-to', "origin/$DefaultRemoteBranch", $BranchName))
        return $true
    }
    Write-Host "[오류] GitHub에서 가져올 브랜치를 찾지 못했습니다. ($BranchName / $DefaultRemoteBranch)" -ForegroundColor Red
    return $false
}

function Test-WorkingChanges {
    $result = Invoke-GitCommand -Arguments @('status', '--porcelain')
    if ($result.ExitCode -ne 0) { throw 'Git 변경사항을 확인하지 못했습니다.' }
    return $result.Output.Length -gt 0
}

function Show-GitStatus {
    $result = Invoke-GitCommand -Arguments @('status', '--short', '--branch') -ShowOutput
    if ($result.ExitCode -ne 0) { throw 'Git 상태를 확인하지 못했습니다.' }
}

function Get-CurrentBranch {
    $result = Invoke-GitCommand -Arguments @('branch', '--show-current')
    if ($result.ExitCode -ne 0) { throw '현재 브랜치를 확인하지 못했습니다.' }
    if ($result.Output) { return $result.Output.Trim() }
    return ''
}

function Confirm-Action([string]$Message) {
    # RB-TEST: 입력이 없는 환경(stdin 닫힘)에서 Read-Host 가 던지면 스크립트가 죽는다. 그때는 '아니오'로 본다.
    try { $answer = (Read-Host "$Message [Y/N]").Trim() } catch { return $false }
    return $answer -match '^[Yy]$'
}

function ConvertTo-GitArgument([string]$Value) {
    # ProcessStartInfo on Windows uses the CommandLineToArgvW quoting rules.
    $escaped = [regex]::Replace($Value, '(\\*)"', '$1$1\"')
    $escaped = [regex]::Replace($escaped, '(\\+)$', '$1$1')
    return '"' + $escaped + '"'
}

function Invoke-GitCommand {
    param([string[]]$Arguments, [switch]$ShowOutput, [string]$OutputFile = '')
    $info = New-Object System.Diagnostics.ProcessStartInfo
    $info.FileName = (Get-Command git -CommandType Application -ErrorAction Stop).Source
    $info.Arguments = (($Arguments | ForEach-Object { ConvertTo-GitArgument $_ }) -join ' ')
    $info.WorkingDirectory = (Get-Location).ProviderPath
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    $info.StandardOutputEncoding = New-Object System.Text.UTF8Encoding($false)
    $info.StandardErrorEncoding = New-Object System.Text.UTF8Encoding($false)
    $process = New-Object System.Diagnostics.Process
    $process.StartInfo = $info
    $stream = $null
    try {
        [void]$process.Start()
        $errorTask = $process.StandardError.ReadToEndAsync()
        if ($OutputFile) {
            $stream = [IO.File]::Create($OutputFile)
            $outputTask = $process.StandardOutput.BaseStream.CopyToAsync($stream)
        } else {
            $outputTask = $process.StandardOutput.ReadToEndAsync()
        }
        $process.WaitForExit()
        $exitCode = $process.ExitCode
        if ($OutputFile) {
            $outputTask.GetAwaiter().GetResult()
            $output = ''
        } else {
            $output = $outputTask.GetAwaiter().GetResult()
        }
        $errorOutput = $errorTask.GetAwaiter().GetResult()
        if ($ShowOutput) {
            foreach ($line in (($output + $errorOutput) -split '\r?\n')) {
                if ($line) { Write-Host "  > $line" -ForegroundColor Gray }
            }
        }
        return [PSCustomObject]@{ ExitCode = $exitCode; Output = $output; ErrorOutput = $errorOutput }
    } finally {
        if ($null -ne $stream) { $stream.Dispose() }
        $process.Dispose()
    }
}

function Get-GitPaths([string[]]$Arguments) {
    $result = Invoke-GitCommand -Arguments $Arguments
    if ($result.ExitCode -ne 0) { throw "Git 파일 목록 확인 실패: $($result.ErrorOutput)" }
    foreach ($item in ($result.Output -split "`0")) {
        if ($item.Length -gt 0) { Write-Output $item }
    }
}

function Test-RebaseInProgress {
    foreach ($name in @('rebase-merge', 'rebase-apply')) {
        $result = Invoke-GitCommand -Arguments @('rev-parse', '--git-path', $name)
        if ($result.ExitCode -ne 0) { throw 'Git 작업 상태를 확인하지 못했습니다.' }
        if (Test-Path -LiteralPath $result.Output.Trim()) { return $true }
    }
    return $false
}

function Get-CommitCandidates {
    $head = Invoke-GitCommand -Arguments @('rev-parse', '--verify', 'HEAD')
    $ignored = New-Object 'System.Collections.Generic.HashSet[string]' ([StringComparer]::Ordinal)
    foreach ($item in @(Get-GitPaths @('ls-files', '-ci', '--exclude-standard', '-z'))) { [void]$ignored.Add($item) }
    $paths = New-Object 'System.Collections.Generic.HashSet[string]' ([StringComparer]::Ordinal)
    if ($head.ExitCode -eq 0) {
        $changed = @(foreach ($entry in @(Get-GitPaths @('diff', '--ignore-cr-at-eol', '--numstat', '--no-renames', '-z', 'HEAD', '--'))) {
            if ($entry -match '^(?:[0-9]+|-)\t(?:[0-9]+|-)\t([\s\S]+)$') { Write-Output $Matches[1] }
        })
    } else {
        $changed = @(Get-GitPaths @('ls-files', '--cached', '-z'))
    }
    foreach ($item in ($changed + @(Get-GitPaths @('ls-files', '--others', '--exclude-standard', '-z')))) {
        if (-not $ignored.Contains($item)) { [void]$paths.Add($item) }
    }
    return @($paths | Sort-Object)
}

function New-WorkingBackup([string]$TargetRef = '') {
    $rootResult = Invoke-GitCommand -Arguments @('rev-parse', '--show-toplevel')
    if ($rootResult.ExitCode -ne 0) { throw '백업할 저장소 경로를 확인하지 못했습니다.' }
    $root = $rootResult.Output.Trim()
    $stamp = (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
    $destination = Join-Path (Split-Path -Parent $root) ('mama-sync-backup-' + $stamp)
    [void](New-Item -ItemType Directory -Path $destination -ErrorAction Stop)
    $filesDir = Join-Path $destination 'files'
    [void](New-Item -ItemType Directory -Path $filesDir -ErrorAction Stop)
    $paths = New-Object 'System.Collections.Generic.HashSet[string]' ([StringComparer]::Ordinal)
    foreach ($item in @(Get-GitPaths @('ls-files', '--cached', '-z'))) { [void]$paths.Add($item) }
    foreach ($item in @(Get-GitPaths @('ls-tree', '-r', '--name-only', '-z', 'HEAD'))) { [void]$paths.Add($item) }
    foreach ($item in @(Get-GitPaths @('ls-files', '--others', '--exclude-standard', '-z'))) { [void]$paths.Add($item) }
    if ($TargetRef) {
        # Also back up ignored files/directories colliding with the target tree.
        foreach ($item in @(Get-GitPaths @('ls-tree', '-r', '--name-only', '-z', $TargetRef))) {
            [void]$paths.Add($item)
            $targetPath = Join-Path $root $item
            if (Test-Path -LiteralPath $targetPath -PathType Container) {
                foreach ($child in @(Get-ChildItem -LiteralPath $targetPath -File -Recurse -Force -ErrorAction Stop)) {
                    [void]$paths.Add($child.FullName.Substring($root.Length + 1).Replace('\', '/'))
                }
            }
            $ancestor = Split-Path -Parent $item
            while ($ancestor) {
                if (Test-Path -LiteralPath (Join-Path $root $ancestor) -PathType Leaf) { [void]$paths.Add($ancestor) }
                $ancestor = Split-Path -Parent $ancestor
            }
        }
    }
    $manifest = @()
    foreach ($rel in ($paths | Sort-Object)) {
        $src = Join-Path $root $rel
        if (-not (Test-Path -LiteralPath $src -PathType Leaf)) { continue }
        $dst = Join-Path $filesDir $rel
        [void](New-Item -ItemType Directory -Path (Split-Path -Parent $dst) -Force -ErrorAction Stop)
        $hash = (Get-FileHash -LiteralPath $src -Algorithm SHA256 -ErrorAction Stop).Hash
        Copy-Item -LiteralPath $src -Destination $dst -Force -ErrorAction Stop
        if ($hash -ne (Get-FileHash -LiteralPath $dst -Algorithm SHA256 -ErrorAction Stop).Hash) { throw "백업 검증 실패: $rel" }
        $manifest += [PSCustomObject]@{ Path = $rel; SHA256 = $hash }
    }
    $head = Invoke-GitCommand -Arguments @('rev-parse', 'HEAD')
    if ($head.ExitCode -ne 0) { throw '백업할 커밋을 확인하지 못했습니다.' }
    $index = Invoke-GitCommand -Arguments @('rev-parse', '--git-path', 'index')
    if ($index.ExitCode -ne 0) { throw 'Git 준비 상태를 확인하지 못했습니다.' }
    if (Test-Path -LiteralPath $index.Output.Trim()) {
        Copy-Item -LiteralPath $index.Output.Trim() -Destination (Join-Path $destination 'index') -ErrorAction Stop
    }
    foreach ($entry in @(@{ Name = 'working.patch'; Args = @('diff', '--binary') }, @{ Name = 'staged.patch'; Args = @('diff', '--cached', '--binary') }, @{ Name = 'status.txt'; Args = @('status', '--porcelain=v1', '-z') })) {
        $result = Invoke-GitCommand -Arguments $entry.Args -OutputFile (Join-Path $destination $entry.Name)
        if ($result.ExitCode -ne 0) { throw "Git 상태 백업 실패: $($entry.Name)" }
    }
    # Preserve staged blobs even when their content differs from the working file.
    $staged = New-Object 'System.Collections.Generic.HashSet[string]' ([StringComparer]::Ordinal)
    foreach ($item in @(Get-GitPaths @('diff', '--cached', '--name-only', '--no-renames', '-z'))) { [void]$staged.Add($item) }
    $blobDir = Join-Path $destination 'staged-blobs'
    [void](New-Item -ItemType Directory -Path $blobDir -ErrorAction Stop)
    foreach ($entry in @(Get-GitPaths @('ls-files', '--stage', '-z'))) {
        if ($entry -match '^[0-9]+ ([0-9a-f]+) [0-3]\t(.+)$' -and $staged.Contains($Matches[2])) {
            $oid = $Matches[1]
            $blob = Join-Path $blobDir $oid
            $result = Invoke-GitCommand -Arguments @('cat-file', 'blob', $oid) -OutputFile $blob
            if ($result.ExitCode -ne 0) { throw '커밋 준비 내용 백업에 실패했습니다.' }
            $verify = Invoke-GitCommand -Arguments @('hash-object', '--no-filters', '--', $blob)
            if ($verify.ExitCode -ne 0 -or $verify.Output.Trim() -ne $oid) { throw '커밋 준비 내용 백업 검증에 실패했습니다.' }
        }
    }
    $bundle = Join-Path $destination 'repository.bundle'
    $result = Invoke-GitCommand -Arguments @('bundle', 'create', $bundle, '--all')
    if ($result.ExitCode -ne 0) { throw 'Git 기록 백업에 실패했습니다.' }
    $result = Invoke-GitCommand -Arguments @('bundle', 'verify', $bundle)
    if ($result.ExitCode -ne 0) { throw 'Git 기록 백업 검증에 실패했습니다.' }
    $record = [PSCustomObject]@{ Head = $head.Output.Trim(); Target = $TargetRef; Files = @($manifest) }
    $json = $record | ConvertTo-Json -Depth 5
    [IO.File]::WriteAllText((Join-Path $destination 'manifest.json'), $json, (New-Object Text.UTF8Encoding($false)))
    Write-Host "[백업 완료] 현재 파일과 Git 기록: $destination" -ForegroundColor Green
    return $destination
}

function Save-Commit([string]$Message = '') {
    if (Test-RebaseInProgress) { throw '리베이스를 먼저 완료하거나 되돌린 뒤 커밋하세요.' }
    if (@(Get-GitPaths @('diff', '--name-only', '--diff-filter=U', '-z')).Count -gt 0) { throw '충돌 파일을 먼저 해결하세요.' }
    $candidates = @(Get-CommitCandidates)
    if ($candidates.Count -eq 0) {
        Write-Host '[안내] 커밋할 파일이 없습니다. 제외된 임시 파일은 커밋하지 않습니다.' -ForegroundColor Yellow
        return $true
    }
    $selected = $candidates
    Write-Host ''
    Write-Host "[자동 선별] 커밋할 변경 $($selected.Count)개. 테스트 결과·로그·캐시·백업은 제외합니다." -ForegroundColor Cyan
    $message = $Message.Trim()
    if (-not $message) { $message = ([string](Read-Host '커밋 메모를 입력하세요')).Trim() }
    if (-not $message) { Write-Host '[취소] 커밋 메모가 비어 있습니다.' -ForegroundColor Yellow; return $false }
    $removed = New-Object 'System.Collections.Generic.HashSet[string]' ([StringComparer]::Ordinal)
    foreach ($item in @(Get-GitPaths @('diff', '--cached', '--name-only', '--diff-filter=D', '--no-renames', '-z'))) { [void]$removed.Add($item) }
    $previousIndex = $env:GIT_INDEX_FILE
    $temporaryIndex = Join-Path ([IO.Path]::GetTempPath()) ('mama-commit-' + [guid]::NewGuid().ToString('N') + '.index')
    $committed = $false
    try {
        # Review and cancellation must leave the real index unchanged.
        $env:GIT_INDEX_FILE = $temporaryIndex
        $head = Invoke-GitCommand -Arguments @('rev-parse', '--verify', 'HEAD')
        $treeArguments = if ($head.ExitCode -eq 0) { @('read-tree', 'HEAD') } else { @('read-tree', '--empty') }
        $result = Invoke-GitCommand -Arguments $treeArguments
        if ($result.ExitCode -ne 0) { throw '커밋 준비에 실패했습니다.' }
        foreach ($file in $selected) {
            if ($removed.Contains($file)) {
                $result = Invoke-GitCommand -Arguments @('--literal-pathspecs', 'rm', '--cached', '--ignore-unmatch', '--', $file)
            } else {
                $result = Invoke-GitCommand -Arguments @('--literal-pathspecs', 'add', '-A', '--', $file)
            }
            if ($result.ExitCode -ne 0) { throw "파일 준비 실패: $file $($result.ErrorOutput)" }
        }
        $result = Invoke-GitCommand -Arguments @('diff', '--cached', '--quiet')
        if ($result.ExitCode -eq 0) { Write-Host '[안내] 자동 선별한 파일에 커밋할 변경이 없습니다.' -ForegroundColor Yellow; return $false }
        if ($result.ExitCode -ne 1) { throw '커밋할 변경사항을 확인하지 못했습니다.' }
        Write-Host ''
        Write-Host "커밋 메모: $message" -ForegroundColor Cyan
        Write-Host '실제로 커밋할 변경사항:' -ForegroundColor Cyan
        [void](Invoke-GitCommand -Arguments @('-c', 'core.quotepath=false', 'diff', '--cached', '--stat') -ShowOutput)
        [void](Invoke-GitCommand -Arguments @('-c', 'core.quotepath=false', 'diff', '--cached', '--name-status') -ShowOutput)
        if (-not (Confirm-Action '자동 선별한 변경사항을 커밋하시겠습니까?')) { Write-Host '[취소] 커밋하지 않았습니다.' -ForegroundColor Yellow; return $false }
        $result = Invoke-GitCommand -Arguments @('commit', '-m', $message) -ShowOutput
        if ($result.ExitCode -ne 0) { Write-Host '[오류] 커밋하지 못했습니다.' -ForegroundColor Red; return $false }
        $committed = $true
    } finally {
        $env:GIT_INDEX_FILE = $previousIndex
        foreach ($file in @($temporaryIndex, ($temporaryIndex + '.lock'))) {
            if (Test-Path -LiteralPath $file) { Remove-Item -LiteralPath $file -Force -ErrorAction Stop }
        }
    }
    if ($committed) {
        # Keep unrelated, previously staged changes exactly as they were.
        foreach ($file in $selected) {
            $result = Invoke-GitCommand -Arguments @('--literal-pathspecs', 'reset', '-q', 'HEAD', '--', $file)
            if ($result.ExitCode -ne 0) { throw '커밋은 완료됐지만 준비 상태 갱신에 실패했습니다. 상태를 확인하세요.' }
        }
        Write-Host '[완료] 자동 선별한 변경사항을 커밋했습니다.' -ForegroundColor Green
        return $true
    }
    return $false
}

function Invoke-PullWorkflow {
    # Clear-Host
    Write-Host ''
    Write-Host '=== GitHub 변경사항 가져오기 ===' -ForegroundColor Cyan
    Write-Host ''
    Show-GitStatus

    if (Test-RebaseInProgress) { Invoke-ConflictWorkflow; return }

    if (Test-WorkingChanges) {
        Write-Host ''
        Write-Host '현재 작업 폴더에 커밋하지 않은 변경사항이 있습니다.' -ForegroundColor Yellow
        if (-not (Confirm-Action '변경사항을 먼저 커밋하시겠습니까?')) {
            Write-Host ''
            Write-Host '[취소] 로컬 변경사항을 보호하기 위해 가져오지 않았습니다.' -ForegroundColor Yellow
            return
        }
        if (-not (Save-Commit)) { return }
        if (Test-WorkingChanges) {
            Write-Host '[중단] 남은 변경사항을 먼저 보관하거나 커밋한 뒤 가져오세요.' -ForegroundColor Yellow
            return
        }
    }

    Write-Host ''
    if (-not (Confirm-Action 'GitHub의 변경사항을 정말 가져오시겠습니까?')) {
        Write-Host '[취소] 가져오지 않았습니다.' -ForegroundColor Yellow
        return
    }
    if (-not (Test-Origin)) { return }

    $currentBranch = Get-CurrentBranch
    if ([string]::IsNullOrWhiteSpace($currentBranch)) {
        Write-Host ''
        Write-Host '[오류] 현재 브랜치를 확인할 수 없습니다 (리베이스 또는 분리된 HEAD 상태).' -ForegroundColor Red
        Write-Host '일반 가져오기 대신 [5] 강제동기화를 사용하시거나 충돌/리베이스를 먼저 완료하세요.' -ForegroundColor Yellow
        Write-Host ''
        if (Confirm-Action '로컬 변경사항을 포기하고 GitHub 최신본으로 100% 강제 동기화하시겠습니까?') {
            Invoke-ForcePullWorkflow
        }
        return
    }

    Write-Host ''
    Write-Host 'GitHub 변경사항을 가져오는 중입니다...' -ForegroundColor Cyan
    $fetchFirst = Invoke-GitCommand -Arguments @('fetch', 'origin', '--prune')
    if ($fetchFirst.ExitCode -ne 0) {
        Write-Host '[오류] GitHub에서 정보를 가져오지 못했습니다. 네트워크나 로그인을 확인하세요.' -ForegroundColor Red
        return
    }
    if (-not (Confirm-Upstream $currentBranch)) { return }
    $beforeHead = (& git rev-parse HEAD 2>$null).Trim()
    $pullResult = Invoke-GitCommand -Arguments @('pull', '--rebase') -ShowOutput
    if ($pullResult.ExitCode -ne 0) {
        Invoke-ConflictWorkflow
        return
    }
    $afterResult = Invoke-GitCommand -Arguments @('rev-parse', 'HEAD')
    if ($afterResult.ExitCode -ne 0) { throw '가져온 커밋을 확인하지 못했습니다.' }
    $afterHead = $afterResult.Output.Trim()

    Write-Host ''
    if ($beforeHead -eq $afterHead) {
        Write-Host '[안내] 원격(GitHub)에서 가져올 새로운 내용이 없습니다. (이미 최신 상태)' -ForegroundColor Yellow
    } else {
        Write-Host '[완료] 최신 변경사항을 성공적으로 가져왔습니다.' -ForegroundColor Green
        Write-Host ''
        Write-Host '새로 반영된 커밋 목록:' -ForegroundColor Cyan
        & git log --oneline "$beforeHead..$afterHead" | ForEach-Object { Write-Host "  + $_" -ForegroundColor Green }
    }
}

function Invoke-ConflictWorkflow {
    $gitDir = (& git rev-parse --git-dir 2>$null)
    $inRebase = $false
    if ($gitDir) {
        $inRebase = (Test-Path (Join-Path $gitDir 'rebase-merge')) -or (Test-Path (Join-Path $gitDir 'rebase-apply'))
    }

    if (-not $inRebase) {
        Write-Host '[오류] 가져오지 못했습니다.' -ForegroundColor Red
        Write-Host '리베이스 충돌은 아닙니다. 네트워크 또는 GitHub 로그인을 확인하세요.' -ForegroundColor Yellow
        Write-Host '로컬을 전부 포기하려면 메뉴 [5] 강제동기화를 쓰세요 (추적되지 않은 파일이 삭제됩니다).' -ForegroundColor DarkYellow
        return
    }

    Write-Host '--------------------------------------------------------' -ForegroundColor Yellow
    Write-Host '  [충돌] 같은 파일을 양쪽에서 고쳐서 자동 합치기에 실패했습니다.' -ForegroundColor Yellow
    Write-Host '  아래에서 고르면 됩니다. 강제 동기화는 필요 없습니다.' -ForegroundColor Cyan
    Write-Host '--------------------------------------------------------' -ForegroundColor Yellow
    Write-Host ''

    $stopSha = ''
    $msgFile = Join-Path $gitDir 'rebase-merge/message'
    $shaFile = Join-Path $gitDir 'rebase-merge/stopped-sha'
    if (Test-Path $shaFile) { $stopSha = (Get-Content $shaFile -ErrorAction SilentlyContinue | Select-Object -First 1) }
    if ($stopSha) {
        Write-Host "멈춘 커밋: $stopSha" -ForegroundColor Gray
        & git show --stat --oneline $stopSha 2>$null | Select-Object -First 12
        Write-Host ''
    }
    Write-Host '충돌 파일:' -ForegroundColor Yellow
    $conf = @(& git diff --name-only --diff-filter=U 2>$null)
    if ($conf.Count -eq 0) { Write-Host '  (없음 - 이미 해결됨)' } else { $conf | ForEach-Object { Write-Host "  $_" } }
    Write-Host ''
    Write-Host '  [1] GitHub(원격) 내용으로 덮고 계속하기' -ForegroundColor Green
    Write-Host '  [2] 이 커밋은 건너뛰기 (내 커밋 1개를 버림)' -ForegroundColor Yellow
    Write-Host '  [3] 리베이스 되돌리기 (가져오기 전 상태로)' -ForegroundColor Yellow
    Write-Host '  [4] 아무것도 하지 않고 나가기 (직접 해결)' -ForegroundColor Gray
    Write-Host ''
    $pick = (Read-Host '번호를 고르세요').Trim()

    switch ($pick) {
        '1' {
            foreach ($f in $conf) {
                & git checkout --ours -- $f 2>$null
                & git add -- $f 2>$null
            }
            $left = @(& git diff --name-only --diff-filter=U 2>$null)
            if ($left.Count -gt 0) {
                Write-Host '[중단] 아직 해결되지 않은 파일이 있습니다:' -ForegroundColor Red
                $left | ForEach-Object { Write-Host "  $_" }
                return
            }
            & git -c core.editor=true rebase --continue
            if ($LASTEXITCODE -eq 0) { Write-Host '[완료] 이어서 가져왔습니다.' -ForegroundColor Green }
            else { Write-Host '[중단] 리베이스가 완료되지 않았습니다. 상태를 확인하거나 [1] 가져오기에서 처리하세요.' -ForegroundColor Yellow }
        }
        '2' {
            & git rebase --skip
            if ($LASTEXITCODE -eq 0) { Write-Host '[완료] 해당 커밋을 건너뛰었습니다.' -ForegroundColor Green }
            else { Write-Host '[중단] 리베이스가 완료되지 않았습니다. 상태를 확인하거나 [1] 가져오기에서 처리하세요.' -ForegroundColor Yellow }
        }
        '3' {
            $orig = (& git rev-parse --short ORIG_HEAD 2>$null)
            Write-Host "되돌릴 위치(ORIG_HEAD) = $orig" -ForegroundColor Cyan
            if (Confirm-Action '이 위치로 되돌립니다. 진행할까요?') {
                & git rebase --abort
                if ($LASTEXITCODE -ne 0) { throw '리베이스를 되돌리지 못했습니다.' }
                Write-Host '[완료] 가져오기 전 상태로 되돌렸습니다.' -ForegroundColor Green
            } else { Write-Host '[취소] 그대로 두었습니다.' -ForegroundColor Yellow }
        }
        default {
            Write-Host '[대기] 리베이스가 진행 중인 상태로 남았습니다.' -ForegroundColor Gray
            Write-Host '직접 해결한 뒤 git add <파일> 후 git rebase --continue 를 실행하세요.' -ForegroundColor Gray
        }
    }
    Write-Host ''
    & git status --short --branch
}

function Invoke-ForcePullWorkflow {
    # Clear-Host
    Write-Host ''
    Write-Host '=== 백업 후 GitHub 원격으로 강제 동기화 ===' -ForegroundColor Red
    Write-Host ''
    Write-Host '이 기능은 현재 컴퓨터(로컬)의 변경사항을 모두 포기하고,' -ForegroundColor Yellow
    Write-Host 'GitHub 원격 저장소의 최신 상태 그대로 100% 강제 일치시킵니다.' -ForegroundColor Yellow
    Write-Host '사무실에서 작업한 최신 내용을 집에서 깨끗하게 그대로 가져올 때 사용합니다.' -ForegroundColor Cyan
    Write-Host ''
    Write-Host '※ 커밋된 상태는 backup 브랜치에 보관됩니다.' -ForegroundColor DarkGray
    Write-Host '※ 커밋하지 않은 새 파일은 브랜치에 들어가지 않으므로, 아래에서' -ForegroundColor DarkGray
    Write-Host '   수정 중인 파일과 함께 저장소 밖에 복사·검증한 뒤 진행합니다.' -ForegroundColor DarkGray
    Write-Host ''

    if (-not (Confirm-Action '정말로 현재 로컬 변경사항을 모두 포기하고 GitHub 최신본으로 100% 덮어쓰시겠습니까?')) {
        Write-Host '[취소] 강제 동기화를 취소했습니다.' -ForegroundColor Yellow
        return
    }
    if (-not (Test-Origin)) { return }

    Write-Host ''
    Write-Host 'GitHub 최신 브랜치 목록을 갱신하는 중...' -ForegroundColor Cyan
    $fetchResult = Invoke-GitCommand -Arguments @('fetch', 'origin', '--prune') -ShowOutput
    if ($fetchResult.ExitCode -ne 0) {
        Write-Host '[오류] GitHub에서 정보를 가져오지 못했습니다. 네트워크나 로그인을 확인하세요.' -ForegroundColor Red
        return
    }

    $branchResult = Invoke-GitCommand -Arguments @('for-each-ref', '--format=%(refname:strip=3)', 'refs/remotes/origin')
    if ($branchResult.ExitCode -ne 0) { throw '원격 브랜치를 확인하지 못했습니다.' }
    $remoteBranches = @($branchResult.Output -split '\r?\n' | Where-Object { $_ -and $_ -ne 'HEAD' })
    if ($remoteBranches.Count -eq 0) { throw '가져올 원격 브랜치가 없습니다.' }
    $currentBranch = Get-CurrentBranch

    Write-Host ''
    Write-Host '가져올 GitHub 원격 브랜치를 선택하세요:' -ForegroundColor Cyan
    for ($i = 0; $i -lt $remoteBranches.Count; $i++) {
        $bName = $remoteBranches[$i]
        $mark = if ($bName -eq $currentBranch) { '  [현재]' } else { '' }
        Write-Host ('  [{0}] {1}{2}' -f ($i + 1), $bName, $mark)
    }
    Write-Host ''
    Write-Host '  [0] 취소'
    Write-Host ''

    $defaultIndex = [array]::IndexOf($remoteBranches, $currentBranch) + 1
    if ($defaultIndex -le 0) { $defaultIndex = [array]::IndexOf($remoteBranches, $DefaultRemoteBranch) + 1 }
    if ($defaultIndex -le 0) { $defaultIndex = 1 }
    $bChoiceText = (Read-Host "동기화할 브랜치 번호를 선택하세요 [기본: $defaultIndex]").Trim()
    $bChoice = 0
    if ([string]::IsNullOrWhiteSpace($bChoiceText)) {
        $bChoice = $defaultIndex
    } elseif (-not [int]::TryParse($bChoiceText, [ref]$bChoice) -or $bChoice -lt 0 -or $bChoice -gt $remoteBranches.Count) {
        Write-Host '[취소] 올바른 번호가 아닙니다.' -ForegroundColor Yellow
        return
    }
    if ($bChoice -eq 0) {
        Write-Host '[취소] 동기화하지 않았습니다.' -ForegroundColor Yellow
        return
    }

    $selectedRemoteBranch = $remoteBranches[$bChoice - 1]

    $targetRef = "refs/remotes/origin/$selectedRemoteBranch"
    $verify = Invoke-GitCommand -Arguments @('rev-parse', '--verify', ($targetRef + '^{commit}'))
    if ($verify.ExitCode -ne 0) { throw '선택한 원격 브랜치를 확인하지 못했습니다.' }
    $targetCommit = $verify.Output.Trim()
    $backupDir = New-WorkingBackup -TargetRef $targetCommit
    $discardBackup = 'backup/local-discarded-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
    $result = Invoke-GitCommand -Arguments @('branch', $discardBackup, 'HEAD')
    if ($result.ExitCode -ne 0) { throw '백업 브랜치를 만들지 못해 동기화를 중단했습니다.' }
    Write-Host "[백업 브랜치] $discardBackup" -ForegroundColor DarkGray
    Write-Host "[파일 백업] $backupDir" -ForegroundColor DarkGray
    if (Test-RebaseInProgress) {
        $result = Invoke-GitCommand -Arguments @('rebase', '--quit')
        if ($result.ExitCode -ne 0) { throw '리베이스 상태 정리에 실패했습니다.' }
    }
    # Detach before resetting the selected branch so the previous branch keeps its commits.
    $result = Invoke-GitCommand -Arguments @('checkout', '--detach', '--force', $targetCommit) -ShowOutput
    if ($result.ExitCode -ne 0) { throw '파일 동기화에 실패했습니다. 백업을 보존하고 중단합니다.' }
    $result = Invoke-GitCommand -Arguments @('checkout', '-B', $selectedRemoteBranch, $targetCommit) -ShowOutput
    if ($result.ExitCode -ne 0) { throw '브랜치 전환에 실패했습니다. 백업을 보존하고 중단합니다.' }
    $result = Invoke-GitCommand -Arguments @('branch', '--set-upstream-to', "origin/$selectedRemoteBranch", $selectedRemoteBranch)
    if ($result.ExitCode -ne 0) { throw '원격 연결 설정에 실패했습니다. 백업을 보존하고 중단합니다.' }
    # Ignored runtime/config/backup files are preserved; never use clean -x.
    $result = Invoke-GitCommand -Arguments @('clean', '-fd') -ShowOutput
    if ($result.ExitCode -ne 0) { throw '새 파일 정리에 실패했습니다. 백업을 보존하고 중단합니다.' }

    Write-Host ''
    Write-Host "========================================================" -ForegroundColor Green
    Write-Host " [성공] GitHub origin/$selectedRemoteBranch 상태로 100% 강제 일치 완료!" -ForegroundColor Green
    Write-Host "========================================================" -ForegroundColor Green
    Write-Host "현재 브랜치: $selectedRemoteBranch" -ForegroundColor Cyan
    Write-Host "이제 최신 상태에서 바로 작업하시면 됩니다." -ForegroundColor Cyan
}

function Invoke-CommitWorkflow {
    Write-Host ''
    Write-Host '=== 변경사항 자동 선별 후 커밋 ===' -ForegroundColor Cyan
    Show-GitStatus
    [void](Save-Commit)
}

function Invoke-PushWorkflow {
    # Clear-Host
    Write-Host ''
    Write-Host '=== 현재 커밋 GitHub에 올리기 ===' -ForegroundColor Cyan
    Write-Host ''
    Show-GitStatus

    if (Test-WorkingChanges) {
        Write-Host ''
        Write-Host '현재 작업 폴더에 커밋하지 않은 변경사항이 있습니다.' -ForegroundColor Yellow
        if (Confirm-Action '변경사항을 먼저 커밋하시겠습니까?') {
            if (-not (Save-Commit)) { return }
        } else {
            Write-Host '주의: 커밋하지 않은 변경사항은 GitHub에 올라가지 않습니다.' -ForegroundColor Yellow
        }
    }

    $branch = Get-CurrentBranch
    if ([string]::IsNullOrWhiteSpace($branch)) {
        Write-Host '[오류] 현재 브랜치를 확인할 수 없습니다 (리베이스 또는 분리된 HEAD 상태).' -ForegroundColor Red
        return
    }

    if (-not (Test-Origin)) { return }
    $fetchResult = Invoke-GitCommand -Arguments @('fetch', 'origin', '--prune') -ShowOutput
    if ($fetchResult.ExitCode -ne 0) { throw '원격 상태를 확인하지 못해 올리기를 중단했습니다.' }

    # 원격(origin) 대비 올라갈 커밋 목록 및 파일 변경 미리보기
    $upstream = "origin/$branch"
    $hasUpstream = (& git rev-parse --verify $upstream 2>$null)
    if ($hasUpstream) {
        $aheadCountRaw = (& git rev-list --count "$upstream..HEAD" 2>$null)
        $aheadCount = 0
        if ([int]::TryParse($aheadCountRaw, [ref]$aheadCount) -and $aheadCount -gt 0) {
            Write-Host ''
            Write-Host "GitHub에 올라갈 커밋 ($($aheadCount)개):" -ForegroundColor Cyan
            & git log -n 10 --pretty=format:'  * %h  %cd  %s (%an)' --date=format:'%m-%d %H:%M' "$upstream..HEAD" | ForEach-Object { Write-Host $_ -ForegroundColor Green }
            if ($aheadCount -gt 10) {
                Write-Host "    ... 외 $($aheadCount - 10)개 커밋" -ForegroundColor DarkGray
            }
            Write-Host ''
            Write-Host '올라갈 파일 변경 요약:' -ForegroundColor Cyan
            & git diff --stat "$upstream..HEAD" | ForEach-Object { Write-Host "  $_" -ForegroundColor DarkCyan }
        } else {
            Write-Host ''
            Write-Host '[안내] 원격(GitHub)과 비교 시 새로 올라갈 커밋이 없습니다.' -ForegroundColor Yellow
        }
    } else {
        Write-Host ''
        Write-Host "[안내] GitHub 원격에 아직 '$branch' 브랜치가 없습니다. 새 브랜치로 올라갑니다." -ForegroundColor Cyan
    }

    Write-Host ''
    if (-not (Confirm-Action '현재 커밋을 GitHub에 정말 올리시겠습니까?')) {
        Write-Host '[취소] GitHub에 올리지 않았습니다.' -ForegroundColor Yellow
        return
    }
    if (-not (Test-Origin)) { return }

    Write-Host ''
    Write-Host 'GitHub에 올리는 중입니다...' -ForegroundColor Cyan
    $pushResult = Invoke-GitCommand -Arguments @('push', '-u', 'origin', "HEAD:refs/heads/$branch") -ShowOutput
    $pushText = $pushResult.Output + $pushResult.ErrorOutput

    if ($pushResult.ExitCode -ne 0) {
        Write-Host ''
        Write-Host '[오류] GitHub에 올리지 못했습니다.' -ForegroundColor Red
        Write-Host $pushText -ForegroundColor DarkGray
        Write-Host ''

        $isRejected = $pushText -match 'rejected|fetch first|non-fast-forward'
        if ($isRejected) {
            Write-Host '--------------------------------------------------------' -ForegroundColor Yellow
            Write-Host '  [원인] GitHub 원격에 다른 변경사항이 있어 일반 푸시가 거부되었습니다.' -ForegroundColor Yellow
            Write-Host '--------------------------------------------------------' -ForegroundColor Yellow
            Write-Host ''
            Write-Host '  [1] [추천] 새 브랜치로 깔끔하게 올리기 (충돌 없이 안전 보존)' -ForegroundColor Green
            Write-Host '  [2] 원격에 강제로 덮어쓰기 (force push - 주의: 원격 내용 덮어씀)' -ForegroundColor Red
            Write-Host '  [0] 취소'
            Write-Host ''
            $pushChoice = (Read-Host '해결 방법을 선택하세요 [0-2]').Trim()
            if ($pushChoice -eq '1') {
                $suggestedBranch = 'work-' + (Get-Date -Format 'yyyyMMdd-HHmmss')
                $newBranchInput = (Read-Host "새 브랜치 이름을 입력하세요 (기본값: $suggestedBranch)").Trim()
                $targetBranch = if ([string]::IsNullOrWhiteSpace($newBranchInput)) { $suggestedBranch } else { $newBranchInput }
                Write-Host ''
                Write-Host "새 브랜치 '$targetBranch' 생성 및 GitHub 푸시 중..." -ForegroundColor Cyan
                $checkoutResult = Invoke-GitCommand -Arguments @('checkout', '-b', $targetBranch) -ShowOutput
                if ($checkoutResult.ExitCode -eq 0) {
                    $newPush = Invoke-GitCommand -Arguments @('push', '-u', 'origin', $targetBranch) -ShowOutput
                    if ($newPush.ExitCode -eq 0) {
                        Write-Host ''
                        Write-Host "========================================================" -ForegroundColor Green
                        Write-Host " [성공] 새 브랜치 '$targetBranch'로 안전하게 올렸습니다!" -ForegroundColor Green
                        Write-Host "========================================================" -ForegroundColor Green
                        Write-Host '[안내] 집이나 다른 PC에서는 이 브랜치를 선택하여 작업하시면 됩니다.' -ForegroundColor Cyan
                        return
                    }
                }
                Write-Host '[오류] 새 브랜치 푸시에 실패했습니다.' -ForegroundColor Red
                return
            } elseif ($pushChoice -eq '2') {
                if (Confirm-Action '정말로 원격 저장소를 로컬 상태로 강제 덮어쓰시겠습니까?') {
                    Write-Host '원격에 강제 푸시 중...' -ForegroundColor Yellow
                    $forcedPush = Invoke-GitCommand -Arguments @('push', '--force-with-lease', 'origin', $branch) -ShowOutput
                    if ($forcedPush.ExitCode -eq 0) {
                        Write-Host '[완료] 원격 저장소에 강제로 반영되었습니다.' -ForegroundColor Green
                        return
                    }
                }
            }
        }
        return
    }

    Write-Host ''
    if ($pushText -match 'Everything up-to-date') {
        Write-Host '[안내] 원격(GitHub)과 로컬이 이미 완전히 같습니다. (새로 올라간 커밋 없음)' -ForegroundColor Yellow
    } else {
        Write-Host '[완료] GitHub에 성공적으로 올렸습니다.' -ForegroundColor Green
    }
}

function Get-RecentCommits([int]$Count = 10) {
    $lines = @(& git log -n $Count --date=format:'%Y-%m-%d %H:%M' --pretty=format:'%H%x09%h%x09%ad%x09%s')
    if ($LASTEXITCODE -ne 0) { throw '최근 커밋 목록을 불러오지 못했습니다.' }

    $commits = @()
    foreach ($line in $lines) {
        $parts = $line -split "`t", 4
        if ($parts.Count -lt 4) { continue }
        $commits += [PSCustomObject]@{
            FullHash = $parts[0]
            ShortHash = $parts[1]
            Date = $parts[2]
            Subject = $parts[3]
        }
    }
    return $commits
}

function Invoke-SyntaxCheck([string[]]$Files) {
    # EMERGENCY-ROLLBACK: 되돌린 코드가 문법 오류면 서버가 안 뜨므로, 복원 직후 검사하고 실패하면 원상복구한다.
    $node = Join-Path $PSScriptRoot 'runtime\node\node.exe'
    if (-not (Test-Path $node)) {
        $found = Get-Command node -ErrorAction SilentlyContinue
        if (-not $found) { return @() }
        $node = $found.Source
    }
    $bad = @()
    foreach ($file in $Files) {
        $full = Join-Path $PSScriptRoot $file
        if (-not (Test-Path $full)) { continue }
        & $node --check $full 2>&1 | Out-Null
        if ($LASTEXITCODE -ne 0) { $bad += $file }
    }
    return $bad
}

function Invoke-RestoreTree([string]$TreeIsh) {
    # EMERGENCY-ROLLBACK: git restore 에는 --remove 옵션이 없다(git 2.51에서 exit=129).
    # 추가된 파일까지 지우고 그 시점 상태로 맞추려면 read-tree -u --reset 을 써야 한다.
    # 복원 도구 자체(git-sync.*)는 현재 버전을 유지해야 다음 복원/되돌리기도 계속 쓸 수 있다.
    $keep = @()
    foreach ($path in @('git-sync.bat', 'git-sync.ps1')) {
        $full = Join-Path $PSScriptRoot $path
        if (Test-Path $full) { $keep += [pscustomobject]@{ Path = $path; Bytes = [System.IO.File]::ReadAllBytes($full) } }
    }

    & git read-tree -u --reset $TreeIsh
    if ($LASTEXITCODE -ne 0) { return $false }

    foreach ($item in $keep) {
        [System.IO.File]::WriteAllBytes((Join-Path $PSScriptRoot $item.Path), $item.Bytes)
    }
    # RB-TEST: git add -A 를 하면 사용자가 만든 미추적 파일(진단용 등)이 스테이징되어
    # 문법 검사 대상에 끌려들어와 멀정한 롤백을 중단시킨다. read-tree 가 이미 인덱스를 맞추므로 불필요.
    return $true
}

function Invoke-QuickRollback([int]$Index = 0) {
    # EMERGENCY-ROLLBACK: 서버가 안 뜰 때 git-sync.bat -rollback 한 줄로 최근 커밋 10개 중 하나로 되돌린다.
    # 커밋을 강요하지 않고(작업 변경사항이 있어도 진행), 추가된 파일도 함께 제거하며, 문법 검사까지 한다.
    Write-Host ''
    Write-Host '=== 비상 롤백 (서버가 안 뜰 때) ===' -ForegroundColor Cyan
    Write-Host ''
    $commits = @(Get-RecentCommits -Count 10)
    if ($commits.Count -eq 0) { Write-Host '[오류] 복원할 커밋이 없습니다.' -ForegroundColor Red; return }

    $currentHead = (& git rev-parse HEAD).Trim()
    # RB-TEST: PowerShell 변수명은 대소문자를 구분하지 않으므로 루프 변수를 $index 로 쓰면
    # 파라미터 $Index 가 덮어써져 -Index 2 같은 직접 지정이 무시된다(항상 마지막 번호가 선택됨).
    for ($i = 0; $i -lt $commits.Count; $i++) {
        $commit = $commits[$i]
        $marker = if ($commit.FullHash -eq $currentHead) { '  [현재]' } else { '' }
        Write-Host ('  [{0}] {1}  {2}  {3}{4}' -f ($i + 1), $commit.ShortHash, $commit.Date, $commit.Subject, $marker)
    }
    Write-Host ''

    if ($Index -le 0) {
        # 입력이 없거나(비대화 실행) 잘못된 값이면 '바로 이전 커밋'을 기본으로 삼는다. [1]은 현재 상태라 의미가 없다.
        $choiceText = ''
        try { $choiceText = [string](Read-Host '되돌릴 커밋 번호 [기본: 2 = 바로 이전 커밋]') } catch { $choiceText = '' }
        $choiceText = $choiceText.Trim()
        if ([string]::IsNullOrWhiteSpace($choiceText)) { $Index = 2 }
        else { [void][int]::TryParse($choiceText, [ref]$Index) }
    }
    if ($Index -le 0 -or $Index -gt $commits.Count) {
        Write-Host '[취소] 올바른 번호가 아닙니다.' -ForegroundColor Yellow
        return
    }

    $selected = $commits[$Index - 1]
    if ($selected.FullHash -eq $currentHead) {
        Write-Host '[안내] 선택한 커밋이 이미 현재 상태입니다.' -ForegroundColor Yellow
        return
    }

    Write-Host "선택: $($selected.ShortHash)  $($selected.Date)  $($selected.Subject)" -ForegroundColor Cyan
    Write-Host '바뀔 파일:' -ForegroundColor DarkGray
    & git diff --stat $selected.FullHash HEAD

    if (-not (Confirm-Action '이 커밋 상태로 되돌리시겠습니까?')) {
        Write-Host '[취소] 되돌리지 않았습니다.' -ForegroundColor Yellow
        return
    }

    $backupBranch = 'backup/emergency-rollback-' + (Get-Date -Format 'yyyyMMdd-HHmmss')
    & git branch $backupBranch $currentHead
    if ($LASTEXITCODE -ne 0) {
        Write-Host '[오류] 백업 브랜치를 만들지 못해 중단했습니다.' -ForegroundColor Red
        return
    }
    Write-Host "[백업] 되돌리기 전 상태: $backupBranch" -ForegroundColor Green

    if (-not (Invoke-RestoreTree -TreeIsh $selected.FullHash)) {
        Write-Host '[오류] 파일을 되돌리지 못했습니다.' -ForegroundColor Red
        Write-Host "되돌리기 전 상태는 $backupBranch 에 남아 있습니다." -ForegroundColor Yellow
        return
    }

    $restored = @(& git diff --cached --name-only)
    $checked = @($restored | Where-Object { $_ -match '\.(js|mjs|cjs)$' })
    if ($checked.Count -gt 0) {
        Write-Host "[검사] 되돌린 JS 파일 $($checked.Count)개 문법 확인 중..." -ForegroundColor DarkGray
        $bad = @(Invoke-SyntaxCheck -Files $checked)
        if ($bad.Count -gt 0) {
            Write-Host '[실패] 문법 오류가 있는 커밋입니다. 되돌리기를 취소하고 원래 상태로 복구합니다.' -ForegroundColor Red
            foreach ($file in $bad) { Write-Host "   - $file" -ForegroundColor Red }
            [void](Invoke-RestoreTree -TreeIsh $currentHead)
            Write-Host "[복구] 원래 상태로 돌아왔습니다. 백업 브랜치: $backupBranch" -ForegroundColor Yellow
            return
        }
        Write-Host '[통과] 문법 오류 없음' -ForegroundColor Green
    }

    & git diff --cached --quiet
    if ($LASTEXITCODE -eq 0) {
        Write-Host '[안내] 파일 상태가 이미 같아 새 커밋을 만들지 않았습니다.' -ForegroundColor Yellow
        return
    }

    & git commit -m "비상 롤백: $($selected.ShortHash) $($selected.Subject)"
    if ($LASTEXITCODE -ne 0) {
        Write-Host '[오류] 파일은 되돌렸지만 커밋을 만들지 못했습니다.' -ForegroundColor Red
        Write-Host "되돌리기 전 상태는 $backupBranch 에 남아 있습니다." -ForegroundColor Yellow
        return
    }

    Write-Host ''
    Write-Host "[완료] $($selected.ShortHash) 시점으로 되돌렸습니다." -ForegroundColor Green
    Write-Host "[백업] 되돌리기 전 상태: $backupBranch" -ForegroundColor Green
    Write-Host '[안내] 이제 start-glasses.cmd 로 PC 브리지를 다시 켜 보세요.' -ForegroundColor Cyan
}

function Invoke-RestoreWorkflow {
    # Clear-Host
    Write-Host ''
    Write-Host '=== 최근 커밋 목록 및 안전 롤백(복원) ===' -ForegroundColor Cyan
    Write-Host ''
    Write-Host '최근 커밋 목록을 확인하고 원하는 커밋 시점의 파일 상태로 안전하게 롤백(복원)합니다.'
    Write-Host '커밋 목록만 확인하려면 0번(취소)을 누르면 되며, 롤백 시 기존 기록 보존과 함께 백업 브랜치가 자동 생성됩니다.' -ForegroundColor DarkGray
    Write-Host ''

    $commits = @(Get-RecentCommits -Count 10)
    if ($commits.Count -eq 0) {
        Write-Host '[오류] 복원할 커밋이 없습니다.' -ForegroundColor Red
        return
    }

    $currentHead = (& git rev-parse HEAD).Trim()
    for ($index = 0; $index -lt $commits.Count; $index++) {
        $commit = $commits[$index]
        $marker = if ($commit.FullHash -eq $currentHead) { '  [현재]' } else { '' }
        Write-Host ('  [{0}] {1}  {2}  {3}{4}' -f ($index + 1), $commit.ShortHash, $commit.Date, $commit.Subject, $marker)
    }
    Write-Host ''
    Write-Host '  [0] 취소'
    Write-Host ''

    $choiceText = (Read-Host "롤백(복원)할 커밋 번호를 선택하세요 [0-$($commits.Count)]").Trim()
    $choice = 0
    if (-not [int]::TryParse($choiceText, [ref]$choice) -or $choice -lt 0 -or $choice -gt $commits.Count) {
        Write-Host '[취소] 올바른 번호가 아닙니다.' -ForegroundColor Yellow
        return
    }
    if ($choice -eq 0) {
        Write-Host '[취소] 복원하지 않았습니다.' -ForegroundColor Yellow
        return
    }

    $selected = $commits[$choice - 1]
    if ($selected.FullHash -eq $currentHead) {
        Write-Host '[안내] 선택한 커밋이 이미 현재 상태입니다.' -ForegroundColor Yellow
        return
    }

    Write-Host ''
    Write-Host "선택한 커밋: $($selected.ShortHash)  $($selected.Date)  $($selected.Subject)" -ForegroundColor Cyan
    Write-Host ''
    Write-Host '현재 상태와 선택한 커밋의 파일 차이:' -ForegroundColor DarkGray
    & git diff --stat $selected.FullHash HEAD
    if ($LASTEXITCODE -ne 0) { throw '복원 차이를 확인하지 못했습니다.' }

    if (Test-WorkingChanges) {
        Write-Host ''
        Write-Host '현재 작업 폴더에 커밋하지 않은 변경사항이 있습니다.' -ForegroundColor Yellow
        Write-Host '변경사항을 먼저 커밋해야 안전하게 복원할 수 있습니다.' -ForegroundColor Yellow
        if (-not (Confirm-Action '현재 변경사항을 먼저 커밋하시겠습니까?')) {
            Write-Host '[취소] 로컬 변경사항을 보호하기 위해 복원하지 않았습니다.' -ForegroundColor Yellow
            return
        }
        if (-not (Save-Commit)) { return }
        if (Test-WorkingChanges) {
            Write-Host '[중단] 남은 변경사항을 먼저 보관하거나 커밋한 뒤 복원하세요.' -ForegroundColor Yellow
            return
        }
        $currentHead = (& git rev-parse HEAD).Trim()
    }

    Write-Host ''
    Write-Host '롤백(복원)하면 현재 브랜치의 파일들이 선택한 시점의 내용으로 변경됩니다.' -ForegroundColor Yellow
    if (-not (Confirm-Action "정말 $($selected.ShortHash) 상태로 롤백(복원)하시겠습니까?")) {
        Write-Host '[취소] 복원하지 않았습니다.' -ForegroundColor Yellow
        return
    }

    $backupBranch = 'backup/before-restore-' + (Get-Date -Format 'yyyyMMdd-HHmmss')
    & git branch $backupBranch $currentHead
    if ($LASTEXITCODE -ne 0) {
        Write-Host '[오류] 복원 전 백업 브랜치를 만들지 못해 복원을 중단했습니다.' -ForegroundColor Red
        return
    }
    Write-Host "[백업] 현재 상태를 $backupBranch 브랜치에 보관했습니다." -ForegroundColor Green

    # 복원 도구 자체는 현재 버전을 유지해야 다음 복원/되돌리기도 계속 사용할 수 있다.
    if (-not (Invoke-RestoreTree -TreeIsh $selected.FullHash)) {
        Write-Host '[오류] 선택한 커밋의 파일을 복원하지 못했습니다.' -ForegroundColor Red
        Write-Host "복원 전 상태는 $backupBranch 브랜치에 남아 있습니다." -ForegroundColor Yellow
        return
    }

    & git diff --cached --quiet
    if ($LASTEXITCODE -eq 0) {
        Write-Host '[안내] 선택한 커밋과 현재 파일 상태가 같아 새 커밋을 만들지 않았습니다.' -ForegroundColor Yellow
        return
    }

    $restoreMessage = "복원: $($selected.ShortHash) $($selected.Subject)"
    & git commit -m $restoreMessage
    if ($LASTEXITCODE -ne 0) {
        Write-Host '[오류] 파일은 복원되었지만 복원 커밋을 만들지 못했습니다.' -ForegroundColor Red
        Write-Host "복원 전 상태는 $backupBranch 브랜치에 남아 있습니다." -ForegroundColor Yellow
        return
    }

    Write-Host ''
    Write-Host "[완료] $($selected.ShortHash) 시점의 파일 상태로 안전하게 롤백(복원)했습니다." -ForegroundColor Green
    Write-Host "[백업] 복원 전 상태: $backupBranch" -ForegroundColor Green
    Write-Host '[안내] 확인 후 메뉴의 올리기를 실행하면 복원 커밋을 GitHub에 반영할 수 있습니다.' -ForegroundColor Cyan
}

if ($FunctionsOnly) { return }

if (-not (Test-GitReady)) {
    Wait-ForMenu
    exit 1
}

$directRollback = [bool]$Rollback
while ($true) {
    # Clear-Host
    if ($directRollback) {
        # EMERGENCY-ROLLBACK: git-sync.bat -rollback [번호] 로 메뉴 없이 바로 되돌린다.
        $directRollback = $false
        try { Invoke-QuickRollback -Index $CommitIndex } catch { Write-Host "[오류] $($_.Exception.Message)" -ForegroundColor Red }
        Wait-ForMenu
        # RB-TEST: 비상 롤백은 목적을 다했으므로 메뉴로 돌아가지 않고 끝낸다.
        # (돌아가면 입력이 없는 환경에서 메뉴를 무한 반복하며 멈춘 것처럼 보인다.)
        break
    }
    Write-Host ''
    $branch = Get-CurrentBranch
    if ([string]::IsNullOrWhiteSpace($branch)) { $branch = '(확인 불가/리베이스 중)' }

    Write-Host '========================================================' -ForegroundColor DarkCyan
    Write-Host '        MaMa-AI (스마트앱) - GitHub 동기화' -ForegroundColor Cyan
    Write-Host '========================================================' -ForegroundColor DarkCyan
    Write-Host ''
    Write-Host "  현재 폴더   : $PWD"
    Write-Host "  현재 브랜치 : $branch"
    Write-Host "  공유 저장소 : $RepoUrl" -ForegroundColor DarkGray
    Write-Host ''
    Write-Host '--------------------------------------------------------' -ForegroundColor DarkGray
    Write-Host ''
    Write-Host '  [1] 가져오기      GitHub  ->  이 컴퓨터 (일반 동기화)'
    Write-Host '  [2] 커밋          자동 선별 → 변경사항 확인 → 저장'
    Write-Host '  [3] 올리기        이 컴퓨터  ->  GitHub (거부 시 새 브랜치 추천)'
    Write-Host '  [4] 롤백(복원)    최근 커밋 목록 확인 및 원하는 커밋으로 안전 롤백'
    Write-Host '  [5] 강제동기화    현재 파일을 백업한 뒤 GitHub 상태로 전환'
    Write-Host '  [6] 종료'
    Write-Host ''
    Write-Host '  (서버가 안 뜰 때: git-sync.bat -rollback  또는  -rollback 2 처럼 번호를 바로 지정)' -ForegroundColor DarkGray
    Write-Host ''
    Write-Host '========================================================' -ForegroundColor DarkCyan
    Write-Host ''

    $rawSel = Read-Host '실행할 번호를 선택하세요 [1-6]'
    $selection = if ($rawSel) { $rawSel.Trim() } else { '' }
    try {
        switch ($selection) {
            '1' { Invoke-PullWorkflow; Wait-ForMenu }
            '2' { Invoke-CommitWorkflow; Wait-ForMenu }
            '3' { Invoke-PushWorkflow; Wait-ForMenu }
            '4' { Invoke-RestoreWorkflow; Wait-ForMenu }
            '5' { Invoke-ForcePullWorkflow; Wait-ForMenu }
            '6' { exit 0 }
            default {
                Write-Host '1부터 6까지의 번호를 입력하세요.' -ForegroundColor Yellow
                Start-Sleep -Seconds 1
            }
        }
    } catch {
        Write-Host ''
        Write-Host "[오류] $($_.Exception.Message)" -ForegroundColor Red
        Wait-ForMenu
    }
}
