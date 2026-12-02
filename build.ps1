param(
    [string]$Modrinth = "$env:APPDATA\ModrinthApp",
    [string]$Profile = "Default",
    [string]$Jdk = "$env:USERPROFILE\jdks\jdk-25.0.3+9"
)

$ErrorActionPreference = "Stop"
$meta = Join-Path $Modrinth "meta"
$mods = Join-Path $Modrinth "profiles/$Profile/mods"
$version = "26.3-0.20.1"
$versionDir = Join-Path $meta "versions/$version"
$manifest = Get-Content -LiteralPath "$versionDir/$version.json" -Raw | ConvertFrom-Json
$build = Join-Path $PSScriptRoot "build"
$classes = Join-Path $build "classes"
$dependencies = Join-Path $build "dependencies"

New-Item -ItemType Directory -Force -Path $classes, $dependencies | Out-Null
Add-Type -AssemblyName System.IO.Compression.FileSystem
$fabricApi = Get-ChildItem -LiteralPath $mods -Filter 'fabric-api-*+26.3.jar' | Select-Object -First 1
if (!$fabricApi) { throw "Fabric API for Minecraft 26.3 is missing from $mods" }
$zip = [IO.Compression.ZipFile]::OpenRead($fabricApi.FullName)
try {
    $modules = foreach ($entry in $zip.Entries) {
        if ($entry.Name -match '^fabric-(api-base|key-mapping-api-v1|lifecycle-events-v1)-.*\.jar$') {
            $destination = Join-Path $dependencies $entry.Name
            [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $destination, $true)
            $destination
        }
    }
} finally {
    $zip.Dispose()
}

$classpath = @(
    "$versionDir/$version.jar"
    "$mods/xaerominimap-fabric-26.3-26.6.2.jar"
    "$mods/xaeroworldmap-fabric-26.3-1.47.2.jar"
    (Get-ChildItem -LiteralPath $mods -Filter 'modmenu-*.jar' | Select-Object -First 1 -ExpandProperty FullName)
    $modules
    foreach ($library in $manifest.libraries) {
        $relative = $library.downloads.artifact.path
        if (!$relative) {
            $group, $artifactName, $artifactVersion, $classifier = $library.name -split ':'
            $suffix = if ($classifier) { "-$classifier" } else { "" }
            $relative = "$($group.Replace('.', '/'))/$artifactName/$artifactVersion/$artifactName-$artifactVersion$suffix.jar"
        }
        $path = Join-Path "$meta/libraries" $relative
        if (Test-Path -LiteralPath $path -PathType Leaf) { $path }
    }
)
$sources = Get-ChildItem -LiteralPath "$PSScriptRoot/src/main/java" -Filter '*.java' -File -Recurse |
    Select-Object -ExpandProperty FullName

& "$Jdk/bin/javac.exe" --release 25 -encoding UTF-8 -proc:none -classpath ($classpath -join ';') -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw "Compilation failed" }

$mod = Get-Content -LiteralPath "$PSScriptRoot/src/main/resources/fabric.mod.json" -Raw | ConvertFrom-Json
$artifact = Join-Path $build "xaerosee-$($mod.version).jar"
& "$Jdk/bin/jar.exe" --create --file $artifact -C $classes . -C "$PSScriptRoot/src/main/resources" .
if ($LASTEXITCODE -ne 0) { throw "Packaging failed" }
Get-Item -LiteralPath $artifact
