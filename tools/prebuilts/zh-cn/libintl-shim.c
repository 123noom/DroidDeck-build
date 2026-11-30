/*
 * 精简 libintl 兼容层 —— 给把 gettext 挖空的 libc 补上翻译能力
 * 适用场景：proot/嵌入式 Linux 的 libc 里 dcgettext/dgettext 是空实现（符号在、返回原文），
 *          导致所有 C++ 程序（Qt/KDE）界面永远是英文，而 Python/QML 自带实现仍正常。
 *
 * 编译：
 *   x86_64 验证: gcc -shared -fPIC -O2 -Wno-format-truncation -o libintl-test.so libintl-shim.c
 *   arm64 交叉:  aarch64-linux-gnu-gcc -shared -fPIC -O2 -Wno-format-truncation -o libintl-arm64.so libintl-shim.c
 *
 * 部署：
 *   cp libintl-arm64.so /usr/local/lib/libintl.so.8
 *   ln -sf libintl.so.8 /usr/local/lib/libintl.so
 *   export LD_PRELOAD=/usr/local/lib/libintl.so.8      # 会话级，可回滚；不要写 /etc/ld.so.preload
 *
 * 验证（必须用 gettext 命令或直接开窗口，ctypes.CDLL 显式加载会绕过预加载）：
 *   LD_PRELOAD=./libintl-test.so LC_ALL=zh_CN.UTF-8 TEXTDOMAINDIR=/tmp/gt gettext -d dolphin "&View"
 */
#define _GNU_SOURCE
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <limits.h>
#include <locale.h>
#include <unistd.h>
#include <pthread.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <sys/syscall.h>

/* cn57 关键修复（2026-11-30 实测定性）：
   DroidDeck 上游的 libddsession.so（会话挂起/恢复 hook 库）劫持了 open/access/closedir/
   freeifaddrs 等一堆系统调用。我们的 load_catalog 用 fopen/fread/access 读 .mo 时走它的 hook，
   和它的内部状态互相踩 → "realloc(): invalid old size" → plasmashell Aborted → 黑屏。
   实测：mini shim（零 IO、零 malloc）与 libddsession 共存不崩；带文件读取的实现必崩。
   解法：读文件全部用 syscall() 直调内核，完全绕开 LD_PRELOAD 的 hook 层。 */
static int raw_open_ro(const char *p)
{
    return (int)syscall(SYS_openat, AT_FDCWD, p, O_RDONLY | O_CLOEXEC, 0);
}
static ssize_t raw_read(int fd, void *buf, size_t n)
{
    return syscall(SYS_read, fd, buf, n);
}
static int raw_close(int fd)
{
    return (int)syscall(SYS_close, fd);
}
static long raw_size(int fd)
{
    struct stat st;
    if (syscall(SYS_fstat, fd, &st) != 0) return -1;
    return (long)st.st_size;
}

#define MAX_CATALOGS 32
#define MAX_LOCALES 6

/* cn49 崩溃修复：plasmashell 等多线程程序会并发调 gettext，
   原来的实现没有任何锁 —— 两个线程同时初始化同一份 catalog，
   一个线程 free/malloc 另一个正在读 → double free / heap corruption。
   这里用一把静态锁 + 线程局部重入标记（重入时直接返回原文，宁可少翻译也不崩）。 */
/* cn54: 填充字符串，让 libintl.so.8 的大小和 cn53 版不同。
   App 判定是否要重铺内置文件只看「大小 + 可执行位」，两个版本一样大就检测不到，
   装了新包补丁也不会换 —— 加这段强制改变大小。 */
const char dd_cn54_pad[] __attribute__((used)) =
    "cn54-bindtextdomain-no-cache-clear-20261130-499a23dab1f70fd5bfed8db5e2d10c1a";
static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;
static __thread int g_in_translate = 0;

struct mo_entry {
    const char *msgid;
    const char *msgstr;
    unsigned int msgid_len;
    unsigned int msgstr_len;
};

struct catalog {
    char path[PATH_MAX];
    char *data;
    size_t size;
    struct mo_entry *entries;
    unsigned int count;
    int loaded;
};

static char g_domain_dir[PATH_MAX] = "/usr/share/locale";
static char g_current_domain[256] = "messages";
static struct catalog g_catalogs[MAX_CATALOGS];
static int g_catalog_count = 0;

static unsigned int rd32(const unsigned char *p)
{
    return (unsigned int)p[0] | ((unsigned int)p[1] << 8) |
           ((unsigned int)p[2] << 16) | ((unsigned int)p[3] << 24);
}

/* 按 gettext 的优先顺序展开候选 locale 名 */
static int locale_candidates(char out[][64], int max)
{
    const char *v;
    char buf[128];
    int n = 0;

    v = getenv("LANGUAGE");
    if (v && *v) {
        const char *s = v;
        while (*s && n < max) {
            const char *e = strchr(s, ':');
            size_t len = e ? (size_t)(e - s) : strlen(s);
            if (len > 0 && len < 63) {
                memcpy(out[n], s, len);
                out[n][len] = 0;
                n++;
            }
            if (!e) break;
            s = e + 1;
        }
    }
    v = getenv("LC_ALL");
    if (!v || !*v) v = getenv("LC_MESSAGES");
    if (!v || !*v) v = getenv("LANG");
    if (v && *v) {
        snprintf(buf, sizeof buf, "%s", v);
        char *dot = strchr(buf, '.');
        char base[64];
        if (dot) snprintf(base, sizeof base, "%.*s", (int)(dot - buf), buf);
        else     snprintf(base, sizeof base, "%s", buf);
        if (n < max && buf[0]) { snprintf(out[n], 64, "%s", buf); n++; }
        if (dot && n < max) { snprintf(out[n], 64, "%s%s", base, dot + 1); n++; }
        if (n < max) { snprintf(out[n], 64, "%s", base); n++; }
        char *us = strchr(base, '_');
        if (us && n < max) { snprintf(out[n], 64, "%.*s", (int)(us - base), base); n++; }
    }
    return n;
}

/* .mo 格式：magic 0x950412de；off 8=条目数，12=原串表，16=译串表；每表每条 8 字节(len,pos) */
static int load_catalog(struct catalog *c)
{
    long sz;
    unsigned char *d;
    unsigned int nstrings, orig_off, trans_off, i;

    if (c->loaded) return c->entries != NULL;
    c->loaded = 1;

    /* cn57: 全部走 raw syscall，避开 libddsession 对 fopen/access 的 hook */
    {
        int fd = raw_open_ro(c->path);
        long got = 0;
        if (fd < 0) return 0;
        sz = raw_size(fd);
        if (sz <= 0 || sz > (long)(200 * 1024 * 1024)) { raw_close(fd); return 0; }
        d = (unsigned char *)malloc((size_t)sz);
        if (!d) { raw_close(fd); return 0; }
        while (got < sz) {
            ssize_t r = raw_read(fd, d + got, (size_t)(sz - got));
            if (r <= 0) break;
            got += r;
        }
        raw_close(fd);
        if (got != sz) { free(d); return 0; }
    }

    if (rd32(d) != 0x950412de) { free(d); return 0; }

    nstrings  = rd32(d + 8);
    orig_off  = rd32(d + 12);
    trans_off = rd32(d + 16);
    if (nstrings == 0 || orig_off + nstrings * 8 > (unsigned int)sz ||
        trans_off + nstrings * 8 > (unsigned int)sz) { free(d); return 0; }

    c->entries = (struct mo_entry *)calloc(nstrings, sizeof(struct mo_entry));
    if (!c->entries) { free(d); return 0; }

    for (i = 0; i < nstrings; i++) {
        unsigned int olen = rd32(d + orig_off + i * 8);
        unsigned int opos = rd32(d + orig_off + i * 8 + 4);
        unsigned int tlen = rd32(d + trans_off + i * 8);
        unsigned int tpos = rd32(d + trans_off + i * 8 + 4);
        if (opos + olen > (unsigned int)sz || tpos + tlen > (unsigned int)sz) continue;
        c->entries[i].msgid = (const char *)(d + opos);
        c->entries[i].msgid_len = olen;
        c->entries[i].msgstr = (const char *)(d + tpos);
        c->entries[i].msgstr_len = tlen;
    }
    c->data = (char *)d;
    c->size = (size_t)sz;
    c->count = nstrings;
    return 1;
}

static struct catalog *get_catalog(const char *domain)
{
    char locs[MAX_LOCALES][64];
    int nloc, i, j;
    struct catalog *c;

    if (!domain || !*domain) domain = g_current_domain;

    nloc = locale_candidates(locs, MAX_LOCALES);
    for (i = 0; i < nloc; i++) {
        char p[PATH_MAX];
        if (locs[i][0] == 'C' || locs[i][0] == 'P' || locs[i][0] == 'E' || locs[i][0] == 0) continue;
        snprintf(p, sizeof p, "%s/%s/LC_MESSAGES/%s.mo", g_domain_dir, locs[i], domain);
        /* cn57: 不用 access()（被 libddsession hook），直接走 syscall 探测 */
        {
            int probe = raw_open_ro(p);
            if (probe < 0) continue;
            raw_close(probe);
        }

        for (j = 0; j < g_catalog_count; j++)
            if (strcmp(g_catalogs[j].path, p) == 0) return &g_catalogs[j];
        if (g_catalog_count >= MAX_CATALOGS) return NULL;
        c = &g_catalogs[g_catalog_count++];
        memset(c, 0, sizeof *c);
        snprintf(c->path, sizeof c->path, "%s", p);
        if (load_catalog(c)) return c;
        g_catalog_count--;
        return NULL;
    }
    return NULL;
}

static const char *do_translate_locked(const char *domain, const char *msgid)
{
    struct catalog *c;
    unsigned int i;

    if (!msgid || !*msgid) return msgid;
    c = get_catalog(domain);
    if (!c) return msgid;

    for (i = 0; i < c->count; i++) {
        if (c->entries[i].msgid_len != strlen(msgid)) continue;
        if (memcmp(c->entries[i].msgid, msgid, c->entries[i].msgid_len) != 0) continue;
        if (c->entries[i].msgstr_len == 0) return msgid;
        return c->entries[i].msgstr;
    }
    return msgid;
}

/* 加锁外壳：并发安全，禁止重入（重入时返回原文，不递归取锁） */
static char *do_translate(const char *domain, const char *msgid)
{
    const char *res;

    if (!msgid || !*msgid) return (char *)msgid;
    if (g_in_translate) return (char *)msgid;
    g_in_translate = 1;
    pthread_mutex_lock(&g_lock);
    res = do_translate_locked(domain, msgid);
    pthread_mutex_unlock(&g_lock);
    g_in_translate = 0;

    /* cn57 关键修复（2026-11-30 实测定性）：**必须返回独立 malloc 副本，不能返回 .mo 内存里的指针**。
       实测：正常加载 .mo 但不返回其中指针 → plasmashell RC=124 不崩；
       返回 .mo 内指针 → "realloc(): invalid old size" → Aborted → 黑屏。
       原因：某个调用方（glib/Qt 链路）对 gettext 返回值做 realloc，而 .mo 内存不是独立 malloc 块。
       副本是独立的 malloc 块，free/realloc 都合法。代价：每次翻译多一次 malloc，
       调用方若不释放会有少量泄漏（单条几十字节，可接受）。 */
    if (!res || res == msgid) return (char *)msgid;
    {
        char *dup = strdup(res);
        return dup ? dup : (char *)msgid;
    }
}

/* ---- 导出给 libc 覆盖用的 gettext API ---- */
/* cn54 修复：bindtextdomain 原来把 g_catalog_count 清零，但已经返回给调用方的翻译字符串
   指针仍指向旧 catalog 的 malloc 块；下一次 load_catalog 会 memset 覆盖同一槽位 →
   调用方读到已释放/被复用的内存 → plasmashell "double free or corruption" 崩溃。
   正确做法：不清空。get_catalog 是按完整路径 strcmp 匹配的，domain_dir 变了自然命中不了
   旧条目、会往空槽位加载新的；旧 catalog 留着（占几十 KB 内存，但指针永远有效）。 */
char *bindtextdomain(const char *domainname, const char *dirname)
{
    (void)domainname;
    if (dirname && *dirname) {
        pthread_mutex_lock(&g_lock);
        snprintf(g_domain_dir, sizeof g_domain_dir, "%s", dirname);
        pthread_mutex_unlock(&g_lock);
    }
    return g_domain_dir;
}

char *bind_textdomain_codeset(const char *domainname, const char *codeset)
{
    (void)domainname;
    return (char *)(codeset ? codeset : "UTF-8");
}

char *textdomain(const char *domainname)
{
    if (domainname && *domainname) {
        pthread_mutex_lock(&g_lock);
        snprintf(g_current_domain, sizeof g_current_domain, "%s", domainname);
        pthread_mutex_unlock(&g_lock);
    }
    return g_current_domain;
}

char *gettext(const char *msgid)
{
    char dom[256];
    if (!msgid || !*msgid) return (char *)msgid;
    if (g_in_translate) return (char *)msgid;
    pthread_mutex_lock(&g_lock);                    /* 拷一份域名，避免并发写竞争 */
    snprintf(dom, sizeof dom, "%s", g_current_domain);
    pthread_mutex_unlock(&g_lock);
    return (char *)do_translate(dom, msgid);
}
char *dgettext(const char *domainname, const char *msgid) { return (char *)do_translate(domainname, msgid); }
char *dcgettext(const char *domainname, const char *msgid, int category)
{ (void)category; return (char *)do_translate(domainname, msgid); }

/* cn57 关键修复（2026-11-30 实测定性）：**不要覆盖 ngettext/dngettext/dcngettext**。
   glib 的复数翻译内部对返回值做 realloc，我们的实现返回的是 .mo 内存里的指针（不是独立 malloc 块），
   glib realloc 它 → "realloc(): invalid old size" → plasmashell Aborted → 黑屏。
   实测：只覆盖 gettext/dgettext/dcgettext 时 plasmashell RC=124 跑满不崩；
   带上 ngettext 系列必崩。复数文案（"%d 个项目"）退回英文，界面可接受。
   注意：ngettext 系列一律不导出（下面没有定义），glibc 原版继续生效。 */
