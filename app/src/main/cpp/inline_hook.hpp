// language: C++, file: inline_hook.hpp, target: Android NDK C++17 (arm64-v8a / armeabi-v7a)
#pragma once
#include <cstdint>
#include <cstring>
#include <dlfcn.h>
#include <setjmp.h>
#include <signal.h>
#include <sys/mman.h>
#include <unistd.h>

namespace mem_guard {

inline thread_local sigjmp_buf g_jmp_env;
inline thread_local volatile sig_atomic_t g_in_safe_read = 0;
inline struct sigaction g_old_segv{};

inline void segv_handler(int sig, siginfo_t* info, void* ctx) {
    if (g_in_safe_read) {
        g_in_safe_read = 0;
        siglongjmp(g_jmp_env, 1);
    }
    if (g_old_segv.sa_sigaction) {
        g_old_segv.sa_sigaction(sig, info, ctx);
    }
}

inline void install_sigsegv_guard() {
    struct sigaction sa{};
    sa.sa_sigaction = segv_handler;
    sa.sa_flags = SA_SIGINFO;
    sigemptyset(&sa.sa_mask);
    sigaction(SIGSEGV, &sa, &g_old_segv);
}

template <typename T>
inline bool safe_read_local(uintptr_t addr, T& out) {
    if (addr < 0x10000ULL || addr > 0x7FFFFFFFFFFFULL) return false;
    g_in_safe_read = 1;
    if (sigsetjmp(g_jmp_env, 1) == 0) {
        out = *reinterpret_cast<const volatile T*>(addr);
        g_in_safe_read = 0;
        return true;
    }
    g_in_safe_read = 0;
    return false;
}

} // namespace mem_guard

namespace hook_arm {

inline bool make_rwx(uintptr_t addr, size_t len) {
    long page_size = sysconf(_SC_PAGESIZE);
    uintptr_t page_start = addr & ~(static_cast<uintptr_t>(page_size) - 1);
    uintptr_t page_end = (addr + len + page_size - 1) & ~(static_cast<uintptr_t>(page_size) - 1);
    return mprotect(reinterpret_cast<void*>(page_start), page_end - page_start,
                    PROT_READ | PROT_WRITE | PROT_EXEC) == 0;
}

inline bool install_trampoline(uintptr_t target, uintptr_t detour, uint8_t* backup_out, size_t* backup_len) {
    if (!target || !detour) return false;
#if defined(__aarch64__)
    // LDR X16, #8; BR X16; .quad detour (16 bytes)
    constexpr size_t kSize = 16;
    if (!make_rwx(target, kSize)) return false;
    if (backup_out) std::memcpy(backup_out, reinterpret_cast<void*>(target), kSize);
    if (backup_len) *backup_len = kSize;

    uint32_t insns[2] = {0x58000050u, 0xD61F0200u};
    std::memcpy(reinterpret_cast<void*>(target), insns, 8);
    std::memcpy(reinterpret_cast<void*>(target + 8), &detour, 8);
    __builtin___clear_cache(reinterpret_cast<char*>(target), reinterpret_cast<char*>(target + kSize));
    return true;
#else
    // LDR PC, [PC, #-4]; .word detour (8 bytes)
    constexpr size_t kSize = 8;
    if (!make_rwx(target, kSize)) return false;
    if (backup_out) std::memcpy(backup_out, reinterpret_cast<void*>(target), kSize);
    if (backup_len) *backup_len = kSize;

    uint32_t ldr_pc = 0xE51FF004u;
    uint32_t dst32 = static_cast<uint32_t>(detour);
    std::memcpy(reinterpret_cast<void*>(target), &ldr_pc, 4);
    std::memcpy(reinterpret_cast<void*>(target + 4), &dst32, 4);
    __builtin___clear_cache(reinterpret_cast<char*>(target), reinterpret_cast<char*>(target + kSize));
    return true;
#endif
}

} // namespace hook_arm
