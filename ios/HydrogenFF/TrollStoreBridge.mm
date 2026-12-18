// language: Objective-C++, file: TrollStoreBridge.mm, target: iOS TrollStore / Jailbreak external memory reader
#import <Foundation/Foundation.h>
#import <mach/mach.h>

extern "C" {
    kern_return_t mach_vm_read_overwrite(
        vm_map_t target_task,
        mach_vm_address_t address,
        mach_vm_size_t size,
        mach_vm_address_t data,
        mach_vm_size_t* outsize
    );
    kern_return_t mach_vm_write(
        vm_map_t target_task,
        mach_vm_address_t address,
        vm_offset_t data,
        mach_msg_type_number_t dataCnt
    );
}

namespace troll_bridge {

inline mach_port_t attachToPid(pid_t pid) {
    mach_port_t task = MACH_PORT_NULL;
    if (task_for_pid(mach_task_self(), pid, &task) != KERN_SUCCESS) {
        return MACH_PORT_NULL;
    }
    return task;
}

inline bool readRemote(mach_port_t task, uint64_t addr, void* outBuf, size_t len) {
    if (task == MACH_PORT_NULL || addr == 0) return false;
    mach_vm_size_t outSize = 0;
    return mach_vm_read_overwrite(
        task,
        addr,
        len,
        reinterpret_cast<mach_vm_address_t>(outBuf),
        &outSize
    ) == KERN_SUCCESS && outSize == len;
}

inline bool writeRemote(mach_port_t task, uint64_t addr, const void* inBuf, size_t len) {
    if (task == MACH_PORT_NULL || addr == 0) return false;
    return mach_vm_write(
        task,
        addr,
        reinterpret_cast<vm_offset_t>(inBuf),
        static_cast<mach_msg_type_number_t>(len)
    ) == KERN_SUCCESS;
}

} // namespace troll_bridge
