$root = Split-Path $PSScriptRoot -Parent
. "$PSScriptRoot\load-env.ps1"
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
Set-Location "$root\backend-java"
.\mvnw.cmd spring-boot:run
