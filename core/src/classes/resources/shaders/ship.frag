#ifdef GL_ES
precision mediump float;
#endif
uniform sampler2D u_texture;
uniform sampler2D u_surface;
uniform vec3 u_sun;
uniform float u_pulse;
uniform int u_high;
uniform int u_count;
uniform vec4 u_flash[4];
varying vec4 v_color;
varying vec2 v_uv;
varying vec2 v_world;
varying vec4 v_hull;
varying vec2 v_flags;
uniform vec2 u_player;

// Квадрат вращается вокруг центра щита, поэтому удар всегда направлен вдоль локальной оси X.
vec4 shield() {
    vec2 p = vec2(v_uv.x-.5,v_uv.y+1.5)*2.56;
    float r = length(p);
    float edge = 1.-smoothstep(.015,.085,abs(r-1.));
    float glow = 1.-smoothstep(0.,.21,abs(r-1.));
    float pulse = v_color.b;
    float d = length(p-vec2(1.,0.));
    float wave = 1.-smoothstep(.0,.11,abs(d-(1.-pulse)*1.12));
    float contact = pulse*(1.-smoothstep(0.,.85,d)+.47*wave)*glow;
    float alpha = min(1.,.64*edge+.24*glow+contact)*v_color.a;
    return vec4(mix(vec3(.12,.77,1.),vec3(1.),min(1.,contact*1.6))*alpha,alpha);
}

void main() {
    if (v_uv.y < 0.) { gl_FragColor = shield(); return; }
    vec4 base = texture2D(u_texture, abs(v_uv));
    // Эффекты сохраняют исходный цвет и порядок смешивания в общем пакете.
    if (base.a == 0.0 || v_uv.x >= 0.0) {
        gl_FragColor = base * v_color;
        return;
    }
    vec4 map = texture2D(u_surface, abs(v_uv));
    vec2 xy = (map.rg * 255.0 - 128.0) / 127.0;
    vec2 axis = v_hull.xy;
    vec3 n = vec3(mat2(axis.x,axis.y,-axis.y,axis.x)*xy, sqrt(max(0.0,1.0-dot(xy,xy))));
    float signedLight = (map.b * 255.0 - 128.0) / 127.0;
    float emission = max(0.0,signedLight);
    float damage = v_hull.z;
    float heat = v_hull.w;
    float gun = 1.0-smoothstep(.02,.11,map.a);
    float rough = min(1.0,mix(map.a,.40,gun) + damage*.14);
    float diffuse = max(0.0,dot(n,u_sun));
    vec3 halfVector = normalize(u_sun+vec3(0.,0.,1.));
    float gloss = max(0.0,dot(n,halfVector));
    float specular = (u_high == 1 ? pow(gloss,mix(42.,6.,rough)) : pow(gloss,16.0))*(1.0-rough);
    vec3 rgb = base.rgb*(.78+.28*diffuse + min(signedLight,0.0)*.36);
    rgb += base.rgb*emission*(.16+.22*u_pulse);
    if (v_flags.x > .5) {
        float engine = smoothstep(.83,.97,emission);
        rgb += vec3(.32,.68,1.)*base.a*engine*u_player.x;
        rgb += vec3(1.,.76,.36)*base.a*gun*u_player.y;
    }
    float metal = .55*smoothstep(.22,.40,rough);
    rgb += mix(vec3(base.a),base.rgb,metal)*specular*.44;
    float hot = heat*(.045+gun*(.23+.6*emission))+damage*emission*.24;
    vec3 incandescent = vec3(base.a,.17*base.a+.36*base.g,.05*base.b);
    rgb = mix(rgb,incandescent,clamp(hot*(.7+.3*u_pulse),0.,1.));
    if (u_high == 1 && v_flags.y > .5) {
        float intensity = 0.;
        for (int i=0;i<4;i++) {
            if (i>=u_count) break;
            vec4 source = u_flash[i];
            vec2 delta = (source.xy-v_world)*source.z;
            float falloff = max(0.,1.-dot(delta,delta));
            float light = max(0.,dot(n,normalize(vec3(delta,.45))));
            intensity += source.w*falloff*falloff*light;
        }
        float flash = intensity/(1.+intensity);
        rgb += (base.a-rgb)*vec3(.85,.51,.19)*flash;
    }
    gl_FragColor = vec4(min(rgb,vec3(base.a)),base.a)*v_color.a;
}
