param(
    [string]$PublicRemoteUrl = "https://github.com/tswixx/Roamy.git",
    [switch]$PushToPublicRepo
)

$ErrorActionPreference = "Stop"

Write-Host "==> Building clean orphan branch 'public-readme' containing ONLY README.md..." -ForegroundColor Cyan

if (-not (Test-Path -LiteralPath "README.md")) {
    throw "README.md not found in current directory."
}

$blobSha = (git hash-object -w README.md).Trim()
$tempIndex = Join-Path ([System.IO.Path]::GetTempPath()) ("relax_public_idx_" + [Guid]::NewGuid().ToString("N"))

try {
    $prevIndex = $env:GIT_INDEX_FILE
    $env:GIT_INDEX_FILE = $tempIndex
    git update-index --add --cacheinfo "100644,$blobSha,README.md"
    $treeSha = (git write-tree).Trim()
} finally {
    if ($null -eq $prevIndex) {
        Remove-Item Env:GIT_INDEX_FILE -ErrorAction SilentlyContinue
    } else {
        $env:GIT_INDEX_FILE = $prevIndex
    }
    if (Test-Path -LiteralPath $tempIndex) {
        Remove-Item -LiteralPath $tempIndex -Force -ErrorAction SilentlyContinue
    }
}

$commitSha = (git commit-tree $treeSha -m "Publish user-facing README").Trim()
git update-ref refs/heads/public-readme $commitSha

Write-Host "==> Created 'public-readme' ($commitSha) with files:" -ForegroundColor Green
git ls-tree -r --name-only public-readme

if ($PushToPublicRepo) {
    Write-Host "==> Force-pushing README-only branch to $PublicRemoteUrl (main)..." -ForegroundColor Yellow
    git push $PublicRemoteUrl refs/heads/public-readme:refs/heads/main --force
    Write-Host "==> Done! Public repo now exposes ONLY README.md, Releases, and Release Notes." -ForegroundColor Green
} else {
    Write-Host ""
    Write-Host "Local branch 'public-readme' is ready (your local source code is untouched)." -ForegroundColor Green
    Write-Host "To publish ONLY README.md to your public GitHub repo, run:" -ForegroundColor Cyan
    Write-Host "  .\publish-public-readme.ps1 -PushToPublicRepo" -ForegroundColor White
}
