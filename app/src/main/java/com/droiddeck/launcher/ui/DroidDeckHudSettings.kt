package com.droiddeck.launcher.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import com.droiddeck.launcher.R
import com.droiddeck.launcher.hud.DroidDeckHudConfig
import com.droiddeck.launcher.input.SecondScreenDisplay
import com.droiddeck.launcher.hud.DroidDeckHudSize
import com.droiddeck.launcher.session.GpuClockPin
import com.droiddeck.launcher.session.SessionPrefs
import com.droiddeck.launcher.session.StripMetric


private class HudMetric(val key: String, val label: Int)

// Wrapper and DX version have nothing to show in DroidDeck.
private val METRICS = listOf(
    HudMetric("showGpuModel", R.string.hud_metric_gpu_model),
    HudMetric("showGPULoad", R.string.hud_metric_gpu),
    HudMetric("showCPUUsage", R.string.hud_metric_cpu),
    HudMetric("showPerCore", R.string.hud_metric_per_core),
    HudMetric("showTemp", R.string.hud_metric_temp),
    HudMetric("showBatteryTemp", R.string.drawer_hud_battery),
    HudMetric("showGpuTemp", R.string.hud_metric_gpu_temp),
    HudMetric("showVram", R.string.hud_metric_vram),
    HudMetric("showRAM", R.string.hud_metric_ram),
    HudMetric("showSwap", R.string.hud_metric_swap),
    HudMetric("showBattery", R.string.hud_metric_battery),
    HudMetric("showBatteryTime", R.string.hud_metric_battery_time),
    HudMetric("showPower", R.string.hud_metric_power),
    HudMetric("showFPS", R.string.drawer_hud_fps),
    HudMetric("showFPSGraph", R.string.hud_metric_graph),
    HudMetric("showLatency", R.string.hud_metric_latency),
    HudMetric("showAvg", R.string.hud_metric_avg),
    HudMetric("showLow1", R.string.hud_metric_low1),
    HudMetric("showLow01", R.string.hud_metric_low01),
    HudMetric("showLow001", R.string.hud_metric_low001),
    HudMetric("showEngine", R.string.hud_metric_engine),
    HudMetric("showDisplay", R.string.hud_metric_display),
    HudMetric("showHdr", R.string.hud_metric_hdr),
    HudMetric("showNet", R.string.hud_metric_network),
    HudMetric("showResolution", R.string.hud_metric_resolution),
    HudMetric("showProton", R.string.hud_metric_proton),
    HudMetric("showSession", R.string.hud_metric_session),
    HudMetric("showClock", R.string.hud_metric_clock),
)

internal fun hudMetricLabel(key: String): Int? =
    METRICS.firstOrNull { it.key == key }?.label
