package com.droiddeck.launcher.ui

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.droiddeck.launcher.R
import com.droiddeck.launcher.core.FileUtils
import com.droiddeck.launcher.frontend.Library
import com.droiddeck.launcher.runtime.UserApps
import com.droiddeck.launcher.session.SessionService
import com.droiddeck.launcher.store.UserAppsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope


private val DESKTOP_TABS = modeSheetTabs(steam = false) + SheetTab.FILES

@Composable
internal fun DesktopPage(s: FrontEndState, a: FrontEndActions, modifier: Modifier, onSelect: (String) -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val narrow = LocalNarrowPane.current
    val short = compactDesktop()
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(Unit) { UserAppsState.refresh(ctx) }
    LaunchedEffect(s.ready) { com.droiddeck.launcher.store.StoreState.refresh(ctx) }
    val installed = s.emulators.filter { it.installed }
    val apps = UserAppsState.items
    var adding by rememberSaveable { mutableStateOf(false) }
    val mode = SessionService.MODE_DESKTOP
    val tabs = DESKTOP_TABS.map { it to sheetTabLabel(it) }
    val open = if (s.desktopInstalled) stringResource(R.string.content_open_desktop) else stringResource(R.string.content_install_open_desktop)
    fun openFrom(at: Rect?, art: Any?, page: String) {
        at?.let { PageOrigin.mark(Origin(it, 16f * density.density, art = art)) }
        onSelect(page)
    }

    LiftHero(
        key = "desktop", tabs = tabs,
        onOpen = a.onDesktopSettings, onPrimary = a.onDesktop,
        modifier = modifier.clipToBounds(),
        start = if (narrow) 20.dp else 44.dp, bottom = 44.dp,
        background = {
            DesktopWall(installed.map { it.iconRes } + apps.mapNotNull { it.icon })
        },
        scrim = { lifted ->
            WallFade()
            Box(Modifier.graphicsLayer { val v = lifted(); alpha = 1f - v; translationY = -12.dp.toPx() * v }) {
                Column {
                    // [cn47 定制] 恢复「应用」卡片行，但只显示已装应用（不显示模拟器/游戏）
                    if (true) DesktopDock(s, a, emptyList(), apps, openFrom = ::openFrom)
                    // cn58: 维护区（终端 / 远程通道 / 检查更新）
                    // cn71: 侧边工具箱删掉后，分享日志 / 启动安卓应用 / 回到后台 搬到这一行
                    MaintenanceDock(ctx, a)
                }
            }
        },
        words = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (LocalConfiguration.current.screenHeightDp >= 400) Text(
                    stringResource(R.string.rail_desktop), fontSize = if (short) 30.sp else 42.sp, lineHeight = if (short) 34.sp else 46.sp,
                    fontWeight = FontWeight.Black, color = colors.onBackground,
                )
                BusyChip(s)
            }
        },
        button = { click ->
            PrimaryButton(open, enabled = !s.busy, main = true, large = true, icon = Icons.Outlined.DesktopWindows, onClick = click)
        },
        // cn55: 按效果图精简（主人 2026-11-29 已确认「做成这样」）—— 去掉「商店」「＋」「卸载」三个入口。
        // 常用应用由 DesktopDock 自动读取已装 flatpak / 脚本，不需要手动添加；
        // 卸载桌面从「设置 → Linux 桌面」进，不在首页露出。
        beside = {},
        rows = { tab ->
            if (tab == SheetTab.FILES) DesktopFiles(s, a, onAdd = { if (!s.busy) adding = true })
            else a.modeSheet(mode, tab, SheetExtras(
                performance = { PerformanceLink(a, "desktop", SheetTab.SESSION) },
                drivers = { summary -> DriversLink(a, summary, "desktop", stringResource(R.string.hop_from_play)) },
            ))
        },
    )
    if (adding && !s.busy) AddAppDialog(s.ready, onDismiss = { adding = false }) { request, label -> UserAppsState.add(ctx, request, label) }
}

@Composable
private fun compactDesktop() = LocalNarrowPane.current || LocalConfiguration.current.screenHeightDp < 600

/* cn58: 首页「维护」区 —— 终端 / 远程通道 / 检查更新（效果图的维护区 + 黑屏教训）。
   · 终端：App 内置 Termux 终端面板（依赖 Linux 会话在跑）
   · 远程通道：DiagnosticChannel 8911 接口的开关与提示 —— 这个跑在 App 层，Linux 挂了也能救
   · 检查更新：读局域网 latest.json 比对 versionCode */
@Composable
private fun MaintenanceDock(ctx: android.content.Context, a: FrontEndActions) {
    val colors = MaterialTheme.colorScheme
    val narrow = LocalNarrowPane.current
    var showTerm by remember { mutableStateOf(false) }
    var showAndroidApps by remember { mutableStateOf(false) }
    var diagOn by remember { mutableStateOf(com.droiddeck.launcher.core.DiagnosticChannel.running()) }
    var note by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        Text(
            "维护", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(start = if (narrow) 20.dp else 44.dp, bottom = 8.dp),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(start = if (narrow) 20.dp else 44.dp, end = 20.dp),
        ) {
            HeroIconButton(Icons.Outlined.Terminal, "终端", null, "maint:term") { showTerm = true }
            // cn64: 图标下加「已开/已关」文字；关的时候用灰色，开用青色。
            // 另外 start() 改成异步 bind 了，立刻读 running() 会是 false，所以延迟再刷新一次。
            HeroIconButton(
                Icons.Outlined.Wifi, "远程通道",
                if (diagOn) FlathubTeal else colors.onSurfaceVariant,
                "maint:diag",
                label = if (diagOn) "已开" else "已关",
            ) {
                if (diagOn) com.droiddeck.launcher.core.DiagnosticChannel.stop()
                else com.droiddeck.launcher.core.DiagnosticChannel.start(ctx)
                diagOn = com.droiddeck.launcher.core.DiagnosticChannel.running()
                scope.launch {
                    kotlinx.coroutines.delay(800)
                    diagOn = com.droiddeck.launcher.core.DiagnosticChannel.running()
                    note = when {
                        diagOn -> "远程通道已开：电脑上 POST http://手机IP:8911/run（带 X-DD-Token 头）"
                        else -> com.droiddeck.launcher.core.DiagnosticChannel.error()
                            ?.let { "远程通道没开起来：$it" } ?: "远程通道已关"
                    }
                }
            }
            HeroIconButton(Icons.Outlined.Refresh, "检查更新", null, "maint:upd") {
                if (!checking) {
                    checking = true
                    note = "正在检查…"
                    scope.launch {
                        note = try {
                            val body = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                val c = java.net.URL("http://192.168.1.8:8898/latest.json").openConnection() as java.net.HttpURLConnection
                                c.connectTimeout = 4000
                                c.readTimeout = 4000
                                val t = c.inputStream.bufferedReader().use { it.readText() }
                                c.disconnect()
                                t
                            }
                            val vc = Regex("\"versionCode\"\\s*:\\s*(\\d+)").find(body)?.groupValues?.get(1)?.toIntOrNull()
                            val vn = Regex("\"versionName\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
                            when {
                                vc == null -> "更新服务器没返回版本号"
                                vc > 78 -> "有新版本 ${vn ?: vc}（当前 0.7.11-cn57）"
                                else -> "已是最新（${vn ?: "cn57"}）"
                            }
                        } catch (e: Exception) {
                            "检查失败：${e.message?.take(30) ?: "网络不通"}"
                        }
                        checking = false
                    }
                }
            }
            // cn71：原来只在侧边工具箱里能点的三个动作，搬到首页维护行
            HeroIconButton(Icons.Outlined.Share, "分享日志", null, "maint:share") { a.onShareLogs() }
            HeroIconButton(Icons.Outlined.Apps, "安卓应用", null, "maint:apps") { showAndroidApps = true }
            HeroIconButton(Icons.AutoMirrored.Outlined.ExitToApp, "回到后台", null, "maint:bg") {
                ctx.findActivity()?.moveTaskToBack(true)
            }
        }
        note?.let {
            Text(
                it, fontSize = 11.sp, color = colors.onSurfaceVariant, lineHeight = 16.sp,
                modifier = Modifier.padding(start = if (narrow) 20.dp else 44.dp, end = 20.dp, top = 8.dp),
            )
        }
    }
    if (showTerm) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { showTerm = false }) {
            androidx.compose.material3.Surface(Modifier.fillMaxWidth().height(520.dp)) {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("终端", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        androidx.compose.material3.TextButton(onClick = { showTerm = false }) { Text("关闭") }
                    }
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { c -> com.droiddeck.launcher.ui.SessionTerminalPanel(c, systemShell = true) },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }
            }
        }
    }
    if (showAndroidApps) {
        // 读应用列表要遍历 launcher + 解图标，放到 IO 线程，别卡首页
        val apps by produceState(initialValue = emptyList<com.droiddeck.launcher.HomeApp.LaunchableApp>(), showAndroidApps) {
            value = withContext(Dispatchers.IO) {
                runCatching { com.droiddeck.launcher.HomeApp.launchableApps(ctx) }.getOrDefault(emptyList())
            }
        }
        androidx.compose.ui.window.Dialog(onDismissRequest = { showAndroidApps = false }) {
            androidx.compose.material3.Surface(
                Modifier.fillMaxWidth().heightIn(max = 520.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("启动安卓应用", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        androidx.compose.material3.TextButton(onClick = { showAndroidApps = false }) { Text("关闭") }
                    }
                    if (apps.isEmpty()) {
                        Text(
                            "正在读取应用列表…（若一直为空，说明这台机器上没有可启动的安卓应用）", fontSize = 12.sp, color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    } else {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                            apps.forEach { app ->
                                Text(
                                    app.label, fontSize = 14.sp, color = colors.onBackground, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                        .clickable {
                                            showAndroidApps = false
                                            a.onAndroidApp(app, null)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 从 Compose 的 Context 往上找到 Activity（「回到后台」要用 moveTaskToBack）。 */
private fun android.content.Context.findActivity(): android.app.Activity? {
    var c: android.content.Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}

@Composable
private fun DesktopDock(
    s: FrontEndState, a: FrontEndActions, installed: List<Library.Emulator>, apps: List<UserApps.App>,
    openFrom: (Rect?, Any?, String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val pal = LocalPalette.current
    val narrow = LocalNarrowPane.current
    // [cn47 定制] 不显示「可安装的模拟器」卡片（办公版不做游戏）
    val available = emptyList<Library.Emulator>()
    val flatpaks = com.droiddeck.launcher.store.StoreState.installed.filter { f -> apps.none { it.key == "flatpak:${f.id}" } }
    val keys = installed.map { "emu:${it.id}" } + apps.map { "user:${it.key}" } + flatpaks.map { "flatpak:${it.id}" }
    var lastAt by remember { mutableStateOf<Rect?>(null) }
    var dockAt by remember { mutableStateOf<Rect?>(null) }
    val seen = remember { mutableSetOf<String>() }
    val mounted = remember { booleanArrayOf(false) }
    LaunchedEffect(Unit) { mounted[0] = true }
    val scroll = rememberScrollState()
    if (keys.isEmpty() && available.isEmpty() && UserAppsState.working == null && UserAppsState.lastError == null) return
    Column(Modifier.fillMaxWidth().padding(top = if (compactDesktop()) 14.dp else 22.dp)) {
        Text(
            stringResource(R.string.user_apps_section).uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp,
            color = colors.onSurfaceVariant, modifier = Modifier.padding(start = if (narrow) 20.dp else 44.dp, bottom = 8.dp),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth().onGloballyPositioned { dockAt = it.boundsInRoot() }
                .edgeFade(scroll).horizontalScroll(scroll).padding(start = if (narrow) 20.dp else 44.dp, end = 20.dp, top = 2.dp, bottom = 4.dp),
        ) {
            keys.forEachIndexed { i, k ->
                key(k) {
                    val state = remember { MutableTransitionState(!mounted[0] || k in seen) }.apply { targetState = true }
                    LaunchedEffect(Unit) { seen += k }
                    AnimatedVisibility(state, enter = expandHorizontally(Motion.sp(0.75f)) + fadeIn(Motion.tw(300, 80))) {
                        Box(if (i == keys.lastIndex) Modifier.onGloballyPositioned { lastAt = it.boundsInRoot() } else Modifier) {
                            val e = installed.firstOrNull { "emu:${it.id}" == k }
                            val flatpak = flatpaks.firstOrNull { "flatpak:${it.id}" == k }
                            val app = apps.firstOrNull { "user:${it.key}" == k }
                            if (e != null) {
                                val system = if (e.systemRes != 0) stringResource(e.systemRes) else e.system.replaceFirstChar { c -> c.uppercase() }
                                DesktopCard(
                                    k, e.name,
                                    if (e.id == "retroarch") system else "$system · " + pluralStringResource(R.plurals.mode_added_count, e.games.size, e.games.size),
                                    art = e.iconRes, first = i == 0,
                                ) { at -> openFrom(at, e.iconRes, k) }
                            } else if (flatpak != null) DesktopCard(
                                k, flatpak.name, flatpak.summary ?: stringResource(R.string.flathub_name),
                                art = flatpak.icon ?: com.droiddeck.launcher.store.FlathubApi.iconUrl(flatpak.id), first = i == 0,
                            ) { at ->
                                com.droiddeck.launcher.store.StoreState.openRequest = flatpak.id
                                openFrom(at, flatpak.icon, "store")
                            } else if (app != null) DesktopCard(k, app.name, stringResource(app.kind.label()), art = app.icon, fallback = if (app.kind == UserApps.Kind.SCRIPT) Icons.Outlined.Terminal else Icons.Outlined.Apps, first = i == 0) { at ->
                                openFrom(at, app.icon, k)
                            }
                        }
                    }
                }
            }
            if (keys.isNotEmpty()) Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(120.dp).background(pal.line2))
            available.forEach { e ->
                key(e.id) {
                    val pkg = Library.packageId(e.id)?.let { id -> s.packages?.firstOrNull { it.id == id } }
                    val busyHere = pkg != null && s.packageBusyId == pkg.id
                    val canGet = pkg != null && !s.busy && s.packageBusyId == null && s.ready && !s.packageCatalogLoading && !s.sessionRunning
                    val system = if (e.systemRes != 0) stringResource(e.systemRes) else e.system.replaceFirstChar { c -> c.uppercase() }
                    DesktopCard(
                        "emu:${e.id}", e.name, if (busyHere) (s.packageStage ?: stringResource(R.string.store_installing)) else system,
                        art = e.iconRes, badge = if (busyHere) null else stringResource(R.string.comp_get),
                        progress = if (busyHere) s.packagePercent else null, first = keys.isEmpty() && e == available.first(),
                    ) { at ->
                        if (canGet && pkg != null && at != null) {
                            a.onInstallPackage(pkg.id)
                            val end = lastAt
                            val row = dockAt
                            Flights.fly(Flight(at, to = {
                                val r = row ?: return@Flight null
                                Offset((end?.right ?: r.left) + 70.dp.toPx(), r.center.y)
                            }))
                        } else openFrom(at, e.iconRes, "emu:${e.id}")
                    }
                }
            }
        }
        if (UserAppsState.working != null || UserAppsState.lastError != null) {
            Box(Modifier.padding(start = if (narrow) 20.dp else 44.dp, end = 20.dp, top = 6.dp)) { UserAppsProgressLine() }
        }
    }
}

@Composable
private fun HeroIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, tint: Color?, id: String, label: String? = null, onClick: (Rect?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val pal = LocalPalette.current
    val src = remember { MutableInteractionSource() }
    val hot = rememberHot(src)
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else if (hot) 1.04f else 1f, Motion.sp(0.5f, Spring.StiffnessMedium), label = "heroIcon")
    val shape = RoundedCornerShape(12.dp)
    val accent = tint ?: pal.signal
    var at by remember { mutableStateOf<Rect?>(null) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(56.dp).paneItem("btn:$id").onGloballyPositioned { at = it.boundsInRoot() }
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape).background(if (hot) accent.copy(alpha = 0.18f) else colors.surface.copy(alpha = 0.92f))
            .glideBorder(hot, shape, accent, pal.line2)
            .hoverable(src).clickable(interactionSource = src, indication = LocalIndication.current, role = Role.Button) { onClick(at) }
            .controllerConfirm { onClick(at) }
            .semantics { contentDescription = description },
    ) {
        // cn64: 有 label 时在图标下面加一行小字（远程通道用来显示"已开/已关"，
        // 之前只有 tint 变色，用户反馈分不清开还是关）
        if (label == null) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(26.dp))
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp))
                Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
            }
        }
    }
}

@Composable
private fun DesktopWall(icons: List<Any>) {
    val pal = LocalPalette.current
    val ground = remember(pal) { Brush.linearGradient(listOf(pal.surfaceVariant, pal.surface)) }
    TiltedWall(icons.size, if (icons.isEmpty()) 75_000 else 50_000, capW = 132.dp, capH = 84.dp, gap = 14.dp, corner = 8.dp) { i ->
        WallCapsule(ground, edge = pal.line2, icon = icons.getOrNull(i), bar = pal.background.copy(alpha = 0.7f))
    }
}

@Composable
private fun DesktopCard(
    key: String, name: String, detail: String, art: Any?,
    fallback: androidx.compose.ui.graphics.vector.ImageVector = Icons.Outlined.Apps,
    first: Boolean = false, badge: String? = null, progress: Int? = null, accent: Boolean = false, tint: Color? = null,
    onClick: (Rect?) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val pal = LocalPalette.current
    val src = remember { MutableInteractionSource() }
    val hot = rememberHot(src)
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else if (hot) 1.03f else 1f, Motion.sp(0.5f, Spring.StiffnessMedium), label = "deskCard")
    val shape = RoundedCornerShape(16.dp)
    var artAt by remember { mutableStateOf<Rect?>(null) }
    val width = if (LocalNarrowPane.current) 116.dp else 132.dp
    val artH = width * 0.62f
    val ground = tint?.copy(alpha = 0.25f) ?: if (accent) pal.signal.copy(alpha = 0.12f) else colors.surfaceVariant
    Column(
        Modifier.width(width).paneItem("tile:desktop:$key").then(if (first) Modifier.firstTile() else Modifier)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape).background(colors.surface).then(if (hot) Modifier.background(pal.signal.copy(alpha = 0.10f)) else Modifier)
            .glideBorder(hot, shape, pal.signal, pal.line)
            .hoverable(src).clickable(interactionSource = src, indication = LocalIndication.current, role = Role.Button) { onClick(artAt) }
            .controllerConfirm { onClick(artAt) }
            .semantics { contentDescription = name },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth().height(artH).onGloballyPositioned { artAt = it.boundsInRoot() }
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).background(ground),
        ) {
            when (art) {
                is Int -> {
                    Image(
                        painterResource(art), null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.8f; scaleY = 1.8f; alpha = 0.5f }
                            .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(18.dp) else Modifier),
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                    Image(painterResource(art), null, modifier = Modifier.size(artH * 0.6f))
                }
                null -> Icon(fallback, null, tint = tint ?: if (accent) pal.signal else colors.onSurfaceVariant, modifier = Modifier.size(artH * 0.42f))
                else -> {
                    AsyncImage(
                        model = art, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.8f; scaleY = 1.8f; alpha = 0.5f }
                            .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(18.dp) else Modifier),
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                    AsyncImage(model = art, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(artH * 0.6f))
                }
            }
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                if (progress != null) Box(Modifier.clip(RoundedCornerShape(99.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(4.dp)) {
                    if (progress >= 0) CircularProgressIndicator(progress = { progress / 100f }, strokeWidth = 2.dp, color = pal.signal, trackColor = pal.signal.copy(alpha = 0.25f), modifier = Modifier.size(16.dp))
                    else CircularProgressIndicator(strokeWidth = 2.dp, color = pal.signal, modifier = Modifier.size(16.dp))
                }
                else if (badge != null) Text(
                    badge, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = pal.onSignal, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(pal.signal).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp)) {
            Text(name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp, color = colors.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, fontSize = 12.sp, lineHeight = 15.sp, color = colors.onSurfaceVariant, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
        }
    }
}

@Composable
private fun DesktopFiles(s: FrontEndState, a: FrontEndActions, onAdd: () -> Unit = {}) {
    val ctx = LocalContext.current
    // cn55: 「添加应用」原来只挂在首页的 ＋ 按钮上，首页按效果图精简后没有它了，
    // 但它是添加自定义脚本/flatpak 的唯一入口 —— 挪到这里，功能不丢、首页不重复。
    SettingsGroup(stringResource(R.string.user_apps_section)) {
        SettingsRow(stringResource(R.string.user_apps_add), stringResource(R.string.user_apps_section)) {
            SecondaryButton(stringResource(R.string.user_apps_add), compact = true, onClick = onAdd)
        }
    }
    SettingsGroup(stringResource(R.string.setup_tool_files)) {
        SettingsRow(stringResource(R.string.setup_tool_files), stringResource(R.string.setup_tool_files_hint)) {
            SecondaryButton(stringResource(R.string.store_open), compact = true, onClick = a.onFiles)
        }
        SettingsRow(stringResource(R.string.setup_tool_roms), s.romsDir ?: stringResource(R.string.setup_tool_roms_hint)) {
            SecondaryButton(stringResource(R.string.setup_choose), compact = true, onClick = a.onRoms)
        }
    }
    if (s.desktopPresent) SettingsGroup(stringResource(R.string.content_linux_desktop)) {
        val size by produceState<Long?>(null) { value = withContext(Dispatchers.IO) { runCatching { com.droiddeck.launcher.runtime.DesktopCatalog.desktopSize(ctx) }.getOrNull() } }
        SettingsRow(stringResource(R.string.desktop_size), size?.let { FileUtils.sizeToString(it) } ?: "…") {}
        SettingsRow(stringResource(R.string.desktop_remove_title), stringResource(R.string.desktop_remove_text)) {
            UninstallDesktop(enabled = !s.runtimeActionsBlocked, onUninstall = a.onRemoveDesktop)
        }
    }
}

@Composable
private fun UninstallDesktop(enabled: Boolean, onUninstall: () -> Unit) {
    val canUninstall by rememberUpdatedState(enabled)
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.common_uninstall)
    val title = stringResource(R.string.desktop_uninstall_title)
    val note = stringResource(R.string.desktop_remove_text)
    val keep = stringResource(R.string.flathub_keep)
    var at by remember { mutableStateOf<Rect?>(null) }
    Box(Modifier.onGloballyPositioned { at = it.boundsInRoot() }) {
        SecondaryButton(label, enabled = enabled, compact = true) {
            val from = at ?: return@SecondaryButton
            Steps.ask(StepAsk(
                anchor = from, side = StepSide.Left, accent = colors.error, pillCorner = 12.dp, items = 3,
                handle = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.error, maxLines = 1) },
            ) {
                StepTitle(title)
                Text(note, fontSize = 13.sp, color = colors.onSurfaceVariant, modifier = Modifier.stepItem(1).padding(start = 4.dp, bottom = 12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth().stepItem(2)) {
                    StepChoice(keep, enabled = open, modifier = Modifier.focusRequester(first)) { Steps.fold() }
                    StepChoice(label, danger = true, enabled = open && canUninstall) { Steps.fold(); onUninstall() }
                }
            })
        }
    }
}

@Composable
private fun UserAppsProgressLine() {
    val colors = MaterialTheme.colorScheme
    val working = UserAppsState.working
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        if (working != null) {
            val stage = UserAppsState.stage ?: stringResource(R.string.user_apps_starting)
            val percent = UserAppsState.percent
            Text(
                if (percent >= 0) stringResource(R.string.user_apps_progress_percent, working, stage, percent) else stringResource(R.string.user_apps_progress, working, stage),
                fontSize = 12.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (percent >= 0) androidx.compose.material3.LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth().height(4.dp))
            else androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp))
        } else UserAppsState.lastError?.let { Note(it) }
    }
}
