/**
 * RailRadar v3.0 — High-Resolution Procedural PBR & CanvasTexture Library.
 * Zero external binary downloads; crisp offline-first Indian Railways liveries,
 * front loco cabs, window-only night emissive maps, ballast, corridor grass/soil,
 * animated water ripples, station boards, and isometric overview sprites.
 */
(function (global) {
  'use strict';

  const textureCache = {};

  function roundRect(ctx, x, y, w, h, r) {
    const rad = Math.min(r, w / 2, h / 2);
    ctx.beginPath();
    ctx.moveTo(x + rad, y);
    ctx.arcTo(x + w, y, x + w, y + h, rad);
    ctx.arcTo(x + w, y + h, x, y + h, rad);
    ctx.arcTo(x, y + h, x, y, rad);
    ctx.arcTo(x, y, x + w, y, rad);
    ctx.closePath();
  }

  function makeCanvasTexture(key, width, height, drawFn, isLinearData) {
    if (textureCache[key]) return textureCache[key];
    const c = document.createElement('canvas');
    c.width = width;
    c.height = height;
    const ctx = c.getContext('2d');
    drawFn(ctx, width, height);
    const tex = new THREE.CanvasTexture(c);
    if (!isLinearData && THREE.SRGBColorSpace) {
      tex.colorSpace = THREE.SRGBColorSpace;
    }
    tex.anisotropy = 8;
    tex.needsUpdate = true;
    textureCache[key] = tex;
    return tex;
  }

  function drawPanelSeams(ctx, w, h, step, bottomCut, alpha) {
    ctx.strokeStyle = 'rgba(15, 23, 42, ' + (alpha || 0.14) + ')';
    ctx.lineWidth = 2;
    for (let x = step; x < w; x += step) {
      ctx.beginPath();
      ctx.moveTo(x, 10);
      ctx.lineTo(x, h - bottomCut);
      ctx.stroke();
    }
    // Subtle vertical metallic sheen gradient across full body
    const grad = ctx.createLinearGradient(0, 0, 0, h);
    grad.addColorStop(0.0, 'rgba(255,255,255,0.16)');
    grad.addColorStop(0.32, 'rgba(255,255,255,0.03)');
    grad.addColorStop(0.75, 'rgba(0,0,0,0.05)');
    grad.addColorStop(1.0, 'rgba(0,0,0,0.22)');
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, w, h);
  }

  function getLocoSideTexture(rakeType, variantKey) {
    const key = 'loco_side_v3_' + rakeType + '_' + (variantKey || 'def');
    return makeCanvasTexture(key, 1024, 256, function (ctx, w, h) {
      if (rakeType === 'VANDE_BHARAT') {
        const isSaffron = variantKey === 'saffron';
        const primary = isSaffron ? '#EA580C' : '#0284C7';
        const deep = isSaffron ? '#9A3412' : '#0369A1';
        ctx.fillStyle = isSaffron ? '#E2E8F0' : '#F8FAFC';
        ctx.fillRect(0, 0, w, h);
        // Sculpted bottom aero skirt
        ctx.fillStyle = '#1E293B';
        ctx.fillRect(0, h - 38, w, 38);
        ctx.fillStyle = '#0F172A';
        ctx.fillRect(0, h - 14, w, 14);
        // Swept livery band
        ctx.fillStyle = primary;
        ctx.fillRect(0, 108, w, 52);
        ctx.fillStyle = deep;
        ctx.fillRect(0, 160, w, 12);
        ctx.fillStyle = '#0F172A';
        ctx.fillRect(0, 172, w, 6);
        // Flush continuous panoramic tinted glass band
        ctx.fillStyle = '#090D16';
        roundRect(ctx, 36, 40, w - 72, 62, 12);
        ctx.fill();
        for (let i = 0; i < 8; i++) {
          const wx = 58 + i * 114;
          const g = ctx.createLinearGradient(wx, 44, wx + 92, 96);
          g.addColorStop(0, '#334155');
          g.addColorStop(0.5, '#0F172A');
          g.addColorStop(1, '#1E293B');
          ctx.fillStyle = g;
          roundRect(ctx, wx, 46, 92, 50, 6);
          ctx.fill();
          ctx.fillStyle = 'rgba(226,232,240,0.22)';
          ctx.fillRect(wx + 8, 50, 74, 8);
        }
        drawPanelSeams(ctx, w, h, 128, 38, 0.12);
        ctx.fillStyle = '#FFFFFF';
        ctx.font = 'bold 28px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('VANDE BHARAT EXPRESS · वंदे भारत', w / 2, 144);
      } else if (rakeType === 'EXPRESS_ICF') {
        // Classic WAP-4 maroon & cream livery
        ctx.fillStyle = '#7F1D1D';
        ctx.fillRect(0, 0, w, h);
        ctx.fillStyle = '#FEF3C7';
        ctx.fillRect(0, 118, w, 24);
        ctx.fillStyle = '#F59E0B';
        ctx.fillRect(0, 142, w, 6);
        ctx.fillStyle = '#450A0A';
        ctx.fillRect(0, h - 38, w, 38);
        // Cab doors & vertical grab rails
        ctx.strokeStyle = '#FDE68A';
        ctx.lineWidth = 3;
        ctx.strokeRect(30, 44, 68, 162);
        ctx.strokeRect(w - 98, 44, 68, 162);
        ctx.fillStyle = '#0F172A';
        roundRect(ctx, 42, 58, 44, 42, 5);
        ctx.fill();
        roundRect(ctx, w - 86, 58, 44, 42, 5);
        ctx.fill();
        // Louvers
        for (let i = 0; i < 8; i++) {
          const lx = 196 + i * 78;
          ctx.fillStyle = '#450A0A';
          ctx.fillRect(lx, 50, 52, 50);
          ctx.fillStyle = '#991B1B';
          for (let l = 0; l < 5; l++) ctx.fillRect(lx + 4, 55 + l * 9, 44, 3);
        }
        drawPanelSeams(ctx, w, h, 128, 38, 0.22);
        ctx.fillStyle = '#FEF3C7';
        ctx.font = 'bold 34px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('INDIAN RAILWAYS · WAP-4', w / 2, 186);
      } else if (rakeType === 'WDP4D' || variantKey === 'diesel') {
        // WDP-4D EMD dual-cab diesel hood
        ctx.fillStyle = '#0D4A4E';
        ctx.fillRect(0, 0, w, h);
        ctx.fillStyle = '#EA580C';
        ctx.fillRect(0, 112, w, 40);
        ctx.fillStyle = '#FBBF24';
        ctx.fillRect(0, 152, w, 12);
        ctx.fillStyle = '#0F172A';
        ctx.fillRect(0, h - 38, w, 38);
        // Heavy flared radiator grilles
        for (let i = 0; i < 10; i++) {
          const lx = 148 + i * 72;
          ctx.fillStyle = '#082F32';
          ctx.fillRect(lx, 34, 54, 62);
          ctx.fillStyle = '#1E293B';
          for (let l = 0; l < 6; l++) ctx.fillRect(lx + 4, 40 + l * 9, 46, 3);
        }
        // Dual cab side windows
        ctx.fillStyle = '#090D16';
        roundRect(ctx, 36, 48, 62, 46, 6);
        ctx.fill();
        roundRect(ctx, w - 98, 48, 62, 46, 6);
        ctx.fill();
        drawPanelSeams(ctx, w, h, 128, 38, 0.2);
        ctx.fillStyle = '#FFFFFF';
        ctx.font = 'bold 32px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('INDIAN RAILWAYS · WDP-4D', w / 2, 144);
      } else if (rakeType === 'FREIGHT') {
        // WAG-12B DFC Blue/Yellow electric freight
        ctx.fillStyle = '#0369A1';
        ctx.fillRect(0, 0, w, h);
        ctx.fillStyle = '#FBBF24';
        ctx.fillRect(0, 108, w, 38);
        ctx.fillStyle = '#0F172A';
        ctx.fillRect(0, h - 40, w, 40);
        ctx.strokeStyle = '#E0F2FE';
        ctx.lineWidth = 3;
        ctx.strokeRect(28, 38, 68, 164);
        ctx.strokeRect(w - 96, 38, 68, 164);
        ctx.fillStyle = '#0F172A';
        roundRect(ctx, 40, 50, 44, 42, 5);
        ctx.fill();
        for (let i = 0; i < 8; i++) {
          const lx = 180 + i * 82;
          ctx.fillStyle = '#0C4A6E';
          ctx.fillRect(lx, 42, 56, 50);
          ctx.fillStyle = '#075985';
          for (let l = 0; l < 5; l++) ctx.fillRect(lx + 4, 47 + l * 9, 48, 3);
        }
        drawPanelSeams(ctx, w, h, 128, 40, 0.18);
        ctx.fillStyle = '#0F172A';
        ctx.font = 'bold 34px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('WAG-12B · DFC 12000 HP', w / 2, 138);
      } else {
        // Signature WAP-7 / WAP-5 crisp white + crimson belt ("INDIAN RAILWAYS")
        ctx.fillStyle = '#F8FAFC';
        ctx.fillRect(0, 0, w, h);
        // Subtle lower grey chassis stripe
        ctx.fillStyle = '#1E293B';
        ctx.fillRect(0, h - 38, w, 38);
        // Bold crimson IR belt
        ctx.fillStyle = '#DC2626';
        ctx.fillRect(0, 108, w, 44);
        ctx.fillStyle = '#991B1B';
        ctx.fillRect(0, 152, w, 6);
        // Upper dark rain gutter trim
        ctx.fillStyle = '#64748B';
        ctx.fillRect(0, 0, w, 12);
        // Cab doors & tinted recessed side windows
        ctx.strokeStyle = '#64748B';
        ctx.lineWidth = 3;
        ctx.strokeRect(26, 36, 78, 174);
        ctx.strokeRect(w - 104, 36, 78, 174);
        ctx.fillStyle = '#0F172A';
        roundRect(ctx, 40, 48, 50, 46, 6);
        ctx.fill();
        roundRect(ctx, w - 90, 48, 50, 46, 6);
        ctx.fill();
        // Door grab handles
        ctx.fillStyle = '#CBD5E1';
        ctx.fillRect(94, 96, 4, 52);
        ctx.fillRect(w - 98, 96, 4, 52);
        // Cooling radiator louver banks (placed cleanly above brand lettering)
        for (let i = 0; i < 6; i++) {
          const lx = 190 + i * 108;
          ctx.fillStyle = '#CBD5E1';
          ctx.fillRect(lx, 22, 72, 34);
          ctx.fillStyle = '#334155';
          for (let l = 0; l < 4; l++) ctx.fillRect(lx + 4, 26 + l * 7, 64, 3);
        }
        // Subtle mid lower side louver strip
        ctx.fillStyle = '#334155';
        ctx.fillRect(360, 174, 304, 22);
        drawPanelSeams(ctx, w, h, 128, 38, 0.14);
        ctx.fillStyle = '#0F172A';
        ctx.font = 'bold 42px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('INDIAN RAILWAYS', w / 2, 97);
        ctx.fillStyle = '#FFFFFF';
        ctx.font = 'bold 28px sans-serif';
        ctx.fillText(rakeType === 'SHATABDI_LHB' ? 'WAP-5 · 30001' : 'WAP-7 · 37102', w / 2, 141);
      }
    });
  }

  /** High-detail front locomotive face texture (headlamps, windshield mesh guards, IR crest, Devanagari branding). */
  function getLocoFrontTexture(rakeType, variantKey) {
    const key = 'loco_front_v3_' + rakeType + '_' + (variantKey || 'def');
    return makeCanvasTexture(key, 512, 512, function (ctx, w, h) {
      const isSaffron = variantKey === 'saffron';
      if (rakeType === 'VANDE_BHARAT') {
        ctx.fillStyle = isSaffron ? '#E2E8F0' : '#F8FAFC';
        ctx.fillRect(0, 0, w, h);
        // Sculpted aero colored V-stripe
        ctx.fillStyle = isSaffron ? '#EA580C' : '#0284C7';
        ctx.beginPath();
        ctx.moveTo(0, 210);
        ctx.lineTo(w, 210);
        ctx.lineTo(w, 330);
        ctx.lineTo(w / 2, 380);
        ctx.lineTo(0, 330);
        ctx.closePath();
        ctx.fill();
        // Bottom matte slate nose skirt
        ctx.fillStyle = '#1E293B';
        ctx.fillRect(0, 415, w, 97);
        // Panoramic black wraparound cockpit windshield
        ctx.fillStyle = '#05080F';
        roundRect(ctx, 48, 86, w - 96, 150, 24);
        ctx.fill();
        // Diagonal glass reflection sheen
        ctx.fillStyle = 'rgba(186,230,253,0.18)';
        ctx.beginPath();
        ctx.moveTo(90, 94);
        ctx.lineTo(220, 94);
        ctx.lineTo(140, 228);
        ctx.lineTo(66, 228);
        ctx.closePath();
        ctx.fill();
        // Dual wipers
        ctx.strokeStyle = '#334155';
        ctx.lineWidth = 6;
        ctx.beginPath();
        ctx.moveTo(160, 230); ctx.lineTo(220, 128);
        ctx.moveTo(352, 230); ctx.lineTo(310, 128);
        ctx.stroke();
        // Center IR crest badge
        ctx.fillStyle = '#F8FAFC';
        ctx.beginPath();
        ctx.arc(w / 2, 294, 34, 0, Math.PI * 2);
        ctx.fill();
        ctx.strokeStyle = '#0F172A';
        ctx.lineWidth = 4;
        ctx.stroke();
        ctx.fillStyle = isSaffron ? '#EA580C' : '#0284C7';
        ctx.font = 'bold 20px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('IR', w / 2, 302);
        // Devanagari branding
        ctx.fillStyle = '#FFFFFF';
        ctx.font = 'bold 34px sans-serif';
        ctx.fillText('वंदे भारत', w / 2, 360);
        // Sleek twin LED DRL headlight bars
        ctx.fillStyle = '#FEF9C3';
        roundRect(ctx, 46, 308, 108, 28, 12);
        ctx.fill();
        roundRect(ctx, w - 154, 308, 108, 28, 12);
        ctx.fill();
      } else if (rakeType === 'WDP4D' || variantKey === 'diesel') {
        ctx.fillStyle = '#0D4A4E';
        ctx.fillRect(0, 0, w, h);
        ctx.fillStyle = '#EA580C';
        ctx.fillRect(0, 250, w, 90);
        ctx.fillStyle = '#FBBF24';
        ctx.fillRect(0, 340, w, 24);
        ctx.fillStyle = '#0F172A';
        ctx.fillRect(0, 412, w, 100);
        // Twin angled cab glass
        ctx.fillStyle = '#070B14';
        roundRect(ctx, 56, 108, 178, 118, 10); ctx.fill();
        roundRect(ctx, 278, 108, 178, 118, 10); ctx.fill();
        // Number board
        ctx.fillStyle = '#FFFFFF';
        ctx.font = 'bold 34px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('WDP-4D', w / 2, 308);
        ctx.fillStyle = '#FEF9C3';
        ctx.beginPath(); ctx.arc(w / 2, 68, 26, 0, Math.PI * 2); ctx.fill();
      } else if (rakeType === 'FREIGHT') {
        ctx.fillStyle = '#0369A1';
        ctx.fillRect(0, 0, w, h);
        ctx.fillStyle = '#FBBF24';
        ctx.fillRect(0, 260, w, 72);
        ctx.fillStyle = '#0F172A';
        ctx.fillRect(0, 412, w, 100);
        ctx.fillStyle = '#070B14';
        roundRect(ctx, 56, 110, 180, 116, 10); ctx.fill();
        roundRect(ctx, 276, 110, 180, 116, 10); ctx.fill();
        ctx.fillStyle = '#0F172A';
        ctx.font = 'bold 36px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('WAG-12B', w / 2, 310);
      } else {
        // Signature WAP-7 / WAP-5 / WAP-4 authentic front cab face
        const isWap4 = rakeType === 'EXPRESS_ICF';
        ctx.fillStyle = isWap4 ? '#7F1D1D' : '#F8FAFC';
        ctx.fillRect(0, 0, w, h);
        ctx.fillStyle = isWap4 ? '#FEF3C7' : '#DC2626';
        ctx.fillRect(0, 250, w, 62);
        ctx.fillStyle = '#1E293B';
        ctx.fillRect(0, 392, w, 120);
        // Subtle hazard stripes on lower buffer beam
        ctx.fillStyle = '#F59E0B';
        for (let sx = 0; sx < w; sx += 44) {
          ctx.fillRect(sx, 456, 22, 56);
        }
        // Twin front windshields with iconic Indian Railways protective wire mesh!
        [56, 274].forEach(function (wx) {
          ctx.fillStyle = '#090D16';
          roundRect(ctx, wx, 102, 182, 126, 12);
          ctx.fill();
          ctx.strokeStyle = '#334155';
          ctx.lineWidth = 4;
          ctx.strokeRect(wx + 6, 108, 170, 114);
          // Protective wire stone-guard grid
          ctx.strokeStyle = 'rgba(148,163,184,0.38)';
          ctx.lineWidth = 2;
          for (let gx = wx + 22; gx < wx + 174; gx += 18) {
            ctx.beginPath(); ctx.moveTo(gx, 110); ctx.lineTo(gx, 220); ctx.stroke();
          }
          for (let gy = 126; gy < 218; gy += 18) {
            ctx.beginPath(); ctx.moveTo(wx + 8, gy); ctx.lineTo(wx + 174, gy); ctx.stroke();
          }
        });
        // Twin circular beam headlamp bezel housing
        ctx.fillStyle = '#1E293B';
        roundRect(ctx, w / 2 - 58, 258, 116, 46, 20); ctx.fill();
        ctx.fillStyle = '#FEF9C3';
        ctx.beginPath(); ctx.arc(w / 2 - 24, 281, 16, 0, Math.PI * 2); ctx.fill();
        ctx.beginPath(); ctx.arc(w / 2 + 24, 281, 16, 0, Math.PI * 2); ctx.fill();
        // Top amber flasher + circular twin-beam headlight
        ctx.fillStyle = '#FEF9C3';
        ctx.beginPath(); ctx.arc(w / 2, 54, 22, 0, Math.PI * 2); ctx.fill();
        ctx.strokeStyle = '#475569'; ctx.lineWidth = 5; ctx.stroke();
        // Loco number stencil
        ctx.fillStyle = isWap4 ? '#FEF3C7' : '#0F172A';
        ctx.font = 'bold 30px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText(isWap4 ? 'WAP-4 · 22691' : (rakeType === 'SHATABDI_LHB' ? 'WAP-5 · 30001' : 'WAP-7 · 37102'), w / 2, 362);
      }
    });
  }

  function getCoachSideTexture(rakeType, isNight) {
    const key = 'coach_side_v3_' + rakeType + '_' + (isNight ? 'n' : 'd');
    return makeCanvasTexture(key, 1024, 256, function (ctx, w, h) {
      let body = '#B91C1C', upper = '#991B1B', lower = '#64748B', stripe = '#E2E8F0', label = 'RAJDHANI EXPRESS · राजधानी';
      if (rakeType === 'VANDE_BHARAT') {
        body = '#F8FAFC'; upper = '#E2E8F0'; lower = '#334155'; stripe = '#0284C7'; label = 'VANDE BHARAT EXPRESS';
      } else if (rakeType === 'SHATABDI_LHB') {
        body = '#1D4ED8'; upper = '#1E40AF'; lower = '#1E293B'; stripe = '#F8FAFC'; label = 'SHATABDI EXPRESS';
      } else if (rakeType === 'EXPRESS_ICF') {
        body = '#047857'; upper = '#065F46'; lower = '#064E3B'; stripe = '#FDE68A'; label = 'INDIAN RAILWAYS';
      } else if (rakeType === 'EXPRESS_LHB') {
        body = '#C2410C'; upper = '#9A3412'; lower = '#7C2D12'; stripe = '#FDE68A'; label = 'LHB SUPERFAST';
      }
      ctx.fillStyle = body;
      ctx.fillRect(0, 0, w, h);
      // Authentic LHB two-tone silver/slate lower skirt & top rain gutter band
      ctx.fillStyle = upper;
      ctx.fillRect(0, 0, w, 24);
      ctx.fillStyle = lower;
      ctx.fillRect(0, h - 46, w, 46);
      // Crisp horizontal livery stripes
      ctx.fillStyle = stripe;
      ctx.fillRect(0, 128, w, 14);
      ctx.fillRect(0, 26, w, 9);
      ctx.fillStyle = 'rgba(255,255,255,0.22)';
      ctx.fillRect(0, h - 48, w, 4);

      // End vestibule boarding doors with porthole windows & stainless handles
      [18, w - 76].forEach(function (dx) {
        ctx.fillStyle = 'rgba(15,23,42,0.18)';
        ctx.fillRect(dx, 36, 58, 174);
        ctx.strokeStyle = 'rgba(15,23,42,0.55)';
        ctx.lineWidth = 3;
        ctx.strokeRect(dx, 36, 58, 174);
        ctx.fillStyle = '#0F172A';
        roundRect(ctx, dx + 13, 52, 32, 48, 5); ctx.fill();
        ctx.fillStyle = isNight ? '#FDE68A' : '#334155';
        roundRect(ctx, dx + 16, 55, 26, 42, 4); ctx.fill();
        // Door grab handrails
        ctx.fillStyle = '#E2E8F0';
        ctx.fillRect(dx + 4, 118, 4, 58);
        ctx.fillRect(dx + 50, 118, 4, 58);
      });

      // Framed double-glazed LHB panoramic coach windows
      const winCount = 9;
      const startX = 100;
      const span = w - 200;
      const step = span / winCount;
      for (let i = 0; i < winCount; i++) {
        const wx = startX + i * step + 5;
        const ww = step - 12;
        // Black rubber gasket
        ctx.fillStyle = '#090D16';
        roundRect(ctx, wx, 46, ww, 66, 8);
        ctx.fill();
        // Glass pane
        if (isNight) {
          const g = ctx.createLinearGradient(wx, 50, wx, 108);
          g.addColorStop(0, '#FEF3C7');
          g.addColorStop(0.55, '#FCD34D');
          g.addColorStop(1, '#D97706');
          ctx.fillStyle = g;
        } else {
          const g = ctx.createLinearGradient(wx, 50, wx + ww, 108);
          g.addColorStop(0, '#475569');
          g.addColorStop(0.45, '#1E293B');
          g.addColorStop(1, '#0F172A');
          ctx.fillStyle = g;
        }
        roundRect(ctx, wx + 4, 50, ww - 8, 58, 5);
        ctx.fill();
        if (!isNight) {
          ctx.fillStyle = 'rgba(226,232,240,0.34)';
          ctx.fillRect(wx + 8, 54, ww - 16, 10);
          // Subtle interior curtain hint
          ctx.fillStyle = 'rgba(255,255,255,0.08)';
          ctx.fillRect(wx + 6, 52, 8, 54);
        }
        // Center mullion
        ctx.fillStyle = '#090D16';
        ctx.fillRect(wx + ww / 2 - 2, 46, 4, 66);
      }

      drawPanelSeams(ctx, w, h, 128, 46, 0.12);

      // Coach class plaque & crisp branding
      ctx.fillStyle = rakeType === 'VANDE_BHARAT' ? '#0F172A' : '#F8FAFC';
      ctx.font = 'bold 20px sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText(label, w / 2, 182);
    });
  }

  /**
   * Window-ONLY emissive map: pure black everywhere except warm lit coach windows!
   * Prevents the whole coach metal body from glowing brown at dusk/night.
   */
  function getCoachWindowEmissiveTexture() {
    return makeCanvasTexture('coach_win_emissive_v3', 512, 128, function (ctx, w, h) {
      ctx.fillStyle = '#000000';
      ctx.fillRect(0, 0, w, h);
      // Warm end door portholes
      [9, w - 38].forEach(function (dx) {
        ctx.fillStyle = '#F59E0B';
        roundRect(ctx, dx + 8, 27, 13, 21, 2);
        ctx.fill();
      });
      // Main passenger bay windows with realistic random dim/bright variation
      const winCount = 9;
      const startX = 50;
      const span = w - 100;
      const step = span / winCount;
      for (let i = 0; i < winCount; i++) {
        const wx = startX + i * step + 4.5;
        const ww = step - 10;
        const warmColor = (i === 2 || i === 6) ? '#FDE68A' : (i === 4 ? '#F59E0B' : '#FCD34D');
        ctx.fillStyle = warmColor;
        roundRect(ctx, wx, 25, ww, 29, 3);
        ctx.fill();
        ctx.fillStyle = '#000000';
        ctx.fillRect(wx + ww / 2 - 1, 24, 2, 31);
      }
    });
  }

  const boardCacheKeys = [];
  function getStationBoardTexture(code, name) {
    const cleanCode = String(code || 'STN').toUpperCase().slice(0, 6);
    const cleanName = String(name || 'INDIAN RAILWAYS').toUpperCase().slice(0, 22);
    const key = 'board_v3_' + cleanCode + '|' + cleanName;
    if (!textureCache[key] && boardCacheKeys.length >= 24) {
      const oldest = boardCacheKeys.shift();
      if (oldest && textureCache[oldest]) {
        try { textureCache[oldest].dispose(); } catch (e) {}
        delete textureCache[oldest];
      }
    }
    if (!textureCache[key]) boardCacheKeys.push(key);
    return makeCanvasTexture(key, 512, 160, function (ctx, w, h) {
      ctx.fillStyle = '#FACC15';
      ctx.fillRect(0, 0, w, h);
      // Classic Indian Railways double black frame border
      ctx.strokeStyle = '#0F172A';
      ctx.lineWidth = 10;
      ctx.strokeRect(5, 5, w - 10, h - 10);
      ctx.lineWidth = 3;
      ctx.strokeRect(16, 16, w - 32, h - 32);
      ctx.fillStyle = '#0F172A';
      ctx.textAlign = 'center';
      ctx.font = 'bold 36px sans-serif';
      ctx.fillText(cleanName, w / 2, 76);
      ctx.font = 'bold 26px sans-serif';
      ctx.fillText('भारतीय रेल  ·  ' + cleanCode, w / 2, 122);
    });
  }

  function getBallastTexture() {
    return makeCanvasTexture('ballast_gravel_v3', 256, 256, function (ctx, w, h) {
      ctx.fillStyle = '#6B655F';
      ctx.fillRect(0, 0, w, h);
      // Dark oil/brake-dust track center band
      const g = ctx.createLinearGradient(0, 0, w, 0);
      g.addColorStop(0.0, 'rgba(30,27,24,0.22)');
      g.addColorStop(0.28, 'rgba(0,0,0,0.0)');
      g.addColorStop(0.5, 'rgba(28,25,23,0.28)');
      g.addColorStop(0.72, 'rgba(0,0,0,0.0)');
      g.addColorStop(1.0, 'rgba(30,27,24,0.22)');
      ctx.fillStyle = g;
      ctx.fillRect(0, 0, w, h);
      let seed = 42;
      function rand() {
        seed = (seed * 16807) % 2147483647;
        return (seed - 1) / 2147483646;
      }
      for (let i = 0; i < 2400; i++) {
        const shade = Math.floor(62 + rand() * 98);
        const warm = Math.floor(rand() * 10);
        ctx.fillStyle = 'rgb(' + (shade + warm) + ',' + shade + ',' + Math.max(20, shade - 8) + ')';
        ctx.fillRect(rand() * w, rand() * h, 2 + rand() * 4, 2 + rand() * 3);
      }
    });
  }

  /** Crisp close-up procedural grass/soil corridor skirt texture so tracks never float on blurry satellite pixels. */
  function getCorridorGroundTexture() {
    return makeCanvasTexture('corridor_ground_v3', 256, 256, function (ctx, w, h) {
      ctx.fillStyle = '#4B5D3A';
      ctx.fillRect(0, 0, w, h);
      // Edge blending alpha mask painted directly via horizontal fade gradient toward outer edges
      let seed = 1337;
      function rand() {
        seed = (seed * 16807) % 2147483647;
        return (seed - 1) / 2147483646;
      }
      for (let i = 0; i < 1800; i++) {
        const r = rand();
        if (r < 0.25) {
          ctx.fillStyle = 'rgba(110, 96, 72, 0.45)';
        } else if (r < 0.65) {
          ctx.fillStyle = 'rgba(65, 92, 42, 0.55)';
        } else {
          ctx.fillStyle = 'rgba(95, 118, 56, 0.45)';
        }
        ctx.fillRect(rand() * w, rand() * h, 3 + rand() * 7, 3 + rand() * 6);
      }
    });
  }

  /** Subtle procedural water ripple texture for 3D river/sea crossings under steel truss bridges. */
  function getWaterRippleTexture() {
    return makeCanvasTexture('water_ripple_v3', 256, 256, function (ctx, w, h) {
      ctx.fillStyle = '#0B4A6E';
      ctx.fillRect(0, 0, w, h);
      let seed = 2025;
      function rand() {
        seed = (seed * 16807) % 2147483647;
        return (seed - 1) / 2147483646;
      }
      for (let i = 0; i < 220; i++) {
        const y = rand() * h;
        const x = rand() * w;
        const len = 18 + rand() * 44;
        ctx.strokeStyle = rand() > 0.5 ? 'rgba(186,230,253,0.28)' : 'rgba(14,116,144,0.36)';
        ctx.lineWidth = 1.5 + rand() * 2;
        ctx.beginPath();
        ctx.moveTo(x, y);
        ctx.lineTo(x + len, y + (rand() - 0.5) * 3);
        ctx.stroke();
      }
    });
  }

  /** Crisp isometric mini-train canvas sprite for the national map overview. */
  function createIsoTrainSpriteImage(hexColor, isHalted, isNotRunning) {
    const sz = 64;
    const c = document.createElement('canvas');
    c.width = sz;
    c.height = sz;
    const ctx = c.getContext('2d');
    ctx.clearRect(0, 0, sz, sz);

    // Subtle ground drop shadow
    ctx.fillStyle = 'rgba(0, 0, 0, 0.45)';
    roundRect(ctx, 21, 11, 24, 44, 7);
    ctx.fill();

    // Main locomotive + coupled carriage silhouette
    ctx.fillStyle = isNotRunning ? '#EF4444' : hexColor;
    ctx.strokeStyle = '#0A0F1A';
    ctx.lineWidth = 2.6;
    roundRect(ctx, 20, 7, 22, 44, 7);
    ctx.fill();
    ctx.stroke();

    // Highlight bevel for isometric 3D look
    ctx.fillStyle = 'rgba(255, 255, 255, 0.34)';
    roundRect(ctx, 23, 11, 6, 36, 3);
    ctx.fill();

    // Dark front windshield / aero nose cab
    ctx.fillStyle = '#0F172A';
    roundRect(ctx, 23, 10, 16, 8, 3);
    ctx.fill();

    // Glowing twin headlights (or red parked bar when stopped)
    if (isNotRunning) {
      ctx.fillStyle = '#FEE2E2';
      ctx.fillRect(25, 12, 12, 3);
    } else if (isHalted) {
      ctx.fillStyle = '#FED7AA';
      ctx.beginPath();
      ctx.arc(26, 8.5, 2.2, 0, Math.PI * 2);
      ctx.arc(36, 8.5, 2.2, 0, Math.PI * 2);
      ctx.fill();
    } else {
      ctx.fillStyle = '#FEF9C3';
      ctx.beginPath();
      ctx.arc(26, 8.5, 2.6, 0, Math.PI * 2);
      ctx.arc(36, 8.5, 2.6, 0, Math.PI * 2);
      ctx.fill();
    }

    // Coupler gap line separating loco and rear coach roof
    ctx.fillStyle = '#0F172A';
    ctx.fillRect(20, 32, 22, 2.5);

    // Roof HVAC pods
    ctx.fillStyle = 'rgba(15, 23, 42, 0.55)';
    ctx.fillRect(26, 21, 10, 8);
    ctx.fillRect(26, 37, 10, 9);

    return { width: sz, height: sz, data: ctx.getImageData(0, 0, sz, sz).data };
  }

  function buildContainerTexture(baseHex) {
    const key = 'container_v3_' + baseHex;
    return makeCanvasTexture(key, 256, 128, function (ctx, w, h) {
      ctx.fillStyle = baseHex;
      ctx.fillRect(0, 0, w, h);
      for (let x = 6; x < w; x += 12) {
        ctx.fillStyle = 'rgba(0,0,0,0.18)';
        ctx.fillRect(x, 0, 4, h);
        ctx.fillStyle = 'rgba(255,255,255,0.09)';
        ctx.fillRect(x + 4, 0, 2, h);
      }
      ctx.strokeStyle = 'rgba(255,255,255,0.28)';
      ctx.lineWidth = 4;
      ctx.strokeRect(2, 2, w - 4, h - 4);
      ctx.fillStyle = 'rgba(255,255,255,0.75)';
      ctx.font = 'bold 18px sans-serif';
      ctx.fillText('CONCOR', 16, 32);
    });
  }

  global.Rail3DTextures = {
    getLocoSideTexture: getLocoSideTexture,
    getLocoFrontTexture: getLocoFrontTexture,
    getCoachSideTexture: getCoachSideTexture,
    getCoachWindowEmissiveTexture: getCoachWindowEmissiveTexture,
    getStationBoardTexture: getStationBoardTexture,
    getBallastTexture: getBallastTexture,
    getCorridorGroundTexture: getCorridorGroundTexture,
    getWaterRippleTexture: getWaterRippleTexture,
    getContainerTexture: buildContainerTexture,
    createIsoTrainSpriteImage: createIsoTrainSpriteImage
  };
})(window);
