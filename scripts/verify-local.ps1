param(
    [string]$RdiRoot = 'E:\INSTALADORES2\IBM_Rational_Developer_for_i_9.9\IBM Rational Developer for i'
)

$ErrorActionPreference = 'Stop'
$workspace = Split-Path -Parent $PSScriptRoot
$plugins = Join-Path $RdiRoot 'plugins'
$out = Join-Path $workspace '.compile-check\classes'
$javac = Join-Path $RdiRoot 'jdk\bin\javac.exe'
if (!(Test-Path $javac)) {
  $javac = 'javac'
}
New-Item -ItemType Directory -Force -Path $out | Out-Null

function Add-LatestJar([string[]]$Patterns) {
    $result = @()
    foreach ($pattern in $Patterns) {
        $jar = Get-ChildItem -Path $plugins -Filter $pattern -File -ErrorAction SilentlyContinue | Sort-Object Name | Select-Object -Last 1
        if ($jar) { $result += $jar.FullName } else { Write-Warning "No se encontró $pattern" }
    }
    return $result
}

$jars = @()
$jars += Add-LatestJar @(
  'org.eclipse.core.commands_*.jar', 'org.eclipse.core.contenttype_*.jar', 'org.eclipse.core.expressions_*.jar',
  'org.eclipse.core.filesystem_*.jar', 'org.eclipse.core.jobs_*.jar', 'org.eclipse.core.resources_*.jar', 'org.eclipse.core.runtime_*.jar',
  'org.eclipse.equinox.app_*.jar', 'org.eclipse.equinox.common_*.jar', 'org.eclipse.equinox.preferences_*.jar',
  'org.eclipse.equinox.registry_*.jar', 'org.eclipse.equinox.security_*.jar', 'org.eclipse.osgi_*.jar',
  'org.eclipse.compare_*.jar', 'org.eclipse.jface_*.jar', 'org.eclipse.jface.text_*.jar', 'org.eclipse.text_*.jar',
  'org.eclipse.swt_*.jar', 'org.eclipse.swt.win32.win32.x86_64_*.jar', 'org.eclipse.ui_*.jar',
  'org.eclipse.ui.editors_*.jar', 'org.eclipse.ui.forms_*.jar', 'org.eclipse.ui.ide_*.jar', 'org.eclipse.ui.views_*.jar',
  'org.eclipse.ui.workbench_*.jar', 'org.eclipse.ui.workbench.texteditor_*.jar', 'org.eclipse.ui.navigator_*.jar',
  'org.eclipse.e4.core.commands_*.jar', 'org.eclipse.e4.core.contexts_*.jar', 'org.eclipse.e4.core.di_*.jar',
  'org.eclipse.e4.core.services_*.jar', 'org.eclipse.e4.ui.bindings_*.jar', 'org.eclipse.e4.ui.di_*.jar',
  'org.eclipse.e4.ui.model.workbench_*.jar', 'org.eclipse.e4.ui.services_*.jar', 'org.eclipse.e4.ui.widgets_*.jar',
  'org.eclipse.e4.ui.workbench_*.jar', 'org.eclipse.e4.ui.workbench.swt_*.jar',
  'org.eclipse.rse.core_*.jar', 'org.eclipse.rse.services_*.jar', 'org.eclipse.rse.subsystems.files.core_*.jar',
  'org.eclipse.rse.files.ui_*.jar', 'org.eclipse.rse.ui_*.jar', 'com.ibm.lpex_*.jar'
)

$nestedPatterns = @(
  'com.ibm.etools.systems.editor_*\systemseditor.jar',
  'com.ibm.etools.iseries.edit_*\runtime\edit.jar',
  'com.ibm.etools.iseries.services.qsys_*\runtime\qsys.jar',
  'com.ibm.etools.iseries.services.ifs_*\runtime\ifs.jar',
  'com.ibm.etools.iseries.subsystems.qsys_*\runtime\qsys.jar',
  'com.ibm.etools.iseries.subsystems.ifs_*\runtime\ifssubsystem.jar',
  'com.ibm.etools.iseries.rse.ui_*\runtime\rseui.jar'
)
foreach ($pat in $nestedPatterns) {
  $matches = Get-ChildItem -Path $plugins -Recurse -File -ErrorAction SilentlyContinue | Where-Object { $_.FullName -like (Join-Path $plugins $pat) } | Sort-Object FullName
  if ($matches) { $jars += ($matches | Select-Object -Last 1).FullName } else { Write-Warning "No se encontró nested $pat" }
}

$jars = $jars | Where-Object { $_ -and (Test-Path $_) } | Select-Object -Unique
Write-Host "Classpath RDi: $($jars.Count) JARs"
$cp = ($jars | ForEach-Object { $_.Replace('\','/') }) -join ';'
$sources = Get-ChildItem -Path (Join-Path $workspace 'com.chriskirsch.codex.rdi\src') -Recurse -Filter *.java -File | ForEach-Object { $_.FullName.Replace('\','/') }
$argsFile = Join-Path $workspace '.compile-check\javac.args'
$lines = @('--release','17','-encoding','UTF-8','-cp',('"' + $cp + '"'),'-d',('"' + $out.Replace('\','/') + '"')) + ($sources | ForEach-Object { '"' + $_ + '"' })
[System.IO.File]::WriteAllLines($argsFile, $lines, [System.Text.UTF8Encoding]::new($false))

& $javac ('@' + $argsFile)
if ($LASTEXITCODE -ne 0) { throw "javac falló con código $LASTEXITCODE. Revisa $argsFile" }
Write-Host "Compilación javac OK: $out"

$testSrcRoot = Join-Path $workspace 'com.chriskirsch.codex.rdi.tests\src'
if (Test-Path $testSrcRoot) {
  $testOut = Join-Path $workspace '.compile-check\test-classes'
  New-Item -ItemType Directory -Force -Path $testOut | Out-Null
  $testSources = Get-ChildItem -Path $testSrcRoot -Recurse -Filter *.java -File | ForEach-Object { $_.FullName.Replace('\','/') }
  if ($testSources.Count -gt 0) {
    $testArgsFile = Join-Path $workspace '.compile-check\javac-tests.args'
    $testCp = $out.Replace('\','/')
    $testLines = @('--release','17','-encoding','UTF-8','-cp',('"' + $testCp + '"'),'-d',('"' + $testOut.Replace('\','/') + '"')) + ($testSources | ForEach-Object { '"' + $_ + '"' })
    [System.IO.File]::WriteAllLines($testArgsFile, $testLines, [System.Text.UTF8Encoding]::new($false))
    & $javac ('@' + $testArgsFile)
    if ($LASTEXITCODE -ne 0) { throw "javac de pruebas falló con código $LASTEXITCODE. Revisa $testArgsFile" }
    $java = Join-Path $RdiRoot 'jdk\bin\java.exe'
    if (!(Test-Path $java)) { $java = 'java' }
    $runtimeCp = ($testOut.Replace('\','/') + ';' + $out.Replace('\','/'))
    & $java -cp $runtimeCp com.chriskirsch.codex.rdi.tests.CodexRdiLocalTestRunner
    if ($LASTEXITCODE -ne 0) { throw "Pruebas locales Codex RDi fallaron con código $LASTEXITCODE" }
  }
}

Push-Location $workspace
try {
    .\mvnw.cmd clean verify
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
} finally {
    Pop-Location
}

