/*
 * arbkold —— 独立 KO 加载器。
 *
 * 为什么不放进 SO：
 * 链的主程序在 stage8 之后要放开 root shell 交给 App 层（动态走 ksud late-load）。
 * SO 一旦在 root shell 之后再执行自己的动作，late-load 路线就没法用了。
 * 所以把「静态加载」整个拆出来做成独立可执行文件，由 App 在 root shell 里调用：
 *
 *   动态：ksud late-load（管理器自己的 KO）
 *   静态：arbkold --ko <KO> --table <筛选后的符号表>
 *
 * 它读的符号表是 App 层用整机全量表筛出来的（offsets-runtime/ko_*.conf），
 * 内容就是 「符号名 0x地址」，只包含这个 KO 真正需要的那些符号。
 *
 * 编译（不加 -lpthread，必须 -static）：
 *   aarch64-linux-android33-clang -O2 -static arbkold.c -o arbkold
 */

#include <elf.h>
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <unistd.h>

#define MAX_SYMBOLS 4096

struct sym_ent {
    char name[128];
    uint64_t addr;
};

static struct sym_ent g_syms[MAX_SYMBOLS];
static int g_sym_count;
static uint64_t g_slide;

static int read_file(const char *path, unsigned char **out, size_t *out_size) {
    int fd = open(path, O_RDONLY | O_CLOEXEC);
    struct stat st;
    unsigned char *buf;
    size_t done = 0;

    if (fd < 0)
        return -1;
    if (fstat(fd, &st) || st.st_size <= 0) {
        close(fd);
        return -1;
    }
    buf = malloc((size_t)st.st_size);
    if (!buf) {
        close(fd);
        return -1;
    }
    while (done < (size_t)st.st_size) {
        ssize_t n = read(fd, buf + done, (size_t)st.st_size - done);

        if (n < 0 && errno == EINTR)
            continue;
        if (n <= 0)
            break;
        done += (size_t)n;
    }
    close(fd);
    if (done != (size_t)st.st_size) {
        free(buf);
        return -1;
    }
    *out = buf;
    *out_size = done;
    return 0;
}

/* 表格式：每行 "符号名 0x地址"，# 开头为注释。 */
static int load_table(const char *path) {
    unsigned char *buf = NULL;
    size_t size = 0;
    char *line;
    char *save = NULL;

    if (read_file(path, &buf, &size)) {
        printf("KO_LOAD_FAIL stage=table_read errno=%d\n", errno);
        return -1;
    }
    line = strtok_r((char *)buf, "\n", &save);
    g_sym_count = 0;
    while (line && g_sym_count < MAX_SYMBOLS) {
        char *sp;

        if (line[0] == '#' || line[0] == '\0') {
            line = strtok_r(NULL, "\n", &save);
            continue;
        }
        sp = strchr(line, ' ');
        if (sp) {
            size_t len = (size_t)(sp - line);
            unsigned long long v = 0;

            if (len < sizeof(g_syms[0].name) && sscanf(sp + 1, "%llx", &v) == 1) {
                memcpy(g_syms[g_sym_count].name, line, len);
                g_syms[g_sym_count].name[len] = '\0';
                g_syms[g_sym_count].addr = (uint64_t)v;
                g_sym_count++;
            }
        }
        line = strtok_r(NULL, "\n", &save);
    }
    free(buf);
    printf("KO_TABLE_LOADED symbols=%d path=%s\n", g_sym_count, path);
    return g_sym_count > 0 ? 0 : -1;
}

static const struct sym_ent *find_symbol(const char *name) {
    int i;

    for (i = 0; i < g_sym_count; i++) {
        if (!strcmp(g_syms[i].name, name))
            return &g_syms[i];
    }
    return NULL;
}

/*
 * 把 KO 里所有 SHN_UNDEF 符号填成 SHN_ABS + 绝对地址。
 *
 * 内核 simplify_symbols() 对 SHN_ABS 直接采信 st_value，跳过版本/CRC 校验，
 * 于是绕开 kptr_restrict 读不到 kallsyms 的问题。
 * 表里没有的符号不计入 missing 的致命项之外——缺任何一个都意味着这个 KO
 * 和当前内核不匹配，直接拒绝加载比加载后崩内核安全。
 */
static int patch_module(unsigned char *image, size_t size, int *patched, int *missing) {
    const Elf64_Ehdr *header = (const Elf64_Ehdr *)image;
    const Elf64_Shdr *sections;
    const Elf64_Shdr *symtab = NULL;
    const Elf64_Shdr *strtab;
    Elf64_Sym *symbols;
    const char *names;
    size_t count;
    int index;

    *patched = 0;
    *missing = 0;
    if (size < sizeof(*header))
        return -1;
    if (memcmp(header->e_ident, ELFMAG, SELFMAG) || header->e_ident[EI_CLASS] != ELFCLASS64 ||
        header->e_type != ET_REL || header->e_machine != EM_AARCH64 || !header->e_shoff ||
        !header->e_shnum || header->e_shentsize != sizeof(Elf64_Shdr) ||
        header->e_shoff + (size_t)header->e_shnum * sizeof(Elf64_Shdr) > size)
        return -1;

    sections = (const Elf64_Shdr *)(image + header->e_shoff);
    for (index = 0; index < header->e_shnum; index++) {
        if (sections[index].sh_type == SHT_SYMTAB && !symtab)
            symtab = &sections[index];
    }
    if (!symtab || symtab->sh_entsize != sizeof(Elf64_Sym) || !symtab->sh_link ||
        symtab->sh_link >= header->e_shnum || symtab->sh_size % sizeof(Elf64_Sym) ||
        symtab->sh_offset + symtab->sh_size > size)
        return -1;

    strtab = &sections[symtab->sh_link];
    if (strtab->sh_offset + strtab->sh_size > size)
        return -1;

    symbols = (Elf64_Sym *)(image + symtab->sh_offset);
    names = (const char *)(image + strtab->sh_offset);
    count = symtab->sh_size / sizeof(Elf64_Sym);

    for (index = 1; index < (int)count; index++) {
        const struct sym_ent *found;
        const char *name;

        if (symbols[index].st_shndx != SHN_UNDEF || !symbols[index].st_name)
            continue;
        name = names + symbols[index].st_name;
        found = find_symbol(name);
        if (!found) {
            if (*missing < 8)
                printf("KO_SYM_MISS name=%s\n", name);
            (*missing)++;
            continue;
        }
        symbols[index].st_value = found->addr + g_slide;
        symbols[index].st_shndx = SHN_ABS;
        (*patched)++;
    }
    return 0;
}

/*
 * finit_module 的 flags。
 *
 * 官方 KO 的 vermagic 是编译时的精确内核（如 6.12.76-4k SMP preempt ...），
 * 和目标设备（6.12.69-android16-...）必然不同 —— 同一 KMI 下小版本差异就是这么来的。
 * 而 GKI 承诺同 KMI 的符号 ABI 稳定，所以这里跳过 vermagic 检查是安全的；
 * 真正的符号地址由我们填的 SHN_ABS 决定，不依赖内核解析。
 *
 * 不去改 KO 里的 vermagic 字符串：目标 release 比原始串长得多，
 * 段内长度不够放，改起来要么截断要么搬段，得不偿失。
 */
#define MODULE_INIT_IGNORE_MODVERSIONS 1
#define MODULE_INIT_IGNORE_VERMAGIC 2

static int load_via_memfd(unsigned char *image, size_t size) {
    int fd = (int)syscall(SYS_memfd_create, "arbko", 1U);
    size_t done = 0;
    int result;

    if (fd < 0) {
        printf("KO_LOAD_FAIL stage=memfd errno=%d\n", errno);
        return -1;
    }
    while (done < size) {
        ssize_t n = write(fd, image + done, size - done);

        if (n < 0 && errno == EINTR)
            continue;
        if (n <= 0)
            break;
        done += (size_t)n;
    }
    if (done != size || lseek(fd, 0, SEEK_SET)) {
        printf("KO_LOAD_FAIL stage=write done=%zu size=%zu errno=%d\n", done, size, errno);
        close(fd);
        return -1;
    }
    /* 两个检查都跳过：
       - IGNORE_VERMAGIC：官方 KO 编在 6.12.76，本机是 6.12.69，vermagic 串必然不同；
       - IGNORE_MODVERSIONS：同理，各家 KO 的 symbol CRC 与目标内核不一定一致。
       符号已由我们填成 SHN_ABS，内核不再 resolve_symbol，安全性由偏移表保证。 */
    result = (int)syscall(SYS_finit_module, fd, "",
                          MODULE_INIT_IGNORE_MODVERSIONS | MODULE_INIT_IGNORE_VERMAGIC);
    printf("KO_FINIT_MODULE result=%d errno=%d flags=IGNORE_MODVERSIONS|IGNORE_VERMAGIC\n", result,
           result ? errno : 0);
    close(fd);
    return result;
}

static void usage(const char *argv0) {
    fprintf(stderr,
            "usage: %s --ko <module.ko> --table <symbols.conf> --slide <0x...>\n"
            "  KO 必须是 DDK 对目标内核编译的版本；符号表由 App 层从整机全量表筛出；\n"
            "  slide 取自提权输出里的 ARB_SLIDE。\n",
            argv0);
}

int main(int argc, char **argv) {
    const char *ko_path = NULL;
    const char *table_path = NULL;
    const char *slide_text = NULL;
    unsigned char *image = NULL;
    size_t size = 0;
    int patched = 0;
    int missing = 0;
    int i;

    for (i = 1; i < argc; i++) {
        if (!strcmp(argv[i], "--ko") && i + 1 < argc)
            ko_path = argv[++i];
        else if (!strcmp(argv[i], "--table") && i + 1 < argc)
            table_path = argv[++i];
        else if (!strcmp(argv[i], "--slide") && i + 1 < argc)
            slide_text = argv[++i];
    }
    if (!ko_path || !table_path) {
        usage(argv[0]);
        return 2;
    }
    if (slide_text)
        g_slide = strtoull(slide_text, NULL, 0);
    printf("KO_LOADER slide=%#llx\n", (unsigned long long)g_slide);
    fflush(stdout);

    if (load_table(table_path))
        return 3;
    if (read_file(ko_path, &image, &size)) {
        printf("KO_LOAD_FAIL stage=ko_read path=%s errno=%d\n", ko_path, errno);
        return 3;
    }
    if (patch_module(image, size, &patched, &missing)) {
        printf("KO_LOAD_FAIL stage=elf size=%zu\n", size);
        free(image);
        return 3;
    }
    printf("KO_PATCH_SYMBOLS patched=%d missing=%d\n", patched, missing);
    fflush(stdout);
    if (missing) {
        printf("KO_LOAD_FAIL stage=symbols missing=%d\n", missing);
        free(image);
        return 4;
    }
    i = load_via_memfd(image, size);
    free(image);
    if (i) {
        printf("KO_LOAD_FAIL stage=finit errno=%d\n", errno);
        return 5;
    }
    printf("KO_LOAD_PASS\n");
    return 0;
}
