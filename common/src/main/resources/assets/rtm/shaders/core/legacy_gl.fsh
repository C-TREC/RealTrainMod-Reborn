#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler2;

uniform vec4 ColorModulator;
uniform int LegacyFlags;
uniform float LegacyAlphaRef;
uniform int LegacyAlphaFunc;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
// lightmap table (vehicle light gradient sampled along the car): entry i = m[i / 4][i % 4], genLightUV.x = position
uniform int LegacyGenTableCount;
uniform mat4 LegacyGenTableU;
uniform mat4 LegacyGenTableV;

in float vertexDistance;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec2 texCoord0;
in vec2 genLightUV;

out vec4 fragColor;

void main() {
    vec4 color = (LegacyFlags & 4) != 0 ? texture(Sampler0, texCoord0) : vec4(1.0);
    color *= vertexColor * ColorModulator;
    // GL_ALPHA_TEST with glAlphaFunc(func, ref); GREATER with ref < 0 = disabled / GL_ALWAYS
    // func: 0 GREATER, 1 GEQUAL, 2 EQUAL, 3 LESS, 4 LEQUAL, 5 NOTEQUAL, 6 NEVER
    // alpha at 8-bit precision (fixed-function / 8-bit framebuffer): interpolated 1.0 can be 0.99999994 in a shader,
    // which made glAlphaFunc(GL_EQUAL, 1.0) (RTM opaque vehicle pass) drop random fragments
    float a = floor(color.a * 255.0 + 0.5) / 255.0;
    bool pass;
    if (LegacyAlphaFunc == 1) pass = a >= LegacyAlphaRef;
    else if (LegacyAlphaFunc == 2) pass = a == LegacyAlphaRef;
    else if (LegacyAlphaFunc == 3) pass = a < LegacyAlphaRef;
    else if (LegacyAlphaFunc == 4) pass = a <= LegacyAlphaRef;
    else if (LegacyAlphaFunc == 5) pass = a != LegacyAlphaRef;
    else if (LegacyAlphaFunc == 6) pass = false;
    else pass = a > LegacyAlphaRef;
    if (!pass) {
        discard;
    }
    vec4 lightColor = lightMapColor;
    if ((LegacyFlags & 48) == 32) {
        // 1.12: texgen coordinates through the lightmap texture matrix (1/256, +8/256), GL_LINEAR, GL_CLAMP
        vec2 uv = genLightUV;
        if (LegacyGenTableCount > 1) {
            // per fragment: a light between two samples of the car stays where it is on a large face
            float t = clamp(genLightUV.x, 0.0, float(LegacyGenTableCount - 1));
            int a = min(int(floor(t)), LegacyGenTableCount - 2);
            int b = a + 1;
            float f = t - float(a);
            uv = mix(vec2(LegacyGenTableU[a / 4][a % 4], LegacyGenTableV[a / 4][a % 4]),
                     vec2(LegacyGenTableU[b / 4][b % 4], LegacyGenTableV[b / 4][b % 4]), f);
        }
        vec2 p = clamp(uv / 16.0, vec2(0.0), vec2(15.0));
        ivec2 i0 = ivec2(floor(p));
        ivec2 i1 = min(i0 + 1, ivec2(15));
        vec2 t = p - vec2(i0);
        lightColor = mix(mix(texelFetch(Sampler2, i0, 0), texelFetch(Sampler2, ivec2(i1.x, i0.y), 0), t.x),
                         mix(texelFetch(Sampler2, ivec2(i0.x, i1.y), 0), texelFetch(Sampler2, i1, 0), t.x), t.y);
    }
    color *= lightColor;
    // bit6: GL_FOG disabled by the 1.12 code
    fragColor = (LegacyFlags & 64) != 0 ? color : linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
