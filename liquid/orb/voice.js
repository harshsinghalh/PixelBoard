// This module has no microphone or network access. The native meter sends two normalized values.
export const surfaceGLSL = `
uniform vec4 sceneMix;
uniform vec2 speech;
void voiceSurface(inout vec3 color, vec3 n, vec3 ray, float clock) {
    float energy = speech.x;
    float tone = speech.y;
    float phi = dot(n,vec3(.47,.81,.34));
    float d = abs(dot(n,ray));
    float phase = clock * 1.35;
    vec2 drift = n.xy + .25*n.z + .09*sin(n.yx*8. + phase);
    float water = sin(drift.x*6. + phase)*sin(drift.y*8. - phase*.7);
    float ridge = sin(13.*phi + water*2.5 + sin(phase + 5.*n.z) - phase);
    float silver = pow(max(0., .5+.5*ridge),5.);
    vec3 liquid = vec3(dot(color,vec3(.24,.64,.12))) * vec3(.92,.96,1.08)
                   + (.04 + .26*silver)*(.35+.65*d);
    vec3 galaxy = color.brg*vec3(.83,.66,1.12)+color*vec3(.29,.38,.88)
                   + vec3(.1,.025,.19)*max(0.,water);
    float wave = pow(.5+.5*sin(36.*d + 2.2*water - 2.*phase),14.);
    vec3 pulse = vec3(.45,.85,1.2)*dot(color,vec3(.3,.4,.3)) + vec3(.25,.57,1.)*wave*.32;
    color = color*sceneMix.x + liquid*sceneMix.y + galaxy*sceneMix.z + pulse*sceneMix.w;
    if (energy > .002) {
        // Thin white caustics move over the surface. The underlying stars remain visible.
        float a = 19.*phi + 3.*water + 1.6*ridge - 3.2*phase;
        float b = dot(n, vec3(-11.,6.,13.)) + 1.8*phase + 1.2*sin(a*.7);
        float fold = sin(a + 2.6*sin(b*.6) + tone*sin(b*2.));
        float crest = pow(1.-abs(fold), 4.+6.*tone);
        float veil = (.5+.5*cos(a*.5 + b)) * (.72+.28*water);
        float shine = smoothstep(.015,.22,d) * energy * (.08 + .42*veil + 1.28*crest);
        color = mix(color, vec3(1.), clamp(shine,0.,.94));
    }
}`;

export function cycle(next, now = () => performance.now()) {
    let active = 0, deadline = now()+30000;
    function move(delta, time = now()) {
        active = ((active+delta)%4+4)%4;
        deadline = time+30000;
        next(active);
    }
    return {
        move,
        get active() { return active; },
        tick(time) {
            if (time < deadline) return;
            const count = 1 + Math.floor((time-deadline)/30000);
            move(count, deadline + (count-1)*30000);
        }
    };
}

export function connect(canvas, label, uniforms, calm, orb) {
    const names = ['Singularity','Liquid Voice','Galactic Core','Quantum Pulse'];
    let to = 0, level = 0, treble = 0, sample = -Infinity;
    let start = null, touching = new Set(), previous = performance.now(), timer;
    const mix = uniforms.sceneMix.value, meter = uniforms.speech.value;
    const carousel = cycle(i => {
        to = i;
        label.textContent = names[i];
        clearTimeout(timer);
        timer = setTimeout(() => {
            if (label.textContent === names[i]) label.textContent = '';
        }, 1700);
    });
    canvas.addEventListener('pointerdown', e => {
        touching.add(e.pointerId);
        start = touching.size === 1 ? [e.clientX,e.clientY,performance.now()] : null;
    });
    for (const type of ['pointerup','pointercancel','lostpointercapture']) {
        canvas.addEventListener(type, e => {
            touching.delete(e.pointerId);
            if (type === 'pointerup' && start && touching.size === 0) {
                const dx = e.clientX-start[0], dy = e.clientY-start[1];
                if (Math.abs(dx)>Math.max(42,canvas.clientWidth*.14) &&
                    Math.abs(dx)>Math.abs(dy)*1.7 && performance.now()-start[2]<550) {
                    carousel.move(dx<0 ? 1 : -1);
                }
            }
            start = null;
        });
    }
    const clamp = n => Number.isFinite(n) ? Math.max(0, Math.min(1,n)) : 0;
    orb.voice = (rms, high) => {
        level=clamp(rms); treble=clamp(high); sample=performance.now();
    };
    orb.change = n => carousel.move(n<0?-1:1);
    orb.mode = () => carousel.active;
    return now => {
        const dt=Math.max(0, Math.min(.25,(now-previous)*.001));
        previous=now;
        carousel.tick(now);
        const k=calm?1:1-Math.exp(-dt*4.7);
        for (let i=0;i<4;i++) mix[i]+=((to===i ? 1 : 0)-mix[i])*k;
        if (now-sample>220) level=treble=0;
        meter.x+=(level-meter.x)*(1-Math.exp(-dt*(level>meter.x?26:6.5)));
        meter.y+=(treble-meter.y)*(1-Math.exp(-dt*9));
    };
}
