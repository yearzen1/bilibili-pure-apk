<#
.SYNOPSIS
    性能基线 / 回归测量脚本（Windows / pwsh）。

.DESCRIPTION
    只依赖 adb，不修改任何源码。所有指标都按"同一台设备、同一个构建类型"
    前后各测一次做相对比较，绝对值仅作参考。

.EXAMPLE
    ./tools/perf/measure.ps1 -Command coldstart -Runs 5
    ./tools/perf/measure.ps1 -Command gfx-reset
    ./tools/perf/measure.ps1 -Command gfx
    ./tools/perf/measure.ps1 -Command mem
#>
param(
    [string]$Serial = $env:ANDROID_SERIAL,
    [ValidateSet('install', 'coldstart', 'gfx-reset', 'gfx', 'mem', 'gfx-stats')]
    [string]$Command = 'coldstart',
    [int]$Runs = 5,
    [string]$Apk = "app\build\outputs\apk\debug\app-debug.apk"
)

$ErrorActionPreference = 'Stop'
$pkg = 'com.bilibili.pure'
$activity = "$pkg/.MainActivity"

function Get-Adb {
    foreach ($root in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT)) {
        if ($root) {
            $p = Join-Path $root 'platform-tools\adb.exe'
            if (Test-Path $p) { return $p }
        }
    }
    return 'adb'
}

$adb = Get-Adb

function Adb {
    param([string]$Shell)
    $base = if ($Serial) { @('-s', $Serial) } else { @() }
    $out = & $adb @base shell $Shell 2>&1
    return $out
}

switch ($Command) {
    'install' {
        if (-not (Test-Path $Apk)) { throw "APK not found: $Apk" }
        $base = if ($Serial) { @('-s', $Serial) } else { @() }
        & $adb @base install -r -d $Apk
    }

    'coldstart' {
        $times = @()
        for ($i = 1; $i -le $Runs; $i++) {
            Adb "am force-stop $pkg" | Out-Null
            Start-Sleep -Milliseconds 800
            $out = Adb "am start -W -n $activity"
            $total = ($out | Where-Object { $_ -match '^TotalTime:' }) -replace '.*:\s*', ''
            $times += [int]$total.Trim()
            Write-Host "run $i : TotalTime = $($total.Trim()) ms"
        }
        $sorted = $times | Sort-Object
        $median = $sorted[[int][math]::Floor($sorted.Count / 2)]
        $p90 = $sorted[[int][math]::Ceiling($sorted.Count * 0.9) - 1]
        Write-Host ""
        Write-Host "coldstart ms: $($times -join ', ')"
        Write-Host "median = $median ms; p90 = $p90 ms"
    }

    'gfx-reset' {
        Adb "dumpsys gfxinfo $pkg reset" | Out-Null
        Write-Host 'gfxinfo reset'
    }

    'gfx-stats' {
        $out = Adb "dumpsys gfxinfo $pkg"
        $out | Select-String -Pattern 'Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile|Number Missed Vsync|Number Slow UI thread|Number Slow bitmap uploads|Number Slow issue draw commands'
    }

    'mem' {
        $out = Adb "dumpsys meminfo $pkg"
        $out | Select-String -Pattern 'TOTAL PSS|TOTAL RSS|Java Heap|Native Heap|Graphics|Views:|Activities:'
    }

    'gfx' {
        # 采集 $Runs 秒内的帧统计
        Adb "dumpsys gfxinfo $pkg reset" | Out-Null
        Start-Sleep -Seconds $Runs
        $out = Adb "dumpsys gfxinfo $pkg"
        $out | Select-String -Pattern 'Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile|Number Missed Vsync|Number Slow UI thread'
    }
}
