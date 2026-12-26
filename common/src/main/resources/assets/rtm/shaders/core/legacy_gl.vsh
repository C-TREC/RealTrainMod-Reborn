#version 150

// Emulates the 1.7.10/1.12.2 fixed-function pipeline used by RTM models and pack scripts.
// LegacyFlags: bit0 = GL_LIGHTING, bit1 = per-vertex lightmap (NGTTessellator.setBrightness),
//              bit2 = GL_TEXTURE_2D, bit3 = per-vertex color present, bit4 = lightmap texture disabled
//              bit5 = lightmap texgen (GL_EYE_LINEAR planes LegacyGenS/T, sampled per fragment like GL_LINEAR)
//              bit6 = GL_FOG disabled (fragment shader)

#moj_import <light.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat3 IViewRotMat;
uniform mat3 LegacyNormalMat;
uniform mat4 TextureMat;
uniform int FogShape;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;
uniform ivec2 LegacyLightUV;
uniform vec4 LegacyGenS;
uniform vec4 LegacyGenT;
uniform int LegacyFlags;
// bit0 GL_LIGHT0, bit1 GL_LIGHT1, bit2..5 GL_LIGHT4..7 (point lights of RTM RenderUtil#enableCustomLighting)
uniform int LegacyLightMask;
uniform vec3 LegacyPointPos0;
uniform vec3 LegacyPointPos1;
uniform vec3 LegacyPointPos2;
uniform vec3 LegacyPointPos3;
uniform vec3 LegacyPointSpec0;
uniform vec3 LegacyPointSpec1;
uniform vec3 LegacyPointSpec2;
uniform vec3 LegacyPointSpec3;

out float vertexDistance;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec2 texCoord0;
out vec2 genLightUV;

// fixed-function point light as 1.12 RenderUtil sets it: ambient 0.2, diffuse 0.7, specular = light colour x gold
// material specular (0.628281, 0.555802, 0.366065), shininess 51.2, no attenuation, infinite viewer (eye +Z);
// ambient / diffuse material = vertex colour (GL_COLOR_MATERIAL)
void pointLight(vec3 pos, vec3 spec, vec3 eye, vec3 n, inout float acc, inout vec3 specAcc) {
    vec3 l = normalize(pos - eye);
    float nl = max(dot(n, l), 0.0);
    acc += 0.2 + 0.7 * nl;
    if (nl > 0.0) {
        float nh = max(dot(n, normalize(l + vec3(0.0, 0.0, 1.0))), 0.0);
        specAcc += spec * vec3(0.628281, 0.555802, 0.366065) * pow(nh, 51.2);
    }
}

// the lightmap as block.vsh of the terrain reads it (LegacyGL.TERRAIN_LIGHT), else the texel of the light level
vec4 lightOf(ivec2 light) {
    if ((light.x & ~0xF0) == 0x4000) return texture(Sampler2, clamp(vec2(light - ivec2(0x4000, 0)) / 256.0, vec2(0.5 / 16.0), vec2(15.5 / 16.0)));
    return texelFetch(Sampler2, clamp(light / 16, ivec2(0), ivec2(15)), 0);
}

void main() {
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * viewPos;

    vec3 fogPos = IViewRotMat * viewPos.xyz;
    vertexDistance = FogShape == 0 ? length(fogPos) : max(length(fogPos.xz), abs(fogPos.y));

    vec4 color = (LegacyFlags & 8) != 0 ? Color : vec4(1.0);
    if ((LegacyFlags & 1) != 0) {
        vec3 n = normalize(LegacyNormalMat * Normal);
        if (LegacyLightMask == 3) {
            color = minecraft_mix_light(Light0_Direction, Light1_Direction, n, color);
        } else {
            // GL_LIGHT0/1 switched off and / or point lights on: the fixed-function sum (global ambient 0.4, MC
            // lights diffuse 0.6), clamped after the colour is applied as GL does
            float acc = 0.4;
            vec3 specAcc = vec3(0.0);
            if ((LegacyLightMask & 1) != 0) acc += 0.6 * max(dot(Light0_Direction, n), 0.0);
            if ((LegacyLightMask & 2) != 0) acc += 0.6 * max(dot(Light1_Direction, n), 0.0);
            vec3 eye = viewPos.xyz;
            if ((LegacyLightMask & 4) != 0) pointLight(LegacyPointPos0, LegacyPointSpec0, eye, n, acc, specAcc);
            if ((LegacyLightMask & 8) != 0) pointLight(LegacyPointPos1, LegacyPointSpec1, eye, n, acc, specAcc);
            if ((LegacyLightMask & 16) != 0) pointLight(LegacyPointPos2, LegacyPointSpec2, eye, n, acc, specAcc);
            if ((LegacyLightMask & 32) != 0) pointLight(LegacyPointPos3, LegacyPointSpec3, eye, n, acc, specAcc);
            color = vec4(clamp(color.rgb * acc + specAcc, 0.0, 1.0), color.a);
        }
    }
    vertexColor = color;

    ivec2 light = (LegacyFlags & 2) != 0 ? UV2 : LegacyLightUV;
    lightMapColor = (LegacyFlags & 16) != 0 ? vec4(1.0) : lightOf(light);
    texCoord0 = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;
    genLightUV = vec2(dot(LegacyGenS, vec4(Position, 1.0)), dot(LegacyGenT, vec4(Position, 1.0)));
}
