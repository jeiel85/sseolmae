// What stands on the slope. The colour of the batch carries: red how much haze lies before it, green how white it flashes, blue how bright it is.
#ifdef GL_ES
precision mediump float;
#endif
uniform sampler2D u_texture; uniform vec3 u_haze; uniform vec3 u_tint;
varying vec4 v_color; varying vec2 v_texCoords;
void main() { vec4 t = texture2D(u_texture, v_texCoords); vec3 c = t.rgb * u_tint * v_color.b; c = mix(c, vec3(1.0, .98, .94), v_color.g); gl_FragColor = vec4(mix(c, u_haze, v_color.r), t.a * v_color.a); }
