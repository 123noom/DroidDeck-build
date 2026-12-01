package com.droiddeck.launcher.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droiddeck.launcher.R
import com.droiddeck.launcher.gpu.ScreenEffectLooks
import com.droiddeck.launcher.gpu.ScreenEffects
import com.droiddeck.launcher.hud.DroidDeckHudConfig
import com.droiddeck.launcher.hud.DroidDeckHudSize
import com.droiddeck.launcher.session.GpuClockPin
import com.droiddeck.launcher.session.SessionHdr
import com.droiddeck.launcher.session.SessionPrefs
import com.droiddeck.launcher.session.SessionService
import com.droiddeck.launcher.session.StripMetric
import com.droiddeck.launcher.wayland.HdrSupport
import java.util.Locale
import kotlin.math.roundToInt

/*
 * cn71：侧边工具箱（Session Drawer）整份删除后，里面还在用的显示/性能设置搬到这里。
 *
 * 两份来源：
 *   · HUD 设置 + 副屏底条   ← ui/DroidDeckHudSettings.kt（原本吃 DrawerActions）
 *   · 屏幕特效 / 纹理过滤     ← ui/SessionOverlay.kt（ScreenEffectsGroup / TextureFilteringGroup）
 *
 * 这里一律改成「显式参数 + 直接读 SessionPrefs」：
 *   - 不再依赖 DrawerActions（那个类跟 SessionOverlay.kt 一起被删）
 *   - 会话里的实时应用不在这里做（SessionActivity 才有 CompositorHost/hud.applyConfig），
 *     这里只写 SessionPrefs / DroidDeckHudConfig，下次进会话生效
 */

private const val LOOK_CUSTOM = "custom"

/** 本包只有桌面模式，HDR 偏好按桌面模式存。 */
private val HDR_PREF_MODE = SessionService.MODE_DESKTOP

private fun hudFlag(on: Boolean) = if (on) "1" else "0"

private fun signedPct(v: Int) = if (v > 0) "+$v" else "$v"

// ───────────────────────── HUD 悬浮信息条 ─────────────────────────

@Composable
internal fun HudSettingsPanel(host: MenuHost, track: (String) -> Modifier = { Modifier }) {
    val context = LocalContext.current
    var cfg by remember { mutableStateOf<Map<String, String>>(DroidDeckHudConfig.load(context)) }
    var on by remember { mutableStateOf(SessionPrefs.hudEnabled(context)) }
    var onlyDuringGame by remember { mutableStateOf(SessionPrefs.hudOnlyDuringGame(context)) }
    fun write(key: String, value: String) { cfg = DroidDeckHudConfig.set(context, key, value) }
    fun flag(key: String) = cfg[key] == "1"
    fun num(key: String, fallback: Int) = cfg[key]?.toIntOrNull() ?: fallback

    SettingsGroup(stringResource(R.string.drawer_hud)) {
        ToggleRow(host, "hud", stringResource(R.string.drawer_hud), null, on, chipModifier = track("hud")) { v ->
            on = v
            SessionPrefs.setHudEnabled(context, v)
        }
        if (on) ToggleRow(
            host, "hud-only-during-game", stringResource(R.string.hud_only_during_game),
            stringResource(R.string.hud_only_during_game_hint), onlyDuringGame,
            chipModifier = track("hud-only-during-game"),
        ) { v ->
            onlyDuringGame = v
            SessionPrefs.setHudOnlyDuringGame(context, v)
        }
        if (!on) return@SettingsGroup
        ChoiceRow(
            host, "hud-size", stringResource(R.string.hud_size), stringResource(R.string.hud_size_hint),
            listOf(
                DroidDeckHudSize.FULL to stringResource(R.string.hud_size_full),
                DroidDeckHudSize.TILES to stringResource(R.string.hud_size_tiles),
                DroidDeckHudSize.PILL to stringResource(R.string.hud_size_pill),
                DroidDeckHudSize.MINIMAL to stringResource(R.string.hud_size_minimal),
                DroidDeckHudSize.MEGA to stringResource(R.string.hud_size_mega),
                DroidDeckHudSize.STRIP to stringResource(R.string.hud_size_strip),
            ),
            DroidDeckHudSize.from(cfg["hudSize"]), chipModifier = track("hud-size"),
        ) { write("hudSize", it.token) }
        ChoiceRow(
            host, "hud-hold", stringResource(R.string.hud_hold), null,
            listOf(
                "collapse" to stringResource(R.string.hud_hold_collapse),
                DroidDeckHudConfig.HOLD_LOCKS to stringResource(R.string.hud_hold_lock),
            ),
            if (cfg["hudHold"] == DroidDeckHudConfig.HOLD_LOCKS) DroidDeckHudConfig.HOLD_LOCKS else "collapse",
            chipModifier = track("hud-hold"),
        ) { write("hudHold", it) }
        ToggleRow(host, "hud-locked", stringResource(R.string.hud_locked), stringResource(R.string.hud_locked_hint), flag("hudLocked"),
            chipModifier = track("hud-locked")) { write("hudLocked", hudFlag(it)) }
        ToggleRow(host, "hud-snap", stringResource(R.string.hud_snap), stringResource(R.string.hud_snap_hint), flag("hudSnap"),
            chipModifier = track("hud-snap")) { write("hudSnap", hudFlag(it)) }
    }
    if (GpuClockPin.supported) GpuClockGroup(host, SessionPrefs.gpuClockPin(context), track("gpuclock")) { v ->
        SessionPrefs.setGpuClockPin(context, v)
    }
    if (!on) return

    SettingsGroup(stringResource(R.string.hud_group_look)) {
        SliderRow(stringResource(R.string.hud_scale), null, num("hudScale", 100), 50..150, step = 5, format = { "$it%" },
            modifier = track("hud-scale")) { write("hudScale", it.toString()) }
        SliderRow(stringResource(R.string.drawer_hud_opacity), null, num("hudOpacity", 80), 0..100, step = 5, format = { "$it%" },
            modifier = track("hud-opacity")) { write("hudOpacity", it.toString()) }
        ChoiceRow(
            host, "hud-color", stringResource(R.string.drawer_hud_color), null,
            listOf(
                "soft" to stringResource(R.string.hud_color_soft),
                "mid" to stringResource(R.string.hud_color_mid),
                "vivid" to stringResource(R.string.hud_color_vivid),
            ),
            cfg["hudColor"] ?: "mid", chipModifier = track("hud-color"),
        ) { write("hudColor", it) }
        SliderRow(stringResource(R.string.hud_outline), null, num("hudOutline", 40), 0..100, step = 10,
            modifier = track("hud-outline")) { write("hudOutline", it.toString()) }
        ChoiceRow(
            host, "hud-outline-color", stringResource(R.string.hud_outline_color), null,
            listOf("0" to stringResource(R.string.hud_outline_gray), "1" to stringResource(R.string.hud_outline_theme)),
            if (cfg["hudOutlineAccent"] == "0") "0" else "1", chipModifier = track("hud-outline-color"),
        ) { write("hudOutlineAccent", it) }
        ToggleRow(host, "hud-fps-decimal", stringResource(R.string.hud_metric_decimal), null, flag("fpsDecimal"),
            chipModifier = track("hud-fps-decimal")) { write("fpsDecimal", hudFlag(it)) }
        ToggleRow(host, "hud-clock", stringResource(R.string.hud_metric_clock), null, flag("showClock"),
            chipModifier = track("hud-clock")) { write("showClock", hudFlag(it)) }
        ToggleRow(host, "hud-graph", stringResource(R.string.hud_metric_graph), null, flag("showFPSGraph"),
            chipModifier = track("hud-graph")) { write("showFPSGraph", hudFlag(it)) }
    }

    var editing by remember { mutableStateOf(false) }
    SettingsGroup(stringResource(R.string.hud_group_metrics)) {
        ActionRow(
            stringResource(R.string.hud_group_metrics), null, stringResource(R.string.common_edit),
            onClick = { editing = true }, modifier = track("hud-readings"),
        )
        val rows = DroidDeckHudSize.rowsFor(DroidDeckHudSize.from(cfg["hudSize"]), cfg)
        SettingsRow(stringResource(R.string.hud_readings_shown), null) {
            Text(
                stringResource(R.string.hud_readings_count, rows.count { flag(it) }, rows.size),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (editing) HudReadingsDialog(
            visible = rows,
            initialOrder = rows,
            initialOn = rows.associateWith { flag(it) },
            onDismiss = { editing = false },
            onSave = { switches, order -> cfg = DroidDeckHudConfig.choose(context, switches, order) },
            onReset = { cfg = DroidDeckHudConfig.clearOrder(context) },
        )
    }

    if (flag("showTemp") || flag("showGpuTemp") || flag("showBatteryTemp")) SettingsGroup(stringResource(R.string.hud_group_temps)) {
        ChoiceRow(
            host, "hud-temp-unit", stringResource(R.string.hud_temp_unit), null,
            listOf("c" to "°C", "f" to "°F"), if (cfg["tempUnit"].equals("f", true)) "f" else "c",
            chipModifier = track("hud-temp-unit"),
        ) { write("tempUnit", it) }
        val bands = when {
            cfg["tempBands"] == "0" -> "0"
            cfg["tempAuto"] == "0" -> "2"
            else -> "1"
        }
        ChoiceRow(
            host, "hud-temp-bands", stringResource(R.string.hud_temp_bands), stringResource(R.string.hud_temp_bands_hint),
            listOf(
                "0" to stringResource(R.string.hud_temp_bands_off),
                "1" to stringResource(R.string.hud_temp_bands_auto),
                "2" to stringResource(R.string.hud_temp_bands_manual),
            ),
            bands, chipModifier = track("hud-temp-bands"),
        ) {
            write("tempBands", if (it == "0") "0" else "1")
            write("tempAuto", if (it == "2") "0" else "1")
        }
        if (bands == "2") {
            SliderRow(stringResource(R.string.hud_temp_red_cpu), null, num("tempRedCpu", 90), 50..110, format = { "$it°C" },
                modifier = track("hud-red-cpu")) { write("tempRedCpu", it.toString()) }
            SliderRow(stringResource(R.string.hud_temp_red_gpu), null, num("tempRedGpu", 90), 50..110, format = { "$it°C" },
                modifier = track("hud-red-gpu")) { write("tempRedGpu", it.toString()) }
            SliderRow(stringResource(R.string.hud_temp_red_battery), null, num("tempRedBat", 48), 35..60, format = { "$it°C" },
                modifier = track("hud-red-battery")) { write("tempRedBat", it.toString()) }
        }
    }

    SettingsGroup(stringResource(R.string.hud_group_more)) {
        ActionRow(
            stringResource(R.string.hud_reset), null, stringResource(R.string.hud_reset_button),
            onClick = { cfg = DroidDeckHudConfig.reset(context) }, modifier = track("hud-reset"),
        )
    }
}

// ───────────────────────── 副屏底条 HUD ─────────────────────────

private val BOTTOM_STRIP_ROWS = listOf(
    StripMetric.ENGINE to R.string.hud_metric_engine,
    StripMetric.GRAPH to R.string.hud_metric_graph,
    StripMetric.LOWS to R.string.bottom_strip_lows,
    StripMetric.LOW001 to R.string.hud_metric_low001,
    StripMetric.GPU to R.string.hud_metric_gpu,
    StripMetric.GPU_TEMP to R.string.hud_metric_gpu_temp,
    StripMetric.CPU to R.string.hud_metric_cpu,
    StripMetric.CPU_TEMP to R.string.bottom_strip_cpu_temp,
    StripMetric.VRAM to R.string.hud_metric_vram,
    StripMetric.RAM to R.string.hud_metric_ram,
    StripMetric.CLOCK to R.string.hud_metric_clock,
)

/** 副屏底条 HUD（原来只有「接上第二块屏」时才在抽屉里出现，搬出来后常驻）。 */
@Composable
internal fun BottomStripHudPanel(host: MenuHost, track: (String) -> Modifier = { Modifier }) {
    val context = LocalContext.current
    var hudOn by remember { mutableStateOf(SessionPrefs.bottomHud(context)) }
    var onTabs by remember { mutableStateOf(SessionPrefs.bottomStripOnTabs(context)) }
    var shown by remember { mutableStateOf(SessionPrefs.bottomStripMetrics(context)) }
    SettingsGroup(stringResource(R.string.bottom_hud_group)) {
        ToggleRow(host, "bottom-hud", stringResource(R.string.bottom_hud_group), null, hudOn,
            chipModifier = track("bottom-hud")) { v ->
            hudOn = v
            SessionPrefs.setBottomHud(context, v)
        }
        ToggleRow(host, "bottom-strip-tabs", stringResource(R.string.bottom_strip_tabs), null, onTabs,
            enabled = hudOn, chipModifier = track("bottom-strip-tabs")) { v ->
            onTabs = v
            SessionPrefs.setBottomStripOnTabs(context, v)
        }
        for ((metric, label) in BOTTOM_STRIP_ROWS) {
            ToggleRow(host, "bottom-strip-${metric.id}", stringResource(label), null, metric in shown,
                enabled = hudOn, chipModifier = track("bottom-strip-${metric.id}")) { v ->
                shown = if (v) shown + metric else shown - metric
                SessionPrefs.setBottomStripMetric(context, metric, v)
            }
        }
    }
}

// ───────────────────────── 屏幕特效 ─────────────────────────

@Composable
internal fun ScreenEffectsPanel(host: MenuHost, track: (String) -> Modifier = { Modifier }) {
    val context = LocalContext.current
    var effects by remember { mutableStateOf(SessionPrefs.screenEffects(context)) }
    var upscaler by remember { mutableStateOf(SessionPrefs.upscaler(context)) }
    val hdrAvailable = remember { HdrSupport.probe(context, null).reason == null }
    var hdrOn by remember { mutableStateOf(SessionPrefs.hdr(context, HDR_PREF_MODE)) }
    var bfi by remember { mutableStateOf(SessionPrefs.blackFrameInsertion(context)) }
    var advanced by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val pal = LocalPalette.current
    fun applyEffects(e: ScreenEffects) {
        effects = e
        SessionPrefs.setScreenEffects(context, e)
    }

    val preset = ScreenEffectLooks.match(effects, upscaler)
    SettingsGroup(stringResource(R.string.drawer_effects)) {
        ActionRow(
            stringResource(R.string.screen_effects_reset),
            stringResource(R.string.screen_effects_reset_hint),
            stringResource(R.string.hud_reset_button),
            {
                SessionPrefs.resetScreenEffectsProfile(context, null)
                effects = ScreenEffects.OFF
                upscaler = SessionPrefs.upscaler(context)
            },
            modifier = track("effects-reset"),
        )
        val presets = ScreenEffectLooks.LOOKS.map { it.name to stringResource(it.label) }
        ChoiceRow(
            host, "look", stringResource(R.string.drawer_look), null,
            if (preset == null) listOf(LOOK_CUSTOM to stringResource(R.string.drawer_look_custom)) + presets else presets,
            preset?.name ?: LOOK_CUSTOM, chipModifier = track("look"),
        ) { name ->
            ScreenEffectLooks.LOOKS.firstOrNull { it.name == name }?.let { picked ->
                picked.scalingMode?.let { mode ->
                    SessionPrefs.setUpscaler(context, mode)
                    upscaler = mode
                }
                applyEffects(picked.effects)
            }
        }
        ChoiceRow(
            host, "antialiasing", stringResource(R.string.drawer_antialiasing), null,
            listOf(
                "off" to stringResource(R.string.frame_gen_off),
                "fxaa" to stringResource(R.string.drawer_fxaa),
                "smaa" to stringResource(R.string.drawer_smaa),
            ),
            when (effects.aaMode) {
                ScreenEffects.AA_FXAA -> "fxaa"
                ScreenEffects.AA_SMAA -> "smaa"
                else -> "off"
            },
            chipModifier = track("antialiasing"),
        ) { mode ->
            val aaMode = when (mode) {
                "fxaa" -> ScreenEffects.AA_FXAA
                "smaa" -> ScreenEffects.AA_SMAA
                else -> ScreenEffects.AA_OFF
            }
            applyEffects(effects.copy(aaMode = aaMode))
        }
        ToggleRow(host, "toon", stringResource(R.string.drawer_toon), null, effects.toon, chipModifier = track("toon")) { applyEffects(effects.copy(toon = it)) }
        ToggleRow(host, "crt", stringResource(R.string.drawer_crt), null, effects.crt, chipModifier = track("crt")) { applyEffects(effects.copy(crt = it)) }
        ToggleRow(host, "ntsc", stringResource(R.string.drawer_ntsc), null, effects.ntsc, chipModifier = track("ntsc")) { applyEffects(effects.copy(ntsc = it)) }
        if (hdrAvailable) ToggleRow(host, "hdr", stringResource(R.string.mode_hdr), null, hdrOn,
            chipModifier = track("hdr")) { v ->
            hdrOn = v
            SessionHdr.set(context, HDR_PREF_MODE, v)
        }
        else ToggleRow(host, "fake-hdr", stringResource(R.string.drawer_fake_hdr), null, effects.hdr, chipModifier = track("fake-hdr")) { applyEffects(effects.copy(hdr = it)) }
        ToggleRow(host, "bfi", stringResource(R.string.drawer_bfi),
            stringResource(R.string.drawer_bfi_note), bfi, chipModifier = track("bfi")) { v ->
            bfi = v
            SessionPrefs.setBlackFrameInsertion(context, v)
        }
    }

    // 高级项：原来在抽屉里是一个可折叠区，这里保留同样的折叠方式。
    val rotation by animateFloatAsState(if (advanced) 180f else 0f, Motion.tw(180), label = "advancedArrow")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = track("effects-advanced").fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp)
            .clickable(role = Role.Button) { advanced = !advanced }.padding(horizontal = 4.dp),
    ) {
        Text(
            stringResource(R.string.drawer_effects_advanced).uppercase(), fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, color = colors.onSurfaceVariant,
        )
        Box(Modifier.weight(1f).height(1.dp).background(pal.line))
        Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = colors.onSurfaceVariant,
            modifier = Modifier.size(22.dp).rotate(rotation))
    }
    AnimatedVisibility(advanced) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surface).border(1.dp, pal.line, RoundedCornerShape(14.dp))) {
            ToggleRow(host, "cas", stringResource(R.string.drawer_cas), null, effects.cas, chipModifier = track("cas")) { applyEffects(effects.copy(cas = it)) }
            if (effects.cas) SliderRow(stringResource(R.string.drawer_cas_level), null, effects.casLevel, 0..100, step = 5,
                format = { "$it%" }, modifier = track("cas-level")) { applyEffects(effects.copy(casLevel = it)) }
            ToggleRow(host, "deband", stringResource(R.string.drawer_deband), null, effects.deband, chipModifier = track("deband")) { applyEffects(effects.copy(deband = it)) }
            if (effects.deband) SliderRow(stringResource(R.string.drawer_deband_strength), null, effects.debandStrength, 0..200, step = 5,
                format = { "$it%" }, modifier = track("deband-strength")) { applyEffects(effects.copy(debandStrength = it)) }
            SliderRow(stringResource(R.string.drawer_brightness), null, effects.brightness, -100..100, step = 2,
                format = ::signedPct, modifier = track("brightness")) { applyEffects(effects.copy(brightness = it)) }
            SliderRow(stringResource(R.string.drawer_contrast), null, effects.contrast, -100..100, step = 2,
                format = ::signedPct, modifier = track("contrast")) { applyEffects(effects.copy(contrast = it)) }
            SliderRow(stringResource(R.string.drawer_gamma), null, (effects.gamma * 100f).roundToInt(), 50..300, step = 5,
                format = { String.format(Locale.US, "%.2f", it / 100f) }, modifier = track("gamma")) { applyEffects(effects.copy(gamma = it / 100f)) }
            SliderRow(stringResource(R.string.drawer_saturation), null, effects.saturation, 0..200, step = 5,
                format = { "$it%" }, modifier = track("saturation")) { applyEffects(effects.copy(saturation = it)) }
        }
    }
}

// ───────────────────────── 纹理过滤 ─────────────────────────

@Composable
internal fun TextureFilteringPanel(host: MenuHost, track: (String) -> Modifier = { Modifier }) {
    val context = LocalContext.current
    var anisotropy by remember { mutableStateOf(SessionPrefs.textureAnisotropy(context)) }
    var lodBias by remember { mutableStateOf(SessionPrefs.textureLodBias(context)) }
    SettingsGroup(stringResource(R.string.drawer_texture)) {
        ChoiceRow(
            host, "anisotropy", stringResource(R.string.drawer_anisotropy), null,
            SessionPrefs.textureAnisotropyChoices(context), anisotropy, chipModifier = track("anisotropy"),
        ) { v ->
            anisotropy = v
            SessionPrefs.setTextureAnisotropy(context, v)
        }
        ChoiceRow(
            host, "texture-sharpness", stringResource(R.string.drawer_texture_sharpness), null,
            SessionPrefs.textureLodBiasChoices(context), lodBias,
            note = stringResource(R.string.drawer_texture_sharpness_note),
            chipModifier = track("texture-sharpness"),
        ) { v ->
            lodBias = v
            SessionPrefs.setTextureLodBias(context, v)
        }
    }
}
