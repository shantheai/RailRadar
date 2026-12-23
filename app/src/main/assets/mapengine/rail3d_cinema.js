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

    // Focused ballast shoulder beneath the main double-line corridor (avoids giant empty dark slab between tracks!)
    const yardBedGeo = new THREE.BoxGeometry(11.6, 0.24, totalLen + 260);
    const yardBed = new THREE.Mesh(yardBedGeo, new THREE.MeshStandardMaterial({
      color: 0x6E675E,
      map: ballastTex ? ballastTex.clone() : null,
      roughness: 0.98
    }));
    if (yardBed.material.map) {
      yardBed.material.map.wrapS = THREE.RepeatWrapping;
      yardBed.material.map.wrapT = THREE.RepeatWrapping;
      yardBed.material.map.repeat.set(3, 56);
      yardBed.material.map.needsUpdate = true;
    }
    yardBed.position.set(2.7, -0.14, 0);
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

    // Scrolling concrete PSC sleepers + rail clips across main & parallel tracks (InstancedMesh batched)
    const sleeperGeo = new THREE.BoxGeometry(2.68, 0.10, 0.28);
    const clipGeo = new THREE.BoxGeometry(0.18, 0.055, 0.15);
    const bandZPositions = [];
    for (let z = -SEG_LEN / 2 + 1.0; z < SEG_LEN / 2; z += 1.6) {
      bandZPositions.push(z);
    }
    const sleeperInstanceCount = bandZPositions.length * TRACK_X.length;
    const clipInstanceCount = bandZPositions.length * Math.min(2, TRACK_X.length) * 2;
    const dummyMat4 = new THREE.Matrix4();
    const sleeperBands = [];
    for (let i = 0; i < SEG_COUNT; i++) {
      const band = new THREE.Group();
      const sleeperInst = new THREE.InstancedMesh(sleeperGeo, sleeperMat, sleeperInstanceCount);
      sleeperInst.receiveShadow = true;
      const clipInst = new THREE.InstancedMesh(clipGeo, clipMat, clipInstanceCount);
      let sIdx = 0;
      let cIdx = 0;
      for (let zi = 0; zi < bandZPositions.length; zi++) {
        const z = bandZPositions[zi];
        for (let ti = 0; ti < TRACK_X.length; ti++) {
          const tx = TRACK_X[ti];
          dummyMat4.makeTranslation(tx, 0.145, z);
          sleeperInst.setMatrixAt(sIdx++, dummyMat4);
          if (ti <= 1) {
            dummyMat4.makeTranslation(tx - 0.84, 0.195, z);
            clipInst.setMatrixAt(cIdx++, dummyMat4);
            dummyMat4.makeTranslation(tx + 0.84, 0.195, z);
            clipInst.setMatrixAt(cIdx++, dummyMat4);
          }
        }
      }
      sleeperInst.instanceMatrix.needsUpdate = true;
      clipInst.instanceMatrix.needsUpdate = true;
      band.add(sleeperInst);
      band.add(clipInst);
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

  function buildValleyTerrain(biome, zSeedOffset) {
    const sizeX = 1900;
    const sizeZ = 960;
    const segsX = 76;
    const segsZ = 42;
    const geo = new THREE.PlaneGeometry(sizeX, sizeZ, segsX, segsZ);
    geo.rotateX(-Math.PI / 2);
    const pos = geo.attributes.position;
    const colors = new Float32Array(pos.count * 3);

    const isMountain = biome === 'MOUNTAIN';
    const isCoastal = biome === 'COASTAL';
    const isArid = biome === 'ARID';
    const hillAmp = isMountain ? 155 : (isCoastal ? 82 : (isArid ? 54 : 46));

    const cFlat = new THREE.Color(isArid ? 0xB69A6B : (isCoastal ? 0x3D5436 : (isMountain ? 0x434D3E : 0x4D5F3D)));
    const cHill = new THREE.Color(isArid ? 0x9E7E52 : (isCoastal ? 0x324733 : (isMountain ? 0x3F4650 : 0x48563A)));
    const cPeak = new THREE.Color(isMountain ? 0x94A3B8 : (isArid ? 0x8A6D48 : (isCoastal ? 0x475569 : 0x56604B)));
    const tmp = new THREE.Color();
    const zOff = (zSeedOffset || 0) * 0.0032;

    for (let i = 0; i < pos.count; i++) {
      const x = pos.getX(i);
      const z = pos.getZ(i);
      const absX = Math.abs(x - 4.0);
      // Tile seamlessly along Z by wrapping periodic cosine/sine modulation at chunk edges!
      const zNorm = (z + sizeZ / 2) / sizeZ;
      const edgeFade = Math.sin(zNorm * Math.PI);
      const valleyMask = smoothstep(64, 165, absX);
      const ridgeBoost = smoothstep(170, 620, absX) * 0.85;
      // Blend periodic wave with seeded fbm so chunk seams stay smooth at y = -0.18..ridge
      const wave = 0.5 + 0.5 * Math.sin(x * 0.0055 + 1.2) * Math.cos(zNorm * Math.PI * 2 + (zSeedOffset || 0) * 0.001);
      const n = fbm(x * 0.0032 + 12.3, z * 0.0032 + zOff) * edgeFade + wave * (1 - edgeFade) * 0.75;
      const n2 = fbm(x * 0.0085 - 4.2, z * 0.0085 + 9.4 + zOff * 0.5);
      let y = -0.18;
      if (valleyMask > 0.001) {
        const hVal = Math.pow(Math.max(0, n), isArid ? 1.15 : 1.35) * hillAmp * (0.30 + ridgeBoost) + (n2 - 0.5) * 14 * valleyMask * edgeFade;
        y = -0.18 + hVal * valleyMask;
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

  function makeSceneryMaterials() {
    return {
      trunk: new THREE.MeshStandardMaterial({ color: 0x5C4026, roughness: 0.94 }),
      palmTrunk: new THREE.MeshStandardMaterial({ color: 0x785A3D, roughness: 0.92 }),
      neemA: new THREE.MeshStandardMaterial({ color: 0x205E32, roughness: 0.88 }),
      neemB: new THREE.MeshStandardMaterial({ color: 0x2E7340, roughness: 0.86 }),
      palmLeaf: new THREE.MeshStandardMaterial({ color: 0x1E7D3F, roughness: 0.80 }),
      pineA: new THREE.MeshStandardMaterial({ color: 0x14452C, roughness: 0.90 }),
      pineB: new THREE.MeshStandardMaterial({ color: 0x1D5C38, roughness: 0.88 }),
      acacia: new THREE.MeshStandardMaterial({ color: 0x5C6E36, roughness: 0.92 }),
      rock: new THREE.MeshStandardMaterial({ color: 0x78716C, roughness: 0.94 }),
      wallWhite: new THREE.MeshStandardMaterial({ color: 0xD6D3CD, roughness: 0.86 }),
      wallCream: new THREE.MeshStandardMaterial({ color: 0xD4B996, roughness: 0.86 }),
      roofTile: new THREE.MeshStandardMaterial({ color: 0x9A3412, roughness: 0.82 }),
      roofBlue: new THREE.MeshStandardMaterial({ color: 0x1D4ED8, roughness: 0.72 }),
      winGlow: new THREE.MeshBasicMaterial({ color: 0xFDE68A }),
      steel: new THREE.MeshStandardMaterial({ color: 0x64748B, metalness: 0.68, roughness: 0.38 }),
      road: new THREE.MeshStandardMaterial({ color: 0x3F4650, roughness: 0.94 }),
      gateYellow: new THREE.MeshStandardMaterial({ color: 0xEAB308, roughness: 0.65 }),
      gateBlack: new THREE.MeshStandardMaterial({ color: 0x111827, roughness: 0.72 }),
      redLamp: new THREE.MeshBasicMaterial({ color: 0xEF4444 }),
      kmYellow: new THREE.MeshStandardMaterial({ color: 0xFACC15, roughness: 0.7 }),
      fieldPaddy: new THREE.MeshStandardMaterial({ color: 0x3F6A2E, roughness: 0.96 }),
      fieldMustard: new THREE.MeshStandardMaterial({ color: 0xB89B2E, roughness: 0.96 }),
      fieldSoil: new THREE.MeshStandardMaterial({ color: 0x6B523B, roughness: 0.98 }),
      fieldSand: new THREE.MeshStandardMaterial({ color: 0xC2A677, roughness: 0.98 }),
      waterTank: new THREE.MeshStandardMaterial({ color: 0x94A3B8, roughness: 0.78 })
    };
  }

  function buildOrganicTree(biome, mats, hVal) {
    const t = new THREE.Group();
    if (biome === 'COASTAL') {
      // Curved slender coconut palm with 7 arched fronds
      const h = 7.2 + (hVal % 35) * 0.1;
      const trunk = new THREE.Mesh(new THREE.CylinderGeometry(0.14, 0.28, h, 7), mats.palmTrunk);
      trunk.position.y = h / 2;
      trunk.rotation.z = ((hVal % 20) - 10) * 0.012;
      t.add(trunk);
      const topX = -Math.sin(trunk.rotation.z) * (h / 2);
      const frondGeo = new THREE.BoxGeometry(0.45, 0.08, 3.6);
      for (let f = 0; f < 7; f++) {
        const ang = (f / 7) * Math.PI * 2;
        const fr = new THREE.Mesh(frondGeo, mats.palmLeaf);
        fr.position.set(topX + Math.sin(ang) * 1.4, h - 0.1, Math.cos(ang) * 1.4);
        fr.rotation.y = ang;
        fr.rotation.x = 0.42;
        t.add(fr);
      }
    } else if (biome === 'MOUNTAIN') {
      // 3-tier Himalayan deodar pine
      const trunk = new THREE.Mesh(new THREE.CylinderGeometry(0.18, 0.30, 3.4, 6), mats.trunk);
      trunk.position.y = 1.7;
      t.add(trunk);
      [0, 1, 2].forEach(function (tier) {
        const cone = new THREE.Mesh(new THREE.ConeGeometry(2.6 - tier * 0.55, 3.6 - tier * 0.4, 7), tier % 2 === 0 ? mats.pineA : mats.pineB);
        cone.position.y = 3.6 + tier * 2.1;
        t.add(cone);
      });
    } else if (biome === 'ARID') {
      // Tall gnarled desert acacia/khejri tree with crisp multi-layer crown so trunk is always clearly visible
      const trunk = new THREE.Mesh(new THREE.CylinderGeometry(0.16, 0.30, 4.4, 7), mats.trunk);
      trunk.position.y = 2.1;
      t.add(trunk);
      const branch = new THREE.Mesh(new THREE.CylinderGeometry(0.10, 0.16, 2.2, 6), mats.trunk);
      branch.position.set(0.55, 3.6, 0.1);
      branch.rotation.z = -0.58;
      t.add(branch);
      const top = new THREE.Mesh(new THREE.CylinderGeometry(2.8, 1.5, 1.1, 8), mats.acacia);
      top.position.set(0, 4.5, 0);
      t.add(top);
      const top2 = new THREE.Mesh(new THREE.CylinderGeometry(1.7, 0.9, 0.75, 7), mats.acacia);
      top2.position.set(1.2, 4.1, 0.25);
      t.add(top2);
    } else {
      // Lush multi-cluster neem/banyan canopy
      const trunk = new THREE.Mesh(new THREE.CylinderGeometry(0.22, 0.36, 3.6, 6), mats.trunk);
      trunk.position.y = 1.8;
      t.add(trunk);
      const c1 = new THREE.Mesh(new THREE.DodecahedronGeometry(2.3, 0), mats.neemA);
      c1.position.set(0, 4.7, 0);
      t.add(c1);
      const c2 = new THREE.Mesh(new THREE.DodecahedronGeometry(1.7, 0), mats.neemB);
      c2.position.set(1.4, 4.2, 0.6);
      t.add(c2);
      const c3 = new THREE.Mesh(new THREE.DodecahedronGeometry(1.6, 0), mats.neemA);
      c3.position.set(-1.3, 4.1, -0.5);
      t.add(c3);
    }
    return t;
  }

  const SHARED_CHUNK_GEO = {
    unitPlane: new THREE.PlaneGeometry(1, 1),
    unitBox: new THREE.BoxGeometry(1, 1, 1),
    unitRock: new THREE.DodecahedronGeometry(1, 0),
    unitSphere: new THREE.SphereGeometry(0.24, 8, 8),
    waterLegs: new THREE.CylinderGeometry(1.0, 1.35, 9.0, 6),
    waterTank: new THREE.CylinderGeometry(2.5, 2.5, 3.2, 10),
    pylonBody: new THREE.CylinderGeometry(0.42, 2.2, 24, 4)
  };

  function populateSceneryChunk(chunk, chunkIdx, trainSeed, biome, mats, isNightOrDusk) {
    while (chunk.children.length > 0) {
      const old = chunk.children[0];
      chunk.remove(old);
      old.traverse(function (obj) {
        if (obj.userData && obj.userData.disposable && obj.geometry && typeof obj.geometry.dispose === 'function') {
          obj.geometry.dispose();
        }
      });
    }
    const baseHash = Math.abs((chunkIdx * 73856093) ^ (trainSeed * 19349663));
    function rnd(n) {
      return Math.abs(Math.sin(baseHash * 0.001 + n * 12.9898) * 43758.5453) % 1;
    }

    // 1. Farmland crop patchwork strips along left & right flat valley (staggered y avoids z-fighting)
    const fieldMats = biome === 'ARID'
      ? [mats.fieldSand, mats.fieldSoil]
      : (biome === 'MOUNTAIN' ? [mats.fieldPaddy, mats.fieldSoil] : [mats.fieldPaddy, mats.fieldMustard, mats.fieldSoil]);
    [-1, 1].forEach(function (side, si) {
      for (let p = 0; p < 2; p++) {
        if (rnd(10 + si * 4 + p) > 0.18) {
          const fm = fieldMats[Math.floor(rnd(20 + si * 4 + p) * fieldMats.length)];
          const fw = 36 + rnd(30 + si * 4 + p) * 32;
          const fl = 68 + rnd(40 + si * 4 + p) * 58;
          const patch = new THREE.Mesh(SHARED_CHUNK_GEO.unitPlane, fm);
          patch.scale.set(fw, fl, 1);
          patch.rotation.x = -Math.PI / 2;
          const baseLat = side < 0 ? 22 : 25;
          patch.position.set(
            side * (baseLat + fw / 2 + rnd(50 + si * 4 + p) * 8),
            -0.13 + p * 0.015,
            (p === 0 ? -52 : 52) + (rnd(60 + si * 4 + p) - 0.5) * 28
          );
          patch.receiveShadow = true;
          chunk.add(patch);
        }
      }
    });

    // 2. Organic clustered biome trees grounded cleanly on the flat valley floor (absX <= 62)
    const treeCount = biome === 'ARID' ? 9 : 16;
    for (let i = 0; i < treeCount; i++) {
      const side = rnd(100 + i) > 0.35 ? -1 : 1; // Favor backdrop side visible behind train!
      const lat = (side < 0 ? 21 : 26) + rnd(200 + i) * 36;
      const zLocal = (rnd(300 + i) - 0.5) * 204;
      const hVal = Math.floor(rnd(400 + i) * 1000);
      const tree = buildOrganicTree(biome, mats, hVal);
      tree.traverse(function (obj) {
        if (obj.geometry) {
          obj.userData = obj.userData || {};
          obj.userData.disposable = true;
        }
      });
      const sc = 0.85 + rnd(500 + i) * 0.55;
      tree.scale.set(sc, sc, sc);
      tree.position.set(side * lat, -0.14, zLocal);
      tree.rotation.y = rnd(600 + i) * Math.PI * 2;
      chunk.add(tree);
    }

    // 2b. Scattered boulders & low scrub bushes for natural ground texture & depth parallax
    const bushMat = biome === 'ARID' ? mats.acacia : mats.neemA;
    for (let b = 0; b < 12; b++) {
      const side = rnd(610 + b) > 0.4 ? -1 : 1;
      const lat = (side < 0 ? 17 : 23) + rnd(620 + b) * 34;
      const zLocal = (rnd(630 + b) - 0.5) * 210;
      const isRock = biome === 'ARID' ? (b % 2 === 0) : (b % 4 === 0);
      const sz = 0.55 + rnd(640 + b) * 0.9;
      const prop = new THREE.Mesh(
        SHARED_CHUNK_GEO.unitRock,
        isRock ? mats.rock : bushMat
      );
      prop.scale.set(1.25 * sz, (0.55 + rnd(650 + b) * 0.35) * sz, sz);
      prop.position.set(side * lat, -0.12 + sz * 0.28, zLocal);
      prop.rotation.y = rnd(660 + b) * Math.PI;
      chunk.add(prop);
    }

    // 3. Occasional Indian village house cluster + elevated water tower (~55% of chunks!)
    if (rnd(700) > 0.42) {
      const vSide = rnd(701) > 0.28 ? -1 : 1;
      const vX = vSide * (36 + rnd(702) * 18);
      const vZ = (rnd(703) - 0.5) * 110;
      const houses = 3 + Math.floor(rnd(704) * 3);
      for (let h = 0; h < houses; h++) {
        const hw = 5.0 + rnd(710 + h) * 3.8;
        const hh = 3.2 + rnd(720 + h) * 2.6;
        const hd = 5.5 + rnd(730 + h) * 3.5;
        const hMat = h % 2 === 0 ? mats.wallWhite : mats.wallCream;
        const house = new THREE.Mesh(SHARED_CHUNK_GEO.unitBox, hMat);
        house.scale.set(hw, hh, hd);
        house.position.set(vX + (h % 2 === 0 ? -4 : 5), hh / 2 - 0.14, vZ + (h - 1.5) * 9.5);
        chunk.add(house);
        const roof = new THREE.Mesh(SHARED_CHUNK_GEO.unitBox, h % 3 === 0 ? mats.roofBlue : mats.roofTile);
        roof.scale.set(hw + 0.6, 0.45, hd + 0.6);
        roof.position.set(house.position.x, hh + 0.06, house.position.z);
        chunk.add(roof);
        if (isNightOrDusk) {
          const win = new THREE.Mesh(SHARED_CHUNK_GEO.unitBox, mats.winGlow);
          win.scale.set(0.22, 0.9, 1.4);
          win.position.set(house.position.x - vSide * (hw / 2 + 0.06), hh * 0.55, house.position.z);
          chunk.add(win);
        }
      }
      // Elevated village concrete water tank
      if (rnd(750) > 0.35) {
        const legs = new THREE.Mesh(SHARED_CHUNK_GEO.waterLegs, mats.steel);
        legs.position.set(vX + vSide * 11, 4.35, vZ);
        chunk.add(legs);
        const tank = new THREE.Mesh(SHARED_CHUNK_GEO.waterTank, mats.waterTank);
        tank.position.set(vX + vSide * 11, 9.75, vZ);
        chunk.add(tank);
      }
    }

    // 4. High-voltage steel transmission pylon every ~2 chunks on flat valley shoulder
    if (Math.abs(chunkIdx) % 2 === 1) {
      const pSide = -1;
      const px = pSide * (46 + rnd(801) * 14);
      const pylon = new THREE.Group();
      const body = new THREE.Mesh(SHARED_CHUNK_GEO.pylonBody, mats.steel);
      body.position.y = 12;
      pylon.add(body);
      [17, 21.5].forEach(function (ay) {
        const arm = new THREE.Mesh(SHARED_CHUNK_GEO.unitBox, mats.steel);
        arm.scale.set(10.5, 0.32, 0.32);
        arm.position.y = ay;
        pylon.add(arm);
      });
      pylon.position.set(px, -0.14, (rnd(802) - 0.5) * 60);
      chunk.add(pylon);
    }

    // 5. Indian Railways Level-Crossing Gate (~every 6 chunks, raised above yard bed to prevent z-fighting!)
    if (Math.abs(chunkIdx) % 6 === 3) {
      const road = new THREE.Mesh(SHARED_CHUNK_GEO.unitPlane, mats.road);
      road.scale.set(160, 6.4, 1);
      road.rotation.x = -Math.PI / 2;
      road.position.set(0, 0.035, 0);
      chunk.add(road);
      // Dashed white center markings outside the rails
      for (let rx = -72; rx <= 72; rx += 9) {
        if (rx > -16 && rx < 24) continue;
        const dash = new THREE.Mesh(SHARED_CHUNK_GEO.unitPlane, mats.wallWhite);
        dash.scale.set(4.2, 0.24, 1);
        dash.rotation.x = -Math.PI / 2;
        dash.position.set(rx, 0.055, 0);
        chunk.add(dash);
      }
      [-16.2, 24.8].forEach(function (gx, gi) {
        const cabin = new THREE.Mesh(SHARED_CHUNK_GEO.unitBox, mats.wallCream);
        cabin.scale.set(3.2, 3.0, 3.2);
        cabin.position.set(gx + (gi === 0 ? -3.0 : 3.0), 1.4, -5.4);
        chunk.add(cabin);
        const roof = new THREE.Mesh(SHARED_CHUNK_GEO.unitBox, mats.roofTile);
        roof.scale.set(3.8, 0.35, 3.8);
        roof.position.set(cabin.position.x, 3.0, -5.4);
        chunk.add(roof);
        const boom = new THREE.Mesh(SHARED_CHUNK_GEO.unitBox, mats.gateYellow);
        boom.scale.set(0.18, 0.18, 7.6);
        boom.position.set(gx, 1.15, 0);
        chunk.add(boom);
        const lamp = new THREE.Mesh(SHARED_CHUNK_GEO.unitSphere, mats.redLamp);
        lamp.position.set(gx, 1.9, 3.2);
        chunk.add(lamp);
      });
    }

    // 6. Yellow Whistle (W/L) & Kilometer marker posts right along embankment edge
    const kmPost = new THREE.Mesh(SHARED_CHUNK_GEO.unitBox, mats.kmYellow);
    kmPost.scale.set(0.32, 1.35, 0.14);
    kmPost.position.set(chunkIdx % 2 === 0 ? 3.2 : -3.2, 0.65, -45 + rnd(900) * 90);
    chunk.add(kmPost);

    // 7. Distant warm town light clusters on horizon foothills at dusk/night
    if (isNightOrDusk && rnd(950) > 0.28) {
      const lSide = rnd(951) > 0.35 ? -1 : 1;
      for (let d = 0; d < 8; d++) {
        const dot = new THREE.Mesh(SHARED_CHUNK_GEO.unitBox, mats.winGlow);
        dot.scale.set(1.15, 0.85, 1.15);
        dot.position.set(lSide * (120 + rnd(960 + d) * 140), 2 + rnd(970 + d) * 11, (rnd(980 + d) - 0.5) * 185);
        chunk.add(dot);
      }
    }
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
    scene.fog = new THREE.FogExp2(0x4E5874, 0.00145);

    const camera = new THREE.PerspectiveCamera(46, 1, 0.35, 2200);

    // Sky Dome + Twinkling Stars
    const skyMat = makeSkyShaderMaterial();
    const skyDome = new THREE.Mesh(new THREE.SphereGeometry(1800, 28, 20), skyMat);
    scene.add(skyDome);
    const stars = createStarField();
    scene.add(stars);

    // Lighting rig
    const ambient = new THREE.AmbientLight(0xFFFFFF, 0.56);
    scene.add(ambient);
    const hemi = new THREE.HemisphereLight(0x94AEE0, 0x363E4B, 1.05);
    scene.add(hemi);
    const sun = new THREE.DirectionalLight(0xE2E8F0, 1.95);
    sun.position.set(-48, 52, 80);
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

    const headPoint = new THREE.PointLight(0xFEF3C7, 1.3, 95, 0);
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
        const cBot = modeKey === 'NIGHT' ? 0x0F172A : (modeKey === 'SUNSET' ? 0x64748B : 0xBFDBFE);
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

    // Two seamlessly scrolling biome terrain chunks (960 m each = moving ridges & valleys!)
    const TERRAIN_LEN = 960;
    let currentBiome = 'COASTAL';
    let terrainChunks = [
      buildValleyTerrain(currentBiome, 0),
      buildValleyTerrain(currentBiome, 960)
    ];
    terrainChunks[0].position.z = 0;
    terrainChunks[1].position.z = TERRAIN_LEN;
    scene.add(terrainChunks[0]);
    scene.add(terrainChunks[1]);

    const texLib = global.Rail3DTextures;
    const trackWorld = buildTrackPool(texLib);
    scene.add(trackWorld.group);

    const stationGroup = buildCinemaPlatformPair(texLib);
    stationGroup.position.set(0, 0, -4);
    scene.add(stationGroup);

    const bridgeGroup = buildBridgeOverlay();
    scene.add(bridgeGroup);

    const distantTrain = createDistantValleyTrain();
    distantTrain.position.set(-220, 11, -700);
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
    let oncomingZ = 360;
    let oncomingCounter = 0;
    const ONCOMING_RAKES = ['RAJDHANI_LHB', 'EXPRESS_LHB', 'VANDE_BHARAT', 'SHATABDI_LHB', 'FREIGHT'];

    // 6 rolling non-repeating procedural scenery chunks (220 m each = 1320 m visible span!)
    const CHUNK_LEN = 220;
    const CHUNK_COUNT = 6;
    const sceneryMats = makeSceneryMaterials();
    const sceneryChunks = [];
    let lastTrainSeed = 101;
    let lastSceneryNightFlag = true;
    for (let i = 0; i < CHUNK_COUNT; i++) {
      const ch = new THREE.Group();
      const idx = i - 2;
      ch.position.z = idx * CHUNK_LEN;
      ch.userData = { chunkIdx: idx };
      populateSceneryChunk(ch, idx, lastTrainSeed, currentBiome, sceneryMats, true);
      scene.add(ch);
      sceneryChunks.push(ch);
    }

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
    let curPos = new THREE.Vector3(27.0, 6.4, -32.0);
    let curLook = new THREE.Vector3(-1.5, 2.2, -10.5);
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
    let activeTrainId = '';
    let initialStationGreeted = false;
    let distantZ = -900;
    let frameSkipMs = 0;
    let nextChunkSpawnIdx = CHUNK_COUNT - 2;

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

    const activePointers = new Map();

    function onPtrDown(ev) {
      activePointers.set(ev.pointerId, { x: ev.clientX, y: ev.clientY });
      if (canvas.setPointerCapture) {
        try { canvas.setPointerCapture(ev.pointerId); } catch (_) {}
      }
      if (dragResumeTimer) { clearTimeout(dragResumeTimer); dragResumeTimer = null; }
      isDragging = true;
      if (activePointers.size === 2) {
        const pts = Array.from(activePointers.values());
        pinchStartDist = Math.hypot(pts[0].x - pts[1].x, pts[0].y - pts[1].y);
        pinchStartZoom = userZoomScale;
      } else {
        lastPtr = { x: ev.clientX, y: ev.clientY };
      }
    }

    function onPtrMove(ev) {
      if (!activePointers.has(ev.pointerId)) return;
      activePointers.set(ev.pointerId, { x: ev.clientX, y: ev.clientY });
      if (activePointers.size === 2 && pinchStartDist > 10) {
        const pts = Array.from(activePointers.values());
        const dist = Math.hypot(pts[0].x - pts[1].x, pts[0].y - pts[1].y);
        userZoomScale = clamp(pinchStartZoom * (pinchStartDist / Math.max(10, dist)), 0.45, 2.6);
        return;
      }
      if (activePointers.size === 1) {
        const dx = ev.clientX - lastPtr.x;
        const dy = ev.clientY - lastPtr.y;
        lastPtr = { x: ev.clientX, y: ev.clientY };
        userYawOffset += dx * 0.0065;
        userPitchOffset = clamp(userPitchOffset + dy * 0.0045, -0.35, 0.72);
      }
    }

    function onPtrUp(ev) {
      activePointers.delete(ev.pointerId);
      if (canvas.releasePointerCapture) {
        try { canvas.releasePointerCapture(ev.pointerId); } catch (_) {}
      }
      if (activePointers.size === 1) {
        const remaining = Array.from(activePointers.values())[0];
        lastPtr = { x: remaining.x, y: remaining.y };
        pinchStartDist = 0;
      } else if (activePointers.size === 0) {
        pinchStartDist = 0;
        if (isDragging) scheduleResume();
      }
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
        skyMat.uniforms.uSunSize.value = 0.99982;
        skyMat.uniforms.uHaloStrength.value = 0.36;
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
        skyMat.uniforms.uTopColor.value.setHex(0x0B1022);
        skyMat.uniforms.uMidColor.value.setHex(0x1E2A4A);
        skyMat.uniforms.uHorizonColor.value.setHex(0x33415F);
        skyMat.uniforms.uSunDir.value.set(-0.62, 0.28, 0.73).normalize();
        skyMat.uniforms.uSunColor.value.setHex(0xE2E8F0);
        skyMat.uniforms.uSunSize.value = 0.99982;
        skyMat.uniforms.uHaloStrength.value = 0.30;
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
          desiredPos = new THREE.Vector3(18.5, 5.2, 26.0);
          desiredLook = new THREE.Vector3(-2.5, 2.2, -10.0);
        }
      } else if (camMode === 'WINDOW') {
        const s = windowSide === 'RIGHT' ? 1 : -1;
        desiredPos = new THREE.Vector3(s * 1.95, 2.75, -18.0);
        desiredLook = new THREE.Vector3(s * 55.0, 3.2, 6.0);
      } else if (camMode === 'TRACKSIDE') {
        desiredPos = new THREE.Vector3(28.5, 5.8, 12.0);
        desiredLook = new THREE.Vector3(-3.0, 2.2, -14.0);
      } else if (camMode === 'DRONE') {
        desiredPos = new THREE.Vector3(38.0, 22.0, -40.0);
        desiredLook = new THREE.Vector3(-2.0, 2.0, -8.0);
      } else {
        desiredPos = new THREE.Vector3(23.5, 7.4, -40.0);
        desiredLook = new THREE.Vector3(-3.5, 2.4, -6.0);
      }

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

    function rebuildAllChunks(biome, nightFlag) {
      for (let i = 0; i < sceneryChunks.length; i++) {
        populateSceneryChunk(sceneryChunks[i], sceneryChunks[i].userData.chunkIdx, lastTrainSeed, biome, sceneryMats, nightFlag);
      }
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
      const isNightOrDusk = modeKey !== 'DAY';
      applyLighting(modeKey, state.fogDensity || 0);

      // Reset station greeting & unique scenery seed per train
      const trainId = String(state.trainNumber || 'REPLAY');
      if (trainId !== activeTrainId) {
        activeTrainId = trainId;
        lastTrainSeed = parseInt(trainId.replace(/\D/g, ''), 10) || 307;
        scrollZ = 0;
        initialStationGreeted = false;
        stationGroup.position.z = -4;
        stationGroup.visible = true;
        rebuildAllChunks(currentBiome, isNightOrDusk);
      }

      // Rebuild scrolling biome ridges & scenery when train enters a new region (e.g. Plains -> Rajasthan Arid!)
      const nextBiome = state.biome || 'COASTAL';
      const biomeChanged = nextBiome !== currentBiome;
      if (biomeChanged) {
        currentBiome = nextBiome;
        terrainChunks.forEach(function (tm, idx) {
          const oldZ = tm.position.z;
          scene.remove(tm);
          if (tm.geometry) tm.geometry.dispose();
          if (tm.material) tm.material.dispose();
          const rebuilt = buildValleyTerrain(currentBiome, idx * TERRAIN_LEN + lastTrainSeed);
          rebuilt.position.z = oldZ;
          terrainChunks[idx] = rebuilt;
          scene.add(rebuilt);
        });
        rebuildAllChunks(currentBiome, isNightOrDusk);
      } else if (isNightOrDusk !== lastSceneryNightFlag) {
        lastSceneryNightFlag = isNightOrDusk;
        rebuildAllChunks(currentBiome, isNightOrDusk);
      }
      lastSceneryNightFlag = isNightOrDusk;

      // Build/rebuild hero rake when train type or lighting texture changes
      const rakeKey = (state.rakeType || 'EXPRESS_LHB') + '|' + (state.variantKey || 'def') + '|' + modeKey;
      if (rakeKey !== builtTrainKey && typeof rakeBuilderFn === 'function') {
        builtTrainKey = rakeKey;
        mainCoachMeshes = rakeBuilderFn(trainGroup, state.rakeType || 'EXPRESS_LHB', state.variantKey || 'def', 9);
        for (let i = 0; i < mainCoachMeshes.length; i++) {
          const car = mainCoachMeshes[i];
          const pitch = (car.userData && car.userData.pitch) || 23.0;
          car.position.set(0, 0.268, -i * pitch);
          car.rotation.set(0, 0, 0);
        }
      }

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
      const moveZ = speedMps * dtSec;
      scrollZ += moveZ;
      wheelSpin += moveZ / 0.455;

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

      // Scroll dual valley & mountain terrain chunks seamlessly past the train!
      for (let i = 0; i < terrainChunks.length; i++) {
        const tm = terrainChunks[i];
        tm.position.z -= moveZ;
        if (tm.position.z < -TERRAIN_LEN) {
          tm.position.z += TERRAIN_LEN * 2;
        }
      }

      // Scroll sleeper bands seamlessly
      const halfTotal = trackWorld.totalLen / 2;
      for (let i = 0; i < trackWorld.sleeperBands.length; i++) {
        const b = trackWorld.sleeperBands[i];
        b.position.z -= moveZ;
        if (b.position.z < -halfTotal) b.position.z += trackWorld.totalLen;
      }

      // Scroll lattice OHE masts + sagged catenary
      const oheHalf = trackWorld.oheTotal / 2;
      for (let i = 0; i < trackWorld.oheMasts.length; i++) {
        const m = trackWorld.oheMasts[i];
        m.position.z -= moveZ;
        if (m.position.z < -oheHalf) m.position.z += trackWorld.oheTotal;
      }

      // Scroll signals
      for (let i = 0; i < trackWorld.sigPosts.length; i++) {
        const sg = trackWorld.sigPosts[i];
        sg.position.z -= moveZ;
        if (sg.position.z < -300) sg.position.z += 880;
      }

      // Scroll 6 non-repeating procedural Indian scenery chunks (new index = new village/fields/trees/crossing!)
      for (let i = 0; i < sceneryChunks.length; i++) {
        const ch = sceneryChunks[i];
        ch.position.z -= moveZ;
        if (ch.position.z < -CHUNK_LEN * 2.5) {
          ch.position.z += CHUNK_LEN * CHUNK_COUNT;
          nextChunkSpawnIdx += 1;
          ch.userData.chunkIdx = nextChunkSpawnIdx;
          populateSceneryChunk(ch, nextChunkSpawnIdx, lastTrainSeed, currentBiome, sceneryMats, isNightOrDusk);
        }
      }

      // Show station ONLY during initial departure welcome, near a real station, or while halted (NO 15s loop!)
      const hasRealStation = Boolean(state.nearStationCode);
      const isHalted = speedMps < 2.0;
      if (hasRealStation) {
        stationGroup.visible = true;
        if (stationGroup.userData.stationCode !== state.nearStationCode && texLib && texLib.getStationBoardTexture) {
          stationGroup.userData.stationCode = state.nearStationCode;
          stationGroup.userData.boardFaceMat.map = texLib.getStationBoardTexture(state.nearStationCode, state.nearStationName || state.nearStationCode);
          stationGroup.userData.boardFaceMat.needsUpdate = true;
        }
        if (speedMps < 4) {
          stationGroup.position.z = -4;
        } else {
          stationGroup.position.z -= moveZ;
          if (stationGroup.position.z < -260) stationGroup.position.z = 480;
        }
      } else if (!initialStationGreeted || isHalted) {
        stationGroup.visible = true;
        if (speedMps >= 4) {
          stationGroup.position.z -= moveZ;
          if (stationGroup.position.z < -260) {
            initialStationGreeted = true;
            stationGroup.visible = false;
          }
        }
      } else {
        stationGroup.visible = false;
      }

      // Bridge overlay on waterways
      bridgeGroup.visible = Boolean(state.overWater);

      // Rare distant valley express gliding peacefully across a long 1800 m horizon cycle
      distantZ += dtSec * 12.0;
      if (distantZ > 900) distantZ = -900;
      distantTrain.position.z = distantZ;
      distantTrain.visible = Math.abs(distantZ) < 520;

      // Oncoming crossing train on +5.4 m parallel track (cycled rake liveries for variety!)
      if (state.hasCrossing) {
        const chosenRake = state.crossingRakeType || ONCOMING_RAKES[oncomingCounter % ONCOMING_RAKES.length];
        const oncKey = chosenRake + '|' + modeKey;
        if (oncKey !== builtOncomingKey && typeof rakeBuilderFn === 'function') {
          builtOncomingKey = oncKey;
          oncomingMeshes = rakeBuilderFn(oncomingGroup, chosenRake, 'def', 6);
          for (let i = 0; i < oncomingMeshes.length; i++) {
            oncomingMeshes[i].position.set(0, 0.268, i * 23.0);
            oncomingMeshes[i].rotation.y = Math.PI;
          }
          oncomingZ = 320;
        }
        oncomingGroup.visible = true;
        oncomingZ -= (speedMps + 28) * dtSec;
        if (oncomingZ < -260) {
          oncomingCounter++;
          builtOncomingKey = '';
          oncomingZ = 480;
        }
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
