// The slope: a net that travels with the camera and takes its height from the same sums as Slope.lump.
attribute vec2 a_at;
uniform mat4 u_cam; uniform float u_from; uniform float u_eye; uniform float u_bend; uniform float u_tile; uniform vec3 u_seed;
varying vec2 v_tex; varying vec3 v_up; varying float v_off; varying float v_side; varying float v_far;
float middle(float z) { return 3.2 * sin(z * .021 + u_seed.x) + 2.1 * sin(z * .047 + u_seed.y); }
float broad(float z) { return 5.6 + .9 * sin(z * .033 + 2.0); }
float lump(float x, float z) { float off = max(0.0, abs(x - middle(z)) - broad(z)); return .55 * sin(z * .085 + u_seed.z) + .22 * sin(z * .21 + x * .35) + .16 * sin(x * .8 - z * .12) + min(2.4, off * .42); }
void main() {
    float z = u_from + a_at.y; float m = middle(z); float x = m + a_at.x; float h = lump(x, z);
    v_up = normalize(vec3(lump(x - .4, z) - lump(x + .4, z), .8, lump(x, z - .4) - lump(x, z + .4)));
    v_off = abs(a_at.x) - broad(z); v_side = a_at.x; v_tex = vec2(x, z - u_tile); v_far = max(0.0, z - u_eye);
    gl_Position = u_cam * vec4(x, h - u_bend * v_far * v_far, -z, 1.0);
}
