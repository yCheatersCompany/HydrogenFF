// language: C++, file: hydrogen_daemon.cpp, target: Android NDK Root Daemon (run via su -c)
#include <dirent.h>
#include <fcntl.h>
#include <sys/uio.h>
#include <unistd.h>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <vector>

namespace {

bool is_numeric(const char* s) {
    if (!s || !*s) return false;
    for (const char* p = s; *p; ++p) {
        if (*p < '0' || *p > '9') return false;
    }
    return true;
}

pid_t find_pid(const char* pkg) {
    DIR* dir = opendir("/proc");
    if (!dir) return -1;
    struct dirent* ent;
    char path[128], cmd[256];
    while ((ent = readdir(dir)) != nullptr) {
        if (!is_numeric(ent->d_name)) continue;
        snprintf(path, sizeof(path), "/proc/%s/cmdline", ent->d_name);
        int fd = open(path, O_RDONLY);
        if (fd < 0) continue;
        ssize_t n = read(fd, cmd, sizeof(cmd) - 1);
        close(fd);
        if (n > 0) {
            cmd[n] = '\0';
            if (strstr(cmd, pkg)) {
                pid_t p = static_cast<pid_t>(atoi(ent->d_name));
                closedir(dir);
                return p;
            }
        }
    }
    closedir(dir);
    return -1;
}

uintptr_t find_module_base(pid_t pid, const char* mod) {
    char maps[64];
    snprintf(maps, sizeof(maps), "/proc/%d/maps", pid);
    FILE* fp = fopen(maps, "r");
    if (!fp) return 0;
    char line[512];
    uintptr_t base = 0;
    while (fgets(line, sizeof(line), fp)) {
        if (!strstr(line, mod)) continue;
        unsigned long long start = 0;
        if (sscanf(line, "%llx-", &start) == 1) {
            base = static_cast<uintptr_t>(start);
            break;
        }
    }
    fclose(fp);
    return base;
}

bool write_remote(pid_t pid, uintptr_t addr, const std::vector<uint8_t>& bytes) {
    struct iovec liov{const_cast<uint8_t*>(bytes.data()), bytes.size()};
    struct iovec riov{reinterpret_cast<void*>(addr), bytes.size()};
    if (process_vm_writev(pid, &liov, 1, &riov, 1, 0) == static_cast<ssize_t>(bytes.size())) {
        return true;
    }
    char mem[64];
    snprintf(mem, sizeof(mem), "/proc/%d/mem", pid);
    int fd = open(mem, O_RDWR);
    if (fd < 0) return false;
    ssize_t w = pwrite64(fd, bytes.data(), bytes.size(), static_cast<off64_t>(addr));
    close(fd);
    return w == static_cast<ssize_t>(bytes.size());
}

} // namespace

int main(int argc, char** argv) {
    if (argc < 4) {
        fprintf(stderr, "Usage: hydrogen_daemon <pkg> <rva_hex> <hex_bytes>\n");
        return 1;
    }
    pid_t pid = find_pid(argv[1]);
    if (pid <= 0) return 2;

    uintptr_t base = find_module_base(pid, "libil2cpp.so");
    if (!base) return 3;

    uintptr_t rva = static_cast<uintptr_t>(strtoull(argv[2], nullptr, 16));
    std::string hex = argv[3];
    std::vector<uint8_t> bytes;
    for (size_t i = 0; i + 1 < hex.size(); i += 2) {
        bytes.push_back(static_cast<uint8_t>(strtoul(hex.substr(i, 2).c_str(), nullptr, 16)));
    }
    return write_remote(pid, base + rva, bytes) ? 0 : 4;
}
