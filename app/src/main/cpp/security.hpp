// language: C++, file: security.hpp, target: Android NDK C++17
#pragma once
#include <cstdint>
#include <cstddef>
#include <cstdio>
#include <cstring>
#include <string>
#include <sys/prctl.h>
#include <unistd.h>

namespace sec {

template <size_t N, uint8_t K>
struct XorStr {
    char data[N];

    constexpr XorStr(const char (&str)[N]) : data{} {
        for (size_t i = 0; i < N; ++i) {
            data[i] = static_cast<char>(str[i] ^ static_cast<uint8_t>(K + i * 13));
        }
    }

    inline std::string decrypt() const {
        std::string out(N - 1, '\0');
        for (size_t i = 0; i < N - 1; ++i) {
            out[i] = static_cast<char>(data[i] ^ static_cast<uint8_t>(K + i * 13));
        }
        return out;
    }
};

template <uint64_t Val, uint64_t Key>
struct XorU64 {
    static constexpr uint64_t encoded = Val ^ Key;
    static inline uintptr_t get() {
        volatile uint64_t k = Key;
        return static_cast<uintptr_t>(encoded ^ k);
    }
};

#define ENC_STR(s) ([]() -> std::string { \
    constexpr sec::XorStr<sizeof(s), static_cast<uint8_t>(0x5A ^ (__LINE__ & 0xFF))> xs(s); \
    return xs.decrypt(); \
}())

#define ENC_U64(v) (sec::XorU64<static_cast<uint64_t>(v), (0x9E3779B97F4A7C15ULL ^ (static_cast<uint64_t>(__LINE__) * 0xBF58476D1CE4E5B9ULL))>::get())

inline void harden_process() {
    prctl(PR_SET_DUMPABLE, 0, 0, 0, 0);
}

inline bool is_debugger_attached() {
    FILE* fp = fopen("/proc/self/status", "r");
    if (!fp) return false;
    char line[256];
    int tracer_pid = 0;
    while (fgets(line, sizeof(line), fp)) {
        if (sscanf(line, "TracerPid:\t%d", &tracer_pid) == 1) {
            break;
        }
    }
    fclose(fp);
    return tracer_pid != 0;
}

inline bool has_frida_gadget() {
    FILE* fp = fopen("/proc/self/maps", "r");
    if (!fp) return false;
    char line[512];
    std::string f1 = ENC_STR("frida");
    std::string f2 = ENC_STR("xposed");
    std::string f3 = ENC_STR("substrate");
    bool found = false;
    while (fgets(line, sizeof(line), fp)) {
        if (strstr(line, f1.c_str()) || strstr(line, f2.c_str()) || strstr(line, f3.c_str())) {
            found = true;
            break;
        }
    }
    fclose(fp);
    return found;
}

} // namespace sec
