/**
 * RailRadar v4.0 — Dedicated Full-Viewport Three.js Cinematic 3D Ride Engine.
 * Eliminates MapLibre raster-dem z-fighting, pitch clamps, blurry satellite ground,
 * road shields, and orange route lines during 3D follow/ride mode while keeping
 * full real-map satellite/street views available via one-tap Sat/Map toggle.
 *
 * Local metric coordinate system: 1 unit = 1 m, train runs along +Z.
 */
(function (global) {
  'use strict';

  function clamp(v, lo, hi) {
    return v < lo ? lo : (v > hi ? hi : v);
  }

  function hash2(x, z) {
    const s = Math.sin(x * 127.1 + z * 311.7) * 43758.5453123;
    return s - Math.floor(s);
  }

  function noise2(x, z) {
    const ix = Math.floor(x);
    const iz = Math.floor(z);
    const fx = x - ix;
    const fz = z - iz;
    const ux = fx * fx * (3 - 2 * fx);
    const uz = fz * fz * (3 - 2 * fz);
    const a = hash2(ix, iz);
    const b = hash2(ix + 1, iz);
    const c = hash2(ix, iz + 1);
    const d = hash2(ix + 1, iz + 1);
    return a + (b - a) * ux + (c - a) * uz + (a - b - c + d) * ux * uz;
  }

  function fbm(x, z) {
    let val = 0;
    let amp = 0.5;
    let freq = 1;
    for (let i = 0; i < 4; i++) {
      val += amp * noise2(x * freq, z * freq);
      freq *= 2.02;
      amp *= 0.5;
    }
    return val;
  }

  function smoothstep(edge0, edge1, x) {
    const t = clamp((x - edge0) / (edge1 - edge0), 0, 1);
    return t * t * (3 - 2 * t);
  }

  function makeRedWhiteCopingTexture() {
    const c = document.createElement('canvas');
    c.width = 256;
    c.height = 32;
    const ctx = c.getContext('2d');
    for (let i = 0; i < 8; i++) {
      ctx.fillStyle = (i % 2 === 0) ? '#E2E8F0' : '#B91C1C';
      ctx.fillRect(i * 32, 0, 32, 32);
    }
    ctx.fillStyle = 'rgba(0,0,0,0.20)';
    ctx.fillRect(0, 24, 256, 8);
    const tex = new THREE.CanvasTexture(c);
    tex.wrapS = THREE.RepeatWrapping;
    tex.wrapT = THREE.ClampToEdgeWrapping;
    tex.repeat.set(22, 1);
    tex.needsUpdate = true;
    return tex;
  }

  function makePlatformConcreteTexture() {
    const c = document.createElement('canvas');
    c.width = 256;
    c.height = 256;
    const ctx = c.getContext('2d');
    ctx.fillStyle = '#94A3B8';
    ctx.fillRect(0, 0, 256, 256);
    // Subtle expansion tile joints
    ctx.strokeStyle = 'rgba(30,41,59,0.26)';
    ctx.lineWidth = 2;
    for (let i = 0; i <= 256; i += 64) {
      ctx.beginPath(); ctx.moveTo(i, 0); ctx.lineTo(i, 256); ctx.stroke();
      ctx.beginPath(); ctx.moveTo(0, i); ctx.lineTo(256, i); ctx.stroke();
    }
    // Fine terrazzo grain
    for (let i = 0; i < 1400; i++) {
      const gx = hash2(i, 3.1) * 256;
      const gy = hash2(i, 7.7) * 256;
      const a = 0.04 + hash2(i, 11.3) * 0.08;
      ctx.fillStyle = (i % 2 === 0) ? 'rgba(255,255,255,' + a + ')' : 'rgba(15,23,42,' + a + ')';
      ctx.fillRect(gx, gy, 2, 2);
    }
    const tex = new THREE.CanvasTexture(c);
    tex.wrapS = THREE.RepeatWrapping;
    tex.wrapT = THREE.RepeatWrapping;
    tex.repeat.set(2.5, 24);
    tex.needsUpdate = true;
    return tex;
  }

  function makeSkyShaderMaterial() {
    return new THREE.ShaderMaterial({
      side: THREE.BackSide,
      depthWrite: false,
      uniforms: {
        uTopColor: { value: new THREE.Color(0x1E2952) },
        uMidColor: { value: new THREE.Color(0x47507A) },
        uHorizonColor: { value: new THREE.Color(0x94A3B8) },
        uSunDir: { value: new THREE.Vector3(-0.18, 0.24, 0.95).normalize() },
        uSunColor: { value: new THREE.Color(0xFFFBEB) },
        uSunSize: { value: 0.9990 },
        uHaloStrength: { value: 0.48 },
        uStarAlpha: { value: 0.35 }
      },
      vertexShader: [
        'varying vec3 vWorldPos;',
        'void main() {',
        '  vec4 wp = modelMatrix * vec4(position, 1.0);',
        '  vWorldPos = wp.xyz;',
        '  gl_Position = projectionMatrix * viewMatrix * wp;',
        '}'
      ].join('\n'),
      fragmentShader: [
        'uniform vec3 uTopColor;',
        'uniform vec3 uMidColor;',
        'uniform vec3 uHorizonColor;',
        'uniform vec3 uSunDir;',
        'uniform vec3 uSunColor;',
        'uniform float uSunSize;',
        'uniform float uHaloStrength;',
        'uniform float uStarAlpha;',
        'varying vec3 vWorldPos;',
        'void main() {',
        '  vec3 d = normalize(vWorldPos);',
        '  float h = clamp(d.y, 0.0, 1.0);',
        '  vec3 col = mix(uHorizonColor, uMidColor, smoothstep(0.0, 0.26, h));',
        '  col = mix(col, uTopColor, smoothstep(0.22, 0.85, h));',
        '  float cosTheta = max(dot(d, normalize(uSunDir)), 0.0);',
        '  float disc = smoothstep(uSunSize - 0.00018, uSunSize + 0.00008, cosTheta);',
        '  float halo = pow(cosTheta, 28.0) * uHaloStrength;',
        '  col += uSunColor * (halo + disc * 1.45);',
        '  // Subtle horizon glow haze band',
        '  float haze = pow(1.0 - h, 5.0) * 0.22;',
        '  col = mix(col, uHorizonColor, haze);',
        '  gl_FragColor = vec4(col, 1.0);',
        '}'
      ].join('\n')
    });
  }

  function createStarField() {
    const count = 240;
    const pos = new Float32Array(count * 3);
    for (let i = 0; i < count; i++) {
      const phi = hash2(i, 1.7) * Math.PI * 2;
      const cosT = 0.14 + hash2(i, 5.3) * 0.84;
      const sinT = Math.sqrt(Math.max(0, 1 - cosT * cosT));
      const r = 1650;
      pos[i * 3] = Math.cos(phi) * sinT * r;
      pos[i * 3 + 1] = cosT * r;
      pos[i * 3 + 2] = Math.sin(phi) * sinT * r;
    }
    const geo = new THREE.BufferGeometry();
    geo.setAttribute('position', new THREE.BufferAttribute(pos, 3));
    const mat = new THREE.PointsMaterial({
      color: 0xF1F5F9,
      size: 3.4,
      sizeAttenuation: true,
      transparent: true,
      opacity: 0.45,
      depthWrite: false
    });
    return new THREE.Points(geo, mat);
  }

  function buildCinemaPlatformPair(texLib) {
    const group = new THREE.Group();
    const concreteTex = makePlatformConcreteTexture();
    const copingTex = makeRedWhiteCopingTexture();

    const platMat = new THREE.MeshStandardMaterial({
      color: 0x9CA7B5,
      map: concreteTex,
      roughness: 0.90,
      metalness: 0.03
    });
    const copingMat = new THREE.MeshStandardMaterial({
      color: 0xE2E8F0,
      map: copingTex,
      roughness: 0.78,
      metalness: 0.04
    });
    const tactileMat = new THREE.MeshStandardMaterial({ color: 0xEAB308, roughness: 0.74 });
    const darkMetalMat = new THREE.MeshStandardMaterial({ color: 0x263244, metalness: 0.62, roughness: 0.42 });
    const canopyMat = new THREE.MeshStandardMaterial({ color: 0x1E3A5F, metalness: 0.40, roughness: 0.48 });
    const wallMat = new THREE.MeshStandardMaterial({ color: 0xCBD5E1, roughness: 0.80 });
    const trimMat = new THREE.MeshStandardMaterial({ color: 0x475569, roughness: 0.65 });
    const benchWoodMat = new THREE.MeshStandardMaterial({ color: 0x6B4423, roughness: 0.86 });
    const potMat = new THREE.MeshStandardMaterial({ color: 0x7C2D12, roughness: 0.86 });
    const plantMat = new THREE.MeshStandardMaterial({ color: 0x166534, roughness: 0.84 });
    const lampGlowMat = new THREE.MeshBasicMaterial({ color: 0xFEF08A });
    const tubeLightMat = new THREE.MeshBasicMaterial({ color: 0xFEF9C3 });
    const winWarmMat = new THREE.MeshBasicMaterial({ color: 0xFDE68A });
    const steelTrussMat = new THREE.MeshStandardMaterial({ color: 0x475569, metalness: 0.68, roughness: 0.40 });

    const platLen = 210;
    const lampGlowMeshes = [];

    function addPlatformDetails(xCenter, trackSideSign, includeShed) {
      const platW = 7.4;
      const deck = new THREE.Mesh(new THREE.BoxGeometry(platW, 1.08, platLen), platMat);
      deck.position.set(xCenter, 0.48, 0);
      deck.receiveShadow = true;
      group.add(deck);

      // Red & white painted safety coping along track edge facing the train
      const edgeX = xCenter + trackSideSign * (platW / 2 - 0.14);
      const coping = new THREE.Mesh(new THREE.BoxGeometry(0.32, 0.22, platLen), copingMat);
      coping.position.set(edgeX, 0.96, 0);
      group.add(coping);

      // Yellow tactile warning line inset 0.85 m from platform edge
      const tac = new THREE.Mesh(new THREE.BoxGeometry(0.42, 0.04, platLen), tactileMat);
      tac.position.set(xCenter + trackSideSign * (platW / 2 - 1.05), 1.03, 0);
      group.add(tac);

      // Opposite track-facing coping (gives crisp double-sided island platform look!)
      const edgeX2 = xCenter - trackSideSign * (platW / 2 - 0.14);
      const coping2 = new THREE.Mesh(new THREE.BoxGeometry(0.32, 0.22, platLen), copingMat);
      coping2.position.set(edgeX2, 0.96, 0);
      group.add(coping2);
      const tac2 = new THREE.Mesh(new THREE.BoxGeometry(0.42, 0.04, platLen), tactileMat);
      tac2.position.set(xCenter - trackSideSign * (platW / 2 - 1.05), 1.03, 0);
      group.add(tac2);

      // Tall sleek dual-arm IR lamp posts, benches & terracotta planters
      const lampGeo = new THREE.CylinderGeometry(0.08, 0.11, 5.2, 8);
      const armGeo = new THREE.BoxGeometry(1.5, 0.07, 0.07);
      const bulbGeo = new THREE.BoxGeometry(0.48, 0.09, 0.22);
      for (let z = -88; z <= 88; z += 22) {
        const post = new THREE.Mesh(lampGeo, darkMetalMat);
        post.position.set(xCenter, 3.55, z);
        post.castShadow = true;
        group.add(post);

        const arm = new THREE.Mesh(armGeo, darkMetalMat);
        arm.position.set(xCenter, 6.12, z);
        group.add(arm);

        [-0.64, 0.64].forEach(function (bx) {
          const bulb = new THREE.Mesh(bulbGeo, lampGlowMat);
          bulb.position.set(xCenter + bx, 6.06, z);
          group.add(bulb);
          lampGlowMeshes.push(bulb);
        });

        // Passenger bench with steel legs
        const benchTop = new THREE.Mesh(new THREE.BoxGeometry(0.85, 0.12, 2.5), benchWoodMat);
        benchTop.position.set(xCenter - trackSideSign * 0.6, 1.48, z + 6);
        group.add(benchTop);
        const benchBack = new THREE.Mesh(new THREE.BoxGeometry(0.10, 0.56, 2.5), benchWoodMat);
        benchBack.position.set(xCenter - trackSideSign * 0.96, 1.78, z + 6);
        group.add(benchBack);
        const benchLeg = new THREE.Mesh(new THREE.BoxGeometry(0.75, 0.44, 2.2), darkMetalMat);
        benchLeg.position.set(xCenter - trackSideSign * 0.6, 1.24, z + 6);
        group.add(benchLeg);

        // Terracotta potted plant
        const pot = new THREE.Mesh(new THREE.CylinderGeometry(0.30, 0.21, 0.52, 8), potMat);
        pot.position.set(xCenter + trackSideSign * 0.85, 1.28, z + 11);
        group.add(pot);
        const bush = new THREE.Mesh(new THREE.IcosahedronGeometry(0.42, 0), plantMat);
        bush.position.set(xCenter + trackSideSign * 0.85, 1.74, z + 11);
        group.add(bush);
      }

      if (includeShed) {
        // Compact station canopy placed further down platform so hero view opens onto hills & sky!
        const shedLen = 64;
        const cL = new THREE.Mesh(new THREE.BoxGeometry(3.8, 0.18, shedLen), canopyMat);
        cL.position.set(xCenter - 1.8, 5.15, -62);
        cL.rotation.z = 0.16;
        cL.castShadow = true;
        group.add(cL);
        const cR = new THREE.Mesh(new THREE.BoxGeometry(3.8, 0.18, shedLen), canopyMat);
        cR.position.set(xCenter + 1.8, 5.15, -62);
        cR.rotation.z = -0.16;
        cR.castShadow = true;
        group.add(cR);
        for (let pz = -86; pz <= -38; pz += 16) {
          const col = new THREE.Mesh(new THREE.CylinderGeometry(0.14, 0.18, 4.1, 8), darkMetalMat);
          col.position.set(xCenter, 3.05, pz);
          group.add(col);
          const tube = new THREE.Mesh(new THREE.BoxGeometry(0.14, 0.08, 2.8), tubeLightMat);
          tube.position.set(xCenter + trackSideSign * 0.9, 4.86, pz + 4);
          group.add(tube);
        }
      }
    }

    // Platform 1 beside main track (left side, facing +X toward main track)
    addPlatformDetails(-6.2, 1, true);
    // Platform 2 foreground island platform (right side beyond Track +5.4, facing -X & +X!)
    addPlatformDetails(13.8, -1, false);

    // Classic station building tucked neatly behind canopy so open valley hills & moon shine behind hero train
    const bldg = new THREE.Mesh(new THREE.BoxGeometry(9.2, 8.2, 40), wallMat);
    bldg.position.set(-16.5, 4.1, -68);
    bldg.castShadow = true;
    group.add(bldg);
    const roofTrim = new THREE.Mesh(new THREE.BoxGeometry(10.0, 0.75, 41.2), trimMat);
    roofTrim.position.set(-16.5, 8.25, -68);
    group.add(roofTrim);
    for (let wz = -84; wz <= -52; wz += 7) {
      const w1 = new THREE.Mesh(new THREE.BoxGeometry(0.26, 2.0, 3.0), winWarmMat);
      w1.position.set(-11.85, 2.9, wz);
      group.add(w1);
      const w2 = new THREE.Mesh(new THREE.BoxGeometry(0.26, 1.7, 2.8), winWarmMat);
      w2.position.set(-11.85, 6.1, wz);
      group.add(w2);
    }

    // Pedestrian Foot-Over-Bridge (FOB) steel truss tucked cleanly behind canopy
    const fobDeck = new THREE.Mesh(new THREE.BoxGeometry(24.0, 0.36, 3.2), steelTrussMat);
    fobDeck.position.set(3.8, 7.8, -82);
    fobDeck.castShadow = true;
    group.add(fobDeck);
    [-1.55, 1.55].forEach(function (fz) {
      const rail = new THREE.Mesh(new THREE.BoxGeometry(24.0, 1.35, 0.14), steelTrussMat);
      rail.position.set(3.8, 8.6, -82 + fz);
      group.add(rail);
    });
    const fobTowerR = new THREE.Mesh(new THREE.BoxGeometry(1.2, 7.8, 3.2), steelTrussMat);
    fobTowerR.position.set(15.2, 3.9, -82);
    group.add(fobTowerR);

    // Classic golden double-border bilingual signboard on Platform 1
    const boardSideMat = new THREE.MeshStandardMaterial({ color: 0x1E293B, roughness: 0.6 });
    const boardFaceMat = new THREE.MeshBasicMaterial({ color: 0xFACC15 });
    if (texLib && texLib.getStationBoardTexture) {
      boardFaceMat.map = texLib.getStationBoardTexture('NDLS', 'INDIAN RAILWAYS');
      boardFaceMat.color.setHex(0xFFFFFF);
    }
    const boardMesh = new THREE.Mesh(
      new THREE.BoxGeometry(0.24, 1.75, 6.2),
      [boardFaceMat, boardFaceMat, boardSideMat, boardSideMat, boardSideMat, boardSideMat]
    );
    boardMesh.position.set(-3.45, 2.85, 36);
    group.add(boardMesh);
    const legL = new THREE.Mesh(new THREE.BoxGeometry(0.16, 2.0, 0.16), darkMetalMat);
    legL.position.set(-3.45, 1.5, 33.4);
    group.add(legL);
    const legR = new THREE.Mesh(new THREE.BoxGeometry(0.16, 2.0, 0.16), darkMetalMat);
    legR.position.set(-3.45, 1.5, 38.6);
    group.add(legR);

    group.userData = {
      boardMesh: boardMesh,
      boardFaceMat: boardFaceMat,
      lampGlowMat: lampGlowMat,
      tubeLightMat: tubeLightMat,
      winWarmMat: winWarmMat,
      stationCode: ''
    };
    return group;
  }

  function createDistantValleyTrain() {
    const grp = new THREE.Group();
    const glowMat = new THREE.MeshBasicMaterial({ color: 0xFEF3C7 });
    const shellMat = new THREE.MeshBasicMaterial({ color: 0x475569 });
    for (let i = 0; i < 12; i++) {
      const car = new THREE.Group();
      const body = new THREE.Mesh(new THREE.BoxGeometry(3.4, 4.0, 20.5), shellMat);
      body.position.y = 2.0;
      car.add(body);
      const win = new THREE.Mesh(new THREE.BoxGeometry(3.6, 1.45, 17.5), glowMat);
      win.position.y = 2.4;
      car.add(win);
      car.position.z = -i * 22.0;
      grp.add(car);
    }
    grp.position.set(-155, 10, 40);
    return grp;
  }

  function buildTrackPool(texLib) {
    const group = new THREE.Group();
    const ballastTex = texLib ? texLib.getBallastTexture() : null;
    if (ballastTex) {
      ballastTex.wrapS = THREE.RepeatWrapping;
      ballastTex.wrapT = THREE.RepeatWrapping;
      ballastTex.repeat.set(1.0, 1.0);
    }

    const ballastMat = new THREE.MeshStandardMaterial({
      color: 0x8A8177,
      map: ballastTex || null,
      roughness: 0.96,
      metalness: 0.04
    });
    const sleeperMat = new THREE.MeshStandardMaterial({ color: 0x4E4A45, roughness: 0.90, metalness: 0.04 });
    const clipMat = new THREE.MeshStandardMaterial({ color: 0x292524, roughness: 0.72, metalness: 0.35 });
    const railWebMat = new THREE.MeshStandardMaterial({ color: 0x52525B, metalness: 0.65, roughness: 0.55 });
    const railCrownMat = new THREE.MeshStandardMaterial({ color: 0xF1F5F9, metalness: 0.92, roughness: 0.14 });

    const SEG_LEN = 24.0;
    const SEG_COUNT = 28; // 672 m continuous seamless yard!
    const totalLen = SEG_LEN * SEG_COUNT;

    // Wide continuous gravel yard bed beneath ALL parallel tracks so there's zero seam/gap!
    const yardBedGeo = new THREE.BoxGeometry(32.0, 0.24, totalLen + 260);
    const yardBed = new THREE.Mesh(yardBedGeo, new THREE.MeshStandardMaterial({
      color: 0x5C5954,
      map: ballastTex ? ballastTex.clone() : null,
      roughness: 0.98
    }));
    if (yardBed.material.map) {
      yardBed.material.map.wrapS = THREE.RepeatWrapping;
      yardBed.material.map.wrapT = THREE.RepeatWrapping;
      yardBed.material.map.repeat.set(6, 56);
      yardBed.material.map.needsUpdate = true;
    }
    yardBed.position.set(5.2, -0.14, 0);
    yardBed.receiveShadow = true;
    group.add(yardBed);

    // Track lane X positions matching station platforms (-6.2 & +13.8)
    // Main hero track at 0, parallel passing/yard tracks at +5.4, +20.2, -12.6
    const TRACK_X = [0.0, 5.4, 20.2, -12.6];

    // Continuous welded rails across all 4 parallel tracks!
    TRACK_X.forEach(function (tx) {
      const moundShape = new THREE.Shape();
      moundShape.moveTo(-2.7, 0);
      moundShape.lineTo(2.7, 0);
      moundShape.lineTo(1.85, 0.22);
      moundShape.lineTo(-1.85, 0.22);
      moundShape.closePath();
      const moundGeo = new THREE.ExtrudeGeometry(moundShape, { depth: totalLen + 260, bevelEnabled: false, steps: 1 });
      moundGeo.translate(tx, -0.05, -(totalLen + 260) / 2);
      const mound = new THREE.Mesh(moundGeo, ballastMat);
      mound.receiveShadow = true;
      group.add(mound);

      [-0.84, 0.84].forEach(function (rx) {
        const web = new THREE.Mesh(new THREE.BoxGeometry(0.11, 0.11, totalLen + 260), railWebMat);
        web.position.set(tx + rx, 0.20, 0);
        group.add(web);
        const crown = new THREE.Mesh(new THREE.BoxGeometry(0.088, 0.048, totalLen + 260), railCrownMat);
        crown.position.set(tx + rx, 0.268, 0);
        group.add(crown);
      });
    });

    // Scrolling concrete PSC sleepers + rail clips across main & parallel tracks
    const sleeperGeo = new THREE.BoxGeometry(2.68, 0.10, 0.28);
    const clipGeo = new THREE.BoxGeometry(0.18, 0.055, 0.15);
    const sleeperBands = [];
    for (let i = 0; i < SEG_COUNT; i++) {
      const band = new THREE.Group();
      for (let z = -SEG_LEN / 2 + 1.0; z < SEG_LEN / 2; z += 1.6) {
        TRACK_X.forEach(function (tx, idx) {
          const tie = new THREE.Mesh(sleeperGeo, sleeperMat);
          tie.position.set(tx, 0.145, z);
          tie.receiveShadow = true;
          band.add(tie);
          if (idx <= 1) {
            const cL = new THREE.Mesh(clipGeo, clipMat);
            cL.position.set(tx - 0.84, 0.195, z);
            band.add(cL);
            const cR = new THREE.Mesh(clipGeo, clipMat);
            cR.position.set(tx + 0.84, 0.195, z);
            band.add(cR);
          }
        });
      }
      band.position.z = (i - SEG_COUNT / 2) * SEG_LEN;
      group.add(band);
      sleeperBands.push(band);
    }

    // Continuous 25 kV Overhead Contact + Messenger Wires + Lattice Masts scrolling past
    const OHE_SPAN = 48.0;
    const OHE_COUNT = 16;
    const poleMat = new THREE.MeshStandardMaterial({ color: 0x94A3B8, metalness: 0.68, roughness: 0.32 });
    const poleDarkMat = new THREE.MeshStandardMaterial({ color: 0x475569, metalness: 0.55, roughness: 0.45 });
    const insMat = new THREE.MeshStandardMaterial({ color: 0x7C2D12, roughness: 0.28 });
    const wireMat = new THREE.MeshBasicMaterial({ color: 0xCBD5E1, transparent: true, opacity: 0.72 });
    const oheGroup = new THREE.Group();
    const oheMasts = [];
    const catPts = [];
    for (let c = 0; c <= 8; c++) {
      const t = c / 8;
      catPts.push(new THREE.Vector3(0, 6.32 - 0.62 * (4 * t * (1 - t)), t * OHE_SPAN));
    }
    const catGeo = new THREE.TubeGeometry(new THREE.CatmullRomCurve3(catPts), 12, 0.025, 4, false);
    const contactGeo = new THREE.BoxGeometry(0.044, 0.044, OHE_SPAN);
    const flangeGeo = new THREE.BoxGeometry(0.10, 7.8, 0.24);
    const braceGeo = new THREE.BoxGeometry(0.24, 0.08, 0.08);
    const armGeo = new THREE.BoxGeometry(3.4, 0.10, 0.10);
    const insGeo = new THREE.CylinderGeometry(0.11, 0.11, 0.48, 8);
    insGeo.rotateZ(Math.PI / 2);

    for (let i = 0; i < OHE_COUNT; i++) {
      const m = new THREE.Group();
      const side = (i % 2 === 0) ? 1 : -1;
      const px = side * 3.05;
      const f1 = new THREE.Mesh(flangeGeo, poleMat); f1.position.set(px - 0.11, 3.9, 0); m.add(f1);
      const f2 = new THREE.Mesh(flangeGeo, poleMat); f2.position.set(px + 0.11, 3.9, 0); m.add(f2);
      for (let by = 1.0; by <= 7.0; by += 1.4) {
        const br = new THREE.Mesh(braceGeo, poleDarkMat); br.position.set(px, by, 0); m.add(br);
      }
      const arm = new THREE.Mesh(armGeo, poleMat); arm.position.set(side * 1.45, 5.75, 0); m.add(arm);
      const diag = new THREE.Mesh(new THREE.BoxGeometry(2.9, 0.065, 0.065), poleMat);
      diag.position.set(side * 1.72, 6.52, 0); diag.rotation.z = side * 0.48; m.add(diag);
      const ins1 = new THREE.Mesh(insGeo, insMat); ins1.position.set(side * 2.48, 5.75, 0); m.add(ins1);
      const ct = new THREE.Mesh(contactGeo, wireMat); ct.position.set(0, 5.25, OHE_SPAN / 2); m.add(ct);
      m.add(new THREE.Mesh(catGeo, wireMat));
      m.position.z = (i - OHE_COUNT / 2) * OHE_SPAN;
      oheGroup.add(m);
      oheMasts.push(m);
    }
    group.add(oheGroup);

    // 3-aspect Color-Light Railway Signals
    const sigGroup = new THREE.Group();
    const sigPosts = [];
    const sigHeadMat = new THREE.MeshStandardMaterial({ color: 0x0F172A, roughness: 0.72 });
    const greenLens = new THREE.MeshBasicMaterial({ color: 0x10B981 });
    const amberLens = new THREE.MeshBasicMaterial({ color: 0xF59E0B });
    const redOff = new THREE.MeshBasicMaterial({ color: 0x450A0A });
    for (let i = 0; i < 4; i++) {
      const sg = new THREE.Group();
      const post = new THREE.Mesh(new THREE.CylinderGeometry(0.10, 0.13, 5.2, 8), poleMat);
      post.position.set(-2.7, 2.6, 0);
      sg.add(post);
      const box = new THREE.Mesh(new THREE.BoxGeometry(0.54, 1.44, 0.38), sigHeadMat);
      box.position.set(-2.55, 4.92, 0.12);
      sg.add(box);
      const g = new THREE.Mesh(new THREE.SphereGeometry(0.12, 8, 8), i === 2 ? amberLens : greenLens);
      g.position.set(-2.55, 5.30, -0.06);
      sg.add(g);
      const r = new THREE.Mesh(new THREE.SphereGeometry(0.12, 8, 8), redOff);
      r.position.set(-2.55, 4.54, -0.06);
      sg.add(r);
      sg.position.z = -240 + i * 220;
      sigGroup.add(sg);
      sigPosts.push(sg);
    }
    group.add(sigGroup);

    return {
      group: group,
      yardBed: yardBed,
      sleeperBands: sleeperBands,
      segLen: SEG_LEN,
      totalLen: totalLen,
      oheGroup: oheGroup,
      oheMasts: oheMasts,
      oheSpan: OHE_SPAN,
      oheTotal: OHE_SPAN * OHE_COUNT,
      sigPosts: sigPosts
    };
  }

  function buildValleyTerrain(biome) {
    const size = 1900;
    const segs = 104;
    const geo = new THREE.PlaneGeometry(size, size, segs, segs);
    geo.rotateX(-Math.PI / 2);
    const pos = geo.attributes.position;
    const colors = new Float32Array(pos.count * 3);

    const isMountain = biome === 'MOUNTAIN';
    const isCoastal = biome === 'COASTAL';
    const hillAmp = isMountain ? 155 : (isCoastal ? 82 : 44);

    const cFlat = new THREE.Color(isCoastal ? 0x3D5236 : (isMountain ? 0x434D3E : 0x4E5C3E));
    const cHill = new THREE.Color(isCoastal ? 0x334733 : (isMountain ? 0x3F4650 : 0x4B553A));
    const cPeak = new THREE.Color(isMountain ? 0x94A3B8 : (isCoastal ? 0x475569 : 0x57604B));
    const tmp = new THREE.Color();

    for (let i = 0; i < pos.count; i++) {
      const x = pos.getX(i);
      const z = pos.getZ(i);
      const absX = Math.abs(x - 4.0);
      // Guarantee perfectly flat smooth railway valley within +-30 m of centerline!
      const valleyMask = smoothstep(28, 120, absX);
      const ridgeBoost = smoothstep(140, 620, absX) * 0.72 + smoothstep(260, 760, Math.abs(z)) * 0.65;
      const n = fbm(x * 0.0032 + 12.3, z * 0.0032 - 5.1);
      const n2 = fbm(x * 0.0085 - 4.2, z * 0.0085 + 9.4);
      let y = -0.22;
      if (valleyMask > 0.001) {
        const hVal = Math.pow(n, 1.35) * hillAmp * (0.28 + ridgeBoost) + (n2 - 0.5) * 14 * valleyMask;
        y = -0.22 + hVal * valleyMask;
      }
      pos.setY(i, y);

      const tHill = smoothstep(2, hillAmp * 0.42, y);
      const tPeak = smoothstep(hillAmp * 0.58, hillAmp * 1.05, y);
      tmp.copy(cFlat).lerp(cHill, tHill).lerp(cPeak, tPeak);
      colors[i * 3] = tmp.r;
      colors[i * 3 + 1] = tmp.g;
      colors[i * 3 + 2] = tmp.b;
    }

    geo.setAttribute('color', new THREE.BufferAttribute(colors, 3));
    geo.computeVertexNormals();
    const mat = new THREE.MeshStandardMaterial({
      vertexColors: true,
      roughness: 0.96,
      metalness: 0.02,
      flatShading: false
    });
    const mesh = new THREE.Mesh(geo, mat);
    mesh.receiveShadow = true;
    return mesh;
  }

  function buildBridgeOverlay() {
    const grp = new THREE.Group();
    const steelMat = new THREE.MeshStandardMaterial({ color: 0x64748B, metalness: 0.72, roughness: 0.35 });
    const guardMat = new THREE.MeshStandardMaterial({ color: 0xFACC15, roughness: 0.55 });
    const waterMat = new THREE.MeshPhysicalMaterial({
      color: 0x0EA5E9,
      metalness: 0.16,
      roughness: 0.14,
      clearcoat: 0.92,
      transparent: true,
      opacity: 0.88
    });
    const len = 180;
    const water = new THREE.Mesh(new THREE.PlaneGeometry(280, len + 80), waterMat);
    water.rotation.x = -Math.PI / 2;
    water.position.y = -10.5;
    grp.add(water);
    [-3.15, 3.15].forEach(function (sx) {
      const chord = new THREE.Mesh(new THREE.BoxGeometry(0.32, 0.38, len), steelMat);
      chord.position.set(sx, 6.4, 0);
      grp.add(chord);
      const grd = new THREE.Mesh(new THREE.BoxGeometry(0.14, 0.36, len), guardMat);
      grd.position.set(sx * 0.78, 0.42, 0);
      grp.add(grd);
    });
    for (let bz = -84; bz <= 84; bz += 14) {
      [-3.15, 3.15].forEach(function (sx) {
        const post = new THREE.Mesh(new THREE.BoxGeometry(0.26, 6.6, 0.26), steelMat);
        post.position.set(sx, 3.1, bz);
        grp.add(post);
      });
      const top = new THREE.Mesh(new THREE.BoxGeometry(6.6, 0.26, 0.26), steelMat);
      top.position.set(0, 6.4, bz);
      grp.add(top);
    }
    grp.visible = false;
    return grp;
  }

  function buildCinemaEngine(canvas, rakeBuilderFn) {
    if (!canvas || typeof THREE === 'undefined') return null;

    const renderer = new THREE.WebGLRenderer({
      canvas: canvas,
      antialias: true,
      alpha: false,
      powerPreference: 'high-performance'
    });
    renderer.outputColorSpace = THREE.SRGBColorSpace;
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.08;
    renderer.shadowMap.enabled = true;
    renderer.shadowMap.type = THREE.PCFSoftShadowMap;
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));

    const scene = new THREE.Scene();
    scene.fog = new THREE.FogExp2(0x3B4666, 0.00145);

    const camera = new THREE.PerspectiveCamera(46, 1, 0.35, 2200);

    // Sky Dome + Twinkling Stars
    const skyMat = makeSkyShaderMaterial();
    const skyDome = new THREE.Mesh(new THREE.SphereGeometry(1800, 28, 20), skyMat);
    scene.add(skyDome);
    const stars = createStarField();
    scene.add(stars);

    // Lighting rig
    const ambient = new THREE.AmbientLight(0xFFFFFF, 0.55);
    scene.add(ambient);
    const hemi = new THREE.HemisphereLight(0x93C5FD, 0x334155, 1.05);
    scene.add(hemi);
    const sun = new THREE.DirectionalLight(0xFFFBEB, 2.5);
    sun.position.set(-48, 85, 62);
    sun.castShadow = true;
    sun.shadow.mapSize.set(1024, 1024);
    sun.shadow.camera.near = 10;
    sun.shadow.camera.far = 280;
    sun.shadow.camera.left = -75;
    sun.shadow.camera.right = 75;
    sun.shadow.camera.top = 150;
    sun.shadow.camera.bottom = -150;
    sun.shadow.bias = -0.0006;
    scene.add(sun);

    const headPoint = new THREE.PointLight(0xFEF3C7, 1.4, 95, 0);
    headPoint.position.set(0, 3.6, 22);
    scene.add(headPoint);

    // Procedural PMREM sky environment reflections for clearcoat paint & glass
    let pmrem = null;
    let envRT = null;
    let lastLightingKey = '';
    function updateEnv(modeKey) {
      if (typeof THREE.PMREMGenerator !== 'function') return;
      try {
        if (!pmrem) pmrem = new THREE.PMREMGenerator(renderer);
        const es = new THREE.Scene();
        const cTop = modeKey === 'NIGHT' ? 0x0B1120 : (modeKey === 'SUNSET' ? 0x312E81 : 0x2563EB);
        const cBot = modeKey === 'NIGHT' ? 0x0F172A : (modeKey === 'SUNSET' ? 0xFB923C : 0xBFDBFE);
        es.add(new THREE.HemisphereLight(cTop, cBot, 3.0));
        es.add(new THREE.Mesh(
          new THREE.SphereGeometry(20, 12, 8),
          new THREE.MeshBasicMaterial({ color: cBot, side: THREE.BackSide })
        ));
        if (envRT) envRT.dispose();
        envRT = pmrem.fromScene(es, 0.04);
        scene.environment = envRT.texture;
      } catch (e) {}
    }

    // Terrain + Track World + Station + Bridge + Distant Train + Foliage + Rain
    let currentBiome = 'COASTAL';
    let terrainMesh = buildValleyTerrain(currentBiome);
    scene.add(terrainMesh);

    const texLib = global.Rail3DTextures;
    const trackWorld = buildTrackPool(texLib);
    scene.add(trackWorld.group);

    const stationGroup = buildCinemaPlatformPair(texLib);
    // Keep hero station cleanly framing the train on entry (scrolls naturally once moving fast!)
    stationGroup.position.set(0, 0, -4);
    scene.add(stationGroup);

    const bridgeGroup = buildBridgeOverlay();
    scene.add(bridgeGroup);

    const distantTrain = createDistantValleyTrain();
    scene.add(distantTrain);

    // Hero train group + oncoming crossing train group
    const trainGroup = new THREE.Group();
    trainGroup.userData = { isCinemaMain: true };
    scene.add(trainGroup);
    let builtTrainKey = '';
    let mainCoachMeshes = [];

    const oncomingGroup = new THREE.Group();
    oncomingGroup.visible = false;
    scene.add(oncomingGroup);
    let builtOncomingKey = '';
    let oncomingMeshes = [];
    let oncomingZ = 220;

    // 28 subtle corridor biome trees flanking outside the yard bed
    const treeGroup = new THREE.Group();
    const trees = [];
    const trunkMat = new THREE.MeshStandardMaterial({ color: 0x5C4026, roughness: 0.94 });
    const leafMatA = new THREE.MeshStandardMaterial({ color: 0x1F5E34, roughness: 0.88 });
    const leafMatB = new THREE.MeshStandardMaterial({ color: 0x2F7040, roughness: 0.86 });
    for (let i = 0; i < 28; i++) {
      const t = new THREE.Group();
      const trunk = new THREE.Mesh(new THREE.CylinderGeometry(0.18, 0.30, 3.6, 6), trunkMat);
      trunk.position.y = 1.8;
      t.add(trunk);
      const crown = new THREE.Mesh(new THREE.IcosahedronGeometry(2.1 + (i % 3) * 0.45, 0), i % 2 === 0 ? leafMatA : leafMatB);
      crown.position.y = 4.6 + (i % 2) * 0.5;
      t.add(crown);
      const side = i % 2 === 0 ? 1 : -1;
      t.position.set(side * (26 + (i * 13) % 44), 0, (i - 14) * 28);
      treeGroup.add(t);
      trees.push(t);
    }
    scene.add(treeGroup);

    // Monsoon rain streaks
    const rainCount = 260;
    const rainPos = new Float32Array(rainCount * 6);
    for (let i = 0; i < rainCount; i++) {
      const rx = (Math.random() - 0.5) * 90;
      const ry = Math.random() * 40;
      const rz = (Math.random() - 0.5) * 140;
      rainPos[i * 6] = rx; rainPos[i * 6 + 1] = ry; rainPos[i * 6 + 2] = rz;
      rainPos[i * 6 + 3] = rx + 0.25; rainPos[i * 6 + 4] = ry - 2.2; rainPos[i * 6 + 5] = rz - 0.6;
    }
    const rainGeo = new THREE.BufferGeometry();
    rainGeo.setAttribute('position', new THREE.BufferAttribute(rainPos, 3));
    const rainLines = new THREE.LineSegments(
      rainGeo,
      new THREE.LineBasicMaterial({ color: 0xBAE6FD, transparent: true, opacity: 0.48 })
    );
    rainLines.visible = false;
    scene.add(rainLines);

    // Camera orbit & touch gesture state
    let curPos = new THREE.Vector3(14.5, 5.2, -19.0);
    let curLook = new THREE.Vector3(-1.5, 2.1, 14.0);
    let userYawOffset = 0;
    let userPitchOffset = 0;
    let userZoomScale = 1.0;
    let isDragging = false;
    let dragResumeTimer = null;
    let lastPtr = { x: 0, y: 0 };
    let pinchStartDist = 0;
    let pinchStartZoom = 1.0;
    let orbitPhase = 0;
    let wheelSpin = 0;
    let scrollZ = 0;
    let stationStayActive = true;
    let distantZ = -180;
    let frameSkipMs = 0;

    function resetUserOrbit() {
      userYawOffset = 0;
      userPitchOffset = 0;
      userZoomScale = 1.0;
      isDragging = false;
    }

    function scheduleResume() {
      if (dragResumeTimer) clearTimeout(dragResumeTimer);
      dragResumeTimer = setTimeout(function () {
        isDragging = false;
        userYawOffset = 0;
        userPitchOffset = 0;
        userZoomScale = 1.0;
        dragResumeTimer = null;
      }, 4500);
    }

    function onPtrDown(ev) {
      if (ev.touches && ev.touches.length === 2) {
        const dx = ev.touches[0].clientX - ev.touches[1].clientX;
        const dy = ev.touches[0].clientY - ev.touches[1].clientY;
        pinchStartDist = Math.hypot(dx, dy);
        pinchStartZoom = userZoomScale;
        isDragging = true;
        return;
      }
      const p = ev.touches ? ev.touches[0] : ev;
      isDragging = true;
      if (dragResumeTimer) { clearTimeout(dragResumeTimer); dragResumeTimer = null; }
      lastPtr = { x: p.clientX, y: p.clientY };
    }

    function onPtrMove(ev) {
      if (!isDragging) return;
      if (ev.touches && ev.touches.length === 2 && pinchStartDist > 10) {
        const dx = ev.touches[0].clientX - ev.touches[1].clientX;
        const dy = ev.touches[0].clientY - ev.touches[1].clientY;
        userZoomScale = clamp(pinchStartZoom * (pinchStartDist / Math.max(10, Math.hypot(dx, dy))), 0.45, 2.6);
        return;
      }
      const p = ev.touches ? ev.touches[0] : ev;
      const dx = p.clientX - lastPtr.x;
      const dy = p.clientY - lastPtr.y;
      lastPtr = { x: p.clientX, y: p.clientY };
      userYawOffset += dx * 0.0065;
      userPitchOffset = clamp(userPitchOffset + dy * 0.0045, -0.35, 0.72);
    }

    function onPtrUp() {
      if (isDragging) scheduleResume();
    }

    function onWheel(ev) {
      userZoomScale = clamp(userZoomScale * (ev.deltaY > 0 ? 1.10 : 0.90), 0.45, 2.6);
      isDragging = true;
      scheduleResume();
    }

    canvas.addEventListener('pointerdown', onPtrDown, { passive: true });
    canvas.addEventListener('pointermove', onPtrMove, { passive: true });
    canvas.addEventListener('pointerup', onPtrUp, { passive: true });
    canvas.addEventListener('pointercancel', onPtrUp, { passive: true });
    canvas.addEventListener('touchstart', onPtrDown, { passive: true });
    canvas.addEventListener('touchmove', onPtrMove, { passive: true });
    canvas.addEventListener('touchend', onPtrUp, { passive: true });
    canvas.addEventListener('wheel', onWheel, { passive: true });

    function applyLighting(modeKey, fogDensityWeather) {
      const fogBoost = clamp(fogDensityWeather || 0, 0, 1) * 0.0055;
      if (modeKey === 'DAY') {
        skyMat.uniforms.uTopColor.value.setHex(0x1D65C1);
        skyMat.uniforms.uMidColor.value.setHex(0x6BA9E8);
        skyMat.uniforms.uHorizonColor.value.setHex(0xDCEAF7);
        skyMat.uniforms.uSunDir.value.set(0.32, 0.52, 0.80).normalize();
        skyMat.uniforms.uSunColor.value.setHex(0xFFFBEB);
        skyMat.uniforms.uSunSize.value = 0.99965;
        skyMat.uniforms.uHaloStrength.value = 0.42;
        stars.visible = false;
        scene.fog.color.setHex(0xC9DFF2);
        scene.fog.density = 0.00095 + fogBoost;
        ambient.color.setHex(0xFFFFFF); ambient.intensity = 0.72;
        hemi.color.setHex(0xDBEAFE); hemi.groundColor.setHex(0x52604C); hemi.intensity = 1.25;
        sun.color.setHex(0xFFFBEB); sun.intensity = 2.85; sun.position.set(55, 110, 65);
        headPoint.intensity = 0.35;
        renderer.toneMappingExposure = 1.06;
        stationGroup.userData.lampGlowMat.color.setHex(0xE2E8F0);
        stationGroup.userData.winWarmMat.color.setHex(0x64748B);
      } else if (modeKey === 'SUNSET') {
        skyMat.uniforms.uTopColor.value.setHex(0x283254);
        skyMat.uniforms.uMidColor.value.setHex(0x4E577D);
        skyMat.uniforms.uHorizonColor.value.setHex(0x888EA6);
        skyMat.uniforms.uSunDir.value.set(-0.66, 0.27, 0.70).normalize();
        skyMat.uniforms.uSunColor.value.setHex(0xF1F5F9);
        skyMat.uniforms.uSunSize.value = 0.99974;
        skyMat.uniforms.uHaloStrength.value = 0.38;
        stars.visible = true;
        stars.material.opacity = 0.42;
        scene.fog.color.setHex(0x4E5874);
        scene.fog.density = 0.00145 + fogBoost;
        ambient.color.setHex(0xCBD5E1); ambient.intensity = 0.56;
        hemi.color.setHex(0x94AEE0); hemi.groundColor.setHex(0x363E4B); hemi.intensity = 1.05;
        sun.color.setHex(0xE2E8F0); sun.intensity = 1.95; sun.position.set(-48, 52, 80);
        headPoint.intensity = 1.3;
        renderer.toneMappingExposure = 1.12;
        stationGroup.userData.lampGlowMat.color.setHex(0xFEF08A);
        stationGroup.userData.winWarmMat.color.setHex(0xFDE68A);
      } else {
        // NIGHT
        skyMat.uniforms.uTopColor.value.setHex(0x0B1022);
        skyMat.uniforms.uMidColor.value.setHex(0x1E2A4A);
        skyMat.uniforms.uHorizonColor.value.setHex(0x33415F);
        skyMat.uniforms.uSunDir.value.set(-0.62, 0.28, 0.73).normalize();
        skyMat.uniforms.uSunColor.value.setHex(0xE2E8F0);
        skyMat.uniforms.uSunSize.value = 0.99976;
        skyMat.uniforms.uHaloStrength.value = 0.32;
        stars.visible = true;
        stars.material.opacity = 0.85;
        scene.fog.color.setHex(0x212B44);
        scene.fog.density = 0.00155 + fogBoost;
        ambient.color.setHex(0x94A3B8); ambient.intensity = 0.42;
        hemi.color.setHex(0x64748B); hemi.groundColor.setHex(0x1E293B); hemi.intensity = 0.78;
        sun.color.setHex(0xCBD5E1); sun.intensity = 1.35; sun.position.set(-42, 65, 80);
        headPoint.intensity = 2.2;
        renderer.toneMappingExposure = 1.18;
        stationGroup.userData.lampGlowMat.color.setHex(0xFEF08A);
        stationGroup.userData.winWarmMat.color.setHex(0xFDE68A);
      }
      if (lastLightingKey !== modeKey) {
        lastLightingKey = modeKey;
        updateEnv(modeKey);
      }
    }

    function resize() {
      const w = canvas.clientWidth || window.innerWidth || 390;
      const h = canvas.clientHeight || window.innerHeight || 844;
      renderer.setSize(w, h, false);
      camera.aspect = Math.max(0.4, w / Math.max(1, h));
      // Widen FOV gracefully on portrait phones so hero locomotive + glowing coaches + sky all fit!
      camera.fov = w < h ? 54 : 44;
      camera.updateProjectionMatrix();
    }

    function computeCameraTargets(camMode, cabDriverView, windowSide, dtSec) {
      let desiredPos;
      let desiredLook;
      if (camMode === 'ORBIT360') {
        orbitPhase = (orbitPhase + dtSec * 0.28) % (Math.PI * 2);
        desiredPos = new THREE.Vector3(Math.sin(orbitPhase) * 32, 8.2, Math.cos(orbitPhase) * 32 - 8);
        desiredLook = new THREE.Vector3(0, 2.2, -6);
      } else if (camMode === 'LOCO') {
        if (cabDriverView) {
          desiredPos = new THREE.Vector3(0.0, 3.45, 10.6);
          desiredLook = new THREE.Vector3(0.0, 2.85, 120.0);
        } else {
          // Heroic low front 3/4 view showcasing nose, headlights, "INDIAN RAILWAYS" side & glowing coaches
          desiredPos = new THREE.Vector3(18.5, 5.2, 26.0);
          desiredLook = new THREE.Vector3(-2.5, 2.2, -10.0);
        }
      } else if (camMode === 'WINDOW') {
        const s = windowSide === 'RIGHT' ? 1 : -1;
        desiredPos = new THREE.Vector3(s * 1.95, 2.75, -18.0);
        desiredLook = new THREE.Vector3(s * 55.0, 3.2, 6.0);
      } else if (camMode === 'TRACKSIDE') {
        // Signature low platform/trackside hero side profile framing FULL loco + glowing coaches + mountains + moon!
        desiredPos = new THREE.Vector3(28.5, 5.8, 12.0);
        desiredLook = new THREE.Vector3(-3.0, 2.2, -14.0);
      } else if (camMode === 'DRONE') {
        desiredPos = new THREE.Vector3(38.0, 22.0, -40.0);
        desiredLook = new THREE.Vector3(-2.0, 2.0, -8.0);
      } else {
        // Signature TAIL / Chase — low cinematic elevated 3/4 view framing FULL loco + glowing LHB coach + hills + moon!
        desiredPos = new THREE.Vector3(27.0, 6.4, -32.0);
        desiredLook = new THREE.Vector3(-1.5, 2.2, -10.5);
      }

      // Apply user touch-drag orbit & pinch zoom cleanly around look target
      if (Math.abs(userYawOffset) > 0.001 || Math.abs(userPitchOffset) > 0.001 || Math.abs(userZoomScale - 1.0) > 0.001) {
        const offset = desiredPos.clone().sub(desiredLook);
        const radius = Math.max(2.5, offset.length() * userZoomScale);
        const baseYaw = Math.atan2(offset.x, offset.z);
        const baseElev = Math.atan2(offset.y, Math.hypot(offset.x, offset.z));
        const yaw = baseYaw + userYawOffset;
        const elev = clamp(baseElev + userPitchOffset, 0.04, 1.25);
        desiredPos.set(
          desiredLook.x + Math.sin(yaw) * Math.cos(elev) * radius,
          Math.max(1.2, desiredLook.y + Math.sin(elev) * radius),
          desiredLook.z + Math.cos(yaw) * Math.cos(elev) * radius
        );
      }
      return { pos: desiredPos, look: desiredLook };
    }

    function setBatterySaver(enabled) {
      renderer.setPixelRatio(enabled ? 1.0 : Math.min(window.devicePixelRatio || 1, 2));
      resize();
    }

    function updateAndRender(state, dtSec) {
      if (!state) return;
      if (state.batterySaver30Fps) {
        frameSkipMs += dtSec * 1000;
        if (frameSkipMs < 32) return;
        dtSec = Math.min(0.1, frameSkipMs / 1000);
        frameSkipMs = 0;
      }

      const modeKey = state.lightingMode || 'SUNSET';
      applyLighting(modeKey, state.fogDensity || 0);

      // Update biome mountains if route region changed
      const nextBiome = state.biome || 'COASTAL';
      if (nextBiome !== currentBiome) {
        currentBiome = nextBiome;
        scene.remove(terrainMesh);
        if (terrainMesh.geometry) terrainMesh.geometry.dispose();
        if (terrainMesh.material) terrainMesh.material.dispose();
        terrainMesh = buildValleyTerrain(currentBiome);
        scene.add(terrainMesh);
      }

      // Build/rebuild hero rake when train type or lighting texture changes
      const rakeKey = (state.rakeType || 'EXPRESS_LHB') + '|' + (state.variantKey || 'def') + '|' + modeKey;
      if (rakeKey !== builtTrainKey && typeof rakeBuilderFn === 'function') {
        builtTrainKey = rakeKey;
        mainCoachMeshes = rakeBuilderFn(trainGroup, state.rakeType || 'EXPRESS_LHB', state.variantKey || 'def', 9);
        // Position cars straight along -Z behind the lead loco at z = 0
        for (let i = 0; i < mainCoachMeshes.length; i++) {
          const car = mainCoachMeshes[i];
          const pitch = (car.userData && car.userData.pitch) || 23.0;
          car.position.set(0, 0.268, -i * pitch);
          car.rotation.set(0, 0, 0);
        }
      }

      // Tune coach window emissive glow warmly for twilight/night (and subtle life in daylight!)
      trainGroup.traverse(function (obj) {
        if (obj.isMesh && obj.material && obj.material.emissiveMap) {
          obj.material.emissiveIntensity = modeKey === 'NIGHT' ? 2.1 : (modeKey === 'SUNSET' ? 1.45 : 0.24);
        }
        if (obj.isMesh && obj.userData && obj.userData.isHeadlightBeam) {
          obj.visible = modeKey !== 'DAY';
        }
      });

      const isDiesel = state.variantKey === 'diesel';
      trackWorld.oheGroup.visible = !isDiesel;

      const speedMps = state.isPaused ? 0 : Math.max(0, (state.speedKmh || 0) / 3.6);
      // Slight gentle scenic glide when halted only if demo? NO — respect exact 0 km/h when halted!
      const moveZ = speedMps * dtSec;
      scrollZ += moveZ;
      wheelSpin += moveZ / 0.455;

      // Spin hero locomotive + coach wheels smoothly
      for (let i = 0; i < mainCoachMeshes.length; i++) {
        const car = mainCoachMeshes[i];
        const bob = speedMps > 2 ? Math.abs(Math.sin(scrollZ * 0.4 + i * 0.8)) * 0.014 : 0;
        const sway = speedMps > 2 ? Math.sin(scrollZ * 0.14 + i * 0.9) * 0.0055 : 0;
        car.position.y = 0.268 + bob;
        car.rotation.z = sway;
        car.traverse(function (ch) {
          if (ch.isGroup && ch.children.length >= 3 && Math.abs(ch.position.y - 0.455) < 0.05) {
            ch.rotation.x = wheelSpin;
          }
        });
      }

      // Scroll sleeper bands seamlessly backward at exact train speed
      const halfTotal = trackWorld.totalLen / 2;
      for (let i = 0; i < trackWorld.sleeperBands.length; i++) {
        const b = trackWorld.sleeperBands[i];
        b.position.z -= moveZ;
        if (b.position.z < -halfTotal) b.position.z += trackWorld.totalLen;
      }

      // Scroll lattice OHE masts + sagged catenary wires
      const oheHalf = trackWorld.oheTotal / 2;
      for (let i = 0; i < trackWorld.oheMasts.length; i++) {
        const m = trackWorld.oheMasts[i];
        m.position.z -= moveZ;
        if (m.position.z < -oheHalf) m.position.z += trackWorld.oheTotal;
      }

      // Scroll 3-aspect color-light signals
      for (let i = 0; i < trackWorld.sigPosts.length; i++) {
        const sg = trackWorld.sigPosts[i];
        sg.position.z -= moveZ;
        if (sg.position.z < -300) sg.position.z += 880;
      }

      // Scroll corridor biome trees
      for (let i = 0; i < trees.length; i++) {
        const t = trees[i];
        t.position.z -= moveZ;
        if (t.position.z < -392) t.position.z += 784;
      }

      // Scroll station platform pair cleanly (visible on nearStation OR replay OR gentle cycle!)
      const showNear = Boolean(state.nearStationCode) || speedMps < 2.0 || stationStayActive;
      if (showNear) {
        stationGroup.visible = true;
        if (state.nearStationCode && stationGroup.userData.stationCode !== state.nearStationCode && texLib && texLib.getStationBoardTexture) {
          stationGroup.userData.stationCode = state.nearStationCode;
          stationGroup.userData.boardFaceMat.map = texLib.getStationBoardTexture(state.nearStationCode, state.nearStationName || state.nearStationCode);
          stationGroup.userData.boardFaceMat.needsUpdate = true;
        }
        // Only glide station away once moving briskly AND we've already greeted the rider for the first ~300 m
        if (speedMps > 4 && !state.nearStationCode) {
          stationGroup.position.z -= moveZ;
          if (stationGroup.position.z < -260) {
            stationGroup.position.z = 520; // Next station arrives down the corridor!
          }
        }
      } else {
        stationGroup.visible = false;
      }

      // Bridge overlay on waterways
      bridgeGroup.visible = Boolean(state.overWater);

      // Distant illuminated valley express train cruising peacefully on horizon shelf
      distantZ += dtSec * 14.0;
      if (distantZ > 420) distantZ = -420;
      distantTrain.position.z = distantZ;

      // Oncoming roaring crossing train on +5.4 m parallel track
      if (state.hasCrossing) {
        const oncKey = (state.crossingRakeType || 'EXPRESS_LHB') + '|' + modeKey;
        if (oncKey !== builtOncomingKey && typeof rakeBuilderFn === 'function') {
          builtOncomingKey = oncKey;
          oncomingMeshes = rakeBuilderFn(oncomingGroup, state.crossingRakeType || 'EXPRESS_LHB', 'def', 6);
          for (let i = 0; i < oncomingMeshes.length; i++) {
            oncomingMeshes[i].position.set(0, 0.268, i * 23.0);
            oncomingMeshes[i].rotation.y = Math.PI;
          }
          oncomingZ = 240;
        }
        oncomingGroup.visible = true;
        oncomingZ -= (speedMps + 28) * dtSec;
        if (oncomingZ < -260) oncomingZ = 340;
        oncomingGroup.position.set(5.4, 0, oncomingZ);
      } else {
        oncomingGroup.visible = false;
      }

      // Volumetric monsoon rain streaks
      const raining = (state.rainIntensity || 0) > 0.12;
      rainLines.visible = raining;
      if (raining) {
        const attr = rainLines.geometry.getAttribute('position');
        const arr = attr.array;
        const fall = 32 + (state.rainIntensity || 0.5) * 28;
        for (let i = 0; i < arr.length; i += 6) {
          arr[i + 1] -= fall * dtSec;
          arr[i + 4] -= fall * dtSec;
          if (arr[i + 1] < 0) {
            arr[i + 1] = 40;
            arr[i + 4] = 37.8;
          }
        }
        attr.needsUpdate = true;
      }

      // Smooth damped camera placement
      const targets = computeCameraTargets(state.camMode || 'TAIL', Boolean(state.cabDriverView), state.windowSide || 'LEFT', dtSec);
      const lerpAmt = state.immediateCam ? 1.0 : clamp(dtSec * 6.5, 0.08, 1.0);
      curPos.lerp(targets.pos, lerpAmt);
      curLook.lerp(targets.look, lerpAmt);
      camera.position.copy(curPos);
      camera.lookAt(curLook);

      renderer.render(scene, camera);
    }

    function dispose() {
      canvas.removeEventListener('pointerdown', onPtrDown);
      canvas.removeEventListener('pointermove', onPtrMove);
      canvas.removeEventListener('pointerup', onPtrUp);
      canvas.removeEventListener('pointercancel', onPtrUp);
      canvas.removeEventListener('touchstart', onPtrDown);
      canvas.removeEventListener('touchmove', onPtrMove);
      canvas.removeEventListener('touchend', onPtrUp);
      canvas.removeEventListener('wheel', onWheel);
      if (dragResumeTimer) clearTimeout(dragResumeTimer);
      if (envRT) envRT.dispose();
      if (pmrem) pmrem.dispose();
      renderer.dispose();
    }

    resize();
    return {
      resize: resize,
      updateAndRender: updateAndRender,
      resetUserOrbit: resetUserOrbit,
      setBatterySaver: setBatterySaver,
      dispose: dispose
    };
  }

  global.Rail3DCinema = {
    buildCinemaEngine: buildCinemaEngine
  };
})(window);
