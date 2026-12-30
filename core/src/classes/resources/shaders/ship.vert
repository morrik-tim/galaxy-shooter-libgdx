attribute vec4 a_position;
attribute vec4 a_color;
attribute vec2 a_texCoord0;
uniform mat4 u_projTrans;
varying vec4 v_color;
varying vec2 v_uv;
varying vec2 v_world;
varying vec4 v_hull;
varying vec2 v_flags;

void main() {
    v_world = a_position.xy;
    v_uv = a_texCoord0;
    v_color = a_color;
    v_color.a *= 255.0 / 254.0;
    vec2 axis = normalize(a_color.rg * 2.0 - 1.0);
    float state = floor(a_color.b*255.0+.5);
    v_flags = mod(floor(state / vec2(8.,16.)),2.);
    v_hull = vec4(axis,mod(state,8.0)*.25,step(128.,state));
    gl_Position = u_projTrans * a_position;
}
