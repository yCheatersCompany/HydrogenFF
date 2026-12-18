// language: C++, file: hydrogen_engine.cpp, target: Android NDK C++17 (arm64-v8a / armeabi-v7a)
#include <jni.h>
#include <GLES2/gl2.h>
#include <dirent.h>
#include <dlfcn.h>
#include <fcntl.h>
#include <sys/uio.h>
#include <unistd.h>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <mutex>
#include <string>
#include <unordered_map>
#include <vector>

#include "security.hpp"
#include "ff_offsets.hpp"
#include "math_3d.hpp"
#include "inline_hook.hpp"

namespace {

struct ModuleInfo {
    uintptr_t base = 0;
    uintptr_t end = 0;
};

struct PatchBackup {
    uintptr_t address = 0;
    std::vector<uint8_t> original_bytes;
};

struct EngineState {
    std::mutex mtx;
    pid_t target_pid = -1;
    std::string target_pkg;
    uintptr_t il2cpp_base = 0;
    uintptr_t unity_base = 0;
    uintptr_t anogs_base = 0;
    bool chams_enabled = false;
    bool triggerbot_enabled = false;
    int trigger_delay_ms = 35;
    std::unordered_map<std::string, PatchBackup> active_patches;
};

EngineState g_state;

bool is_numeric(const char* s) {
    if (!s || !*s) return false;
    for (const char* p = s; *p; ++p) {
        if (*p < '0' || *p > '9') return false;
    }
    return true;
}

pid_t find_pid_by_pkg(const char* pkg_name) {
    std::string proc_dir = ENC_STR("/proc");
    DIR* dir = opendir(proc_dir.c_str());
    if (!dir) return -1;
    struct dirent* ent;
    char path[128];
    char cmdline[256];
    std::string fmt = ENC_STR("/proc/%s/cmdline");
    while ((ent = readdir(dir)) != nullptr) {
        if (!is_numeric(ent->d_name)) continue;
        snprintf(path, sizeof(path), fmt.c_str(), ent->d_name);
        int fd = open(path, O_RDONLY);
        if (fd < 0) continue;
        ssize_t n = read(fd, cmdline, sizeof(cmdline) - 1);
        close(fd);
        if (n > 0) {
            cmdline[n] = '\0';
            if (strstr(cmdline, pkg_name) != nullptr) {
                pid_t pid = static_cast<pid_t>(atoi(ent->d_name));
                closedir(dir);
                return pid;
            }
        }
    }
    closedir(dir);
    return -1;
}

ModuleInfo find_module(pid_t pid, const char* module_name) {
    ModuleInfo info;
    char maps_path[64];
    if (pid <= 0) {
        snprintf(maps_path, sizeof(maps_path), "%s", ENC_STR("/proc/self/maps").c_str());
    } else {
        snprintf(maps_path, sizeof(maps_path), ENC_STR("/proc/%d/maps").c_str(), pid);
    }
    FILE* fp = fopen(maps_path, "r");
    if (!fp) return info;

    char line[512];
    while (fgets(line, sizeof(line), fp)) {
        if (!strstr(line, module_name)) continue;
        unsigned long long start = 0, end = 0;
        if (sscanf(line, "%llx-%llx", &start, &end) == 2) {
            uintptr_t s = static_cast<uintptr_t>(start);
            uintptr_t e = static_cast<uintptr_t>(end);
            if (info.base == 0 || s < info.base) info.base = s;
            if (e > info.end) info.end = e;
        }
    }
    fclose(fp);
    return info;
}

bool read_mem(pid_t pid, uintptr_t addr, void* out_buf, size_t len) {
    if (pid <= 0 || addr < 0x10000ULL || len == 0) return false;
    struct iovec local_iov{out_buf, len};
    struct iovec remote_iov{reinterpret_cast<void*>(addr), len};
    ssize_t n = process_vm_readv(pid, &local_iov, 1, &remote_iov, 1, 0);
    if (n == static_cast<ssize_t>(len)) return true;

    char mem_path[64];
    snprintf(mem_path, sizeof(mem_path), ENC_STR("/proc/%d/mem").c_str(), pid);
    int fd = open(mem_path, O_RDONLY);
    if (fd < 0) return false;
    ssize_t r = pread64(fd, out_buf, len, static_cast<off64_t>(addr));
    close(fd);
    return r == static_cast<ssize_t>(len);
}

bool write_mem(pid_t pid, uintptr_t addr, const void* in_buf, size_t len) {
    if (pid <= 0 || addr < 0x10000ULL || len == 0) return false;
    struct iovec local_iov{const_cast<void*>(in_buf), len};
    struct iovec remote_iov{reinterpret_cast<void*>(addr), len};
    ssize_t n = process_vm_writev(pid, &local_iov, 1, &remote_iov, 1, 0);
    if (n == static_cast<ssize_t>(len)) return true;

    char mem_path[64];
    snprintf(mem_path, sizeof(mem_path), ENC_STR("/proc/%d/mem").c_str(), pid);
    int fd = open(mem_path, O_RDWR);
    if (fd < 0) return false;
    ssize_t w = pwrite64(fd, in_buf, len, static_cast<off64_t>(addr));
    close(fd);
    return w == static_cast<ssize_t>(len);
}

std::vector<uint8_t> get_patch_bytes(int patch_type) {
#if defined(__aarch64__)
    if (patch_type == 0) return {0x20, 0x00, 0x80, 0x52, 0xC0, 0x03, 0x5F, 0xD6}; // MOV W0, #1; RET
    if (patch_type == 1) return {0xC0, 0x03, 0x5F, 0xD6}; // RET
    return {0x1F, 0x20, 0x03, 0xD5}; // NOP
#else
    if (patch_type == 0) return {0x01, 0x00, 0xA0, 0xE3, 0x1E, 0xFF, 0x2F, 0xE1}; // MOV R0, #1; BX LR
    if (patch_type == 1) return {0x1E, 0xFF, 0x2F, 0xE1}; // BX LR
    return {0x00, 0xF0, 0x20, 0xE3}; // NOP
#endif
}

bool apply_patch(const std::string& key, uintptr_t addr, const std::vector<uint8_t>& patch_bytes) {
    if (g_state.target_pid <= 0 || addr == 0 || patch_bytes.empty()) return false;
    if (g_state.active_patches.find(key) == g_state.active_patches.end()) {
        std::vector<uint8_t> orig(patch_bytes.size());
        if (!read_mem(g_state.target_pid, addr, orig.data(), orig.size())) {
            return false;
        }
        g_state.active_patches[key] = PatchBackup{addr, std::move(orig)};
    }
    return write_mem(g_state.target_pid, addr, patch_bytes.data(), patch_bytes.size());
}

bool revert_patch(const std::string& key) {
    auto it = g_state.active_patches.find(key);
    if (it == g_state.active_patches.end()) return true;
    bool ok = write_mem(
        g_state.target_pid,
        it->second.address,
        it->second.original_bytes.data(),
        it->second.original_bytes.size()
    );
    g_state.active_patches.erase(it);
    return ok;
}

// OpenGL ES Chams hook (used when injected internally into libunity/libGLESv2)
using fn_glDrawElements = void (*)(GLenum mode, GLsizei count, GLenum type, const void* indices);
fn_glDrawElements orig_glDrawElements = nullptr;

void hooked_glDrawElements(GLenum mode, GLsizei count, GLenum type, const void* indices) {
    if (!orig_glDrawElements) {
        orig_glDrawElements = reinterpret_cast<fn_glDrawElements>(
            dlsym(RTLD_NEXT, ENC_STR("glDrawElements").c_str())
        );
    }
    if (!orig_glDrawElements) return;

    // Filter out 2D UI quads (low vertex count) so HUD/UI is never corrupted
    if (g_state.chams_enabled && mode == GL_TRIANGLES && count > 180) {
        glDepthRangef(0.0f, 0.5f);
        glDepthFunc(GL_ALWAYS);
        orig_glDrawElements(mode, count, type, indices);
        glDepthFunc(GL_LEQUAL);
        glDepthRangef(0.0f, 1.0f);
        return;
    }
    orig_glDrawElements(mode, count, type, indices);
}

} // namespace

extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM*, void*) {
    sec::harden_process();
    mem_guard::install_sigsegv_guard();
    return JNI_VERSION_1_6;
}

JNIEXPORT jboolean JNICALL
Java_com_hydrogen_ff_nativebridge_NativeBridge_nativeCheckSecurity(JNIEnv*, jobject) {
    if (sec::is_debugger_attached() || sec::has_frida_gadget()) {
        return JNI_FALSE;
    }
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_hydrogen_ff_nativebridge_NativeBridge_nativeIsRootAvailable(JNIEnv*, jobject) {
    std::string p1 = ENC_STR("/system/bin/su");
    std::string p2 = ENC_STR("/system/xbin/su");
    std::string p3 = ENC_STR("/sbin/su");
    std::string p4 = ENC_STR("/su/bin/su");
    const char* su_paths[] = {p1.c_str(), p2.c_str(), p3.c_str(), p4.c_str()};
    for (const char* p : su_paths) {
        if (access(p, F_OK) == 0) return JNI_TRUE;
    }
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_hydrogen_ff_nativebridge_NativeBridge_nativeHasValidOffsets(JNIEnv*, jobject) {
    return ff_rva::has_valid_offsets() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_hydrogen_ff_nativebridge_NativeBridge_nativeAttachTarget(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_state.mtx);
    std::string ff1 = ENC_STR("com.dts.freefireth");
    std::string ff2 = ENC_STR("com.dts.freefiremax");
    std::string il2 = ENC_STR("libil2cpp.so");
    std::string uni = ENC_STR("libunity.so");
    std::string ano = ENC_STR("libanogs.so");

    const char* pkgs[] = {ff1.c_str(), ff2.c_str()};
    for (const char* pkg : pkgs) {
        pid_t pid = find_pid_by_pkg(pkg);
        if (pid > 0) {
            g_state.target_pid = pid;
            g_state.target_pkg = pkg;
            g_state.il2cpp_base = find_module(pid, il2.c_str()).base;
            g_state.unity_base = find_module(pid, uni.c_str()).base;
            g_state.anogs_base = find_module(pid, ano.c_str()).base;
            return static_cast<jint>(pid);
        }
    }
    g_state.target_pid = -1;
    g_state.il2cpp_base = 0;
    g_state.unity_base = 0;
    g_state.anogs_base = 0;
    return -1;
}

JNIEXPORT jlong JNICALL
Java_com_hydrogen_ff_nativebridge_NativeBridge_nativeGetIl2CppBase(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_state.mtx);
    return static_cast<jlong>(g_state.il2cpp_base);
}

JNIEXPORT jstring JNICALL
Java_com_hydrogen_ff_nativebridge_NativeBridge_nativeGetTargetPackage(JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> lock(g_state.mtx);
    return env->NewStringUTF(g_state.target_pkg.c_str());
}

JNIEXPORT void JNICALL
Java_com_hydrogen_ff_nativebridge_NativeBridge_nativeSetChamsEnabled(JNIEnv*, jobject, jboolean enabled) {
    std::lock_guard<std::mutex> lock(g_state.mtx);
    g_state.chams_enabled = (enabled == JNI_TRUE);
}

JNIEXPORT jboolean JNICALL
Java_com_hydrogen_ff_nativebridge_NativeBridge_nativeCheckTriggerbox(
    JNIEnv*,
    jobject,
    jfloat screenCx,
    jfloat screenCy,
    jfloat boxLeft,
    jfloat boxTop,
    jfloat boxRight,
    jfloat boxBottom
) {
    return (screenCx >= boxLeft && screenCx <= boxRight &&
            screenCy >= boxTop && screenCy <= boxBottom) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_hydrogen_ff_nativebridge_NativeBridge_nativeSetFeaturePatch(
    JNIEnv* env,
    jobject,
    jstring jkey,
    jlong offset,
    jboolean enabled,
    jint patchType
) {
    std::lock_guard<std::mutex> lock(g_state.mtx);
    const char* key_c = env->GetStringUTFChars(jkey, nullptr);
    std::string key(key_c ? key_c : "");
    env->ReleaseStringUTFChars(jkey, key_c);

    if (g_state.target_pid <= 0 || g_state.il2cpp_base == 0 || offset <= 0) {
        return JNI_FALSE;
    }
    if (!enabled) {
        return revert_patch(key) ? JNI_TRUE : JNI_FALSE;
    }
    uintptr_t addr = g_state.il2cpp_base + static_cast<uintptr_t>(offset);
    return apply_patch(key, addr, get_patch_bytes(patchType)) ? JNI_TRUE : JNI_FALSE;
}

} // extern "C"
