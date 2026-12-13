(function (root) {
  const supported = new Set(['code-rain', 'desert', 'starfield', 'ocean', 'gulls', 'snow', 'petals', 'leaves', 'rain', 'rain-heavy', 'embers', 'fireflies', 'dust']);
  const range = (random, min, max) => min + random() * (max - min);
  function particle(effect, random = Math.random) {
    const depth = range(random, .35, 1), phase = random(), wind = range(random, -12, 12);
    const origin = range(random, -8, 108), wave = range(random, 0, Math.PI * 2), turns = range(random, .5, 1.8);
    const rain = effect === 'rain' || effect === 'rain-heavy', rising = effect === 'embers';
    const bird = effect === 'gulls', direction = random() > .5 ? 1 : -1;
    const code = effect === 'code-rain', sand = effect === 'desert', star = effect === 'starfield';
    const water = effect === 'ocean', bubble = effect === 'bubble';
    const drifting = effect === 'dust', floating = effect === 'fireflies';
    const baseDuration = bubble ? range(random, 7500, 12000) : rain ? range(random, 900, 1700) : rising ? range(random, 10000, 20000) : range(random, 15000, 32000);
    const duration = baseDuration / (.55 + depth * .65), sway = rain ? 0 : range(random, 2, 9) * depth;
    const alpha = rain ? range(random, .08, .2) : range(random, .18, .45) * depth;
    const size = bubble ? 2 + depth * 6 : water ? range(random, 20, 65) : bird ? range(random, 14, 28) * depth : (effect === 'snow' ? range(random, 2, 5) : effect === 'leaves' || effect === 'petals' ? range(random, 7, 15) : range(random, 2, 4)) * (.5 + depth * .65);
    const centerY = range(random, 10, 95), centerX = range(random, 2, 98);
    const frames = [];
    for (let i = 0; i <= 24; i++) {
      const p = i / 24, envelope = Math.min(1, p * 12, (1 - p) * 12);
      let x = origin + wind * p + sway * (Math.sin(wave + p * Math.PI * 2 * turns) - Math.sin(wave));
      let y = rising ? 110 - 125 * p : -12 + 125 * p;
      if (!rain) y += Math.sin(p * Math.PI) * Math.sin(wave + p * 9) * (effect === 'snow' ? 1 : 3);
      if (rain) x = origin - rangeFixed(wind, 5, 11) * p;
      if (drifting) { x = -12 + 125 * p; y = centerY + Math.sin(wave + p * 8) * 5; }
      if (floating) { x = centerX + Math.sin(wave + p * Math.PI * 2) * 2.5; y = centerY + Math.cos(wave + p * Math.PI * 2) * 4; }
      if (code) { x = centerX; y = -35 + 165 * p; }
      if (sand) { x = -10 + 120 * p; y = 64 + centerY * .32 + Math.sin(wave + p * 12) * depth * 3; }
      if (star) { const angle = wave; const radius = 5 + 65 * p; x = 50 + Math.cos(angle) * radius; y = 42 + Math.sin(angle) * radius; }
      if (effect === 'snow') x += Math.sin(wave + p * 4) * 5 * depth + Math.sin(p * Math.PI) * wind;
      if (effect === 'petals') { x += Math.sin(wave + p * 5) * 12 * depth; y += Math.sin(wave + p * 10) * 5 * depth; }
      if (bubble) {
        x = centerX + Math.sin(wave + p * 12) * depth * 1.6 + wind * p * .2;
        y = 102 - (28 + depth * 24) * p;
      }
      if (water) { x = centerX + Math.sin(wave + p * Math.PI * 2) * 7; y = 65 + centerY * .32 + Math.cos(wave + p * Math.PI * 2) * 2; }
      if (bird) { x = direction === 1 ? -12 + 124 * p : 112 - 124 * p; y = centerY * .55 + 6 + Math.sin(wave + p * 6) * (3 + depth * 5); }
      frames.push({ offset: p, transform: `translate3d(${x.toFixed(3)}vw,${y.toFixed(3)}vh,0)`, opacity: water || bubble ? alpha * Math.sin(p * Math.PI) ** 2 : floating ? alpha * (.15 + .85 * Math.sin(p * Math.PI) ** 2) : alpha * envelope });
    }
    return { frames, duration, phase, size, depth, direction, spin: range(random, -160, 160), spinDuration: range(random, 6000, 16000), length: range(random, 16, effect === 'rain-heavy' ? 75 : 42), angle: wave, color: Math.floor(random() * 4) };
  }
  function rangeFixed(value, min, max) { return min + Math.abs(value) / 12 * (max - min); }
  function bosphorus(layer) {
    const shore = root.document.createElement('div');
    shore.className = 'istanbul-strait';
    layer.append(shore);
    function svg(parent, cls, box) {
      const node = root.document.createElementNS('http://www.w3.org/2000/svg', 'svg');
      node.setAttribute('class', cls);
      node.setAttribute('viewBox', box);
      parent.append(node);
      return node;
    }
    function path(parent, d, fill = 'currentColor', stroke = 'none', width = 1) {
      const node = root.document.createElementNS(parent.namespaceURI, 'path');
      for (const [key, value] of Object.entries({ d, fill, stroke, 'stroke-width': width })) node.setAttribute(key, value);
      parent.append(node);
      return node;
    }
    const bridge = svg(shore, 'bogaz-bridge', '0 0 600 115');
    bridge.setAttribute('preserveAspectRatio', 'none');
    path(bridge, 'M0 115L0 94L38 86L67 90L110 103L143 115M456 115L511 98L549 91L600 96V115Z').setAttribute('opacity', '.35');
    path(bridge, 'M0 81Q82 64 150 8Q300 132 450 8Q518 64 600 81', 'none', 'currentColor', 2);
    // Vertical hangers follow the central cable's quadratic curve.
    for (let x = 160; x < 450; x += 10) {
      const t = (x - 150) / 300;
      path(bridge, `M${x} ${8 + 248 * t * (1 - t)}V81`, 'none', 'currentColor', .9);
    }
    for (const x of [150, 450]) {
      path(bridge, `M${x-4} 115l2 -110h4l2 110Z M${x-9} 115v-7h18v7Z`);
      path(bridge, `M${x-2} 4h4`, 'none', '#e65845', 4);
    }
    path(bridge, 'M0 82H600', 'none', 'currentColor', 5);
    const lamps = path(bridge, 'M0 80H600', 'none', 'var(--bridge-lamp)', 2);
    lamps.setAttribute('stroke-dasharray', '2 8');
    lamps.setAttribute('class', 'bogaz-lamps');
    path(bridge, 'M0 80H600', 'none', 'var(--signal-light)', 4).setAttribute('class', 'bogaz-signal');
    for (const [lane, color] of [['outbound', 'var(--car-light)'], ['inbound', '#df5341']]) {
      const cars = path(bridge, lane === 'outbound' ? 'M0 77H600' : 'M0 82H600', 'none', color, 2.8);
      cars.setAttribute('class', 'bogaz-traffic ' + lane);
      cars.setAttribute('stroke-dasharray', '4 22 3 7 4 50 3 27');
    }
    const sunset = layer.dataset.atmosphere === 'sunset';
    for (const side of ['west', 'east']) {
      const coast = svg(shore, 'bogaz-coast ' + side, '0 0 220 48');
      path(coast, 'M0 48V17Q40 -6 87 20T163 30L220 48Z').setAttribute('opacity', '.4');
      for (let i = 0; i < 10; i++) {
        const x = 18 * i, y = 23 + (i * 7 % 10) + i;
        path(coast, `M${x} 48V${y}l8 -5 8 5V48Z`);
        path(coast, `M${x+2} ${y+4}h13`, 'none', 'var(--window-light)', 3).setAttribute('stroke-dasharray','3 2');
      }
      if (sunset) path(coast, 'M36 23a14 14 0 0 1 28 0ZM64 26a9 9 0 0 1 18 0Z', '#ffbf64');
    }
    const reflections = sunset ? [66, 68, 70] : layer.dataset.atmosphere === 'night' ? [7, 15, 25, 75, 85, 93] : [];
    for (const x of reflections) {
      const glow = svg(shore, 'bogaz-reflection', '0 0 40 30');
      glow.style.left = x + '%';
      glow.style.animationDelay = -(x % 7) * .37 + 's';
      path(glow, 'M1 2H37M9 6H32M4 10H29M14 14H35M9 19H25M16 24H28M13 28H21', 'none', '#ffd287', 1.6);
    }
    function wake(boat) {
      path(boat, 'M-26 45Q-10 43 12 45T72 44M-9 48H49', 'none', 'var(--foam)', 2).setAttribute('class', 'bogaz-wake');
    }
    const fishing = svg(shore, 'bogaz-ship fishing', '0 0 150 48');
    wake(fishing);
    path(fishing, 'M23 32H132L115 44H40Z M58 31V15H87V31Z');
    path(fishing, 'M65 21H81', 'none', 'var(--window-light)', 6);
    path(fishing, 'M44 31V1L14 17V28M89 32L119 11', 'none', 'currentColor', 3);
    const sail = svg(shore, 'bogaz-ship sailboat', '0 0 150 100');
    path(sail, 'M20 84H143L120 97H42Z M83 4V80H24Q57 54 83 4Z');
    path(sail, 'M88 13Q121 51 131 80H88Z', 'var(--sail)');
    path(sail, 'M0 98H68', 'none', 'var(--foam)', 3).setAttribute('class','bogaz-wake');
    const ferry = svg(shore, 'bogaz-ship passenger', '0 0 150 48');
    wake(ferry);
    for (let i = 0; i < 3; i++) {
      const bird = path(ferry, 'M-10 0Q-4 -4 0 2Q5 -4 10 0', 'none', 'currentColor', 2);
      bird.setAttribute('class', 'ferry-gull');
      bird.style.setProperty('--x', (8 - 24 * i) + 'px');
      bird.style.setProperty('--y', (-8 - i % 2 * 14) + 'px');
      bird.style.animationDelay = -i * 1.7 + 's';
    }
    path(ferry, 'M28 33H148L135 44H43Z M46 32V23H127V32M58 22V14H113V22M116 22V9H118V22');
    const windows = path(ferry, 'M50 27H125M62 18H110', 'none', '#fff5da', 4);
    windows.setAttribute('class', 'cabin-windows');
    windows.setAttribute('stroke-dasharray', '5 3');
    path(ferry, 'M76 14L74 3H86L88 14Z', '#d68a35');
    path(ferry, 'M74 4H86M38 36H143', 'none', '#ae443a', 2);
    const cargo = svg(shore, 'bogaz-ship freighter', '0 0 150 48');
    wake(cargo);
    path(cargo, 'M24 30H131L149 26L137 43H33Z M37 30V13H55V30M34 12V8H58V12M43 8V1H45V8');
    path(cargo, 'M60 24H132M60 13H114', 'none', 'currentColor', 10).setAttribute('stroke-dasharray', '16 2');
    path(cargo, 'M36 40H138', 'none', '#bf6446', 4);
    const pod = root.document.createElement('div');
    pod.className = 'bogaz-pod';
    shore.append(pod);
    for (let i = 0; i < 2; i++) {
      const dolphin = svg(pod, 'bogaz-dolphin', '0 0 52 26');
      path(dolphin, 'M8 17Q14 8 23 7L19 1Q26 1 30 6Q42 5 46 12L52 14Q51 17 44 16Q37 13 31 14L26 21L25 14Q16 14 10 19Q9 24 2 25L6 19L0 14Q5 13 8 17Z');
      path(dolphin, 'M41 11h1.6', 'none', '#fff', 1.6);
    }
  }
  const active = new Set();
  function mount(layer, effect, count) {
    if (!supported.has(effect) || !root.Element?.prototype.animate) return null;
    layer.classList.add('organic'); const animations = [];
    if (effect === 'gulls') bosphorus(layer);
    let flock;
    for (let i = 0; i < count; i++) {
      // Keep the ocean's particle budget fixed, including the bubbles.
      const bubble = effect === 'ocean' && i % 4 === 1;
      const slot = i % 3;
      if (effect === 'gulls' && slot === 0) {
        flock = { path: particle(effect), beat: range(Math.random, 4200, 5800), delay: -Math.random() * 4000 };
      }
      const model = flock?.path ?? particle(bubble ? 'bubble' : effect);
      const carrier = root.document.createElement('span'), shape = root.document.createElement('i');
      if (effect === 'code-rain') { shape.textContent = Array.from({ length: 9 }, () => '01アイウエオカキクケコ'[Math.floor(Math.random() * 12)]).join('\n'); }
      shape.style.setProperty('--star-angle', `${model.angle}rad`);
      shape.className = `mote tone-${model.color}`;
      if (bubble) shape.classList.add('bubble');
      shape.style.setProperty('--mote-size', `${model.size}px`); shape.style.setProperty('--streak-length', `${model.length}px`);
      shape.style.filter = `blur(${((1 - model.depth) * .65).toFixed(2)}px)`;
      carrier.append(shape); layer.append(carrier);
      const movement = carrier.animate(model.frames, { duration: model.duration, iterations: Infinity, easing: 'linear' }); movement.currentTime = model.phase * model.duration; animations.push(movement);
      if (flock) {
        // A shared flight path keeps the formation intact throughout the loop.
        shape.style.left = slot ? `calc(${-model.direction * slot} * max(3vw, 32px))` : '0px';
        shape.style.top = ['0px', '-18px', '16px'][slot];
        shape.style.setProperty('--wing-duration', `${flock.beat}ms`);
        shape.style.setProperty('--wing-phase', `${flock.delay + slot * 300}ms`);
      }
      if (effect === 'snow' && (i + 1) % 5 === 0) {
        shape.classList.add('crystal');
        const spin = shape.animate([{ transform: 'rotate(0deg)' }, { transform: `rotate(${model.direction * 360}deg)` }],
          { duration: model.spinDuration * 2, iterations: Infinity, easing: 'linear' });
        spin.currentTime = model.phase * model.spinDuration * 2;
        animations.push(spin);
      }
      if (effect === 'leaves' || effect === 'petals') {
        // Translate independently of the tumble so the wind stays in screen coordinates.
        const reach = effect === 'petals' ? 10 * model.depth : 14 * model.depth ** 2;
        animations.push(shape.animate([
          { translate: '0px 0px', easing: 'ease-in-out' },
          { translate: `${reach}vw ${-reach * .3}vh`, offset: 1 / 6, easing: 'ease-out' },
          { translate: '0px 0px', offset: .65 },
          { translate: '0px 0px' }
        ], { duration: 18000, iterations: Infinity, easing: 'linear' }));
        const turn = shape.animate([
          { transform: `rotate(${model.spin}deg) rotateX(20deg) rotateY(10deg)` },
          { transform: `rotate(${model.spin + 40}deg) rotateX(65deg) rotateY(-25deg)`, offset: .3 },
          { transform: `rotate(${model.spin - 25}deg) rotateX(-25deg) rotateY(50deg)`, offset: .7 },
          { transform: `rotate(${model.spin}deg) rotateX(20deg) rotateY(10deg)` }
        ], { duration: model.spinDuration, iterations: Infinity, easing: 'ease-in-out' });
        turn.currentTime = Math.random() * model.spinDuration; animations.push(turn);
      }
    }
    for (const animation of animations) { active.add(animation); if (root.document.hidden) animation.pause(); }
    return () => { for (const animation of animations) { animation.cancel(); active.delete(animation); } };
  }
  root.document?.addEventListener('visibilitychange', () => { for (const animation of active) root.document.hidden ? animation.pause() : animation.play(); });
  function lightning(random = Math.random) {
    let x = range(random, 70, 110);
    const points = [[x, 0]];
    for (let i = 1; i <= 14; i++) { x += range(random, -24, 24); x = Math.max(30, Math.min(170, x)); points.push([x, i * 20]); }
    const path = values => values.map(([px, py], i) => `${i ? 'L' : 'M'}${px.toFixed(1)} ${py.toFixed(1)}`).join(' ');
    const branches = [4, 7, 10].map((index, i) => {
      const start = points[index], direction = i % 2 ? -1 : 1;
      return path([start, [start[0] + direction * range(random, 16, 28), start[1] + 10], [start[0] + direction * range(random, 22, 38), start[1] + 28], [start[0] + direction * range(random, 40, 60), start[1] + 37]]);
    });
    return { trunk: path(points), branches };
  }
  function lightningSvg() {
    const ns = 'http://www.w3.org/2000/svg', svg = root.document.createElementNS(ns, 'svg'), model = lightning();
    svg.setAttribute('viewBox', '0 0 200 300'); svg.setAttribute('preserveAspectRatio', 'none'); svg.setAttribute('aria-hidden', 'true');
    for (const [d, cls] of [[model.trunk, 'lightning-glow'], [model.trunk, 'lightning-core'], ...model.branches.map(d => [d, 'lightning-branch'])]) {
      const line = root.document.createElementNS(ns, 'path'); line.setAttribute('d', d); line.setAttribute('class', cls); svg.append(line);
    }
    return svg;
  }
  const api = { particle, mount, lightning, lightningSvg };
  if (typeof module !== 'undefined') module.exports = api; else root.SwaggerStudioMotion = api;
})(globalThis);
