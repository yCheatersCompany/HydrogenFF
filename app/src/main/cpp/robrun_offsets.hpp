// language: C++, file: robrun_offsets.hpp, target: Android NDK C++17 (encrypted Rob Run IL2CPP offsets)
#pragma once
#include "security.hpp"

namespace robrun_enc {
    inline uintptr_t battle_model_ti() { return ENC_U64(136615656ULL); }
    inline uintptr_t battle_entities() { return ENC_U64(0x90ULL); }
    inline uintptr_t battle_camera() { return ENC_U64(0x358ULL); }
    inline uintptr_t battle_input() { return ENC_U64(0x50ULL); }
    inline uintptr_t input_look() { return ENC_U64(0x18ULL); }
    inline uintptr_t input_shot_look() { return ENC_U64(0x38ULL); }

    // Aimbot / Recoil / Spread patches from Offsets.h
    inline uintptr_t look_skip() { return ENC_U64(0xA95BE6ULL); }
    inline uintptr_t recoil_upd() { return ENC_U64(0xB248D0ULL); }
    inline uintptr_t spread_fn() { return ENC_U64(0x4361190ULL); }
    inline uintptr_t spread_mul_x() { return ENC_U64(0x4361324ULL); }
    inline uintptr_t spread_mul_y() { return ENC_U64(0x4361352ULL); }
    inline uintptr_t weapon_shot_cd() { return ENC_U64(0x20ULL); }

    // Camera / Bone / Chams
    inline uintptr_t cam_pos() { return ENC_U64(0x10ULL); }
    inline uintptr_t cam_fwd() { return ENC_U64(0x3CULL); }
    inline uintptr_t cam_fov() { return ENC_U64(0x170ULL); }
    inline uintptr_t bone_head_pos() { return ENC_U64(0xE8ULL); }
    inline uintptr_t cham_upd() { return ENC_U64(0x9363D0ULL); }
    inline uintptr_t cham_custom() { return ENC_U64(0x36424F0ULL); }
}
