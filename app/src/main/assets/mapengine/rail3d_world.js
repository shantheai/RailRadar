/**
 * RailRadar v3.0 — High-Craft 3D Corridor Infrastructure, Trapezoidal Ballast,
 * I-Profile Rails, Sagged 25 kV OHE + Droppers, Color-Light Signals,
 * Steel Truss Bridges + Animated River Water, FOB Stations, Multi-Tier Biomes,
 * Streak Monsoon Rain & Enhanced WebAudio Soundscape.
 */
(function (global) {
  'use strict';

  function seededRand(seed) {
    let s = Math.abs(Math.floor(seed)) || 1;
    return function () {
      s = (s * 16807) % 2147483647;
      return (s - 1) / 2147483646;
    };
  }

  // Creates a trapezoidal ballast embankment profile extruded along Z
  function createTrapezoidGeo(topW, botW, height, length) {
    const shape = new THREE.Shape();
    shape.moveTo(-botW / 2, 0);
    shape.lineTo(botW / 2, 0);
    shape.lineTo(topW / 2, height);
    shape.lineTo(-topW / 2, height);
    shape.closePath();
    const geo = new THREE.ExtrudeGeometry(shape, { depth: length, bevelEnabled: false, steps: 1 });
    geo.translate(0, 0, -length / 2);
    return geo;
  }

  function buildTrackAndOheGroup() {
    const group = new THREE.Group();
    const texLib = global.Rail3DTextures;
    const ballastTex = texLib ? texLib.getBallastTexture() : null;
    if (ballastTex) {
      ballastTex.wrapS = THREE.RepeatWrapping;
      ballastTex.wrapT = THREE.RepeatWrapping;
      ballastTex.repeat.set(0.18, 0.14);
    }
    const groundTex = texLib ? texLib.getCorridorGroundTexture() : null;
    if (groundTex) {
      groundTex.wrapS = THREE.RepeatWrapping;
      groundTex.wrapT = THREE.RepeatWrapping;
      groundTex.repeat.set(3, 3);
    }
    const waterTex = texLib && texLib.getWaterRippleTexture ? texLib.getWaterRippleTexture() : null;
    if (waterTex) {
      waterTex.wrapS = THREE.RepeatWrapping;
      waterTex.wrapT = THREE.RepeatWrapping;
      waterTex.repeat.set(6, 4);
    }

    const ballastMat = new THREE.MeshStandardMaterial({
      color: 0x857D75,
      map: ballastTex || null,
      roughness: 0.96,
      metalness: 0.04
    });
    const groundSkirtMat = new THREE.MeshStandardMaterial({
      color: 0x7A8C64,
      map: groundTex || null,
      roughness: 0.98,
      metalness: 0.02,
      transparent: true,
      opacity: 0.92,
      polygonOffset: true,
      polygonOffsetFactor: -1
    });
    const sleeperMat = new THREE.MeshStandardMaterial({ color: 0x57534E, roughness: 0.88, metalness: 0.05 });
    const clipMat = new THREE.MeshStandardMaterial({ color: 0x292524, roughness: 0.72, metalness: 0.35 });
    const railFootMat = new THREE.MeshStandardMaterial({ color: 0x52525B, metalness: 0.65, roughness: 0.55 });
    const railCrownMat = new THREE.MeshStandardMaterial({ color: 0xF1F5F9, metalness: 0.92, roughness: 0.16 });
    const poleMat = new THREE.MeshStandardMaterial({ color: 0x94A3B8, metalness: 0.68, roughness: 0.32 });
    const poleDarkMat = new THREE.MeshStandardMaterial({ color: 0x475569, metalness: 0.55, roughness: 0.45 });
    const insulatorMat = new THREE.MeshStandardMaterial({ color: 0x7C2D12, roughness: 0.25, metalness: 0.15 });
    const wireMat = new THREE.MeshBasicMaterial({ color: 0xCBD5E1, transparent: true, opacity: 0.78 });
    const dropperMat = new THREE.MeshBasicMaterial({ color: 0x94A3B8, transparent: true, opacity: 0.65 });

    // Shared geometries (far lower VRAM & faster draw setup)
    const SEG_COUNT = 30;
    const SEG_LEN = 20.0;
    const mainBallastGeo = createTrapezoidGeo(3.6, 5.8, 0.26, SEG_LEN + 0.5);
    const groundSkirtGeo = new THREE.PlaneGeometry(24.0, SEG_LEN + 0.4);
    groundSkirtGeo.rotateX(-Math.PI / 2);
    const sleeperGeo = new THREE.BoxGeometry(2.74, 0.11, 0.28);
    const clipGeo = new THREE.BoxGeometry(0.18, 0.06, 0.16);
    const railWebGeo = new THREE.BoxGeometry(0.11, 0.11, SEG_LEN + 0.5);
    const railCrownGeo = new THREE.BoxGeometry(0.085, 0.045, SEG_LEN + 0.5);

    const yardBallastGeo = createTrapezoidGeo(3.2, 4.7, 0.20, SEG_LEN + 0.4);
    const yardSleeperGeo = new THREE.BoxGeometry(2.6, 0.10, 0.24);
    const yardRailGeo = new THREE.BoxGeometry(0.095, 0.12, SEG_LEN + 0.4);

    // Pre-allocate reusable main track pool (~600 m total, 20 m segments)
    const trackSegments = [];
    for (let i = 0; i < SEG_COUNT; i++) {
      const seg = new THREE.Group();

      // Procedural close-up grass/soil right-of-way skirt hides blurry satellite mush
      const skirt = new THREE.Mesh(groundSkirtGeo, groundSkirtMat);
      skirt.position.y = -0.18;
      skirt.receiveShadow = true;
      seg.add(skirt);

      // Sloped trapezoidal crushed-granite ballast embankment
      const ballast = new THREE.Mesh(mainBallastGeo, ballastMat);
      ballast.position.y = -0.16;
      ballast.receiveShadow = true;
      seg.add(ballast);

      // Concrete PSC sleepers + Pandrol rail clips (13 per 20 m)
      for (let s = -9.0; s <= 9.0; s += 1.5) {
        const tie = new THREE.Mesh(sleeperGeo, sleeperMat);
        tie.position.set(0, 0.10, s);
        tie.receiveShadow = true;
        seg.add(tie);
        const cL = new THREE.Mesh(clipGeo, clipMat);
        cL.position.set(-0.84, 0.155, s);
        seg.add(cL);
        const cR = new THREE.Mesh(clipGeo, clipMat);
        cR.position.set(0.84, 0.155, s);
        seg.add(cR);
      }

      // Broad-gauge (1.676 m) I-profile rails: oxidized foot/web + mirror-bright steel crown cap
      [-0.84, 0.84].forEach(function (rx) {
        const web = new THREE.Mesh(railWebGeo, railFootMat);
        web.position.set(rx, 0.18, 0);
        seg.add(web);
        const crown = new THREE.Mesh(railCrownGeo, railCrownMat);
        crown.position.set(rx, 0.245, 0);
        seg.add(crown);
      });

      seg.userData = { index: i };
      group.add(seg);
      trackSegments.push(seg);
    }

    // Parallel yard/passing tracks pool (now WITH proper sleepers & trapezoidal ballast!)
    const yardSegments = [];
    const YARD_OFFSETS = [-5.4, 5.4, 10.8];
    for (let k = 0; k < YARD_OFFSETS.length; k++) {
      const lane = [];
      for (let i = 0; i < 16; i++) {
        const seg = new THREE.Group();
        const bed = new THREE.Mesh(yardBallastGeo, ballastMat);
        bed.position.y = -0.17;
        bed.receiveShadow = true;
        seg.add(bed);
        for (let s = -8.0; s <= 8.0; s += 2.0) {
          const tie = new THREE.Mesh(yardSleeperGeo, sleeperMat);
          tie.position.set(0, 0.04, s);
          tie.receiveShadow = true;
          seg.add(tie);
        }
        [-0.84, 0.84].forEach(function (rx) {
          const rail = new THREE.Mesh(yardRailGeo, railCrownMat);
          rail.position.set(rx, 0.145, 0);
          seg.add(rail);
        });
        seg.userData = { lateralOffset: YARD_OFFSETS[k], segIndex: i };
        seg.visible = false;
        group.add(seg);
        lane.push(seg);
      }
      yardSegments.push(lane);
    }

    // H-beam Lattice 25 kV AC OHE masts, ceramic insulators, sagged parabolic catenary & droppers
    const OHE_SPAN = 48.0;
    const OHE_COUNT = 13;
    const oheMasts = [];
    const flangeGeo = new THREE.BoxGeometry(0.10, 7.8, 0.24);
    const braceGeo = new THREE.BoxGeometry(0.24, 0.08, 0.08);
    const armGeo = new THREE.BoxGeometry(3.55, 0.11, 0.11);
    const steadyGeo = new THREE.BoxGeometry(1.1, 0.06, 0.06);
    const insGeo = new THREE.CylinderGeometry(0.12, 0.12, 0.52, 8);
    insGeo.rotateZ(Math.PI / 2);
    const contactGeo = new THREE.BoxGeometry(0.048, 0.048, OHE_SPAN);
    const dropperGeo = new THREE.BoxGeometry(0.026, 1.0, 0.026);
    const catSegCount = 8;
    const catCurvePts = [];
    for (let c = 0; c <= catSegCount; c++) {
      const t = c / catSegCount;
      const z = t * OHE_SPAN;
      // Parabolic catenary sag: high at masts (6.35 m), dipping gracefully to 5.72 m mid-span
      const sag = 0.63 * (4 * t * (1 - t));
      catCurvePts.push(new THREE.Vector3(0, 6.35 - sag, z));
    }
    const catenaryTubeGeo = new THREE.TubeGeometry(new THREE.CatmullRomCurve3(catCurvePts), 14, 0.026, 4, false);

    for (let i = 0; i < OHE_COUNT; i++) {
      const mast = new THREE.Group();
      const side = (i % 2 === 0) ? 1 : -1;
      const px = side * 3.15;

      // Twin H-beam mast flanges + cross lattice struts
      const f1 = new THREE.Mesh(flangeGeo, poleMat);
      f1.position.set(px - 0.11, 3.9, 0);
      f1.castShadow = true;
      mast.add(f1);
      const f2 = new THREE.Mesh(flangeGeo, poleMat);
      f2.position.set(px + 0.11, 3.9, 0);
      mast.add(f2);
      for (let by = 1.0; by <= 7.0; by += 1.2) {
        const br = new THREE.Mesh(braceGeo, poleDarkMat);
        br.position.set(px, by, 0);
        mast.add(br);
      }
      // Concrete mast foundation plinth
      const plinth = new THREE.Mesh(new THREE.BoxGeometry(0.75, 0.5, 0.75), sleeperMat);
      plinth.position.set(px, 0.12, 0);
      mast.add(plinth);

      // Cantilever register arm + diagonal stay tube + steady arm
      const arm = new THREE.Mesh(armGeo, poleMat);
      arm.position.set(side * 1.48, 5.75, 0);
      mast.add(arm);
      const diag = new THREE.Mesh(new THREE.BoxGeometry(3.0, 0.07, 0.07), poleMat);
      diag.position.set(side * 1.78, 6.55, 0);
      diag.rotation.z = side * 0.48;
      mast.add(diag);
      const steady = new THREE.Mesh(steadyGeo, poleDarkMat);
      steady.position.set(side * 0.52, 5.42, 0);
      steady.rotation.z = side * 0.34;
      mast.add(steady);

      // Ceramic brown ribbed insulator stacks
      const ins1 = new THREE.Mesh(insGeo, insulatorMat);
      ins1.position.set(side * 2.55, 5.75, 0);
      mast.add(ins1);
      const ins2 = new THREE.Mesh(insGeo, insulatorMat);
      ins2.position.set(side * 2.58, 6.85, 0);
      mast.add(ins2);

      // Straight contact wire kissing pantograph at y = 5.25 m
      const contact = new THREE.Mesh(contactGeo, wireMat);
      contact.position.set(0, 5.25, OHE_SPAN / 2);
      mast.add(contact);

      // Sagged parabolic messenger wire
      const catenary = new THREE.Mesh(catenaryTubeGeo, wireMat);
      mast.add(catenary);

      // Vertical droppers connecting messenger wire down to contact wire
      for (let d = 1; d < catSegCount; d++) {
        const t = d / catSegCount;
        const z = t * OHE_SPAN;
        const topY = 6.35 - 0.63 * (4 * t * (1 - t));
        const h = Math.max(0.25, topY - 5.25);
        const drop = new THREE.Mesh(dropperGeo, dropperMat);
        drop.scale.y = h;
        drop.position.set(0, 5.25 + h / 2, z);
        mast.add(drop);
      }

      group.add(mast);
      oheMasts.push(mast);
    }

    // 3D Color-Light Railway Signals & Km Posts (pooled along right-of-way)
    const signalPosts = [];
    const sigHeadMat = new THREE.MeshStandardMaterial({ color: 0x111827, roughness: 0.72, metalness: 0.4 });
    const sigBoxMat = new THREE.MeshStandardMaterial({ color: 0xE2E8F0, roughness: 0.68 });
    const lensGreenMat = new THREE.MeshBasicMaterial({ color: 0x10B981 });
    const lensAmberMat = new THREE.MeshBasicMaterial({ color: 0xF59E0B });
    const lensRedOffMat = new THREE.MeshBasicMaterial({ color: 0x450A0A });
    const kmPostMat = new THREE.MeshStandardMaterial({ color: 0xFACC15, roughness: 0.75 });
    const sigMastGeo = new THREE.CylinderGeometry(0.11, 0.14, 5.2, 8);
    const sigHeadGeo = new THREE.BoxGeometry(0.56, 1.48, 0.42);
    const sigLensGeo = new THREE.SphereGeometry(0.13, 8, 8);
    const kmPostGeo = new THREE.BoxGeometry(0.28, 1.25, 0.14);

    for (let i = 0; i < 4; i++) {
      const sg = new THREE.Group();
      const post = new THREE.Mesh(sigMastGeo, poleMat);
      post.position.set(-2.9, 2.6, 0);
      post.castShadow = true;
      sg.add(post);
      const relayBox = new THREE.Mesh(new THREE.BoxGeometry(0.65, 0.92, 0.46), sigBoxMat);
      relayBox.position.set(-3.35, 0.46, -0.35);
      sg.add(relayBox);
      const head = new THREE.Mesh(sigHeadGeo, sigHeadMat);
      head.position.set(-2.75, 4.95, 0.14);
      sg.add(head);
      // 3-aspect lenses facing approaching train (-Z/backward along track)
      const gLens = new THREE.Mesh(sigLensGeo, i === 2 ? lensAmberMat : lensGreenMat);
      gLens.position.set(-2.75, 5.34, -0.06);
      sg.add(gLens);
      const aLens = new THREE.Mesh(sigLensGeo, i === 2 ? lensAmberMat : lensRedOffMat);
      aLens.position.set(-2.75, 4.95, -0.06);
      sg.add(aLens);
      const rLens = new THREE.Mesh(sigLensGeo, lensRedOffMat);
      rLens.position.set(-2.75, 4.56, -0.06);
      sg.add(rLens);
      // Yellow km marker post across track
      const kmPost = new THREE.Mesh(kmPostGeo, kmPostMat);
      kmPost.position.set(2.9, 0.56, 4.0);
      sg.add(kmPost);

      group.add(sg);
      signalPosts.push(sg);
    }

    // Signature 3D Steel Pratt Truss Bridge + Animated River Water Plane (shown automatically over water!)
    const bridgeGroup = new THREE.Group();
    const steelTrussMat = new THREE.MeshStandardMaterial({ color: 0x64748B, metalness: 0.72, roughness: 0.36 });
    const pierMat = new THREE.MeshStandardMaterial({ color: 0x78716C, roughness: 0.88 });
    const guardMat = new THREE.MeshStandardMaterial({ color: 0xFACC15, roughness: 0.55 });
    const bridgeLen = 140.0;
    const bridgeWaterMat = new THREE.MeshPhysicalMaterial({
      color: 0x0EA5E9,
      map: waterTex || null,
      metalness: 0.18,
      roughness: 0.14,
      clearcoat: 0.9,
      clearcoatRoughness: 0.12,
      transparent: true,
      opacity: 0.88
    });
    const waterMesh = new THREE.Mesh(new THREE.PlaneGeometry(180, bridgeLen + 60), bridgeWaterMat);
    waterMesh.rotation.x = -Math.PI / 2;
    waterMesh.position.y = -11.5;
    bridgeGroup.add(waterMesh);

    // Deck girders & concrete piers
    const deck = new THREE.Mesh(new THREE.BoxGeometry(5.8, 0.85, bridgeLen), steelTrussMat);
    deck.position.y = -0.45;
    bridgeGroup.add(deck);
    [-3.15, 3.15].forEach(function (sideX) {
      const topChord = new THREE.Mesh(new THREE.BoxGeometry(0.32, 0.36, bridgeLen), steelTrussMat);
      topChord.position.set(sideX, 6.2, 0);
      bridgeGroup.add(topChord);
      const guard = new THREE.Mesh(new THREE.BoxGeometry(0.14, 0.38, bridgeLen), guardMat);
      guard.position.set(sideX * 0.78, 0.35, 0);
      bridgeGroup.add(guard);
    });
    for (let bz = -60; bz <= 60; bz += 12) {
      [-3.15, 3.15].forEach(function (sideX) {
        const post = new THREE.Mesh(new THREE.BoxGeometry(0.28, 6.6, 0.28), steelTrussMat);
        post.position.set(sideX, 2.9, bz);
        bridgeGroup.add(post);
        if (bz < 60) {
          const diag = new THREE.Mesh(new THREE.BoxGeometry(0.18, 13.6, 0.18), steelTrussMat);
          diag.position.set(sideX, 2.9, bz + 6);
          diag.rotation.x = (Math.floor(bz / 12) % 2 === 0) ? 1.07 : -1.07;
          bridgeGroup.add(diag);
        }
      });
      // Overhead steel portal cross-beam connecting trusses
      const overhead = new THREE.Mesh(new THREE.BoxGeometry(6.6, 0.28, 0.28), steelTrussMat);
      overhead.position.set(0, 6.2, bz);
      bridgeGroup.add(overhead);
    }
    [-44, 0, 44].forEach(function (pz) {
      const pier = new THREE.Mesh(new THREE.CylinderGeometry(2.2, 3.2, 13.0, 10), pierMat);
      pier.position.set(0, -7.2, pz);
      bridgeGroup.add(pier);
    });
    bridgeGroup.visible = false;
    group.add(bridgeGroup);

    // Upgraded 3D Indian Railways Station: Tactile platform + Corrugated shed + Tube lights + FOB + Multi-mat signboard
    const stationGroup = new THREE.Group();
    const platMat = new THREE.MeshStandardMaterial({ color: 0x64748B, roughness: 0.86 });
    const tactileMat = new THREE.MeshStandardMaterial({ color: 0xFACC15, roughness: 0.72 });
    const redEdgeMat = new THREE.MeshStandardMaterial({ color: 0xB91C1C, roughness: 0.78 });
    const canopyMat = new THREE.MeshStandardMaterial({ color: 0x1E3A5F, metalness: 0.45, roughness: 0.42 });
    const wallMat = new THREE.MeshStandardMaterial({ color: 0xE2E8F0, roughness: 0.70 });
    const benchMat = new THREE.MeshStandardMaterial({ color: 0x475569, metalness: 0.5, roughness: 0.55 });
    const tubeLightMat = new THREE.MeshBasicMaterial({ color: 0xFEF9C3 });
    const warmWinMat = new THREE.MeshBasicMaterial({ color: 0xFDE68A });

    const platform = new THREE.Mesh(new THREE.BoxGeometry(7.2, 1.05, 148), platMat);
    platform.position.set(-6.1, 0.48, 0);
    platform.receiveShadow = true;
    stationGroup.add(platform);

    // Yellow tactile warning line & red coping edge along track
    const tactile = new THREE.Mesh(new THREE.BoxGeometry(0.45, 0.04, 148), tactileMat);
    tactile.position.set(-3.15, 1.02, 0);
    stationGroup.add(tactile);
    const coping = new THREE.Mesh(new THREE.BoxGeometry(0.22, 0.16, 148), redEdgeMat);
    coping.position.set(-2.55, 0.94, 0);
    stationGroup.add(coping);

    // Pitched corrugated shed canopy + support columns + glowing tube lights
    const canopyL = new THREE.Mesh(new THREE.BoxGeometry(3.8, 0.18, 98), canopyMat);
    canopyL.position.set(-7.6, 4.75, 0);
    canopyL.rotation.z = 0.16;
    canopyL.castShadow = true;
    stationGroup.add(canopyL);
    const canopyR = new THREE.Mesh(new THREE.BoxGeometry(3.8, 0.18, 98), canopyMat);
    canopyR.position.set(-4.1, 4.75, 0);
    canopyR.rotation.z = -0.16;
    canopyR.castShadow = true;
    stationGroup.add(canopyR);

    for (let pz = -42; pz <= 42; pz += 14) {
      const col = new THREE.Mesh(new THREE.CylinderGeometry(0.14, 0.18, 3.9, 8), poleMat);
      col.position.set(-5.85, 2.7, pz);
      col.castShadow = true;
      stationGroup.add(col);
      // Warm/cool under-canopy tube light strip
      const tube = new THREE.Mesh(new THREE.BoxGeometry(0.14, 0.08, 2.4), tubeLightMat);
      tube.position.set(-5.2, 4.48, pz + 4);
      stationGroup.add(tube);
      // Passenger waiting bench
      const bench = new THREE.Mesh(new THREE.BoxGeometry(0.9, 0.48, 2.6), benchMat);
      bench.position.set(-6.9, 1.24, pz);
      stationGroup.add(bench);
    }

    // Pedestrian Foot-Over-Bridge (FOB) steel truss arching across tracks
    const fobDeck = new THREE.Mesh(new THREE.BoxGeometry(16.0, 0.35, 3.2), steelTrussMat);
    fobDeck.position.set(1.5, 7.6, -24);
    fobDeck.castShadow = true;
    stationGroup.add(fobDeck);
    [-1.55, 1.55].forEach(function (fz) {
      const rail = new THREE.Mesh(new THREE.BoxGeometry(16.0, 1.4, 0.14), steelTrussMat);
      rail.position.set(1.5, 8.45, -24 + fz);
      stationGroup.add(rail);
    });
    const fobTowerR = new THREE.Mesh(new THREE.BoxGeometry(1.2, 7.8, 3.2), steelTrussMat);
    fobTowerR.position.set(9.1, 3.9, -24);
    stationGroup.add(fobTowerR);

    // Classic Indian Railways Station Building (warm sandstone/cream + terracotta trim)
    const bldg = new THREE.Mesh(new THREE.BoxGeometry(9.6, 9.8, 46), wallMat);
    bldg.position.set(-14.4, 4.9, 0);
    bldg.castShadow = true;
    stationGroup.add(bldg);
    const roofTrim = new THREE.Mesh(new THREE.BoxGeometry(10.5, 0.9, 47.4), new THREE.MeshStandardMaterial({ color: 0xB45309, roughness: 0.7 }));
    roofTrim.position.set(-14.4, 9.85, 0);
    stationGroup.add(roofTrim);

    for (let wz = -18; wz <= 18; wz += 6) {
      const w1 = new THREE.Mesh(new THREE.BoxGeometry(0.26, 2.2, 3.4), warmWinMat);
      w1.position.set(-9.55, 3.3, wz);
      stationGroup.add(w1);
      const w2 = new THREE.Mesh(new THREE.BoxGeometry(0.26, 1.9, 3.0), warmWinMat);
      w2.position.set(-9.55, 7.0, wz);
      stationGroup.add(w2);
    }

    // 6-face material board: yellow signboard texture ONLY on the two broad platform faces (+X / -X)!
    const boardSideMat = new THREE.MeshStandardMaterial({ color: 0x1E293B, roughness: 0.6 });
    const boardFaceMat = new THREE.MeshBasicMaterial({ color: 0xFACC15 });
    const boardMesh = new THREE.Mesh(
      new THREE.BoxGeometry(0.24, 1.75, 6.2),
      [boardFaceMat, boardFaceMat, boardSideMat, boardSideMat, boardSideMat, boardSideMat]
    );
    boardMesh.position.set(-3.55, 2.85, 36);
    stationGroup.add(boardMesh);
    const boardLegL = new THREE.Mesh(new THREE.BoxGeometry(0.16, 2.0, 0.16), poleDarkMat);
    boardLegL.position.set(-3.55, 1.5, 33.4);
    stationGroup.add(boardLegL);
    const boardLegR = new THREE.Mesh(new THREE.BoxGeometry(0.16, 2.0, 0.16), poleDarkMat);
    boardLegR.position.set(-3.55, 1.5, 38.6);
    stationGroup.add(boardLegR);
    stationGroup.visible = false;
    group.add(stationGroup);

    // Rich Multi-Tier Biome Foliage Pool + Granite Boulders (32 corridor-matched instances)
    const foliageGroup = new THREE.Group();
    const trunkMat = new THREE.MeshStandardMaterial({ color: 0x6B4423, roughness: 0.94 });
    const leafPlainsA = new THREE.MeshStandardMaterial({ color: 0x1F6B36, roughness: 0.86 });
    const leafPlainsB = new THREE.MeshStandardMaterial({ color: 0x2F8545, roughness: 0.84 });
    const leafPalm = new THREE.MeshStandardMaterial({ color: 0x1E7D3F, roughness: 0.78 });
    const leafPineA = new THREE.MeshStandardMaterial({ color: 0x14532D, roughness: 0.90 });
    const leafPineB = new THREE.MeshStandardMaterial({ color: 0x1A6638, roughness: 0.88 });
    const rockMat = new THREE.MeshStandardMaterial({ color: 0x78716C, roughness: 0.92 });
    const trees = [];

    for (let i = 0; i < 32; i++) {
      const t = new THREE.Group();

      // PLAINS: multi-cluster neem / banyan canopy with organic asymmetry
      const gPlains = new THREE.Group();
      gPlains.name = 'plains';
      const pTrunk = new THREE.Mesh(new THREE.CylinderGeometry(0.24, 0.42, 4.6, 7), trunkMat);
      pTrunk.position.y = 2.3;
      pTrunk.castShadow = true;
      gPlains.add(pTrunk);
      const cMain = new THREE.Mesh(new THREE.DodecahedronGeometry(2.3, 1), leafPlainsA);
      cMain.position.set(0, 5.4, 0);
      cMain.scale.set(1.15, 0.82, 1.08);
      cMain.castShadow = true;
      gPlains.add(cMain);
      const cSide1 = new THREE.Mesh(new THREE.DodecahedronGeometry(1.65, 1), leafPlainsB);
      cSide1.position.set(1.35, 4.8, 0.85);
      cSide1.castShadow = true;
      gPlains.add(cSide1);
      const cSide2 = new THREE.Mesh(new THREE.DodecahedronGeometry(1.5, 1), leafPlainsA);
      cSide2.position.set(-1.15, 4.6, -0.75);
      gPlains.add(cSide2);
      t.add(gPlains);

      // COASTAL: curved coconut palm trunk + 7 radiating arched palm fronds
      const gPalm = new THREE.Group();
      gPalm.name = 'palm';
      gPalm.visible = false;
      const palmCurve = new THREE.CatmullRomCurve3([
        new THREE.Vector3(0, 0, 0),
        new THREE.Vector3(0.45, 2.8, 0.15),
        new THREE.Vector3(0.85, 5.8, -0.1),
        new THREE.Vector3(1.05, 7.6, 0.12)
      ]);
      const pStem = new THREE.Mesh(new THREE.TubeGeometry(palmCurve, 8, 0.20, 6, false), trunkMat);
      pStem.castShadow = true;
      gPalm.add(pStem);
      for (let f = 0; f < 7; f++) {
        const ang = (f / 7) * Math.PI * 2;
        const frond = new THREE.Mesh(new THREE.BoxGeometry(0.42, 0.08, 3.2), leafPalm);
        frond.position.set(1.05 + Math.sin(ang) * 1.35, 7.35, 0.12 + Math.cos(ang) * 1.35);
        frond.rotation.y = ang;
        frond.rotation.x = 0.36;
        gPalm.add(frond);
      }
      t.add(gPalm);

      // MOUNTAIN: 3-tier Himalayan deodar/pine conifer + granite rock base
      const gPine = new THREE.Group();
      gPine.name = 'pine';
      gPine.visible = false;
      const mTrunk = new THREE.Mesh(new THREE.CylinderGeometry(0.18, 0.32, 3.6, 6), trunkMat);
      mTrunk.position.y = 1.8;
      gPine.add(mTrunk);
      const tier1 = new THREE.Mesh(new THREE.ConeGeometry(2.4, 3.4, 7), leafPineA);
      tier1.position.y = 3.5;
      tier1.castShadow = true;
      gPine.add(tier1);
      const tier2 = new THREE.Mesh(new THREE.ConeGeometry(1.9, 3.2, 7), leafPineB);
      tier2.position.y = 5.4;
      tier2.castShadow = true;
      gPine.add(tier2);
      const tier3 = new THREE.Mesh(new THREE.ConeGeometry(1.25, 2.8, 7), leafPineA);
      tier3.position.y = 7.2;
      gPine.add(tier3);
      const boulder = new THREE.Mesh(new THREE.DodecahedronGeometry(0.95, 0), rockMat);
      boulder.position.set(1.4, 0.35, 0.9);
      boulder.scale.set(1.3, 0.65, 1.0);
      gPine.add(boulder);
      t.add(gPine);

      t.userData = { index: i };
      foliageGroup.add(t);
      trees.push(t);
    }
    group.add(foliageGroup);

    // Volumetric Tilted Monsoon Rain Streaks (LineSegments — far sharper than square Points!)
    const RAIN_COUNT = 260;
    const rainPositions = new Float32Array(RAIN_COUNT * 6);
    const rr = seededRand(99);
    for (let i = 0; i < RAIN_COUNT; i++) {
      const rx = (rr() - 0.5) * 90;
      const ry = rr() * 42;
      const rz = (rr() - 0.5) * 115;
      rainPositions[i * 6] = rx;
      rainPositions[i * 6 + 1] = ry;
      rainPositions[i * 6 + 2] = rz;
      rainPositions[i * 6 + 3] = rx + 0.32;
      rainPositions[i * 6 + 4] = ry - 2.4;
      rainPositions[i * 6 + 5] = rz + 0.65;
    }
    const rainGeo = new THREE.BufferGeometry();
    rainGeo.setAttribute('position', new THREE.BufferAttribute(rainPositions, 3));
    const rainMat = new THREE.LineBasicMaterial({
      color: 0xBAE6FD,
      transparent: true,
      opacity: 0.58
    });
    const rainLines = new THREE.LineSegments(rainGeo, rainMat);
    rainLines.visible = false;
    group.add(rainLines);

    return {
      group: group,
      trackSegments: trackSegments,
      yardSegments: yardSegments,
      oheMasts: oheMasts,
      signalPosts: signalPosts,
      bridgeGroup: bridgeGroup,
      waterMesh: waterMesh,
      stationGroup: stationGroup,
      tubeLightMat: tubeLightMat,
      boardMesh: boardMesh,
      trees: trees,
      rainPoints: rainLines,
      currentStationCode: null,
      currentBiome: null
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
      osc.frequency.setValueAtTime(62, now);
      gain.gain.setValueAtTime(0.048, now);
      gain.gain.exponentialRampToValueAtTime(0.001, now + 0.28);
      osc.connect(gain);
      gain.connect(this.masterGain);
      osc.start(now);
      osc.stop(now + 0.3);
    },

    playCrossingWhoosh: function () {
      if (!this.ctx || !this.masterGain || this.muted || this.ctx.state !== 'running') return;
      try {
        const len = Math.floor(this.ctx.sampleRate * 0.65);
        const buf = this.ctx.createBuffer(1, len, this.ctx.sampleRate);
        const data = buf.getChannelData(0);
        for (let i = 0; i < len; i++) data[i] = (Math.random() * 2 - 1) * 0.55;
        const src = this.ctx.createBufferSource();
        src.buffer = buf;
        const filter = this.ctx.createBiquadFilter();
        filter.type = 'bandpass';
        const now = this.ctx.currentTime;
        filter.frequency.setValueAtTime(620, now);
        filter.frequency.exponentialRampToValueAtTime(140, now + 0.62);
        const gain = this.ctx.createGain();
        gain.gain.setValueAtTime(0.001, now);
        gain.gain.linearRampToValueAtTime(0.18, now + 0.12);
        gain.gain.exponentialRampToValueAtTime(0.001, now + 0.64);
        src.connect(filter);
        filter.connect(gain);
        gain.connect(this.masterGain);
        src.start(now);
        src.stop(now + 0.65);
      } catch (e) {}
    },

    playDualToneHorn: function (isDiesel) {
      if (!this.ensureContext() || this.muted || !this.enabled || this.ctx.state !== 'running') return false;
      const nowMs = Date.now();
      if (nowMs - this.lastHornMs < 6500) return false;
      this.lastHornMs = nowMs;

      const now = this.ctx.currentTime;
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
