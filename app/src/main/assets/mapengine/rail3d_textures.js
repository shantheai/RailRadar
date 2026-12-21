/**
 * RailRadar v2.0 — Procedural CanvasTexture rolling stock liveries, decals & isometric map sprites.
 * Zero external binary downloads; crisp offline-first textures for Indian Railways fleets.
 */
(function (global) {
  'use strict';

  const textureCache = {};

  function roundRect(ctx, x, y, w, h, r) {
    ctx.beginPath();
    ctx.moveTo(x + r, y);
    ctx.arcTo(x + w, y, x + w, y + h, r);
    ctx.arcTo(x + w, y + h, x, y + h, r);
    ctx.arcTo(x, y + h, x, y, r);
    ctx.arcTo(x, y, x + w, y, r);
    ctx.closePath();
  }

  function makeCanvasTexture(key, width, height, drawFn) {
    if (textureCache[key]) return textureCache[key];
    const c = document.createElement('canvas');
    c.width = width;
    c.height = height;
    const ctx = c.getContext('2d');
    drawFn(ctx, width, height);
    const tex = new THREE.CanvasTexture(c);
    if (THREE.SRGBColorSpace) tex.colorSpace = THREE.SRGBColorSpace;
    tex.anisotropy = 4;
    tex.needsUpdate = true;
    textureCache[key] = tex;
    return tex;
  }

  function getLocoSideTexture(rakeType, variantKey) {
    const key = 'loco_side_' + rakeType + '_' + (variantKey || 'def');
    return makeCanvasTexture(key, 512, 160, function (ctx, w, h) {
      if (rakeType === 'VANDE_BHARAT') {
        const isSaffron = variantKey === 'saffron';
        ctx.fillStyle = isSaffron ? '#E5E7EB' : '#F8FAFC';
        ctx.fillRect(0, 0, w, h);
        // Bottom aerodynamic skirt
        ctx.fillStyle = isSaffron ? '#334155' : '#1E293B';
        ctx.fillRect(0, h - 22, w, 22);
        // Primary livery band
        ctx.fillStyle = isSaffron ? '#EA580C' : '#0284C7';
        ctx.fillRect(0, 62, w, 34);
        ctx.fillStyle = isSaffron ? '#0F172A' : '#1D4ED8';
        ctx.fillRect(0, 96, w, 10);
        // Continuous tinted glass strip
        ctx.fillStyle = '#0F172A';
        roundRect(ctx, 26, 26, w - 52, 34, 8);
        ctx.fill();
        ctx.fillStyle = 'rgba(253, 224, 71, 0.25)';
        for (let i = 0; i < 6; i++) {
          ctx.fillRect(42 + i * 74, 30, 56, 26);
        }
        ctx.fillStyle = '#FFFFFF';
        ctx.font = 'bold 17px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('VANDE BHARAT EXPRESS', w / 2, 85);
      } else if (rakeType === 'EXPRESS_ICF') {
        // Classic WAP-4 maroon livery
        ctx.fillStyle = '#7F1D1D';
        ctx.fillRect(0, 0, w, h);
        ctx.fillStyle = '#FEF3C7';
        ctx.fillRect(0, 74, w, 16);
        ctx.fillStyle = '#450A0A';
        ctx.fillRect(0, h - 24, w, 24);
        // Cab doors & louvers
        ctx.strokeStyle = '#F59E0B';
        ctx.lineWidth = 2;
        ctx.strokeRect(18, 28, 34, 96);
        ctx.strokeRect(w - 52, 28, 34, 96);
        ctx.fillStyle = '#3F0E0E';
        for (let i = 0; i < 8; i++) {
          ctx.fillRect(104 + i * 38, 34, 24, 30);
        }
        ctx.fillStyle = '#FEF3C7';
        ctx.font = 'bold 19px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('INDIAN RAILWAYS · WAP-4', w / 2, 114);
      } else if (rakeType === 'WDP4D' || variantKey === 'diesel') {
        // WDP-4D EMD Diesel hood livery
        ctx.fillStyle = '#0B3B3C';
        ctx.fillRect(0, 0, w, h);
        ctx.fillStyle = '#EA580C';
        ctx.fillRect(0, 68, w, 28);
        ctx.fillStyle = '#FBBF24';
        ctx.fillRect(0, 96, w, 8);
        ctx.fillStyle = '#111827';
        ctx.fillRect(0, h - 22, w, 22);
        // Heavy radiator grilles
        ctx.fillStyle = '#0F172A';
        for (let i = 0; i < 12; i++) {
          ctx.fillRect(72 + i * 30, 22, 20, 36);
        }
        ctx.fillStyle = '#FFFFFF';
        ctx.font = 'bold 18px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('INDIAN RAILWAYS · WDP-4D', w / 2, 88);
      } else if (rakeType === 'FREIGHT') {
        // WAG-12B twin-section electric freight
        ctx.fillStyle = '#0369A1';
        ctx.fillRect(0, 0, w, h);
        ctx.fillStyle = '#FBBF24';
        ctx.fillRect(0, 64, w, 24);
        ctx.fillStyle = '#0F172A';
        ctx.fillRect(0, h - 24, w, 24);
        ctx.strokeStyle = '#E0F2FE';
        ctx.lineWidth = 2;
        ctx.strokeRect(18, 22, 34, 102);
        ctx.fillStyle = '#0C4A6E';
        for (let i = 0; i < 9; i++) {
          ctx.fillRect(88 + i * 42, 26, 26, 28);
        }
        ctx.fillStyle = '#0F172A';
        ctx.font = 'bold 19px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('WAG-12B · DFC FREIGHT', w / 2, 82);
      } else {
        // Signature WAP-7 White + Bold Red Stripe ("INDIAN RAILWAYS")
        ctx.fillStyle = '#F8FAFC';
        ctx.fillRect(0, 0, w, h);
        ctx.fillStyle = '#DC2626';
        ctx.fillRect(0, 64, w, 30);
        ctx.fillStyle = '#1E293B';
        ctx.fillRect(0, h - 22, w, 22);
        // Subtle metallic panel seams
        ctx.strokeStyle = '#CBD5E1';
        ctx.lineWidth = 2;
        for (let x = 64; x < w; x += 64) {
          ctx.beginPath();
          ctx.moveTo(x, 8);
          ctx.lineTo(x, h - 22);
          ctx.stroke();
        }
        // Cab doors & tinted cab windows
        ctx.fillStyle = '#0F172A';
        roundRect(ctx, 20, 26, 30, 28, 4);
        ctx.fill();
        roundRect(ctx, w - 50, 26, 30, 28, 4);
        ctx.fill();
        ctx.strokeStyle = '#64748B';
        ctx.strokeRect(14, 22, 42, 106);
        ctx.strokeRect(w - 56, 22, 42, 106);
        // Cooling louvers
        ctx.fillStyle = '#94A3B8';
        for (let i = 0; i < 8; i++) {
          ctx.fillRect(102 + i * 38, 28, 24, 24);
          ctx.fillStyle = '#334155';
          for (let l = 0; l < 4; l++) {
            ctx.fillRect(104 + i * 38, 31 + l * 5, 20, 2);
          }
          ctx.fillStyle = '#94A3B8';
        }
        // Crisp red-stripe Indian Railways branding
        ctx.fillStyle = '#FFFFFF';
        ctx.font = 'bold 20px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('INDIAN RAILWAYS', w / 2, 86);
        ctx.fillStyle = '#334155';
        ctx.font = 'bold 13px sans-serif';
        ctx.fillText(rakeType === 'SHATABDI_LHB' ? 'WAP-5' : 'WAP-7', w / 2, 118);
      }
    });
  }

  function getCoachSideTexture(rakeType, isNight) {
    const key = 'coach_side_' + rakeType + '_' + (isNight ? 'n' : 'd');
    return makeCanvasTexture(key, 512, 128, function (ctx, w, h) {
      let body = '#B91C1C', lower = '#7F1D1D', stripe = '#CBD5E1', label = 'RAJDHANI LHB';
      if (rakeType === 'VANDE_BHARAT') {
        body = '#F8FAFC'; lower = '#334155'; stripe = '#0284C7'; label = 'VANDE BHARAT';
      } else if (rakeType === 'SHATABDI_LHB') {
        body = '#1D4ED8'; lower = '#1E3A8A'; stripe = '#F8FAFC'; label = 'SHATABDI';
      } else if (rakeType === 'EXPRESS_ICF') {
        body = '#047857'; lower = '#064E3B'; stripe = '#FDE68A'; label = 'INDIAN RAILWAYS';
      } else if (rakeType === 'EXPRESS_LHB') {
        body = '#C2410C'; lower = '#7C2D12'; stripe = '#FDE68A'; label = 'LHB EXPRESS';
      }
      ctx.fillStyle = body;
      ctx.fillRect(0, 0, w, h);
      ctx.fillStyle = lower;
      ctx.fillRect(0, h - 24, w, 24);
      ctx.fillStyle = stripe;
      ctx.fillRect(0, 62, w, 10);
      ctx.fillRect(0, 12, w, 6);

      // End vestibule doors
      ctx.strokeStyle = 'rgba(15,23,42,0.45)';
      ctx.lineWidth = 2;
      ctx.strokeRect(10, 22, 26, 82);
      ctx.strokeRect(w - 36, 22, 26, 82);

      // Framed multi-pane windows
      const winCount = 8;
      const startX = 52;
      const span = w - 104;
      const step = span / winCount;
      for (let i = 0; i < winCount; i++) {
        const wx = startX + i * step + 4;
        const ww = step - 10;
        // Black rubber gasket frame
        ctx.fillStyle = '#0F172A';
        roundRect(ctx, wx, 24, ww, 32, 4);
        ctx.fill();
        // Window glass glow
        ctx.fillStyle = isNight ? '#FDE68A' : '#334155';
        roundRect(ctx, wx + 2, 26, ww - 4, 28, 3);
        ctx.fill();
        if (isNight) {
          ctx.fillStyle = 'rgba(245, 158, 11, 0.45)';
          ctx.fillRect(wx + 2, 26, (ww - 4) * 0.4, 28);
        } else {
          ctx.fillStyle = 'rgba(226, 232, 240, 0.35)';
          ctx.fillRect(wx + 4, 28, ww - 8, 6);
        }
        // Subtle vertical mullion
        ctx.fillStyle = '#0F172A';
        ctx.fillRect(wx + ww / 2 - 1, 24, 2, 32);
      }

      // Decal text
      ctx.fillStyle = rakeType === 'VANDE_BHARAT' ? '#0F172A' : '#F8FAFC';
      ctx.font = 'bold 11px sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText(label, w / 2, 92);
    });
  }

  const boardCacheKeys = [];
  function getStationBoardTexture(code, name) {
    const cleanCode = String(code || 'STN').toUpperCase().slice(0, 6);
    const cleanName = String(name || 'INDIAN RAILWAYS').toUpperCase().slice(0, 22);
    const key = 'board_' + cleanCode + '|' + cleanName;
    if (!textureCache[key] && boardCacheKeys.length >= 24) {
      const oldest = boardCacheKeys.shift();
      if (oldest && textureCache[oldest]) {
        try { textureCache[oldest].dispose(); } catch (e) {}
        delete textureCache[oldest];
      }
    }
    if (!textureCache[key]) boardCacheKeys.push(key);
    return makeCanvasTexture(key, 256, 80, function (ctx, w, h) {
      ctx.fillStyle = '#FACC15';
      ctx.fillRect(0, 0, w, h);
      ctx.strokeStyle = '#0F172A';
      ctx.lineWidth = 6;
      ctx.strokeRect(3, 3, w - 6, h - 6);
      ctx.fillStyle = '#0F172A';
      ctx.font = 'bold 20px sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText(cleanName, w / 2, 38);
      ctx.font = 'bold 16px sans-serif';
      ctx.fillText(cleanCode, w / 2, 62);
    });
  }

  function getBallastTexture() {
    return makeCanvasTexture('ballast_gravel', 128, 128, function (ctx, w, h) {
      ctx.fillStyle = '#57534E';
      ctx.fillRect(0, 0, w, h);
      let seed = 42;
      function rand() {
        seed = (seed * 16807) % 2147483647;
        return (seed - 1) / 2147483646;
      }
      for (let i = 0; i < 650; i++) {
        const shade = Math.floor(65 + rand() * 80);
        ctx.fillStyle = 'rgb(' + shade + ',' + (shade - 3) + ',' + (shade - 8) + ')';
        ctx.fillRect(rand() * w, rand() * h, 2 + rand() * 3, 2 + rand() * 2);
      }
    });
  }

  /**
   * Generates a crisp isometric mini-train canvas sprite for the national map overview.
   * Color-coded by train class and oriented nose-up (0° North) so MapLibre rotates by bearing.
   */
  function createIsoTrainSpriteImage(hexColor, isHalted, isNotRunning) {
    const sz = 64;
    const c = document.createElement('canvas');
    c.width = sz;
    c.height = sz;
    const ctx = c.getContext('2d');
    ctx.clearRect(0, 0, sz, sz);

    // Subtle ground drop shadow
    ctx.fillStyle = 'rgba(0, 0, 0, 0.42)';
    roundRect(ctx, 21, 12, 24, 42, 7);
    ctx.fill();

    // Main locomotive + coupled carriage silhouette
    ctx.fillStyle = isNotRunning ? '#EF4444' : hexColor;
    ctx.strokeStyle = '#0A0F1A';
    ctx.lineWidth = 2.6;
    roundRect(ctx, 20, 8, 22, 42, 7);
    ctx.fill();
    ctx.stroke();

    // Highlight bevel for isometric 3D look
    ctx.fillStyle = 'rgba(255, 255, 255, 0.28)';
    roundRect(ctx, 23, 12, 6, 34, 3);
    ctx.fill();

    // Dark front windshield / aero nose cab
    ctx.fillStyle = '#0F172A';
    roundRect(ctx, 23, 11, 16, 8, 3);
    ctx.fill();

    // Glowing twin headlights (or red parked bar when stopped)
    if (isNotRunning) {
      ctx.fillStyle = '#FEE2E2';
      ctx.fillRect(25, 13, 12, 3);
    } else if (isHalted) {
      ctx.fillStyle = '#FED7AA';
      ctx.beginPath();
      ctx.arc(26, 9.5, 2.2, 0, Math.PI * 2);
      ctx.arc(36, 9.5, 2.2, 0, Math.PI * 2);
      ctx.fill();
    } else {
      ctx.fillStyle = '#FEF9C3';
      ctx.beginPath();
      ctx.arc(26, 9.5, 2.5, 0, Math.PI * 2);
      ctx.arc(36, 9.5, 2.5, 0, Math.PI * 2);
      ctx.fill();
    }

    // Coupler gap line separating loco and rear coach roof
    ctx.fillStyle = '#0F172A';
    ctx.fillRect(20, 32, 22, 2.5);

    // Roof HVAC pods
    ctx.fillStyle = 'rgba(15, 23, 42, 0.55)';
    ctx.fillRect(26, 22, 10, 7);
    ctx.fillRect(26, 37, 10, 9);

    return { width: sz, height: sz, data: ctx.getImageData(0, 0, sz, sz).data };
  }

  function buildContainerTexture(baseHex) {
    const key = 'container_' + baseHex;
    return makeCanvasTexture(key, 128, 64, function (ctx, w, h) {
      ctx.fillStyle = baseHex;
      ctx.fillRect(0, 0, w, h);
      ctx.fillStyle = 'rgba(0,0,0,0.16)';
      for (let x = 4; x < w; x += 8) {
        ctx.fillRect(x, 0, 3, h);
      }
      ctx.strokeStyle = 'rgba(255,255,255,0.22)';
      ctx.lineWidth = 2;
      ctx.strokeRect(2, 2, w - 4, h - 4);
    });
  }

  global.Rail3DTextures = {
    getLocoSideTexture: getLocoSideTexture,
    getCoachSideTexture: getCoachSideTexture,
    getStationBoardTexture: getStationBoardTexture,
    getBallastTexture: getBallastTexture,
    getContainerTexture: buildContainerTexture,
    createIsoTrainSpriteImage: createIsoTrainSpriteImage
  };
})(window);
