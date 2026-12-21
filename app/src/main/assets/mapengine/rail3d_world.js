/**
 * RailRadar v2.0 — 3D Corridor Infrastructure, Biomes, Oncoming Crossings, Weather FX & WebAudio Soundscape.
 * Works purely inside MapLibre's shared WebGL2 Three.js scene with zero external binary asset fetches.
 */
(function (global) {
  'use strict';

  // --- Deterministic pseudo-random helper for stable foliage placement ---
  function seededRand(seed) {
    let s = Math.abs(Math.floor(seed)) || 1;
    return function () {
      s = (s * 16807) % 2147483647;
      return (s - 1) / 2147483646;
    };
  }

  // --- Trackbed, Sleepers, Steel Rails & Multi-Track Yard Builder ---
  function buildTrackAndOheGroup() {
    const group = new THREE.Group();
    const ballastTex = global.Rail3DTextures ? global.Rail3DTextures.getBallastTexture() : null;
    if (ballastTex) {
      ballastTex.wrapS = THREE.RepeatWrapping;
      ballastTex.wrapT = THREE.RepeatWrapping;
      ballastTex.repeat.set(1, 3);
    }

    const ballastMat = new THREE.MeshStandardMaterial({
      color: 0x78716C,
      map: ballastTex || null,
      roughness: 0.95,
      metalness: 0.05
    });
    const sleeperMat = new THREE.MeshStandardMaterial({ color: 0x44403C, roughness: 0.88 });
    const railMat = new THREE.MeshStandardMaterial({ color: 0xE2E8F0, metalness: 0.85, roughness: 0.22 });
    const poleMat = new THREE.MeshStandardMaterial({ color: 0x94A3B8, metalness: 0.65, roughness: 0.35 });
    const wireMat = new THREE.MeshBasicMaterial({ color: 0xCBD5E1, transparent: true, opacity: 0.72 });

    // Pre-allocate reusable segment pool along the active polyline (~600 m total, 20 m segments)
    const SEG_COUNT = 30;
    const SEG_LEN = 20.0;
    const trackSegments = [];
    for (let i = 0; i < SEG_COUNT; i++) {
      const seg = new THREE.Group();

      // Gravel ballast trapezoidal bed
      const ballast = new THREE.Mesh(new THREE.BoxGeometry(5.6, 0.22, SEG_LEN + 0.5), ballastMat);
      ballast.position.y = -0.06;
      seg.add(ballast);

      // Sleepers (concrete ties)
      for (let s = -8; s <= 8; s += 2.0) {
        const tie = new THREE.Mesh(new THREE.BoxGeometry(2.7, 0.12, 0.28), sleeperMat);
        tie.position.set(0, 0.09, s);
        seg.add(tie);
      }

      // Dual broad-gauge gleaming steel rails (1.676 m Indian gauge)
      const railGeo = new THREE.BoxGeometry(0.11, 0.16, SEG_LEN + 0.5);
      const railL = new THREE.Mesh(railGeo, railMat);
      railL.position.set(-0.84, 0.19, 0);
      seg.add(railL);
      const railR = new THREE.Mesh(railGeo, railMat);
      railR.position.set(0.84, 0.19, 0);
      seg.add(railR);

      seg.userData = { index: i };
      group.add(seg);
      trackSegments.push(seg);
    }

    // Yard parallel tracks pool (up to 3 extra tracks near major stations/junctions)
    const yardSegments = [];
    const YARD_OFFSETS = [-5.4, 5.4, 10.8];
    for (let k = 0; k < YARD_OFFSETS.length; k++) {
      const lane = [];
      for (let i = 0; i < 16; i++) {
        const seg = new THREE.Group();
        const bed = new THREE.Mesh(new THREE.BoxGeometry(4.4, 0.18, SEG_LEN + 0.4), ballastMat);
        bed.position.y = -0.07;
        seg.add(bed);
        const railGeo = new THREE.BoxGeometry(0.10, 0.14, SEG_LEN + 0.4);
        const rL = new THREE.Mesh(railGeo, railMat);
        rL.position.set(-0.84, 0.16, 0);
        seg.add(rL);
        const rR = new THREE.Mesh(railGeo, railMat);
        rR.position.set(0.84, 0.16, 0);
        seg.add(rR);
        seg.userData = { lateralOffset: YARD_OFFSETS[k], segIndex: i };
        seg.visible = false;
        group.add(seg);
        lane.push(seg);
      }
      yardSegments.push(lane);
    }

    // 25 kV AC OHE masts, cantilever arms, insulators & catenary wires (every 48 m)
    const OHE_COUNT = 13;
    const oheMasts = [];
    for (let i = 0; i < OHE_COUNT; i++) {
      const mast = new THREE.Group();
      const side = (i % 2 === 0) ? 1 : -1;
      const pole = new THREE.Mesh(new THREE.BoxGeometry(0.24, 7.6, 0.24), poleMat);
      pole.position.set(side * 3.1, 3.8, 0);
      mast.add(pole);

      const arm = new THREE.Mesh(new THREE.BoxGeometry(3.4, 0.14, 0.14), poleMat);
      arm.position.set(side * 1.45, 5.75, 0);
      mast.add(arm);

      const diag = new THREE.Mesh(new THREE.BoxGeometry(2.8, 0.08, 0.08), poleMat);
      diag.position.set(side * 1.85, 6.4, 0);
      diag.rotation.z = side * 0.42;
      mast.add(diag);

      const ins = new THREE.Mesh(new THREE.CylinderGeometry(0.11, 0.11, 0.55, 6), new THREE.MeshStandardMaterial({ color: 0x334155 }));
      ins.rotation.z = Math.PI / 2;
      ins.position.set(side * 2.55, 5.75, 0);
      mast.add(ins);

      // Contact & catenary wires spanning forward 48 m
      const contact = new THREE.Mesh(new THREE.BoxGeometry(0.05, 0.05, 48.0), wireMat);
      contact.position.set(0, 5.25, 24.0);
      mast.add(contact);

      const catenary = new THREE.Mesh(new THREE.BoxGeometry(0.04, 0.04, 48.0), wireMat);
      catenary.position.set(0, 6.25, 24.0);
      mast.add(catenary);

      group.add(mast);
      oheMasts.push(mast);
    }

    // 3D Station building + platform canopy + yellow-black board (shown within 400 m of station)
    const stationGroup = new THREE.Group();
    const platMat = new THREE.MeshStandardMaterial({ color: 0x64748B, roughness: 0.85 });
    const canopyMat = new THREE.MeshStandardMaterial({ color: 0x1E293B, metalness: 0.5, roughness: 0.4 });
    const wallMat = new THREE.MeshStandardMaterial({ color: 0xE2E8F0, roughness: 0.72 });
    const warmWinMat = new THREE.MeshBasicMaterial({ color: 0xFDE68A });

    const platform = new THREE.Mesh(new THREE.BoxGeometry(6.5, 1.05, 140), platMat);
    platform.position.set(-5.8, 0.52, 0);
    stationGroup.add(platform);

    const canopy = new THREE.Mesh(new THREE.BoxGeometry(6.2, 0.25, 96), canopyMat);
    canopy.position.set(-5.8, 4.4, 0);
    stationGroup.add(canopy);

    for (let pz = -42; pz <= 42; pz += 14) {
      const col = new THREE.Mesh(new THREE.BoxGeometry(0.22, 3.6, 0.22), poleMat);
      col.position.set(-5.8, 2.6, pz);
      stationGroup.add(col);
    }

    // Warm-lit multi-story Indian Railways station building
    const bldg = new THREE.Mesh(new THREE.BoxGeometry(9.0, 9.5, 42), wallMat);
    bldg.position.set(-13.8, 4.75, 0);
    stationGroup.add(bldg);
    const roofTrim = new THREE.Mesh(new THREE.BoxGeometry(9.8, 0.8, 43.2), new THREE.MeshStandardMaterial({ color: 0xB45309 }));
    roofTrim.position.set(-13.8, 9.6, 0);
    stationGroup.add(roofTrim);

    for (let wz = -15; wz <= 15; wz += 6) {
      const w1 = new THREE.Mesh(new THREE.BoxGeometry(0.25, 2.0, 3.2), warmWinMat);
      w1.position.set(-9.25, 3.2, wz);
      stationGroup.add(w1);
      const w2 = new THREE.Mesh(new THREE.BoxGeometry(0.25, 1.8, 2.8), warmWinMat);
      w2.position.set(-9.25, 6.8, wz);
      stationGroup.add(w2);
    }

    const boardMesh = new THREE.Mesh(
      new THREE.BoxGeometry(0.25, 1.6, 5.8),
      new THREE.MeshBasicMaterial({ color: 0xFACC15 })
    );
    boardMesh.position.set(-3.4, 2.75, 36);
    stationGroup.add(boardMesh);
    stationGroup.visible = false;
    group.add(stationGroup);

    // Biome Foliage Pool (24 corridor-matched trees flanking the right-of-way)
    const foliageGroup = new THREE.Group();
    const trunkMat = new THREE.MeshStandardMaterial({ color: 0x78350F, roughness: 0.92 });
    const leafMatPlains = new THREE.MeshStandardMaterial({ color: 0x166534, roughness: 0.85 });
    const leafMatPalm = new THREE.MeshStandardMaterial({ color: 0x15803D, roughness: 0.80 });
    const leafMatPine = new THREE.MeshStandardMaterial({ color: 0x14532D, roughness: 0.90 });
    const trees = [];
    for (let i = 0; i < 24; i++) {
      const t = new THREE.Group();
      const trunk = new THREE.Mesh(new THREE.CylinderGeometry(0.22, 0.34, 4.8, 6), trunkMat);
      trunk.position.y = 2.4;
      t.add(trunk);

      const canopyPlains = new THREE.Mesh(new THREE.DodecahedronGeometry(2.6, 0), leafMatPlains);
      canopyPlains.position.y = 5.4;
      canopyPlains.name = 'plains';
      t.add(canopyPlains);

      const canopyPalm = new THREE.Mesh(new THREE.ConeGeometry(2.9, 1.6, 6), leafMatPalm);
      canopyPalm.position.y = 5.6;
      canopyPalm.name = 'palm';
      canopyPalm.visible = false;
      t.add(canopyPalm);

      const canopyPine = new THREE.Mesh(new THREE.ConeGeometry(2.1, 6.2, 6), leafMatPine);
      canopyPine.position.y = 5.2;
      canopyPine.name = 'pine';
      canopyPine.visible = false;
      t.add(canopyPine);

      t.userData = { index: i };
      foliageGroup.add(t);
      trees.push(t);
    }
    group.add(foliageGroup);

    // Monsoon Rain Streaks Particle Pool
    const RAIN_COUNT = 220;
    const rainPositions = new Float32Array(RAIN_COUNT * 3);
    const rr = seededRand(99);
    for (let i = 0; i < RAIN_COUNT; i++) {
      rainPositions[i * 3] = (rr() - 0.5) * 90;
      rainPositions[i * 3 + 1] = rr() * 38;
      rainPositions[i * 3 + 2] = (rr() - 0.5) * 110;
    }
    const rainGeo = new THREE.BufferGeometry();
    rainGeo.setAttribute('position', new THREE.BufferAttribute(rainPositions, 3));
    const rainMat = new THREE.PointsMaterial({
      color: 0xBAE6FD,
      size: 0.75,
      transparent: true,
      opacity: 0.68
    });
    const rainPoints = new THREE.Points(rainGeo, rainMat);
    rainPoints.visible = false;
    group.add(rainPoints);

    return {
      group: group,
      trackSegments: trackSegments,
      yardSegments: yardSegments,
      oheMasts: oheMasts,
      stationGroup: stationGroup,
      boardMesh: boardMesh,
      trees: trees,
      rainPoints: rainPoints,
      currentStationCode: null
    };
  }

  function applyBiomeToTree(tree, biome) {
    const p = tree.getObjectByName('plains');
    const c = tree.getObjectByName('palm');
    const m = tree.getObjectByName('pine');
    if (p) p.visible = biome === 'PLAINS';
    if (c) c.visible = biome === 'COASTAL';
    if (m) m.visible = biome === 'MOUNTAIN';
  }

  // --- Synthesized WebAudio Indian Railways Soundscape ---
  const RailAudioEngine = {
    ctx: null,
    masterGain: null,
    muted: false,
    enabled: false,
    lastClackMs: 0,
    lastHornMs: 0,
    lastBridgeMs: 0,
    clackPhase: 0,

    ensureContext: function () {
      try {
        if (!this.ctx) {
          const AC = window.AudioContext || window.webkitAudioContext;
          if (!AC) return false;
          this.ctx = new AC();
          this.masterGain = this.ctx.createGain();
          this.masterGain.gain.value = this.muted ? 0.0 : 0.36;
          this.masterGain.connect(this.ctx.destination);
        }
        if (this.ctx.state === 'suspended') {
          this.ctx.resume().catch(function () {});
        }
        return true;
      } catch (e) {
        return false;
      }
    },

    setMuted: function (muteFlag) {
      this.muted = Boolean(muteFlag);
      if (this.masterGain && this.ctx) {
        this.masterGain.gain.setTargetAtTime(this.muted ? 0.0 : 0.36, this.ctx.currentTime, 0.06);
      }
    },

    start: function () {
      this.enabled = true;
      if (!this.muted) this.ensureContext();
    },

    stop: function () {
      this.enabled = false;
      if (this.masterGain && this.ctx) {
        this.masterGain.gain.setTargetAtTime(0.0, this.ctx.currentTime, 0.08);
      }
    },

    playClack: function (intensity) {
      if (!this.ctx || !this.masterGain || this.muted || this.ctx.state !== 'running') return;
      const now = this.ctx.currentTime;
      const osc = this.ctx.createOscillator();
      const gain = this.ctx.createGain();
      osc.type = 'triangle';
      const base = this.clackPhase % 2 === 0 ? 115 : 92;
      osc.frequency.setValueAtTime(base, now);
      osc.frequency.exponentialRampToValueAtTime(42, now + 0.048);
      gain.gain.setValueAtTime(0.18 * intensity, now);
      gain.gain.exponentialRampToValueAtTime(0.001, now + 0.055);
      osc.connect(gain);
      gain.connect(this.masterGain);
      osc.start(now);
      osc.stop(now + 0.06);
      this.clackPhase = (this.clackPhase + 1) % 4;
    },

    playBridgeRumble: function () {
      if (!this.ctx || !this.masterGain || this.muted || this.ctx.state !== 'running') return;
      const now = this.ctx.currentTime;
      const osc = this.ctx.createOscillator();
      const gain = this.ctx.createGain();
      osc.type = 'sawtooth';
      osc.frequency.setValueAtTime(64, now);
      gain.gain.setValueAtTime(0.045, now);
      gain.gain.exponentialRampToValueAtTime(0.001, now + 0.28);
      osc.connect(gain);
      gain.connect(this.masterGain);
      osc.start(now);
      osc.stop(now + 0.3);
    },

    playDualToneHorn: function (isDiesel) {
      if (!this.ensureContext() || this.muted || !this.enabled || this.ctx.state !== 'running') return false;
      const nowMs = Date.now();
      if (nowMs - this.lastHornMs < 6500) return false;
      this.lastHornMs = nowMs;

      const now = this.ctx.currentTime;
      // Authentic WAP-7 (C#+E# bright dual-tone) vs WDP-4D (deeper F#+A# EMD horn)
      const freqs = isDiesel ? [185, 233] : [311, 392];
      freqs.forEach(function (hz) {
        const osc = RailAudioEngine.ctx.createOscillator();
        const filter = RailAudioEngine.ctx.createBiquadFilter();
        const gain = RailAudioEngine.ctx.createGain();
        osc.type = isDiesel ? 'sawtooth' : 'square';
        osc.frequency.setValueAtTime(hz, now);
        filter.type = 'lowpass';
        filter.frequency.setValueAtTime(isDiesel ? 640 : 1050, now);
        gain.gain.setValueAtTime(0.001, now);
        gain.gain.linearRampToValueAtTime(0.095, now + 0.14);
        gain.gain.setValueAtTime(0.09, now + 0.85);
        gain.gain.exponentialRampToValueAtTime(0.001, now + 1.35);
        osc.connect(filter);
        filter.connect(gain);
        gain.connect(RailAudioEngine.masterGain);
        osc.start(now);
        osc.stop(now + 1.4);
      });
      return true;
    },

    tick: function (speedKmh, isOverWater) {
      if (!this.enabled || this.muted || !this.ctx || this.ctx.state !== 'running') return;
      if (speedKmh < 8) return;
      const nowMs = Date.now();
      // Speed-synced LHB joint rhythm: 13 m rail interval => shorter interval at high speed
      const cadenceMs = Math.max(185, Math.min(760, Math.round(16500 / Math.max(18, speedKmh))));
      if (nowMs - this.lastClackMs >= cadenceMs) {
        this.lastClackMs = nowMs;
        this.playClack(Math.min(1.0, 0.35 + speedKmh / 140));
      }
      if (isOverWater && nowMs - this.lastBridgeMs >= 360) {
        this.lastBridgeMs = nowMs;
        this.playBridgeRumble();
      }
    }
  };

  global.Rail3DWorld = {
    buildTrackAndOheGroup: buildTrackAndOheGroup,
    applyBiomeToTree: applyBiomeToTree,
    seededRand: seededRand
  };
  global.RailAudioEngine = RailAudioEngine;
})(window);
