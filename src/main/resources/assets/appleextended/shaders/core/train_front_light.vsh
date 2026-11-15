#version 150
// port of AppleExtended assets/appleextended/shaders/train_front_light.vsh (GLSL 1.20) to the core profile
in vec2 Position;
out vec2 vUv;
void main() {
    vUv = Position * 0.5 + 0.5;
    gl_Position = vec4(Position, 0.0, 1.0);
}
