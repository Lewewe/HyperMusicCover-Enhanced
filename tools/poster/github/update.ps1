# Re-renders the README preview GIFs. The footer is the latest git tag, so after a release
# tag this is the only step: run it, then commit docs/images/previews/poster-*.webp (bi is the bilingual one for the Xposed-Modules-Repo README).
# The clips go in tools/poster/github/src/ (not committed): outer.mp4, main.mp4, tablet.mp4.
$ErrorActionPreference = 'Stop'
foreach ($lang in 'en', 'zh', 'bi') {
  & powershell -NoProfile -File (Join-Path $PSScriptRoot '..\render.ps1') (Join-Path $PSScriptRoot "$lang.json")
  if ($LASTEXITCODE) { throw "render failed for $lang" }
  Copy-Item (Join-Path $PSScriptRoot "out\poster-$lang.webp") (Join-Path $PSScriptRoot "..\..\..\docs\images\previews\poster-$lang.webp") -Force
}
