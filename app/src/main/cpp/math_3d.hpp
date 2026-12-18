// language: C++, file: math_3d.hpp, target: Android NDK & iOS arm64 C++17
#pragma once
#include <cmath>

namespace math3d {

struct Vec2 {
    float x = 0.0f;
    float y = 0.0f;
};

struct Vec3 {
    float x = 0.0f;
    float y = 0.0f;
    float z = 0.0f;

    Vec3 operator+(const Vec3& o) const { return {x + o.x, y + o.y, z + o.z}; }
    Vec3 operator-(const Vec3& o) const { return {x - o.x, y - o.y, z - o.z}; }
    Vec3 operator*(float s) const { return {x * s, y * s, z * s}; }

    float length() const { return std::sqrt(x * x + y * y + z * z); }
};

struct Matrix4x4 {
    float m[16]{};
};

inline bool WorldToScreen(
    const Vec3& world,
    const Matrix4x4& vm,
    float screenW,
    float screenH,
    Vec2& out
) {
    // Column-major Unity Matrix4x4 projection
    float w = vm.m[3] * world.x + vm.m[7] * world.y + vm.m[11] * world.z + vm.m[15];
    if (w < 0.01f) return false;

    float x = vm.m[0] * world.x + vm.m[4] * world.y + vm.m[8] * world.z + vm.m[12];
    float y = vm.m[1] * world.x + vm.m[5] * world.y + vm.m[9] * world.z + vm.m[13];

    float invW = 1.0f / w;
    float ndcX = x * invW;
    float ndcY = y * invW;

    out.x = (screenW * 0.5f) * (1.0f + ndcX);
    out.y = (screenH * 0.5f) * (1.0f - ndcY);
    return (out.x >= -100.0f && out.x <= screenW + 100.0f &&
            out.y >= -100.0f && out.y <= screenH + 100.0f);
}

inline Vec2 CalcAngle(const Vec3& src, const Vec3& dst, float dropComp = 0.0f) {
    Vec3 delta = dst - src;
    delta.y += dropComp;

    float horiz = std::sqrt(delta.x * delta.x + delta.z * delta.z);
    constexpr float RAD2DEG = 57.2957795f;

    float pitch = -std::atan2(delta.y, horiz) * RAD2DEG;
    float yaw = std::atan2(delta.x, delta.z) * RAD2DEG;

    if (pitch > 89.0f) pitch = 89.0f;
    if (pitch < -89.0f) pitch = -89.0f;
    while (yaw > 180.0f) yaw -= 360.0f;
    while (yaw < -180.0f) yaw += 360.0f;
    return {pitch, yaw};
}

inline Vec2 SmoothAngle(const Vec2& cur, const Vec2& target, float smoothPct) {
    if (smoothPct <= 1.0f) return target;
    float factor = 1.0f / (smoothPct * 0.25f + 1.0f);
    float dp = target.x - cur.x;
    float dy = target.y - cur.y;
    while (dy > 180.0f) dy -= 360.0f;
    while (dy < -180.0f) dy += 360.0f;
    return {cur.x + dp * factor, cur.y + dy * factor};
}

inline float FovDistance(const Vec2& center, const Vec2& target) {
    float dx = target.x - center.x;
    float dy = target.y - center.y;
    return std::sqrt(dx * dx + dy * dy);
}

} // namespace math3d
