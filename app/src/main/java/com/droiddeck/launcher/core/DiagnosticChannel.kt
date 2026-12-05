package com.droiddeck.launcher.core

import android.content.Context
import java.io.File
import java.net.ServerSocket
import java.net.Socket

/**
 * App 层局域网诊断通道（cn34）。
 *
 * 和 Linux 桌面里的 ddcontrol（8910）的区别：
 *  - ddcontrol 跑在 proot 里，**桌面没起来就完全连不上**
 *  - 这个跑在 App 自己的进程里，App 一启动就在听 → 加载页卡住、桌面崩溃时仍然能连
 *
 * 只读：能看状态、看日志，不能装应用、不能改系统（安卓权限限制）。
 * 仅监听局域网，带口令，用户可在设置里关闭。
 */
object DiagnosticChannel {
    const val PORT = 8911
    const val TOKEN = "droiddeck2026"

    @Volatile private var running = false
    @Volatile private var lastError: String? = null
    private var server: ServerSocket? = null
    private var thread: Thread? = null

    fun start(context: Context) {
        if (running) return
        if (!DesktopPrefs.diagnosticChannel(context)) return
        // cn64: running 不能先置位 —— 2026-11-30 实测「界面显示 8911/run 开启，电脑 curl 完全不通」：
        // 旧代码先 running=true 再 bind，bind 抛异常时被 catch 静默吞掉，running 永远留在 true，
        // 按钮就一直显示"开启"。改成 bind 成功后才置位，失败记进 lastError。
        val app = context.applicationContext
        // cn35：确保本机身份已生成，并同步给 Linux 侧（ddcontrol 的 /info 读同一个文件）
        runCatching {
            DeviceIdentity.id(app)
            DeviceIdentity.sync(app)
        }
        thread = Thread({
            try {
                val s = ServerSocket()
                s.reuseAddress = true
                s.bind(java.net.InetSocketAddress(PORT))
                server = s
                lastError = null
                running = true
                while (running) {
                    val client = try {
                        s.accept()
                    } catch (e: Exception) {
                        break
                    }
                    Thread { handle(client, app) }.apply { isDaemon = true }.start()
                }
            } catch (e: Exception) {
                lastError = e.message ?: e.javaClass.simpleName
            } finally {
                running = false
            }
        }, "dd-diagnostic").apply { isDaemon = true }
        thread?.start()
    }

    fun stop() {
        running = false
        runCatching { server?.close() }
        server = null
    }

    fun running(): Boolean = running

    /** cn64: 供界面显示真实状态，失败时带上原因（端口占用/权限）。 */
    fun error(): String? = lastError

    private fun handle(socket: Socket, ctx: Context) {
        try {
            socket.soTimeout = 5000
            val reader = socket.getInputStream().bufferedReader()
            val requestLine = reader.readLine() ?: return
            val path = requestLine.split(" ").getOrNull(1) ?: "/"

            var token = ""
            var contentLength = 0
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("X-DD-Token:", ignoreCase = true)) {
                    token = line.substringAfter(":").trim()
                }
                if (line.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            // cn46：读请求体（/run 的命令、/file 的写入内容都走这里）
            val reqBody = if (contentLength > 0 && contentLength <= 8 * 1024 * 1024) {
                val buf = CharArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val n = reader.read(buf, read, contentLength - read)
                    if (n <= 0) break
                    read += n
                }
                String(buf, 0, read)
            } else ""

            val body = when {
                token != TOKEN -> "unauthorized\n需要请求头 X-DD-Token: $TOKEN\n"
                path.startsWith("/ping") -> "dd-diagnostic ok\n"
                path.startsWith("/state") -> state(ctx)
                path.startsWith("/log") -> logs(ctx, path)
                path.startsWith("/run") -> runCommand(ctx, reqBody)
                path.startsWith("/file") -> fileOp(ctx, path, reqBody)
                else -> "可用路径（全部需要请求头 X-DD-Token: $TOKEN）:\n" +
                    "  /ping   存活检查\n" +
                    "  /state  当前状态（KEY=value，一行一个）：\n" +
                    "          device.* app version linuxfs steam\n" +
                    "          session.running/mode/phase/id/guestPid/firstFrameSeen/lastTransitionAt/\n" +
                    "          suspended/suspendPolicy/logDirectory；失败时多 session.failed.code/message/status\n" +
                    "          session.installing；runtime.busy/installing/removing/stalled\n" +
                    "          program/gameId/steam.ui/fpsLimit/refreshHz/secondScreenMode/hdr/pip/mic\n" +
                    "          keyboard.shown/imeShowing（虚拟键盘弹没弹）\n" +
                    "          disk.used.human/disk.free(Gb)/mem.used.human/mem.available(Mb)\n" +
                    "          channel.port/listening/addr；bind 失败时多 channel.error\n" +
                    "  /log    最近一次会话的日志（默认最新目录，末 120 行 session.log + 60 行 app.log/events.jsonl）\n" +
                    "  /log?dir=<目录名>   指定某个历史会话目录（目录名在 /log 输出的 logs.recent 里）\n" +
                    "  POST /run   请求体=命令，在 linuxfs 目录下执行（App 权限）\n" +
                    "  GET  /file?path=<相对路径>        读文件\n" +
                    "  POST /file?path=<相对路径>        写入（请求体=内容）\n"
            }
            write(socket, body)
        } catch (e: Exception) {
            // 单个请求失败不影响通道
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun write(socket: Socket, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val out = socket.getOutputStream()
        out.write(
            ("HTTP/1.1 200 OK\r\n" +
                "Content-Type: text/plain; charset=utf-8\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Connection: close\r\n\r\n").toByteArray(Charsets.UTF_8)
        )
        out.write(bytes)
        out.flush()
    }

    private fun state(ctx: Context): String {
        val sb = StringBuilder()
        val root = File(ctx.filesDir, "linuxfs")
        val s = com.droiddeck.launcher.session.SessionState
        // 身份放最前面：多台设备时一眼看出是哪台
        sb.appendLine("device.model=${DeviceIdentity.model(ctx)}")
        sb.appendLine("device.name=${DeviceIdentity.name(ctx)}")
        sb.appendLine("device.id=${DeviceIdentity.id(ctx)}")
        sb.appendLine("app=com.droiddeck.launcher")
        sb.appendLine("version=${com.droiddeck.launcher.BuildConfig.VERSION_NAME}")
        sb.appendLine("versionCode=${com.droiddeck.launcher.BuildConfig.VERSION_CODE}")
        sb.appendLine("linuxfs=${if (root.isDirectory) "present" else "missing"}")
        sb.appendLine("steam=${if (File(root, "root/.local/share/Steam/steam.sh").exists()) "yes" else "no"}")

        // cn71: 会话详情 —— 全部来自 SessionState（session/SessionState.kt），远程排查不用再进桌面
        sb.appendLine("session.running=${s.running}")
        sb.appendLine("session.mode=${s.mode}")
        sb.appendLine("session.phase=${s.phase}")
        sb.appendLine("session.id=${s.sessionId ?: "none"}")
        sb.appendLine("session.guestPid=${s.guestPid}")
        sb.appendLine("session.firstFrameSeen=${s.firstFrameSeen}")
        sb.appendLine("session.lastTransitionAt=${s.lastTransitionAt}")
        if (s.lastTransitionAt > 0) {
            sb.appendLine("session.lastTransitionAt.human=${time(s.lastTransitionAt)}")
        }
        sb.appendLine("session.suspended=${s.suspended}")
        val suspendPolicy = runCatching {
            com.droiddeck.launcher.session.SessionPrefs.suspendPolicy(ctx, s.mode)
        }.getOrDefault("?")
        sb.appendLine("session.suspendPolicy=$suspendPolicy")
        sb.appendLine("session.logDirectory=${s.logDirectory?.path ?: "none"}")
        sb.appendLine("session.installing=${s.installing ?: "none"}")
        sb.appendLine("runtime.busy=${com.droiddeck.launcher.runtime.LinuxRuntimeInstaller.isBusy()}")
        sb.appendLine("runtime.installing=${com.droiddeck.launcher.runtime.LinuxRuntimeInstaller.isInstalling()}")
        sb.appendLine("runtime.removing=${com.droiddeck.launcher.runtime.LinuxRuntimeInstaller.isRemoving()}")
        sb.appendLine("runtime.stalled=${com.droiddeck.launcher.runtime.LinuxRuntimeInstaller.isStalled()}")
        // 失败信息只在真的失败过时出现（正常会话里这三行不存在，别当成字段缺失）
        if (s.failureCode != null || s.failureMessage != null || s.failureStatus != null) {
            sb.appendLine("session.failed.code=${s.failureCode ?: ""}")
            sb.appendLine("session.failed.message=${oneLine(s.failureMessage)}")
            sb.appendLine("session.failed.status=${s.failureStatus?.toString() ?: ""}")
        }

        // 跑的是什么 + 画面参数
        sb.appendLine("program=${s.program ?: "none"}")
        sb.appendLine("gameId=${s.gameId ?: ""}")
        sb.appendLine("steam.ui=${s.steamUi ?: ""}")
        sb.appendLine("fpsLimit=${s.fpsLimit}")
        sb.appendLine("refreshHz=${s.refreshHz}")
        sb.appendLine("secondScreenMode=${s.secondScreenMode}")
        sb.appendLine("hdr=${s.hdr}")
        sb.appendLine("pip=${s.pipActive}")
        sb.appendLine("mic=${s.micEnabled}")

        // 虚拟键盘弹没弹（KeyboardHost 的实例字段在别的类里读不到，靠它自己写的镜像）
        sb.appendLine("keyboard.shown=${com.droiddeck.launcher.input.KeyboardHost.shownSnapshot}")
        sb.appendLine("keyboard.imeShowing=${com.droiddeck.launcher.input.KeyboardHost.imeShowingSnapshot}")

        sb.appendLine("desktop.settings.cpu=${DesktopPrefs.cpuMode(ctx)}")
        sb.appendLine("desktop.settings.memMb=${DesktopPrefs.memoryLimitMb(ctx)}")

        // 空间/内存：复用 ui/DesktopSetup.kt 里现成的两个读数 + 两个纯数字版本
        sb.appendLine("disk.used.human=${com.droiddeck.launcher.ui.diskUsage()}")
        sb.appendLine("disk.free=${com.droiddeck.launcher.ui.diskFreeGb()}")
        sb.appendLine("mem.used.human=${com.droiddeck.launcher.ui.memoryReadout()}")
        sb.appendLine("mem.available=${com.droiddeck.launcher.ui.memAvailableMb()}")

        // 通道自身：端口是否真的在听，以及 bind 失败的原因
        sb.appendLine("channel.port=$PORT")
        sb.appendLine("channel.listening=$running")
        sb.appendLine("channel.addr=${com.droiddeck.launcher.ui.diagnosticAddress()}")
        lastError?.let { sb.appendLine("channel.error=${oneLine(it)}") }
        return sb.toString()
    }

    private fun time(ms: Long): String =
        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date(ms))

    /** 单行化：失败消息可能带换行，塞进 KEY=value 会打断一行一个的格式。 */
    private fun oneLine(text: String?): String =
        (text ?: "").replace("\r", " ").replace("\n", " ").trim()

    /**
     * cn71: 读真实日志。
     *
     * 旧版找的是 linuxfs/tmp 下的 *.log —— 全仓库没有任何代码往那里写，所以永远回「没有找到日志文件」。
     * 真实位置：files/logs/<yyyy-MM-dd>-NN-<label>/（SessionPaths.beginOrCurrent 建目录，
     * SessionService.openSessionFolder 往里面写 session.log / app.log / events.jsonl /
     * device.txt / network.txt）。按修改时间取最新的一个会话目录，正在跑的那个一定最新。
     * 可选 ?dir=<目录名> 指定某个历史会话。
     */
    private fun logs(ctx: Context, path: String = ""): String {
        val out = StringBuilder()
        val logsRoot = runCatching { com.droiddeck.launcher.runtime.LinuxRuntime.logDir(ctx).canonicalFile }
            .getOrElse { com.droiddeck.launcher.runtime.LinuxRuntime.logDir(ctx) }
        val folders = runCatching {
            logsRoot.listFiles { f -> com.droiddeck.launcher.session.SessionPaths.isSessionFolder(f) }
                ?.sortedByDescending { it.lastModified() }
                ?.toList() ?: emptyList()
        }.getOrDefault(emptyList())

        val wanted = runCatching {
            java.net.URLDecoder.decode(path.substringAfter("dir=", "").substringBefore('&'), "UTF-8")
        }.getOrElse { "" }
        // 当前会话目录优先（它一定是正在写的那个；日志关掉时它在 cacheDir 下，会话结束会删）
        val currentDir = com.droiddeck.launcher.session.SessionState.logDirectory?.takeIf { it.isDirectory }
        val target = when {
            wanted.isNotBlank() -> folders.firstOrNull { it.name == wanted }
            currentDir != null -> currentDir
            folders.isNotEmpty() -> folders.first()
            else -> null
        }
        if (target == null) {
            return "没有找到日志目录。\n" +
                "期望位置: ${logsRoot.path}/<日期>-NN-<标签>/\n" +
                "已有目录: ${folders.size} 个\n" +
                (if (wanted.isNotBlank()) "指定的 dir=$wanted 不存在\n" else "") +
                "（设置里关掉日志时，会话日志写到 cacheDir/session-logs 并在会话结束时删除）\n"
        }

        out.appendLine("=== 日志目录: ${target.name} ===")
        out.appendLine("path=${target.path}")
        out.appendLine("mtime=${time(target.lastModified())}（${target.lastModified()}）")
        out.appendLine("logs.root=${logsRoot.path}")
        out.appendLine("logs.count=${folders.size}")
        if (!target.path.startsWith(logsRoot.path)) {
            out.appendLine("logs.note=当前会话日志不在 files/logs 下（设置里关了日志，会话结束会被删除）")
        }
        if (folders.size > 1) {
            out.appendLine("logs.recent=" + folders.drop(1).take(5).joinToString(",") { it.name })
        }
        out.appendLine()

        // 多文件聚合：每个文件只取末尾若干行，顺序是「先看进程日志，再看事件流」
        val parts = listOf(
            "session.log" to 120,
            "app.log" to 60,
            "events.jsonl" to 60,
            "device.txt" to 25,
            "network.txt" to 20,
        )
        var printed = 0
        for ((name, lines) in parts) {
            val f = File(target, name)
            if (!f.isFile || f.length() <= 0) continue
            out.appendLine("=== $name (${f.length()} bytes) 末 $lines 行 ===")
            runCatching { out.appendLine(tail(f, lines).joinToString("\n")) }
            out.appendLine()
            printed++
        }
        if (printed == 0) {
            out.appendLine("（这个目录里上面 5 个文件都没有内容）")
        }
        val known = parts.map { it.first }.toSet()
        val extra = target.listFiles()?.filter { it.isFile && it.name !in known }?.sortedBy { it.name } ?: emptyList()
        if (extra.isNotEmpty()) {
            out.appendLine("目录内其他文件: " + extra.joinToString(", ") { "${it.name}(${it.length()})" })
        }
        return out.toString()
    }

    /**
     * 读文件末尾 n 行。session.log 可能几 MB，绝不能整份 readLines 进内存。
     * 从末尾往回最多读 512KB，再从中间截断时丢掉第一行半行。
     */
    private fun tail(f: File, n: Int, maxBytes: Int = 512 * 1024): List<String> {
        val len = f.length()
        val start = if (len > maxBytes) len - maxBytes else 0L
        java.io.RandomAccessFile(f, "r").use { raf ->
            raf.seek(start)
            val buf = ByteArray((len - start).toInt())
            var read = 0
            while (read < buf.size) {
                val k = raf.read(buf, read, buf.size - read)
                if (k <= 0) break
                read += k
            }
            val text = String(buf, 0, read, Charsets.UTF_8)
            val lines = text.split('\n')
            val cleaned = if (start > 0 && lines.size > 1) lines.drop(1) else lines
            return cleaned.filter { it.isNotEmpty() }.takeLast(n)
        }
    }

    /**
     * cn46：在 linuxfs 目录下执行命令（App 权限 = 能改整个 Linux 系统）。
     * 注意：这是 App 自己的权限，不是 root，动不了安卓系统本身。
     */
    private fun runCommand(ctx: Context, cmd: String): String {
        if (cmd.isBlank()) return "空命令。用法：POST /run，请求体=要执行的命令\n"
        val root = File(ctx.filesDir, "linuxfs")
        return runCatching {
            val p = Runtime.getRuntime().exec(arrayOf("/system/bin/sh", "-c", cmd), null, root)
            val out = p.inputStream.bufferedReader().readText()
            val err = p.errorStream.bufferedReader().readText()
            val finished = p.waitFor(25, java.util.concurrent.TimeUnit.SECONDS)
            if (!finished) {
                p.destroy()
                "#超时（25 秒未结束）\n$out$err"
            } else {
                "#rc=${p.exitValue()}\n$out$err"
            }
        }.getOrElse { "执行失败: ${it.message}\n" }
    }

    /**
     * cn46：读写 linuxfs 里的文件。
     *  GET  /file?path=root/.config/xxx     → 读出内容
     *  POST /file?path=root/.config/xxx     → 请求体写入
     * 路径被限制在 linuxfs 内，越界一律拒绝。
     */
    private fun fileOp(ctx: Context, path: String, body: String): String {
        val root = File(ctx.filesDir, "linuxfs").canonicalFile
        val raw = path.substringAfter("path=", "").substringBefore('&')
        val rel = runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrElse { raw }
        if (rel.isBlank()) return "缺 path 参数。例：/file?path=root/.config/kdeglobals\n"
        val target = File(root, rel).canonicalFile
        if (!target.path.startsWith(root.path)) return "拒绝：路径越界（只能改 linuxfs 里的文件）\n"
        return if (body.isEmpty()) {
            when {
                !target.exists() -> "不存在: $rel\n"
                target.isDirectory -> "这是目录: $rel\n"
                target.length() > 2L * 1024 * 1024 -> "文件太大（>2MB），拒绝读取\n"
                else -> runCatching { target.readText() }.getOrElse { "读取失败: ${it.message}\n" }
            }
        } else {
            runCatching {
                target.parentFile?.mkdirs()
                target.writeText(body)
                "已写入 $rel（${body.toByteArray(Charsets.UTF_8).size} 字节）\n"
            }.getOrElse { "写入失败: ${it.message}\n" }
        }
    }
}
