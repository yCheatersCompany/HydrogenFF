// language: C++, file: ff_offsets.hpp, target: Android NDK & iOS arm64 C++17
#pragma once
#include "security.hpp"

namespace ff_rva {
    // Re-derive with tools/derive_offsets.py after each Free Fire OB patch.
    // All RVAs are XOR-encoded at compile time so static strings/constants stay hidden.
    inline uintptr_t camera_get_main()         { return ENC_U64(0x0ULL); }
    inline uintptr_t camera_world_to_screen()  { return ENC_U64(0x0ULL); }
    inline uintptr_t component_get_transform() { return ENC_U64(0x0ULL); }
    inline uintptr_t transform_get_pos()       { return ENC_U64(0x0ULL); }
    inline uintptr_t physics_linecast()        { return ENC_U64(0x0ULL); }

    inline uintptr_t player_is_dead()          { return ENC_U64(0x0ULL); }
    inline uintptr_t player_get_team()         { return ENC_U64(0x0ULL); }
    inline uintptr_t player_head_bone()        { return ENC_U64(0x0ULL); }
    inline uintptr_t weapon_fire_direction()   { return ENC_U64(0x0ULL); }
    inline uintptr_t weapon_recoil_field()     { return ENC_U64(0x0ULL); }
    inline uintptr_t weapon_spread_field()     { return ENC_U64(0x0ULL); }
    inline uintptr_t input_fire_state()        { return ENC_U64(0x0ULL); }

    inline bool has_valid_offsets() {
        return camera_get_main() != 0 && transform_get_pos() != 0;
    }
}
