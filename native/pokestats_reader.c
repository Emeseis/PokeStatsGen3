#define _GNU_SOURCE
#include <ctype.h>
#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <inttypes.h>
#include <signal.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
#include <sys/stat.h>
#include <sys/prctl.h>
#include <sys/types.h>
#include <linux/input.h>
#include <poll.h>
#include <sys/ioctl.h>
#include <time.h>
#include <unistd.h>
#include "touch_type_a.h"

#define TARGET_PROCESS "com.retroarch.aarch64"
#define TARGET_CORE "gpsp_libretro_android.so"
#define EXPECTED_CORE_SIZE UINT64_C(706128)
#define CORE_INSTALL_PATH "/data/data/com.retroarch.aarch64/cores/gpsp_libretro_android.so"
#define CORE_SHA256 "8b496b64f388b48abe7e8a5d8dc942574d0c67bafd431d2890711021a7dfc432"

// Verified against the installed core's load and deinit routines.
#define GAMEPAK_FILE_OFFSET UINT64_C(0xB41B8)
#define GAMEPAK_PAGE_ZERO_OFFSET UINT64_C(0xD82A8)

#define EWRAM_GBA_BASE 0x02000000U
#define EWRAM_SIZE     0x00040000U
#define EWRAM_OFFSET   UINT64_C(0x0019BF50)

#define IWRAM_GBA_BASE 0x03000000U
#define IWRAM_SIZE     0x00008000U
#define IWRAM_OFFSET   UINT64_C(0x0017BF50)

#define MON_SIZE       100U
#define PARTY_BYTES    (MON_SIZE * 6U)
#define BATTLE_HEADER_BYTES   14U
#define ABSENT_BATTLER_OFFSET 0x1A4U

typedef struct {
    pid_t pid;
    uint64_t gpsp_base;
    uint64_t gpsp_size;
    char so_path[512];
    bool ewram_mapped;
    bool iwram_mapped;
    int mem_fd;
    uint64_t process_start;
    bool core_verified;
    int cached_hist_idx;
    time_t cached_hist_mtime_sec;
    long cached_hist_mtime_nsec;
    off_t cached_hist_size;
    char cached_rom_path[512];
    char cached_game_code[5];
} ReaderCtx;

typedef struct {
    const char *name;
    uint32_t party;
    uint32_t party_count;
    uint32_t enemy;
    uint32_t seed;
    uint32_t seed0;
    uint32_t battle_type_flags;
    uint32_t battlers_count;
    uint32_t saveblock1_addr;
    uint8_t saveblock1_is_ptr;
    uint32_t in_battle_addr;
    uint32_t repel_var_offset;
    uint32_t player_avatar_addr;
    uint32_t object_events_addr;
    uint32_t special_var_item_addr;
    uint32_t flute_flag_offset;
    uint32_t saveblock2_addr;
    uint8_t saveblock2_is_ptr;
    uint32_t roamer_offset;
    uint32_t roamer_loc_addr;
    uint32_t outbreak_offset;
    uint32_t feebas_seed_offset;
    uint32_t battle_struct_addr;
    uint8_t battle_struct_is_ptr;
    uint32_t mon_to_switch_offset;
    uint32_t daycare_step_offset;
} Gen3Layout;

typedef struct {
    uint32_t sb1_addr;
    uint8_t sb1_is_ptr;
    uint32_t in_battle_addr;
    uint32_t repel_var_offset;
    uint32_t player_avatar_addr;
    uint32_t object_events_addr;
    uint32_t special_var_item_addr;
    uint32_t flute_flag_offset;
    uint32_t sb2_addr;
    uint8_t sb2_is_ptr;
    uint32_t roamer_offset;
    uint32_t roamer_loc_addr;
    uint32_t outbreak_offset;
    uint32_t feebas_seed_offset;
    uint32_t battle_struct_addr;
    uint8_t battle_struct_is_ptr;
    uint32_t mon_to_switch_offset;
    uint32_t daycare_step_offset;
} OverworldQuery;

typedef struct {
    bool map_valid;
    uint8_t map_group;
    uint8_t map_num;
    bool in_battle_valid;
    bool in_battle;
    uint16_t repel_steps;
    bool repel_valid;
    bool flute_valid;
    int weather;
    int daycare_step;
    bool player_position_valid;
    int16_t player_x;
    int16_t player_y;
    bool avatar_valid;
    uint8_t avatar_flags;
    uint8_t player_gfx_id;
    uint8_t player_facing;
    uint16_t special_item_id;
    uint8_t flute_byte;
    bool dex_valid;
    uint8_t dex_owned[52];
    uint8_t dex_seen[52];
    bool roamer_active;
    uint16_t roamer_species;
    uint8_t roamer_level;
    uint8_t roamer_map_group;
    uint8_t roamer_map_num;
    bool outbreak_active;
    uint16_t outbreak_species;
    uint8_t outbreak_level;
    uint8_t outbreak_prob;
    uint8_t outbreak_map_group;
    uint8_t outbreak_map_num;
    bool feebas_seed_valid;
    uint16_t feebas_seed;
} OverworldState;

#include "gen3_layouts.generated.h"

static uint16_t read_le16(const uint8_t *p) {
    return (uint16_t)p[0] | ((uint16_t)p[1] << 8);
}

static uint32_t read_le32(const uint8_t *p) {
    return (uint32_t)p[0] |
           ((uint32_t)p[1] << 8) |
           ((uint32_t)p[2] << 16) |
           ((uint32_t)p[3] << 24);
}

static bool is_numeric_str(const char *s) {
    if (!s || !*s) return false;
    for (const char *p = s; *p; p++) {
        if (!isdigit((unsigned char)*p)) return false;
    }
    return true;
}

static void close_ctx(ReaderCtx *ctx) {
    if (ctx->mem_fd >= 0) {
        close(ctx->mem_fd);
        ctx->mem_fd = -1;
    }
    ctx->pid = -1;
    ctx->process_start = 0;
    ctx->core_verified = false;
    ctx->gpsp_base = 0;
    ctx->gpsp_size = 0;
    ctx->so_path[0] = '\0';
    ctx->ewram_mapped = false;
    ctx->iwram_mapped = false;
}

static bool is_retroarch_pid(pid_t pid) {
    if (pid <= 0) return false;
    char cmd_path[128];
    snprintf(cmd_path, sizeof(cmd_path), "/proc/%d/cmdline", (int)pid);
    int fd = open(cmd_path, O_RDONLY);
    if (fd < 0) return false;

    char buf[256];
    ssize_t n = read(fd, buf, sizeof(buf) - 1);
    close(fd);
    if (n <= 0) return false;

    buf[n] = '\0';
    return strcmp(buf, TARGET_PROCESS) == 0;
}

static pid_t find_retroarch_pid(void) {
    DIR *dir = opendir("/proc");
    if (!dir) return -1;

    struct dirent *ent;
    pid_t found = -1;
    while ((ent = readdir(dir)) != NULL) {
        if (!is_numeric_str(ent->d_name)) continue;

        pid_t pid = (pid_t)strtol(ent->d_name, NULL, 10);
        if (is_retroarch_pid(pid)) {
            found = pid;
            break;
        }
    }

    closedir(dir);
    return found;
}

static bool path_ends_with_core(const char *path) {
    size_t plen = strlen(path);
    size_t clen = strlen(TARGET_CORE);
    if (plen < clen) return false;
    const char *tail = path + (plen - clen);
    if (strcmp(tail, TARGET_CORE) != 0) return false;
    return plen == clen || path[plen - clen - 1] == '/';
}

static bool find_gpsp_base(pid_t pid,
                           uint64_t *base_out,
                           char *so_path_out,
                           size_t so_path_cap,
                           uint64_t *so_size_out,
                           bool *ewram_mapped_out,
                           bool *iwram_mapped_out) {
    char maps_path[128];
    snprintf(maps_path, sizeof(maps_path), "/proc/%d/maps", (int)pid);
    FILE *fp = fopen(maps_path, "r");
    if (!fp) return false;

    uint64_t base = 0;
    bool found_base = false;
    uint64_t ewram_start = 0, ewram_end = 0, ewram_cov = 0;
    uint64_t iwram_start = 0, iwram_end = 0, iwram_cov = 0;
    char line[1024];

    if (so_path_out && so_path_cap > 0) so_path_out[0] = '\0';
    if (so_size_out) *so_size_out = 0;

    while (fgets(line, sizeof(line), fp) != NULL) {
        size_t len = strlen(line);
        while (len > 0 && (line[len - 1] == '\n' || line[len - 1] == '\r')) {
            line[--len] = '\0';
        }

        uint64_t start = 0, end = 0, offset = 0;
        char perms[16] = {0};
        int path_pos = 0;
        if (sscanf(line, "%" SCNx64 "-%" SCNx64 " %15s %" SCNx64 " %*s %*s %n",
                   &start, &end, perms, &offset, &path_pos) < 4) {
            continue;
        }

        if (!found_base) {
            if (path_pos <= 0 || line[path_pos] == '\0') continue;

            const char *path = line + path_pos;
            while (*path == ' ' || *path == '\t') path++;
            if (*path == '\0') continue;

            if (perms[0] == 'r' && perms[2] == 'x' && offset == 0 && path_ends_with_core(path)) {
                base = start;
                found_base = true;
                if (so_path_out && so_path_cap > 0) {
                    snprintf(so_path_out, so_path_cap, "%s", path);
                }
                struct stat st;
                if (so_size_out && stat(path, &st) == 0) {
                    *so_size_out = (uint64_t)st.st_size;
                }
                ewram_start = base + EWRAM_OFFSET;
                ewram_end = ewram_start + EWRAM_SIZE;
                ewram_cov = ewram_start;

                iwram_start = base + IWRAM_OFFSET;
                iwram_end = iwram_start + IWRAM_SIZE;
                iwram_cov = iwram_start;
            }
        }

        if (found_base && perms[0] == 'r') {
            if (start <= ewram_cov && end > ewram_cov) {
                ewram_cov = end;
            }
            if (start <= iwram_cov && end > iwram_cov) {
                iwram_cov = end;
            }
            if (ewram_cov >= ewram_end && iwram_cov >= iwram_end) {
                break;
            }
        }
    }

    fclose(fp);
    if (!found_base) {
        return false;
    }

    *base_out = base;
    if (ewram_mapped_out) *ewram_mapped_out = (ewram_cov >= ewram_end);
    if (iwram_mapped_out) *iwram_mapped_out = (iwram_cov >= iwram_end);
    return true;
}

static uint64_t process_start_time(pid_t pid) {
    char path[64], line[1024];
    snprintf(path, sizeof(path), "/proc/%d/stat", (int)pid);
    FILE *fp = fopen(path, "r");
    if (!fp) return 0;
    char *end_name = fgets(line, sizeof(line), fp) ? strrchr(line, ')') : NULL;
    fclose(fp);
    if (!end_name) return 0;
    char *field = end_name + 2;
    for (int index = 3; index < 22; index++) {
        field = strchr(field, ' ');
        if (!field) return 0;
        field++;
    }
    return strtoull(field, NULL, 10);
}

static bool verify_core_file(const char *path, uint64_t size) {
    if (size != EXPECTED_CORE_SIZE || strcmp(path, CORE_INSTALL_PATH) != 0) return false;
    FILE *fp = popen("/system/bin/sha256sum " CORE_INSTALL_PATH, "r");
    if (!fp) return false;
    char digest[65] = {0};
    bool read_ok = fread(digest, 1, 64, fp) == 64;
    int status = pclose(fp);
    return read_ok && status == 0 && strcmp(digest, CORE_SHA256) == 0;
}

static bool refresh_ctx(ReaderCtx *ctx) {
    pid_t pid = (ctx->pid > 0 && is_retroarch_pid(ctx->pid)) ? ctx->pid : find_retroarch_pid();
    if (pid <= 0) {
        close_ctx(ctx);
        return false;
    }

    uint64_t process_start = process_start_time(pid);
    if (process_start == 0) {
        close_ctx(ctx);
        return false;
    }

    uint64_t base = 0, so_size = 0;
    char so_path[512] = {0};
    bool ewram_ok = false, iwram_ok = false;
    if (!find_gpsp_base(pid, &base, so_path, sizeof(so_path), &so_size, &ewram_ok, &iwram_ok)) {
        close_ctx(ctx);
        ctx->pid = pid;
        return false;
    }

    if (ctx->mem_fd >= 0 && ctx->pid == pid && ctx->process_start == process_start &&
        ctx->gpsp_base == base && ctx->gpsp_size == so_size && strcmp(ctx->so_path, so_path) == 0) {
        ctx->gpsp_size = so_size;
        ctx->ewram_mapped = ewram_ok;
        ctx->iwram_mapped = iwram_ok;
        return true;
    }

    if (ctx->mem_fd >= 0) {
        close(ctx->mem_fd);
        ctx->mem_fd = -1;
    }

    ctx->pid = pid;
    ctx->process_start = process_start;
    ctx->gpsp_base = base;
    ctx->gpsp_size = so_size;
    snprintf(ctx->so_path, sizeof(ctx->so_path), "%s", so_path);
    ctx->core_verified = verify_core_file(so_path, so_size);
    if (!ctx->core_verified) return false;

    char mem_path[128];
    snprintf(mem_path, sizeof(mem_path), "/proc/%d/mem", (int)pid);
    int fd = open(mem_path, O_RDONLY);
    if (fd < 0) {
        ctx->pid = pid;
        ctx->gpsp_base = base;
        ctx->gpsp_size = so_size;
        snprintf(ctx->so_path, sizeof(ctx->so_path), "%s", so_path);
        ctx->ewram_mapped = ewram_ok;
        ctx->iwram_mapped = iwram_ok;
        return false;
    }

    ctx->pid = pid;
    ctx->gpsp_base = base;
    ctx->gpsp_size = so_size;
    snprintf(ctx->so_path, sizeof(ctx->so_path), "%s", so_path);
    ctx->ewram_mapped = ewram_ok;
    ctx->iwram_mapped = iwram_ok;
    ctx->mem_fd = fd;
    return true;
}

static bool translate_gba_addr(uint64_t base, uint32_t gba_addr, size_t len, uint64_t *host_out) {
    if (len == 0) return false;
    if (gba_addr >= EWRAM_GBA_BASE && gba_addr < EWRAM_GBA_BASE + EWRAM_SIZE) {
        uint32_t off = gba_addr - EWRAM_GBA_BASE;
        if (len > EWRAM_SIZE - off) return false;
        *host_out = base + EWRAM_OFFSET + (uint64_t)off;
        return true;
    }
    if (gba_addr >= IWRAM_GBA_BASE && gba_addr < IWRAM_GBA_BASE + IWRAM_SIZE) {
        uint32_t off = gba_addr - IWRAM_GBA_BASE;
        if (len > IWRAM_SIZE - off) return false;
        *host_out = base + IWRAM_OFFSET + (uint64_t)off;
        return true;
    }
    return false;
}

static bool read_host_mem(int mem_fd, uint64_t host_addr, uint8_t *buf, size_t len) {
    size_t done = 0;
    while (done < len) {
        ssize_t r = pread(mem_fd, buf + done, len - done, (off_t)(host_addr + done));
        if (r < 0) {
            if (errno == EINTR) continue;
            return false;
        }
        if (r == 0) return false;
        done += (size_t)r;
    }
    return true;
}

static bool read_gba_mem(const ReaderCtx *ctx, uint32_t gba_addr, uint8_t *buf, size_t len) {
    if (ctx->mem_fd < 0 || ctx->gpsp_base == 0) return false;
    uint64_t host_addr = 0;
    if (!translate_gba_addr(ctx->gpsp_base, gba_addr, len, &host_addr)) return false;
    return read_host_mem(ctx->mem_fd, host_addr, buf, len);
}

typedef struct {
    uint64_t file_handle;
    uint64_t page_zero;
    uint8_t header[0x1E]; // 0xA0..0xBD
} ActiveRom;

static bool read_active_rom(const ReaderCtx *ctx, ActiveRom *rom) {
    if (!ctx->core_verified || ctx->mem_fd < 0) return false;
    memset(rom, 0, sizeof(*rom));
    if (!read_host_mem(ctx->mem_fd, ctx->gpsp_base + GAMEPAK_FILE_OFFSET,
                       (uint8_t *)&rom->file_handle, sizeof(rom->file_handle)) ||
        !read_host_mem(ctx->mem_fd, ctx->gpsp_base + GAMEPAK_PAGE_ZERO_OFFSET,
                       (uint8_t *)&rom->page_zero, sizeof(rom->page_zero)) ||
        rom->file_handle == 0 || rom->page_zero < 0x10000 ||
        !read_host_mem(ctx->mem_fd, rom->page_zero + 0xA0, rom->header, sizeof(rom->header))) {
        return false;
    }
    uint8_t checksum = 0;
    for (size_t i = 0; i < sizeof(rom->header); i++) checksum += rom->header[i];
    return rom->header[0x12] == 0x96 && checksum == 0xE7;
}

static void print_active_rom(const ReaderCtx *ctx, const ActiveRom *rom) {
    printf("\"processStart\":%" PRIu64 ",\"romRevision\":%u,\"romIdentity\":\"%" PRIx64 ":%" PRIx64 "\",",
           ctx->process_start, (unsigned)rom->header[0x1C], rom->file_handle, rom->page_zero);
}

static int hex_val(char c) {
    if (c >= '0' && c <= '9') return c - '0';
    if (c >= 'a' && c <= 'f') return 10 + (c - 'a');
    if (c >= 'A' && c <= 'F') return 10 + (c - 'A');
    return -1;
}

static void append_utf8(char *out, size_t cap, size_t *pos, uint32_t cp) {
    if (cp == 0) return;
    if (cp < 0x80U) {
        if (*pos + 1 < cap) {
            out[(*pos)++] = (char)cp;
        }
    } else if (cp < 0x800U) {
        if (*pos + 2 < cap) {
            out[(*pos)++] = (char)(0xC0U | (cp >> 6));
            out[(*pos)++] = (char)(0x80U | (cp & 0x3FU));
        }
    } else if (cp <= 0xFFFFU) {
        if (*pos + 3 < cap) {
            out[(*pos)++] = (char)(0xE0U | (cp >> 12));
            out[(*pos)++] = (char)(0x80U | ((cp >> 6) & 0x3FU));
            out[(*pos)++] = (char)(0x80U | (cp & 0x3FU));
        }
    }
}

static bool parse_rom_path_from_history(const char *history_path, char *out, size_t cap) {
    out[0] = '\0';
    int fd = open(history_path, O_RDONLY);
    if (fd < 0) return false;

    char *buf = (char *)malloc(65536);
    if (!buf) {
        close(fd);
        return false;
    }
    ssize_t n = read(fd, buf, 65535);
    close(fd);
    if (n <= 0) {
        free(buf);
        return false;
    }
    buf[n] = '\0';

    const char *items = strstr(buf, "\"items\"");
    if (!items) {
        free(buf);
        return false;
    }
    const char *path_key = strstr(items, "\"path\"");
    if (!path_key) {
        free(buf);
        return false;
    }
    const char *colon = strchr(path_key + 6, ':');
    if (!colon) {
        free(buf);
        return false;
    }
    const char *q = strchr(colon + 1, '"');
    if (!q) {
        free(buf);
        return false;
    }
    q++;

    size_t pos = 0;
    while (*q && *q != '"' && pos + 1 < cap) {
        if (*q == '\\' && *(q + 1) != '\0') {
            q++;
            if (*q == 'n') {
                out[pos++] = '\n';
                q++;
            } else if (*q == 'r') {
                out[pos++] = '\r';
                q++;
            } else if (*q == 't') {
                out[pos++] = '\t';
                q++;
            } else if (*q == 'u' && q[1] && q[2] && q[3] && q[4]) {
                int h0 = hex_val(q[1]), h1 = hex_val(q[2]), h2 = hex_val(q[3]), h3 = hex_val(q[4]);
                if (h0 >= 0 && h1 >= 0 && h2 >= 0 && h3 >= 0) {
                    uint32_t cp = ((uint32_t)h0 << 12) | ((uint32_t)h1 << 8) | ((uint32_t)h2 << 4) | (uint32_t)h3;
                    append_utf8(out, cap, &pos, cp);
                    q += 5;
                } else {
                    out[pos++] = *q++;
                }
            } else {
                out[pos++] = *q++;
            }
        } else {
            out[pos++] = *q++;
        }
    }
    out[pos] = '\0';
    free(buf);
    return pos > 0;
}

static bool has_gba_ext(const char *path) {
    size_t len = strlen(path);
    return len >= 4 && strcasecmp(path + len - 4, ".gba") == 0;
}

static bool read_gba_game_code(const char *rom_path, char code_out[5]) {
    code_out[0] = '\0';
    if (!rom_path || !*rom_path || !has_gba_ext(rom_path)) return false;

    int fd = open(rom_path, O_RDONLY);
    if (fd < 0) return false;

    uint8_t buf[4];
    ssize_t n = pread(fd, buf, 4, 0xAC);
    close(fd);
    if (n != 4) return false;

    for (int i = 0; i < 4; i++) {
        if (!isalnum((unsigned char)buf[i])) return false;
        code_out[i] = (char)buf[i];
    }
    code_out[4] = '\0';
    return true;
}

static bool resolve_rom_info(ReaderCtx *ctx, char *rom_out, size_t rom_cap, char code_out[5]) {
    static const char *const history_paths[] = {
        "/storage/emulated/0/RetroArch/playlists/builtin/content_history.lpl",
        "/storage/emulated/0/Android/data/com.retroarch.aarch64/files/content_history.lpl",
        "/storage/emulated/0/RetroArch/content_history.lpl"
    };

    rom_out[0] = '\0';
    code_out[0] = '\0';

    for (int i = 0; i < (int)(sizeof(history_paths) / sizeof(history_paths[0])); i++) {
        struct stat st;
        if (stat(history_paths[i], &st) != 0) continue;

        if (ctx->cached_hist_idx == i &&
            ctx->cached_hist_mtime_sec == st.st_mtim.tv_sec &&
            ctx->cached_hist_mtime_nsec == st.st_mtim.tv_nsec &&
            ctx->cached_hist_size == st.st_size) {
            snprintf(rom_out, rom_cap, "%s", ctx->cached_rom_path);
            snprintf(code_out, 5, "%s", ctx->cached_game_code);
            return rom_out[0] != '\0';
        }

        if (parse_rom_path_from_history(history_paths[i], rom_out, rom_cap)) {
            read_gba_game_code(rom_out, code_out);
            ctx->cached_hist_idx = i;
            ctx->cached_hist_mtime_sec = st.st_mtim.tv_sec;
            ctx->cached_hist_mtime_nsec = st.st_mtim.tv_nsec;
            ctx->cached_hist_size = st.st_size;
            snprintf(ctx->cached_rom_path, sizeof(ctx->cached_rom_path), "%s", rom_out);
            snprintf(ctx->cached_game_code, sizeof(ctx->cached_game_code), "%s", code_out);
            return true;
        }
    }

    ctx->cached_hist_idx = -1;
    ctx->cached_hist_mtime_sec = 0;
    ctx->cached_hist_mtime_nsec = 0;
    ctx->cached_hist_size = 0;
    ctx->cached_rom_path[0] = '\0';
    ctx->cached_game_code[0] = '\0';
    return false;
}

static const Gen3Layout *select_layout(const char *game_code) {
    if (!game_code || strlen(game_code) != 4) return &LAYOUT_EMERALD_US;
    if (strncmp(game_code, "BPE", 3) == 0) {
        return (game_code[3] == 'J') ? &LAYOUT_EMERALD_JP : &LAYOUT_EMERALD_US;
    }
    if (strncmp(game_code, "BPR", 3) == 0 || strncmp(game_code, "BPG", 3) == 0) {
        return (game_code[3] == 'J') ? &LAYOUT_FRLG_JP : &LAYOUT_FRLG_US;
    }
    if (strncmp(game_code, "AXV", 3) == 0 || strncmp(game_code, "AXP", 3) == 0) {
        char reg = game_code[3];
        if (reg == 'J') return &LAYOUT_RS_JP;
        if (reg == 'D' || reg == 'F' || reg == 'I' || reg == 'S') return &LAYOUT_RS_EU;
        return &LAYOUT_RS_US;
    }
    return &LAYOUT_EMERALD_US;
}

static void read_overworld_state(const ReaderCtx *ctx,
                                 const OverworldQuery *q,
                                 OverworldState *out) {
    memset(out, 0, sizeof(*out));
    out->weather = -1;
    out->daycare_step = -1;

    if (q->in_battle_addr != 0) {
        uint8_t b = 0;
        if (read_gba_mem(ctx, q->in_battle_addr, &b, 1)) {
            out->in_battle_valid = true;
            out->in_battle = ((b & 0x02U) != 0U);
        }
    }

    if (q->player_avatar_addr != 0) {
        uint8_t av[6] = {0};
        if (read_gba_mem(ctx, q->player_avatar_addr, av, sizeof(av))) {
            out->avatar_valid = true;
            out->avatar_flags = av[0];
            uint8_t obj_id = av[5];
            if (q->object_events_addr != 0 && obj_id < 16U) {
                uint8_t obj[0x20] = {0};
                if (read_gba_mem(ctx, q->object_events_addr + ((uint32_t)obj_id * 0x24U), obj, sizeof(obj)) &&
                    (obj[0] & 1U) && (obj[2] & 1U)) {
                    out->player_gfx_id = obj[5];
                    out->player_facing = obj[0x18] & 0x0FU;
                    out->player_x = (int16_t)((int16_t)read_le16(obj + 0x10) - 7);
                    out->player_y = (int16_t)((int16_t)read_le16(obj + 0x12) - 7);
                    out->player_position_valid = out->player_x >= 0 && out->player_y >= 0;
                }
            }
        }
    }

    if (q->special_var_item_addr != 0) {
        uint8_t item_buf[2] = {0};
        if (read_gba_mem(ctx, q->special_var_item_addr, item_buf, sizeof(item_buf))) {
            out->special_item_id = read_le16(item_buf);
        }
    }

    if (q->sb2_addr != 0) {
        uint32_t sb2_base = q->sb2_addr;
        if (q->sb2_is_ptr != 0) {
            uint8_t ptr_buf[4] = {0};
            if (!read_gba_mem(ctx, q->sb2_addr, ptr_buf, sizeof(ptr_buf))) {
                sb2_base = 0;
            } else {
                sb2_base = read_le32(ptr_buf);
            }
        }
        if (sb2_base >= EWRAM_GBA_BASE && sb2_base <= (EWRAM_GBA_BASE + EWRAM_SIZE - 0x100U)) {
            if (read_gba_mem(ctx, sb2_base + 0x28U, out->dex_owned, sizeof(out->dex_owned)) &&
                read_gba_mem(ctx, sb2_base + 0x5CU, out->dex_seen, sizeof(out->dex_seen))) {
                out->dex_valid = true;
            }
        }
    }

    if (q->sb1_addr != 0) {
        uint32_t sb1_base = q->sb1_addr;
        if (q->sb1_is_ptr != 0) {
            uint8_t ptr_buf[4] = {0};
            if (!read_gba_mem(ctx, q->sb1_addr, ptr_buf, sizeof(ptr_buf))) {
                return;
            }
            sb1_base = read_le32(ptr_buf);
        }
        if (sb1_base < EWRAM_GBA_BASE || sb1_base > (EWRAM_GBA_BASE + EWRAM_SIZE - 0x100U)) {
            return;
        }
        uint8_t loc_buf[8] = {0};
        if (read_gba_mem(ctx, sb1_base, loc_buf, sizeof(loc_buf))) {
            uint8_t mg = loc_buf[4];
            uint8_t mn = loc_buf[5];
            if (mg < 64U && mn < 128U) {
                out->map_valid = true;
                out->map_group = mg;
                out->map_num = mn;
                if (!out->player_position_valid) {
                    out->player_x = (int16_t)read_le16(loc_buf + 0);
                    out->player_y = (int16_t)read_le16(loc_buf + 2);
                }
            }
        }
        // Read the current SaveBlock1 weather for Emerald's Sand Veil modifier.
        uint8_t weather;
        if (q->repel_var_offset == 0x13DEU && read_gba_mem(ctx, sb1_base + 0x2EU, &weather, 1)) {
            out->weather = weather;
        }
        uint8_t step;
        if (q->daycare_step_offset != 0 && read_gba_mem(ctx, sb1_base + q->daycare_step_offset, &step, 1)) {
            out->daycare_step = step;
        }
        if (q->repel_var_offset != 0) {
            uint8_t repel_buf[2] = {0};
            if (read_gba_mem(ctx, sb1_base + q->repel_var_offset, repel_buf, sizeof(repel_buf))) {
                out->repel_steps = read_le16(repel_buf);
                out->repel_valid = true;
            }
        }
        if (q->flute_flag_offset != 0) {
            uint8_t fb = 0;
            if (read_gba_mem(ctx, sb1_base + q->flute_flag_offset, &fb, 1)) {
                out->flute_byte = fb;
                out->flute_valid = true;
            }
        }
        if (q->roamer_offset != 0 && q->roamer_loc_addr != 0) {
            uint8_t roamer_buf[20] = {0};
            uint8_t rloc_buf[2] = {0};
            if (read_gba_mem(ctx, sb1_base + q->roamer_offset, roamer_buf, sizeof(roamer_buf)) &&
                read_gba_mem(ctx, q->roamer_loc_addr, rloc_buf, sizeof(rloc_buf))) {
                if (roamer_buf[0x13] != 0U) {
                    out->roamer_active = true;
                    out->roamer_species = read_le16(roamer_buf + 0x08);
                    out->roamer_level = roamer_buf[0x0C];
                    out->roamer_map_group = rloc_buf[0];
                    out->roamer_map_num = rloc_buf[1];
                }
            }
        }
        if (q->outbreak_offset != 0) {
            uint8_t ob_buf[20] = {0};
            if (read_gba_mem(ctx, sb1_base + q->outbreak_offset, ob_buf, sizeof(ob_buf))) {
                uint16_t sp = read_le16(ob_buf + 0x00);
                uint8_t prob = ob_buf[0x11];
                if (sp != 0U && prob != 0U) {
                    out->outbreak_active = true;
                    out->outbreak_species = sp;
                    out->outbreak_map_num = ob_buf[0x02];
                    out->outbreak_map_group = ob_buf[0x03];
                    out->outbreak_level = ob_buf[0x04];
                    out->outbreak_prob = prob;
                }
            }
        }
        if (q->feebas_seed_offset != 0) {
            uint8_t fb_seed[2] = {0};
            if (read_gba_mem(ctx, sb1_base + q->feebas_seed_offset, fb_seed, sizeof(fb_seed))) {
                out->feebas_seed_valid = true;
                out->feebas_seed = read_le16(fb_seed);
            }
        }
    }
}

static OverworldQuery query_from_layout(const Gen3Layout *layout) {
    OverworldQuery q = {
        .sb1_addr = layout->saveblock1_addr,
        .sb1_is_ptr = layout->saveblock1_is_ptr,
        .in_battle_addr = layout->in_battle_addr,
        .repel_var_offset = layout->repel_var_offset,
        .player_avatar_addr = layout->player_avatar_addr,
        .object_events_addr = layout->object_events_addr,
        .special_var_item_addr = layout->special_var_item_addr,
        .flute_flag_offset = layout->flute_flag_offset,
        .sb2_addr = layout->saveblock2_addr,
        .sb2_is_ptr = layout->saveblock2_is_ptr,
        .roamer_offset = layout->roamer_offset,
        .roamer_loc_addr = layout->roamer_loc_addr,
        .outbreak_offset = layout->outbreak_offset,
        .feebas_seed_offset = layout->feebas_seed_offset,
        .battle_struct_addr = layout->battle_struct_addr,
        .battle_struct_is_ptr = layout->battle_struct_is_ptr,
        .mon_to_switch_offset = layout->mon_to_switch_offset,
        .daycare_step_offset = layout->daycare_step_offset
    };
    return q;
}

static void read_mon_to_switch_ids(ReaderCtx *ctx,
                                   const OverworldQuery *q,
                                   bool in_battle_valid,
                                   bool in_battle,
                                   uint8_t out_ids[4]) {
    out_ids[0] = 6U;
    out_ids[1] = 6U;
    out_ids[2] = 6U;
    out_ids[3] = 6U;
    if (!q || q->battle_struct_addr == 0) return;
    if (in_battle_valid && !in_battle) return;

    uint32_t base = q->battle_struct_addr;
    if (q->battle_struct_is_ptr) {
        uint8_t ptr_buf[4] = {0};
        if (!read_gba_mem(ctx, q->battle_struct_addr, ptr_buf, 4)) return;
        base = read_le32(ptr_buf);
    }
    if (base < EWRAM_GBA_BASE || base >= EWRAM_GBA_BASE + EWRAM_SIZE) return;
    if (q->mon_to_switch_offset > EWRAM_SIZE - 4U) return;
    uint32_t target = base + q->mon_to_switch_offset;
    if (target < EWRAM_GBA_BASE || target + 4U > EWRAM_GBA_BASE + EWRAM_SIZE) return;

    uint8_t buf[4] = {6U, 6U, 6U, 6U};
    if (read_gba_mem(ctx, target, buf, 4)) {
        memcpy(out_ids, buf, 4);
    }
}

static bool verify_gen3_mon_checksum(const uint8_t *mon,
                                     uint32_t *pid_out,
                                     uint32_t *otid_out,
                                     uint16_t *stored_cs_out,
                                     uint16_t *calc_cs_out) {
    uint32_t personality = read_le32(mon + 0);
    uint32_t otid = read_le32(mon + 4);
    uint16_t stored_cs = read_le16(mon + 28);
    *pid_out = personality;
    *otid_out = otid;
    *stored_cs_out = stored_cs;

    if (personality == 0 && otid == 0) {
        *calc_cs_out = 0;
        return false;
    }

    uint32_t key = otid ^ personality;
    uint32_t sum = 0;
    for (int i = 0; i < 12; i++) {
        uint32_t dec = read_le32(mon + 32 + i * 4) ^ key;
        sum += (dec & 0xFFFFU) + (dec >> 16);
    }
    uint16_t calc_cs = (uint16_t)(sum & 0xFFFFU);
    *calc_cs_out = calc_cs;
    return calc_cs == stored_cs;
}

static void print_hex(FILE *out, const uint8_t *buf, size_t len) {
    static const char hex[] = "0123456789ABCDEF";
    for (size_t i = 0; i < len; i++) {
        fputc(hex[(buf[i] >> 4) & 0xF], out);
        fputc(hex[buf[i] & 0xF], out);
    }
}

static void print_json_str(FILE *out, const char *s) {
    fputc('"', out);
    for (const unsigned char *p = (const unsigned char *)s; *p; p++) {
        if (*p == '"' || *p == '\\') {
            fputc('\\', out);
            fputc((int)*p, out);
        } else if (*p == '\n') {
            fputs("\\n", out);
        } else if (*p == '\r') {
            fputs("\\r", out);
        } else if (*p == '\t') {
            fputs("\\t", out);
        } else if (*p < 0x20) {
            fprintf(out, "\\u%04x", *p);
        } else {
            fputc((int)*p, out);
        }
    }
    fputc('"', out);
}

static int run_probe(ReaderCtx *ctx) {
    if (!refresh_ctx(ctx)) {
        if (ctx->pid <= 0) {
            printf("STATUS=NO_PROCESS\n");
            printf("ERROR=Process %s not found\n", TARGET_PROCESS);
        } else if (ctx->gpsp_base == 0) {
            printf("STATUS=NO_CORE\n");
            printf("PID=%d\n", (int)ctx->pid);
            printf("ERROR=%s not mapped in /proc/%d/maps\n", TARGET_CORE, (int)ctx->pid);
        } else {
            printf("STATUS=OPEN_MEM_FAILED\n");
            printf("PID=%d\n", (int)ctx->pid);
            printf("GPSP_BASE=0x%" PRIx64 "\n", ctx->gpsp_base);
            printf("ERROR=Cannot open /proc/%d/mem: %s\n", (int)ctx->pid, strerror(errno));
        }
        return 1;
    }

    char rom_path[512] = {0};
    char game_code[5] = {0};
    resolve_rom_info(ctx, rom_path, sizeof(rom_path), game_code);
    ActiveRom active;
    if (!read_active_rom(ctx, &active)) {
        printf("STATUS=NO_CONTENT\n");
        return 1;
    }
    memcpy(game_code, active.header + 0xC, 4);
    game_code[4] = '\0';
    printf("ROM_REVISION=%u\n", (unsigned)active.header[0x1C]);
    Gen3Layout selected = *select_layout(game_code);
    if (!strcmp(game_code, "BPRD") || !strcmp(game_code, "BPGD")) selected.seed = FRLG_DE_SEED;
    const Gen3Layout *layout = &selected;

    uint8_t *ewram = (uint8_t *)malloc(EWRAM_SIZE);
    uint8_t *iwram = (uint8_t *)malloc(IWRAM_SIZE);
    if (!ewram || !iwram) {
        free(ewram);
        free(iwram);
        printf("STATUS=OOM\n");
        return 1;
    }

    bool ewram_read_ok = read_gba_mem(ctx, EWRAM_GBA_BASE, ewram, EWRAM_SIZE);
    bool iwram_read_ok = read_gba_mem(ctx, IWRAM_GBA_BASE, iwram, IWRAM_SIZE);

    printf("STATUS=%s\n", (ewram_read_ok && iwram_read_ok) ? "OK" : "READ_ERROR");
    printf("PID=%d\n", (int)ctx->pid);
    printf("GPSP_PATH=%s\n", ctx->so_path);
    printf("GPSP_BASE=0x%" PRIx64 "\n", ctx->gpsp_base);
    printf("GPSP_SIZE=%" PRIu64 "\n", ctx->gpsp_size);
    if (ctx->gpsp_size != 0 && ctx->gpsp_size != EXPECTED_CORE_SIZE) {
        printf("WARNING=gpsp_libretro_android.so size %" PRIu64 " differs from expected %" PRIu64 "\n",
               ctx->gpsp_size, EXPECTED_CORE_SIZE);
    }
    printf("EWRAM_ADDR=0x%" PRIx64 " EWRAM_MAPPED=%d EWRAM_READ_256K=%s\n",
           ctx->gpsp_base + EWRAM_OFFSET, ctx->ewram_mapped ? 1 : 0, ewram_read_ok ? "OK" : "FAIL");
    printf("IWRAM_ADDR=0x%" PRIx64 " IWRAM_MAPPED=%d IWRAM_READ_32K=%s\n",
           ctx->gpsp_base + IWRAM_OFFSET, ctx->iwram_mapped ? 1 : 0, iwram_read_ok ? "OK" : "FAIL");
    printf("ROM_PATH=%s\n", rom_path[0] ? rom_path : "(unknown)");
    printf("GAME_CODE=%s\n", game_code[0] ? game_code : "(unknown)");
    printf("LAYOUT=%s\n", layout->name);

    free(ewram);
    free(iwram);
    if (!ewram_read_ok || !iwram_read_ok) return 1;

    uint8_t party_count = 0;
    uint8_t seed0_buf[2] = {0};
    uint8_t seed_buf[4] = {0};
    uint8_t party_buf[PARTY_BYTES] = {0};
    uint8_t enemy_buf[PARTY_BYTES] = {0};
    uint8_t bflags_buf[4] = {0};
    uint8_t bhdr_buf[BATTLE_HEADER_BYTES] = {0};
    uint8_t absent_flags = 0;

    if (!read_gba_mem(ctx, layout->party_count, &party_count, 1) ||
        !read_gba_mem(ctx, layout->seed0, seed0_buf, sizeof(seed0_buf)) ||
        !read_gba_mem(ctx, layout->seed, seed_buf, sizeof(seed_buf)) ||
        !read_gba_mem(ctx, layout->party, party_buf, sizeof(party_buf)) ||
        !read_gba_mem(ctx, layout->enemy, enemy_buf, sizeof(enemy_buf)) ||
        !read_gba_mem(ctx, layout->battle_type_flags, bflags_buf, sizeof(bflags_buf)) ||
        !read_gba_mem(ctx, layout->battlers_count, bhdr_buf, sizeof(bhdr_buf)) ||
        !read_gba_mem(ctx, layout->battlers_count + ABSENT_BATTLER_OFFSET, &absent_flags, 1)) {
        printf("GEN3_READ=FAIL\n");
        return 1;
    }

    uint16_t seed0 = read_le16(seed0_buf);
    uint32_t seed = read_le32(seed_buf);
    uint32_t battle_type_flags = read_le32(bflags_buf);
    uint8_t battlers_count = bhdr_buf[0];

    OverworldQuery q = query_from_layout(layout);
    OverworldState ow;
    read_overworld_state(ctx, &q, &ow);
    uint8_t switch_ids[4];
    read_mon_to_switch_ids(ctx, &q, ow.in_battle_valid, ow.in_battle, switch_ids);

    printf("INITIAL_SEED=0x%04X (addr=0x%08X)\n", seed0, layout->seed0);
    printf("CURRENT_SEED=0x%08X (addr=0x%08X)\n", seed, layout->seed);
    printf("MAP_VALID=%d MAP_GROUP=%u MAP_NUM=%u PLAYER_POS=%d,%d FACING=%u\n",
           ow.map_valid ? 1 : 0, (unsigned)ow.map_group, (unsigned)ow.map_num,
           (int)ow.player_x, (int)ow.player_y, (unsigned)ow.player_facing);
    printf("IN_BATTLE_VALID=%d IN_BATTLE=%d REPEL_STEPS=%u FLUTE_BYTE=0x%02X\n",
           ow.in_battle_valid ? 1 : 0, ow.in_battle ? 1 : 0,
           (unsigned)ow.repel_steps, (unsigned)ow.flute_byte);
    printf("AVATAR_VALID=%d AVATAR_FLAGS=0x%02X PLAYER_GFX_ID=%u SPECIAL_ITEM_ID=%u\n",
           ow.avatar_valid ? 1 : 0, (unsigned)ow.avatar_flags,
           (unsigned)ow.player_gfx_id, (unsigned)ow.special_item_id);
    printf("DEX_VALID=%d ROAMER=%d(sp=%u lv=%u map=%u:%u) OUTBREAK=%d(sp=%u prob=%u map=%u:%u) FEEBAS_SEED=%d(0x%04X)\n",
           ow.dex_valid ? 1 : 0,
           ow.roamer_active ? 1 : 0, (unsigned)ow.roamer_species, (unsigned)ow.roamer_level,
           (unsigned)ow.roamer_map_group, (unsigned)ow.roamer_map_num,
           ow.outbreak_active ? 1 : 0, (unsigned)ow.outbreak_species, (unsigned)ow.outbreak_prob,
           (unsigned)ow.outbreak_map_group, (unsigned)ow.outbreak_map_num,
           ow.feebas_seed_valid ? 1 : 0, (unsigned)ow.feebas_seed);
    printf("BATTLE_TYPE_FLAGS=0x%08X (addr=0x%08X)\n", battle_type_flags, layout->battle_type_flags);
    printf("BATTLERS_COUNT=%u (addr=0x%08X)\n", (unsigned)battlers_count, layout->battlers_count);
    printf("BATTLER_PARTY_INDEXES=%u,%u,%u,%u\n",
           (unsigned)read_le16(bhdr_buf + 2),
           (unsigned)read_le16(bhdr_buf + 4),
           (unsigned)read_le16(bhdr_buf + 6),
           (unsigned)read_le16(bhdr_buf + 8));
    printf("BATTLER_POSITIONS=%u,%u,%u,%u\n",
           (unsigned)bhdr_buf[10],
           (unsigned)bhdr_buf[11],
           (unsigned)bhdr_buf[12],
           (unsigned)bhdr_buf[13]);
    printf("ABSENT_BATTLER_FLAGS=0x%02X\n", (unsigned)absent_flags);
    printf("MON_TO_SWITCH_IDS=%u,%u,%u,%u\n",
           (unsigned)switch_ids[0], (unsigned)switch_ids[1],
           (unsigned)switch_ids[2], (unsigned)switch_ids[3]);
    printf("PARTY_COUNT=%u (addr=0x%08X)\n", (unsigned)party_count, layout->party_count);

    int slots_to_show = (party_count <= 6) ? (int)party_count : 6;
    for (int i = 0; i < slots_to_show; i++) {
        const uint8_t *m = party_buf + (i * MON_SIZE);
        uint32_t pid = 0, otid = 0;
        uint16_t cs_stored = 0, cs_calc = 0;
        bool cs_ok = verify_gen3_mon_checksum(m, &pid, &otid, &cs_stored, &cs_calc);
        uint8_t level = m[84];
        uint16_t hp = read_le16(m + 86);
        uint16_t max_hp = read_le16(m + 88);
        printf("PARTY[%d]: PID=0x%08X OTID=0x%08X Lv=%u HP=%u/%u Checksum=%s (0x%04X/0x%04X)\n",
               i + 1, pid, otid, (unsigned)level, (unsigned)hp, (unsigned)max_hp,
               cs_ok ? "OK" : "FAIL", cs_stored, cs_calc);
    }

    for (int i = 0; i < 6; i++) {
        const uint8_t *m = enemy_buf + (i * MON_SIZE);
        uint32_t pid = 0, otid = 0;
        uint16_t cs_stored = 0, cs_calc = 0;
        bool cs_ok = verify_gen3_mon_checksum(m, &pid, &otid, &cs_stored, &cs_calc);
        if (i == 0 || cs_ok) {
            uint8_t level = m[84];
            uint16_t hp = read_le16(m + 86);
            uint16_t max_hp = read_le16(m + 88);
            printf("ENEMY[%d]: PID=0x%08X OTID=0x%08X Lv=%u HP=%u/%u Checksum=%s (0x%04X/0x%04X)\n",
                   i + 1, pid, otid, (unsigned)level, (unsigned)hp, (unsigned)max_hp,
                   cs_ok ? "OK" : "FAIL", cs_stored, cs_calc);
        }
    }

    return 0;
}

static bool ensure_connected(ReaderCtx *ctx) {
    if (ctx->mem_fd >= 0 && ctx->core_verified && ctx->pid > 0 &&
        process_start_time(ctx->pid) == ctx->process_start) {
        return true;
    }
    return refresh_ctx(ctx);
}

static bool read_gba_mem_retry(ReaderCtx *ctx, uint32_t gba_addr, uint8_t *buf, size_t len) {
    if (!ensure_connected(ctx)) return false;
    if (read_gba_mem(ctx, gba_addr, buf, len)) return true;
    close_ctx(ctx);
    if (!refresh_ctx(ctx)) return false;
    return read_gba_mem(ctx, gba_addr, buf, len);
}

typedef struct {
    uint8_t location[6];
    uint8_t sb1_pointer[4];
    uint8_t sb2_pointer[4];
    uint8_t battle;
    uint8_t party_count;
    uint8_t battle_header[BATTLE_HEADER_BYTES];
    uint8_t battle_flags[4];
    uint8_t absent_flags;
} SnapshotAnchor;

static bool read_snapshot_anchor(const ReaderCtx *ctx, const OverworldQuery *q,
                                 uint32_t count, uint32_t battle_header, uint32_t flags,
                                 SnapshotAnchor *anchor) {
    memset(anchor, 0, sizeof(*anchor));
    if (!read_gba_mem(ctx, count, &anchor->party_count, 1)) return false;
    if (battle_header && (!read_gba_mem(ctx, battle_header, anchor->battle_header, sizeof(anchor->battle_header)) ||
                          !read_gba_mem(ctx, battle_header + ABSENT_BATTLER_OFFSET, &anchor->absent_flags, 1))) return false;
    if (flags && !read_gba_mem(ctx, flags, anchor->battle_flags, sizeof(anchor->battle_flags))) return false;
    if (q->in_battle_addr && !read_gba_mem(ctx, q->in_battle_addr, &anchor->battle, 1)) return false;
    anchor->battle &= 2U;
    if (q->sb2_addr && q->sb2_is_ptr &&
        !read_gba_mem(ctx, q->sb2_addr, anchor->sb2_pointer, sizeof(anchor->sb2_pointer))) return false;
    uint32_t sb1 = q->sb1_addr;
    if (sb1 && q->sb1_is_ptr) {
        if (!read_gba_mem(ctx, sb1, anchor->sb1_pointer, sizeof(anchor->sb1_pointer))) return false;
        sb1 = read_le32(anchor->sb1_pointer);
    }
    if (sb1 >= EWRAM_GBA_BASE && sb1 <= EWRAM_GBA_BASE + EWRAM_SIZE - sizeof(anchor->location) &&
        !read_gba_mem(ctx, sb1, anchor->location, sizeof(anchor->location))) return false;
    return true;
}

static int print_snapshot_json(ReaderCtx *ctx,
                               uint32_t party_addr,
                               uint32_t party_count_addr,
                               uint32_t enemy_addr,
                               uint32_t seed_addr,
                               uint32_t seed0_addr,
                               uint32_t battle_type_flags_addr,
                               uint32_t battlers_count_addr,
                               const OverworldQuery *q) {
    if (!ensure_connected(ctx)) {
        const char *st = (ctx->pid <= 0) ? "NO_PROCESS" :
                         (ctx->gpsp_base == 0) ? "NO_CORE" :
                         !ctx->core_verified ? "UNSUPPORTED_CORE" : "OPEN_MEM_FAILED";
        printf("{\"status\":\"%s\",\"pid\":%d}\n", st, (int)ctx->pid);
        return 1;
    }

    ActiveRom active, confirmed;
    if (!read_active_rom(ctx, &active)) {
        printf("{\"status\":\"NO_CONTENT\"}\n");
        return 1;
    }

    SnapshotAnchor before, after;
    uint8_t seed0_buf[2], seed_buf[4], party_buf[PARTY_BYTES], enemy_buf[PARTY_BYTES];
    if (!read_snapshot_anchor(ctx, q, party_count_addr, battlers_count_addr, battle_type_flags_addr, &before) ||
        !read_gba_mem(ctx, seed0_addr, seed0_buf, sizeof(seed0_buf)) ||
        !read_gba_mem(ctx, seed_addr, seed_buf, sizeof(seed_buf)) ||
        !read_gba_mem(ctx, party_addr, party_buf, sizeof(party_buf)) ||
        !read_gba_mem(ctx, enemy_addr, enemy_buf, sizeof(enemy_buf))) {
        printf("{\"status\":\"READ_ERROR\"}\n");
        return 1;
    }
    char rom_path[512], game_code[5];
    resolve_rom_info(ctx, rom_path, sizeof(rom_path), game_code);
    memcpy(game_code, active.header + 0xC, 4);
    game_code[4] = '\0';
    OverworldState ow;
    read_overworld_state(ctx, q, &ow);
    uint8_t switch_ids[4];
    read_mon_to_switch_ids(ctx, q, ow.in_battle_valid, ow.in_battle, switch_ids);

    if (!read_snapshot_anchor(ctx, q, party_count_addr, battlers_count_addr, battle_type_flags_addr, &after) ||
        !read_active_rom(ctx, &confirmed) || memcmp(&active, &confirmed, sizeof(active)) != 0 ||
        memcmp(&before, &after, sizeof(before)) != 0) {
        printf("{\"status\":\"UNSTABLE\"}\n");
        return 1;
    }
    printf("{\"status\":\"OK\",\"pid\":%d,\"gpspBase\":\"0x%" PRIx64 "\",\"gpspSize\":%" PRIu64 ",",
           (int)ctx->pid, ctx->gpsp_base, ctx->gpsp_size);
    print_active_rom(ctx, &active);
    printf("\"romPath\":");
    print_json_str(stdout, rom_path);
    printf(",\"gameCode\":");
    print_json_str(stdout, game_code);
    printf(",\"partyCount\":%u,\"seed0\":%u,\"seed\":%u",
           (unsigned)before.party_count, (unsigned)read_le16(seed0_buf), (unsigned)read_le32(seed_buf));
    printf(",\"battleTypeFlags\":%u,\"battlersCount\":%u,\"absentBattlerFlags\":%u",
           read_le32(before.battle_flags), (unsigned)before.battle_header[0], (unsigned)before.absent_flags);
    printf(",\"battlerPartyIndexes\":\"%u,%u,%u,%u\",\"battlerPositions\":\"%u,%u,%u,%u\",\"monToSwitchIntoIds\":\"%u,%u,%u,%u\"",
           read_le16(before.battle_header + 2), read_le16(before.battle_header + 4),
           read_le16(before.battle_header + 6), read_le16(before.battle_header + 8),
           before.battle_header[10], before.battle_header[11], before.battle_header[12], before.battle_header[13],
           (unsigned)switch_ids[0], (unsigned)switch_ids[1], (unsigned)switch_ids[2], (unsigned)switch_ids[3]);
    printf(",\"mapValid\":%s,\"mapGroup\":%u,\"mapNum\":%u,\"inBattleValid\":%s,\"inBattle\":%s,\"repelSteps\":%u",
           ow.map_valid ? "true" : "false",
           (unsigned)ow.map_group,
           (unsigned)ow.map_num,
           ow.in_battle_valid ? "true" : "false",
           ow.in_battle ? "true" : "false",
           (unsigned)ow.repel_steps);
    printf(",\"playerX\":%d,\"playerY\":%d,\"avatarValid\":%s,\"avatarFlags\":%u,\"playerGfxId\":%u,\"playerFacing\":%u,\"specialItemId\":%u,\"fluteByte\":%u",
           (int)ow.player_x,
           (int)ow.player_y,
           ow.avatar_valid ? "true" : "false",
           (unsigned)ow.avatar_flags,
           (unsigned)ow.player_gfx_id,
           (unsigned)ow.player_facing,
           (unsigned)ow.special_item_id,
           (unsigned)ow.flute_byte);
    printf(",\"playerPositionValid\":%s,\"daycareStep\":%d",
           ow.player_position_valid ? "true" : "false", ow.daycare_step);
    printf(",\"repelValid\":%s,\"fluteValid\":%s,\"weather\":%d",
           ow.repel_valid ? "true" : "false", ow.flute_valid ? "true" : "false", ow.weather);
    printf(",\"dexValid\":%s,\"dexOwnedHex\":\"", ow.dex_valid ? "true" : "false");
    if (ow.dex_valid) print_hex(stdout, ow.dex_owned, sizeof(ow.dex_owned));
    printf("\",\"dexSeenHex\":\"");
    if (ow.dex_valid) print_hex(stdout, ow.dex_seen, sizeof(ow.dex_seen));
    printf("\",\"roamerActive\":%s,\"roamerSpecies\":%u,\"roamerLevel\":%u,\"roamerMapGroup\":%u,\"roamerMapNum\":%u",
           ow.roamer_active ? "true" : "false",
           (unsigned)ow.roamer_species,
           (unsigned)ow.roamer_level,
           (unsigned)ow.roamer_map_group,
           (unsigned)ow.roamer_map_num);
    printf(",\"outbreakActive\":%s,\"outbreakSpecies\":%u,\"outbreakLevel\":%u,\"outbreakProb\":%u,\"outbreakMapGroup\":%u,\"outbreakMapNum\":%u",
           ow.outbreak_active ? "true" : "false",
           (unsigned)ow.outbreak_species,
           (unsigned)ow.outbreak_level,
           (unsigned)ow.outbreak_prob,
           (unsigned)ow.outbreak_map_group,
           (unsigned)ow.outbreak_map_num);
    printf(",\"feebasSeedValid\":%s,\"feebasSeed\":%u",
           ow.feebas_seed_valid ? "true" : "false",
           (unsigned)ow.feebas_seed);
    printf(",\"partyHex\":\"");
    print_hex(stdout, party_buf, sizeof(party_buf));
    printf("\",\"enemyHex\":\"");
    print_hex(stdout, enemy_buf, sizeof(enemy_buf));
    printf("\"}\n");
    return 0;
}

static int run_read_cmd(ReaderCtx *ctx, uint32_t gba_addr, size_t len) {
    if (len == 0 || len > EWRAM_SIZE) {
        fprintf(stderr, "Invalid length %zu (1..%u)\n", len, EWRAM_SIZE);
        return 1;
    }
    uint8_t *buf = (uint8_t *)malloc(len);
    if (!buf) return 1;

    if (!read_gba_mem_retry(ctx, gba_addr, buf, len)) {
        free(buf);
        fprintf(stderr, "Failed to read GBA 0x%08X (%zu bytes)\n", gba_addr, len);
        return 1;
    }

    print_hex(stdout, buf, len);
    fputc('\n', stdout);
    free(buf);
    return 0;
}

static int run_daemon(ReaderCtx *ctx) {
    prctl(PR_SET_PDEATHSIG, SIGTERM);
    signal(SIGPIPE, SIG_IGN);

    char line[512];
    while (fgets(line, sizeof(line), stdin) != NULL) {
        size_t len = strlen(line);
        while (len > 0 && (line[len - 1] == '\n' || line[len - 1] == '\r')) {
            line[--len] = '\0';
        }
        if (len == 0) continue;

        if (strcmp(line, "QUIT") == 0) {
            printf("{\"status\":\"BYE\"}\n");
            fflush(stdout);
            break;
        } else if (strcmp(line, "PROBE") == 0) {
            if (!refresh_ctx(ctx)) {
                const char *st = (ctx->pid <= 0) ? "NO_PROCESS" :
                                 (ctx->gpsp_base == 0) ? "NO_CORE" :
                         !ctx->core_verified ? "UNSUPPORTED_CORE" : "OPEN_MEM_FAILED";
                printf("{\"status\":\"%s\",\"pid\":%d}\n", st, (int)ctx->pid);
            } else {
                ActiveRom active;
                if (!read_active_rom(ctx, &active)) {
                    printf("{\"status\":\"NO_CONTENT\"}\n");
                    fflush(stdout);
                    continue;
                }
                char rom_path[512];
                char game_code[5];
                resolve_rom_info(ctx, rom_path, sizeof(rom_path), game_code);
                memcpy(game_code, active.header + 0xC, 4);
                game_code[4] = '\0';
                printf("{\"status\":\"OK\",\"pid\":%d,\"gpspBase\":\"0x%" PRIx64
                       "\",\"gpspSize\":%" PRIu64 ",\"ewramMapped\":%s,\"iwramMapped\":%s,",
                       (int)ctx->pid, ctx->gpsp_base, ctx->gpsp_size,
                       ctx->ewram_mapped ? "true" : "false",
                       ctx->iwram_mapped ? "true" : "false");
                print_active_rom(ctx, &active);
                printf("\"romPath\":");
                print_json_str(stdout, rom_path);
                printf(",\"gameCode\":");
                print_json_str(stdout, game_code);
                printf("}\n");
            }
            fflush(stdout);
        } else if (strncmp(line, "SNAP ", 5) == 0) {
            uint32_t party = 0, pcount = 0, enemy = 0, seed = 0, seed0 = 0;
            uint32_t bflags = 0, bcount = 0;
            OverworldQuery q;
            memset(&q, 0, sizeof(q));
            unsigned sb1_is_ptr = 0, sb2_is_ptr = 0, bs_is_ptr = 0;
            int n = sscanf(line + 5, "%x %x %x %x %x %x %x %x %u %x %x %x %x %x %x %x %u %x %x %x %x %x %u %x %x",
                           &party, &pcount, &enemy, &seed, &seed0, &bflags, &bcount,
                           &q.sb1_addr, &sb1_is_ptr, &q.in_battle_addr, &q.repel_var_offset,
                           &q.player_avatar_addr, &q.object_events_addr, &q.special_var_item_addr, &q.flute_flag_offset,
                           &q.sb2_addr, &sb2_is_ptr, &q.roamer_offset, &q.roamer_loc_addr,
                           &q.outbreak_offset, &q.feebas_seed_offset,
                           &q.battle_struct_addr, &bs_is_ptr, &q.mon_to_switch_offset, &q.daycare_step_offset);
            q.sb1_is_ptr = sb1_is_ptr ? 1U : 0U;
            q.sb2_is_ptr = sb2_is_ptr ? 1U : 0U;
            q.battle_struct_is_ptr = bs_is_ptr ? 1U : 0U;
            if (n == 25 || n == 24 || n == 21 || n == 15 || n == 14 || n == 11) {
                print_snapshot_json(ctx, party, pcount, enemy, seed, seed0, bflags, bcount, &q);
            } else if (n == 7) {
                memset(&q, 0, sizeof(q));
                print_snapshot_json(ctx, party, pcount, enemy, seed, seed0, bflags, bcount, &q);
            } else if (n == 5) {
                memset(&q, 0, sizeof(q));
                print_snapshot_json(ctx, party, pcount, enemy, seed, seed0, 0, 0, &q);
            } else {
                printf("{\"status\":\"BAD_ARGS\"}\n");
            }
            fflush(stdout);
        } else if (strncmp(line, "READ ", 5) == 0) {
            uint32_t addr = 0;
            size_t rlen = 0;
            if (sscanf(line + 5, "%x %zu", &addr, &rlen) == 2 && rlen > 0 && rlen <= EWRAM_SIZE) {
                uint8_t *buf = (uint8_t *)malloc(rlen);
                if (buf && read_gba_mem_retry(ctx, addr, buf, rlen)) {
                    printf("{\"status\":\"OK\",\"hex\":\"");
                    print_hex(stdout, buf, rlen);
                    printf("\"}\n");
                } else {
                    printf("{\"status\":\"READ_ERROR\"}\n");
                }
                free(buf);
            } else {
                printf("{\"status\":\"BAD_ARGS\"}\n");
            }
            fflush(stdout);
        } else {
            printf("{\"status\":\"UNKNOWN_CMD\"}\n");
            fflush(stdout);
        }
    }
    return 0;
}

static volatile sig_atomic_t g_touch_stop = 0;

static void handle_touch_sig(int sig) {
    (void)sig;
    g_touch_stop = 1;
}

static bool find_input_device_by_name(const char *target_name, char *dev_out, size_t cap) {
    DIR *dir = opendir("/sys/class/input");
    if (!dir) return false;

    struct dirent *ent;
    bool found = false;
    while ((ent = readdir(dir)) != NULL) {
        if (strncmp(ent->d_name, "event", 5) != 0) continue;

        char name_path[256];
        snprintf(name_path, sizeof(name_path), "/sys/class/input/%s/device/name", ent->d_name);
        int fd = open(name_path, O_RDONLY);
        if (fd < 0) continue;

        char name[128];
        ssize_t n = read(fd, name, sizeof(name) - 1);
        close(fd);
        if (n <= 0) continue;

        name[n] = '\0';
        size_t len = strlen(name);
        while (len > 0 && (name[len - 1] == '\n' || name[len - 1] == '\r')) {
            name[--len] = '\0';
        }
        if (strcmp(name, target_name) == 0) {
            snprintf(dev_out, cap, "/dev/input/%s", ent->d_name);
            found = true;
            break;
        }
    }
    closedir(dir);
    return found;
}

static uint64_t monotonic_ms(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint64_t)ts.tv_sec * UINT64_C(1000) + (uint64_t)(ts.tv_nsec / 1000000L);
}

static int run_touch_grab(const char *target_name) {
    prctl(PR_SET_PDEATHSIG, SIGTERM);
    signal(SIGPIPE, SIG_IGN);

    char dev_path[128] = {0};
    if (!find_input_device_by_name(target_name, dev_path, sizeof(dev_path))) {
        fprintf(stderr, "Touch device '%s' not found\n", target_name);
        return 1;
    }

    int fd = open(dev_path, O_RDONLY | O_NONBLOCK);
    if (fd < 0) {
        fprintf(stderr, "Cannot open %s: %s\n", dev_path, strerror(errno));
        return 1;
    }

    char opened_name[128] = {0};
    if (ioctl(fd, EVIOCGNAME(sizeof(opened_name)), opened_name) < 0 ||
        strcmp(opened_name, "gt9xx-0") != 0 || strcmp(opened_name, target_name) != 0 ||
        ioctl(fd, EVIOCGRAB, 1) < 0) {
        fprintf(stderr, "Exclusive bottom touchscreen unavailable: %s\n", dev_path);
        close(fd);
        return 1;
    }
    fprintf(stderr, "TOUCH_OPEN %s grab=1\n", dev_path);
    fflush(stderr);

    struct sigaction sa;
    memset(&sa, 0, sizeof(sa));
    sa.sa_handler = handle_touch_sig;
    sigaction(SIGTERM, &sa, NULL);
    sigaction(SIGINT, &sa, NULL);

    // EVIOCGABS can succeed for an axis the device does not advertise.
    uint8_t abs_bits[(ABS_MAX + 8) / 8] = {0};
    if (ioctl(fd, EVIOCGBIT(EV_ABS, sizeof(abs_bits)), abs_bits) < 0) {
        fprintf(stderr, "Cannot read touchscreen capabilities: %s\n", strerror(errno));
        close(fd);
        return 1;
    }
    const bool has_slots = (abs_bits[ABS_MT_SLOT / 8] & (1U << (ABS_MT_SLOT % 8))) != 0;
    TouchTypeA type_a = {0};
    int slot = 0;
    int cur_x = -1;
    int cur_y = -1;
    bool touching = false;
    bool was_touching = false;
    bool cancelled = false;
    uint32_t contacts = 0;
    uint64_t last_tap_ms = 0;

    while (!g_touch_stop) {
        struct pollfd pfd = { .fd = fd, .events = POLLIN, .revents = 0 };
        int pr = poll(&pfd, 1, 250);
        if (pr < 0) {
            if (errno == EINTR) continue;
            break;
        }
        if (pr == 0) continue;
        if (pfd.revents & (POLLERR | POLLHUP | POLLNVAL)) break;

        struct input_event ev;
        for (;;) {
            ssize_t r = read(fd, &ev, sizeof(ev));
            if (r < 0) {
                if (errno == EAGAIN || errno == EWOULDBLOCK) break;
                if (errno == EINTR) continue;
                g_touch_stop = 1;
                break;
            }
            if (r != (ssize_t)sizeof(ev)) break;

            if (ev.type == EV_SYN && ev.code == SYN_DROPPED) {
                // Reopen with a fresh evdev queue and require a new contact.
                g_touch_stop = 1;
                break;
            }
            bool tap = false;
            if (!has_slots) {
                tap = touch_type_a_event(&type_a, &ev);
                if (tap) {
                    cur_x = type_a.x;
                    cur_y = type_a.y;
                }
            } else if (ev.type == EV_ABS) {
                if (ev.code == ABS_MT_SLOT) {
                    slot = ev.value;
                } else if (ev.code == ABS_MT_TRACKING_ID && slot >= 0 && slot < 32) {
                    const uint32_t bit = UINT32_C(1) << slot;
                    if (ev.value >= 0) {
                        contacts |= bit;
                        if (slot == 0) cur_x = cur_y = -1;
                        if (contacts != 1U) cancelled = true;
                    } else {
                        contacts &= ~bit;
                    }
                } else if (slot == 0) {
                    if (ev.code == ABS_MT_POSITION_X || ev.code == ABS_X) {
                        cur_x = ev.value;
                    } else if (ev.code == ABS_MT_POSITION_Y || ev.code == ABS_Y) {
                        cur_y = ev.value;
                    }
                }
            } else if (ev.type == EV_SYN && ev.code == SYN_REPORT) {
                touching = (contacts & 1U) != 0;
                tap = !cancelled && was_touching && !touching && cur_x >= 0 && cur_y >= 0;
                was_touching = touching;
                if (contacts == 0) cancelled = false;
            }
            if (tap) {
                uint64_t now = monotonic_ms();
                if (now - last_tap_ms >= 120) {
                    if (printf("TAP %d %d\n", cur_x, cur_y) < 0 || fflush(stdout) != 0) {
                        g_touch_stop = 1;
                        break;
                    }
                    last_tap_ms = now;
                }
            }
        }
    }

    ioctl(fd, EVIOCGRAB, 0);
    close(fd);
    return 0;
}

static void print_usage(const char *prog) {
    fprintf(stderr,
            "Usage:\n"
            "  %s [--probe]\n"
            "  %s --read <hex_gba_addr> <dec_len>\n"
            "  %s --snapshot <party_hex> <party_count_hex> <enemy_hex> <seed_hex> <seed0_hex> [<bflags_hex> <bcount_hex>]\n"
            "  %s --daemon\n"
            "  %s --touch [device_name]\n",
            prog, prog, prog, prog, prog);
}

int main(int argc, char **argv) {
    ReaderCtx ctx = {
        .pid = -1,
        .gpsp_base = 0,
        .gpsp_size = 0,
        .so_path = {0},
        .ewram_mapped = false,
        .iwram_mapped = false,
        .mem_fd = -1,
        .cached_hist_idx = -1,
        .cached_hist_mtime_sec = 0,
        .cached_hist_mtime_nsec = 0,
        .cached_hist_size = 0,
        .cached_rom_path = {0},
        .cached_game_code = {0}
    };

    int rc = 0;
    if (argc == 1 || strcmp(argv[1], "--probe") == 0) {
        rc = run_probe(&ctx);
    } else if (strcmp(argv[1], "--read") == 0) {
        if (argc != 4) {
            print_usage(argv[0]);
            rc = 2;
        } else {
            uint32_t addr = (uint32_t)strtoul(argv[2], NULL, 16);
            size_t len = (size_t)strtoul(argv[3], NULL, 10);
            rc = run_read_cmd(&ctx, addr, len);
        }
    } else if (strcmp(argv[1], "--snapshot") == 0) {
        if (argc != 7 && argc != 9) {
            print_usage(argv[0]);
            rc = 2;
        } else {
            uint32_t party = (uint32_t)strtoul(argv[2], NULL, 16);
            uint32_t pcount = (uint32_t)strtoul(argv[3], NULL, 16);
            uint32_t enemy = (uint32_t)strtoul(argv[4], NULL, 16);
            uint32_t seed = (uint32_t)strtoul(argv[5], NULL, 16);
            uint32_t seed0 = (uint32_t)strtoul(argv[6], NULL, 16);
            uint32_t bflags = (argc == 9) ? (uint32_t)strtoul(argv[7], NULL, 16) : 0;
            uint32_t bcount = (argc == 9) ? (uint32_t)strtoul(argv[8], NULL, 16) : 0;
            OverworldQuery q;
            memset(&q, 0, sizeof(q));
            rc = print_snapshot_json(&ctx, party, pcount, enemy, seed, seed0, bflags, bcount, &q);
        }
    } else if (strcmp(argv[1], "--daemon") == 0) {
        rc = run_daemon(&ctx);
    } else if (strcmp(argv[1], "--touch") == 0) {
        const char *dev_name = (argc >= 3) ? argv[2] : "gt9xx-0";
        rc = run_touch_grab(dev_name);
    } else {
        print_usage(argv[0]);
        rc = 2;
    }

    close_ctx(&ctx);
    return rc;
}
