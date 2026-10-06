# Relative classpath avoids the Windows Java launcher issue with non-ASCII absolute paths.
$ErrorActionPreference = 'Stop'
$taskJava = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else { 'java' }
Push-Location $PSScriptRoot
try {
    $taskBuildRoot = Join-Path $env:LOCALAPPDATA 'SOSAppPro/build'
    & $taskJava '-Dfile.encoding=UTF-8' '-classpath' 'gradle/wrapper/gradle-wrapper.jar' 'org.gradle.wrapper.GradleWrapperMain' "-PsosBuildRoot=$taskBuildRoot" @args
    $taskExitCode = $LASTEXITCODE
} finally { Pop-Location }
exit $taskExitCode
