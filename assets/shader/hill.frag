#ifdef GL_ES
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
#endif
uniform sampler2D u_skin; uniform vec3 u_lit; uniform vec3 u_shade; uniform vec3 u_haze; uniform float u_thick;
varying vec2 v_tex; varying vec3 v_up; varying float v_off; varying float v_side; varying float v_far;
void main() {
    vec3 a = texture2D(u_skin, v_tex * .125).rgb; vec3 b = texture2D(u_skin, v_tex.yx * .3125).rgb; float near = clamp(1.0 - v_far * .018, 0.0, 1.0);
    vec3 n = v_up; float calm = 1.0 - .45 * smoothstep(.35, -.5, v_off); n.x -= ((a.r - .5) * .95 + (b.r - .5) * .8 * near) * calm; n.z += ((a.g - .5) * .80 + (b.g - .5) * .8 * near) * calm;
    // The piste is rolled: grooves that run downhill, and a dent across every so often.
    float on = smoothstep(.35, -.5, v_off); n.x += sin(v_side * 8.4) * .15 * on * near; float bar = abs(fract(v_tex.y * .25) - .5) * 2.0; n.z += (smoothstep(.80, .90, bar) - smoothstep(.90, 1.0, bar)) * .20 * on * (.35 + .65 * near);
    // Its edge is a low bank.
    n.x += sign(v_side) * (smoothstep(-.3, .15, v_off) - smoothstep(.15, .7, v_off)) * .7;
    float light = clamp(dot(normalize(n), vec3(-.46, .74, -.49)) * 1.22, 0.0, 1.12); vec3 c = mix(u_shade, u_lit, smoothstep(.30, 1.02, light)); c *= .95 + .10 * a.b; c = mix(c, u_shade, (1.0 - on) * .10);
    float f = 1.0 - exp(-pow(v_far * u_thick, 2.4)); gl_FragColor = vec4(mix(c, u_haze, f), 1.0);
}
