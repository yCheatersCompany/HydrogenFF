#!/usr/bin/env python3
"""
Re-deriva automaticamente os RVAs de Free Fire (Unity IL2CPP) a partir do dump.cs
gerado pelo Il2CppDumper (libil2cpp.so + global-metadata.dat) e atualiza ff_offsets.hpp.

Uso:
  python tools/derive_offsets.py path/to/dump.cs
"""
import re
import sys
from pathlib import Path

PATTERNS = {
    "camera_get_main": r"RVA:\s*(0x[0-9A-Fa-f]+).*?\n.*?Camera\s+get_main\s*\(",
    "camera_world_to_screen": r"RVA:\s*(0x[0-9A-Fa-f]+).*?\n.*?Vector3\s+WorldToScreenPoint\s*\(",
    "component_get_transform": r"RVA:\s*(0x[0-9A-Fa-f]+).*?\n.*?Transform\s+get_transform\s*\(",
    "transform_get_pos": r"RVA:\s*(0x[0-9A-Fa-f]+).*?\n.*?void\s+get_position_Injected\s*\(",
    "physics_linecast": r"RVA:\s*(0x[0-9A-Fa-f]+).*?\n.*?bool\s+Linecast\s*\(",
    "player_is_dead": r"RVA:\s*(0x[0-9A-Fa-f]+).*?\n.*?bool\s+(?:get_IsDead|IsDead)\s*\(",
    "player_get_team": r"RVA:\s*(0x[0-9A-Fa-f]+).*?\n.*?(?:int|Team)\s+(?:get_Team|GetTeam)\s*\(",
    "weapon_fire_direction": r"RVA:\s*(0x[0-9A-Fa-f]+).*?\n.*?(?:Vector3|void)\s+.*?(?:FireDirection|GetShotDirection|Shoot)\s*\(",
}

FIELD_PATTERNS = {
    "player_head_bone": r"(?:Transform|GameObject)\s+.*?(?:HeadBone|m_Head|headTf).*?;\s*//\s*(0x[0-9A-Fa-f]+)",
    "weapon_recoil_field": r"float\s+.*?(?:Recoil|m_Recoil).*?;\s*//\s*(0x[0-9A-Fa-f]+)",
    "weapon_spread_field": r"float\s+.*?(?:Spread|m_Spread).*?;\s*//\s*(0x[0-9A-Fa-f]+)",
    "input_fire_state": r"bool\s+.*?(?:isFiring|m_IsFiring|firePressed).*?;\s*//\s*(0x[0-9A-Fa-f]+)",
}


def main() -> int:
    if len(sys.argv) < 2:
        print("Uso: python tools/derive_offsets.py <dump.cs>")
        return 1

    dump_path = Path(sys.argv[1])
    if not dump_path.is_file():
        print(f"Arquivo não encontrado: {dump_path}")
        return 1

    text = dump_path.read_text(encoding="utf-8", errors="ignore")
    results = {}

    for key, pat in {**PATTERNS, **FIELD_PATTERNS}.items():
        m = re.search(pat, text, flags=re.MULTILINE)
        results[key] = m.group(1) if m else "0x0"
        print(f"[RVA] {key:26s} -> {results[key]}")

    out_hpp = Path(__file__).resolve().parent.parent / "app/src/main/cpp/ff_offsets.hpp"
    lines = [
        "// language: C++, file: ff_offsets.hpp, target: Android NDK & iOS arm64 C++17",
        "#pragma once",
        '#include "security.hpp"',
        "",
        "namespace ff_rva {",
    ]
    for key, val in results.items():
        lines.append(f"    inline uintptr_t {key}() {{ return ENC_U64({val}ULL); }}")
    lines.extend([
        "",
        "    inline bool has_valid_offsets() {",
        "        return camera_get_main() != 0 && transform_get_pos() != 0;",
        "    }",
        "}",
    ])
    out_hpp.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"Atualizado: {out_hpp}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
