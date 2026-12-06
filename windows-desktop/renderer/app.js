const THEMES = {
  RELAX_SKY:        { slug: "sky",      name: "Relax Sky",         primary: "#00A3FF", darkPri: "#0077CC", soft: "#E6F6FF", bg: "#FCF8F5", surface: "#FFFFFF", elevated: "#F5F7FA", muted: "#EEF1F6", ink: "#1C1C1E", sub: "#6E6E73", dark: false },
  MIDNIGHT_OLED:    { slug: "midnight", name: "Midnight Dark",     primary: "#38BDF8", darkPri: "#7DD3FC", soft: "#162C42", bg: "#0B0F17", surface: "#151C28", elevated: "#1C2536", muted: "#243046", ink: "#F8FAFC", sub: "#94A3B8", dark: true  },
  AMALFI_SUN:       { slug: "amalfi",   name: "Amalfi Terracotta", primary: "#E05A47", darkPri: "#B83D2B", soft: "#FFEDE8", bg: "#FCF7F2", surface: "#FFFFFF", elevated: "#FAF1EA", muted: "#F3E7DD", ink: "#1C1C1E", sub: "#6E5D55", dark: false },
  KYOTO_MATCHA:     { slug: "matcha",   name: "Kyoto Matcha",      primary: "#2A855E", darkPri: "#1E6345", soft: "#E3F3EC", bg: "#F3F8F5", surface: "#FFFFFF", elevated: "#EAF3EE", muted: "#E0ECE5", ink: "#16221C", sub: "#566B60", dark: false },
  SANTORINI_COBALT: { slug: "cobalt",   name: "Santorini Cobalt",  primary: "#2563EB", darkPri: "#1D4ED8", soft: "#E8EFFF", bg: "#F4F7FF", surface: "#FFFFFF", elevated: "#ECF1FC", muted: "#E2EAF8", ink: "#111827", sub: "#4B5563", dark: false },
  TOKYO_TWILIGHT:   { slug: "tokyo",    name: "Tokyo Sunset",      primary: "#FB7185", darkPri: "#FDA4AF", soft: "#331D2C", bg: "#13111C", surface: "#1E1B2E", elevated: "#27233B", muted: "#322C4A", ink: "#FAF5FF", sub: "#B4ABC8", dark: true  },
  NORDIC_SLATE:     { slug: "nordic",   name: "Nordic Minimal",    primary: "#334155", darkPri: "#1E293B", soft: "#E2E8F0", bg: "#F8FAFC", surface: "#FFFFFF", elevated: "#F1F5F9", muted: "#E2E8F0", ink: "#0F172A", sub: "#64748B", dark: false }
};

const MAP_STYLES = {
  liberty: "https://tiles.openfreemap.org/styles/liberty",
  positron: "https://tiles.openfreemap.org/styles/positron",
  dark: "https://tiles.openfreemap.org/styles/dark",
  topo: {
    version: 8,
    sources: {
      topo: {
        type: "raster",
        tiles: ["https://services.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/{z}/{y}/{x}"],
        tileSize: 256
      }
    },
    layers: [{ id: "topo-layer", type: "raster", source: "topo" }]
  },
  satellite: {
    version: 8,
    sources: {
      sat: {
        type: "raster",
        tiles: ["https://services.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"],
        tileSize: 256
      }
    },
    layers: [{ id: "sat-layer", type: "raster", source: "sat" }]
  }
};

const SOCIAL_LOGOS = {
  TIKTOK: `<span style="display:inline-flex;align-items:center;justify-content:center;width:18px;height:18px;border-radius:5px;background:#0F0F12;color:#25F4EE;font-weight:900;font-size:11px;">♪</span>`,
  INSTAGRAM: `<span style="display:inline-flex;align-items:center;justify-content:center;width:18px;height:18px;border-radius:5px;background:linear-gradient(45deg,#FEDA75,#D62976,#4F5BD5);color:#FFF;font-weight:900;font-size:10px;">◎</span>`,
  YOUTUBE: `<span style="display:inline-flex;align-items:center;justify-content:center;width:18px;height:18px;border-radius:5px;background:#FF0033;color:#FFF;font-weight:900;font-size:9px;">▶</span>`,
  GOOGLE_MAPS: `<span style="display:inline-flex;align-items:center;justify-content:center;width:18px;height:18px;border-radius:5px;background:#34A853;color:#FFF;font-weight:900;font-size:10px;">📍</span>`
};

let state = {
  profile: {
    displayName: "",
    handle: "",
    email: "",
    authProvider: "LOCAL",
    homeCity: "",
    joinedAtEpochMillis: 0,
    visitedCountryCodes: [],
    themePreset: "RELAX_SKY",
    useMetricUnits: true,
    isLoggedIn: false,
    hasCompletedOnboarding: true
  },
  spots: [],
  lists: [],
  trips: [],
  savedInputs: []
};

let activeTab = "trips";
let activeTripId = null;
let map = null;
let mapMarkers = [];
let globeAnimId = null;
let globeRotLon = 20;
let globeRotLat = 20;

function uid(prefix) {
  return `${prefix}_${Math.random().toString(36).slice(2, 10)}`;
}

function showToast(msg) {
  const el = document.getElementById("toastPill");
  el.textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(showToast._t);
  showToast._t = setTimeout(() => el.classList.add("hidden"), 2800);
}

async function persist() {
  if (window.relaxDesktop) {
    await window.relaxDesktop.saveState(state);
  } else {
    localStorage.setItem("relax_desktop_state", JSON.stringify(state));
  }
}

function applyTheme(presetKey) {
  const t = THEMES[presetKey] || THEMES.RELAX_SKY;
  const r = document.documentElement.style;
  r.setProperty("--bg", t.bg);
  r.setProperty("--surface", t.surface);
  r.setProperty("--elevated", t.elevated);
  r.setProperty("--muted", t.muted);
  r.setProperty("--ink", t.ink);
  r.setProperty("--sub", t.sub);
  r.setProperty("--primary", t.primary);
  r.setProperty("--primary-dark", t.darkPri);
  r.setProperty("--primary-soft", t.soft);
  r.setProperty("--border", t.dark ? "rgba(255,255,255,0.10)" : "rgba(28,28,30,0.09)");

  const iconSrc = `../assets/icon_${t.slug}.png`;
  document.getElementById("sidebarAppIcon").src = iconSrc;
  document.getElementById("authAppIcon").src = iconSrc;
  document.getElementById("activeThemeLabel").textContent = t.name;

  if (window.relaxDesktop) {
    window.relaxDesktop.setThemeIcon(t.slug);
  }
}

function haversineMeters(lat1, lon1, lat2, lon2) {
  const toRad = (d) => (d * Math.PI) / 180;
  const R = 6371000;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a = Math.min(
    1,
    Math.max(
      0,
      Math.sin(dLat / 2) ** 2 +
        Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2
    )
  );
  return Math.round(2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a)));
}

function optimize2Opt(spots) {
  if (spots.length <= 2) return [...spots];
  let route = [...spots];
  let improved = true;
  while (improved) {
    improved = false;
    for (let i = 0; i < route.length - 2; i++) {
      for (let k = i + 2; k < route.length; k++) {
        const a = route[i], b = route[i + 1], c = route[k], d = route[k + 1];
        const cur = haversineMeters(a.lat, a.lng, b.lat, b.lng) + (d ? haversineMeters(c.lat, c.lng, d.lat, d.lng) : 0);
        const alt = haversineMeters(a.lat, a.lng, c.lat, c.lng) + (d ? haversineMeters(b.lat, b.lng, d.lat, d.lng) : 0);
        if (alt + 5 < cur) {
          route = [...route.slice(0, i + 1), ...route.slice(i + 1, k + 1).reverse(), ...route.slice(k + 1)];
          improved = true;
        }
      }
    }
  }
  return route;
}

function computeCountdown(trip) {
  if (!trip.startDateIso || !trip.endDateIso) {
    return { departText: `${(trip.days || []).length || 1}d`, departLbl: "PLANNED", homeText: "Flex", homeLbl: "DATES" };
  }
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  const start = new Date(`${trip.startDateIso}T00:00:00`);
  const end = new Date(`${trip.endDateIso}T00:00:00`);
  const msDay = 86400000;
  if (today < start) {
    return {
      departText: `${Math.round((start - today) / msDay)}d`,
      departLbl: "UNTIL TRIP",
      homeText: `${Math.round((end - today) / msDay)}d`,
      homeLbl: "UNTIL HOME"
    };
  }
  if (today <= end) {
    const curDay = Math.round((today - start) / msDay) + 1;
    return {
      departText: `Day ${curDay}`,
      departLbl: "ON TRIP",
      homeText: `${Math.max(0, Math.round((end - today) / msDay))}d`,
      homeLbl: "UNTIL HOME"
    };
  }
  return { departText: "Done", departLbl: "COMPLETED", homeText: "0d", homeLbl: "BACK HOME" };
}

// ---- MapLibre GL 60fps Vector World Map ----
function initMap() {
  map = new maplibregl.Map({
    container: "mapContainer",
    style: MAP_STYLES.liberty,
    center: [14.2, 34.0],
    zoom: 2.2
  });

  map.addControl(new maplibregl.NavigationControl(), "bottom-right");

  map.on("contextmenu", async (e) => {
    const { lat, lng } = e.lngLat;
    showToast("Geocoding dropped pin...");
    try {
      const resp = await fetch(`https://photon.komoot.io/reverse?lon=${lng}&lat=${lat}&lang=en`);
      const j = await resp.json();
      const props = (j.features && j.features[0] && j.features[0].properties) || {};
      const name = props.name || props.street || `Pinned Spot (${lat.toFixed(3)}, ${lng.toFixed(3)})`;
      const city = props.city || props.town || props.village || props.county || "Pinned Area";
      const cc = (props.countrycode || "").toUpperCase();
      const country = props.country || cc || "World";
      const newSpot = {
        id: uid("spot"),
        name,
        description: `Pinned on map in ${city}, ${country}`,
        address: `${name}, ${city}`,
        city,
        country,
        countryCode: cc,
        lat,
        lng,
        category: "ATTRACTIONS",
        sourceType: "MANUAL",
        sourceTitle: "Pinned on Windows Map",
        defaultDurationMinutes: 60
      };
      state.spots.unshift(newSpot);
      await persist();
      refreshAll();
      showToast(`Pinned ${name} (${city})`);
    } catch {
      showToast("Saved custom coordinate pin");
    }
  });

  map.on("style.load", () => renderMapData());
}

function renderMapData() {
  if (!map || !map.isStyleLoaded()) return;
  mapMarkers.forEach((m) => m.remove());
  mapMarkers = [];

  if (map.getLayer("trip-route-line")) map.removeLayer("trip-route-line");
  if (map.getSource("trip-route")) map.removeSource("trip-route");

  const activeTrip = state.trips.find((t) => t.id === activeTripId);
  let visibleSpots = state.spots;
  const routeCoords = [];

  if (activeTrip) {
    const spotMap = new Map(state.spots.map((s) => [s.id, s]));
    const ordered = [];
    (activeTrip.days || []).forEach((d) => {
      (d.stops || []).forEach((st) => {
        const sp = spotMap.get(st.spotId);
        if (sp) {
          ordered.push(sp);
          routeCoords.push([sp.lng, sp.lat]);
        }
      });
    });
    visibleSpots = ordered.length ? ordered : state.spots;
  }

  if (routeCoords.length >= 2) {
    map.addSource("trip-route", {
      type: "geojson",
      data: {
        type: "Feature",
        geometry: { type: "LineString", coordinates: routeCoords }
      }
    });
    map.addLayer({
      id: "trip-route-line",
      type: "line",
      source: "trip-route",
      paint: {
        "line-color": (THEMES[state.profile.themePreset] || THEMES.RELAX_SKY).primary,
        "line-width": 4
      }
    });
  }

  visibleSpots.forEach((sp, idx) => {
    if (!sp.lat && !sp.lng) return;
    const pin = document.createElement("div");
    pin.style.cssText =
      "width:28px;height:28px;border-radius:50%;background:var(--primary);color:#fff;border:2.5px solid #fff;display:flex;align-items:center;justify-content:center;font-weight:800;font-size:11px;box-shadow:0 4px 12px rgba(0,0,0,0.25);cursor:pointer;";
    pin.textContent = activeTrip ? String(idx + 1) : "•";
    pin.title = `${sp.name} · ${sp.city}`;
    const marker = new maplibregl.Marker({ element: pin })
      .setLngLat([sp.lng, sp.lat])
      .setPopup(new maplibregl.Popup({ offset: 18 }).setHTML(`<strong>${sp.name}</strong><br/><small>${sp.city}, ${sp.country}</small>`))
      .addTo(map);
    mapMarkers.push(marker);
  });

  if (visibleSpots.length === 1) {
    map.flyTo({ center: [visibleSpots[0].lng, visibleSpots[0].lat], zoom: 13 });
  } else if (visibleSpots.length > 1) {
    const b = new maplibregl.LngLatBounds();
    visibleSpots.forEach((s) => b.extend([s.lng, s.lat]));
    map.fitBounds(b, { padding: 70, maxZoom: 14 });
  }
}

// ---- Search & Geocoding ----
async function searchPlacesWorldwide(query) {
  const resp = await fetch(`https://photon.komoot.io/api/?q=${encodeURIComponent(query)}&limit=8&lang=en`);
  const j = await resp.json();
  return (j.features || [])
    .map((f) => {
      const p = f.properties || {};
      const c = (f.geometry && f.geometry.coordinates) || [0, 0];
      if (!p.name) return null;
      const cc = (p.countrycode || "").toUpperCase();
      return {
        id: uid("spot"),
        name: p.name,
        description: `${p.osm_value || "Place"} in ${p.city || p.state || p.country || "World"}`,
        address: [p.street, p.city, p.country].filter(Boolean).join(", "),
        city: p.city || p.town || p.village || p.state || p.name,
        country: p.country || cc || "World",
        countryCode: cc,
        lat: c[1],
        lng: c[0],
        category: "ATTRACTIONS",
        sourceType: "MANUAL",
        sourceTitle: "Worldwide Search",
        defaultDurationMinutes: 75
      };
    })
    .filter(Boolean);
}

// ---- Panel Rendering ----
function refreshAll() {
  const authOverlay = document.getElementById("authOverlay");
  if (!state.profile.isLoggedIn) {
    authOverlay.classList.remove("hidden");
    return;
  }
  authOverlay.classList.add("hidden");
  applyTheme(state.profile.themePreset || "RELAX_SKY");
  document.getElementById("sidebarUserLabel").textContent =
    `${state.profile.displayName || "Traveller"} ${state.profile.email ? `· ${state.profile.email}` : ""}`;

  const isPassport = activeTab === "passport";
  document.getElementById("mapContainer").style.display = isPassport ? "none" : "block";
  document.getElementById("mapToolbar").style.display = isPassport ? "none" : "flex";
  document.getElementById("desktopGlobeCanvas").style.display = isPassport ? "block" : "none";
  document.getElementById("mapHintPill").textContent = isPassport
    ? "Drag the 3D Travel Globe to inspect your stamped countries"
    : "Right-click anywhere on the world map to drop & geocode a pin";

  if (isPassport) startGlobeLoop();
  else stopGlobeLoop();

  if (activeTab === "trips") renderTripsPanel();
  else if (activeTab === "spots") renderSpotsPanel();
  else if (activeTab === "vault") renderVaultPanel();
  else if (activeTab === "passport") renderPassportPanel();

  if (!isPassport) renderMapData();
}

function renderTripsPanel() {
  const titleEl = document.getElementById("panelTitle");
  const actionEl = document.getElementById("panelHeaderAction");
  const body = document.getElementById("panelBody");
  body.innerHTML = "";

  const activeTrip = state.trips.find((t) => t.id === activeTripId);
  if (activeTrip) {
    titleEl.textContent = activeTrip.title;
    actionEl.innerHTML = `<button class="ghost-btn" id="backTripsBtn">← All Trips</button>`;
    document.getElementById("backTripsBtn").onclick = () => {
      activeTripId = null;
      refreshAll();
    };

    const cd = computeCountdown(activeTrip);
    const totalSpent = (activeTrip.expenses || []).reduce((s, e) => s + Number(e.amount || 0), 0);
    const cur = activeTrip.budgetCurrency || "$";

    const cdBanner = document.createElement("div");
    cdBanner.className = "countdown-banner";
    cdBanner.innerHTML = `
      <div>
        <div style="font-size:0.75rem;color:#38BDF8;font-weight:800;">${activeTrip.destination} · ${activeTrip.country}</div>
        <div class="countdown-num">${cd.departText}</div>
        <div class="countdown-lbl">${cd.departLbl}</div>
      </div>
      <div style="text-align:right;">
        <div class="countdown-num" style="color:#38BDF8;">${cd.homeText}</div>
        <div class="countdown-lbl">${cd.homeLbl}</div>
      </div>
    `;
    body.appendChild(cdBanner);

    // Action bar: Optimize 2-Opt, Share RLXT Code, Add Spot, Budget/Ticket
    const bar = document.createElement("div");
    bar.style.cssText = "display:flex;flex-wrap:wrap;gap:8px;";
    bar.innerHTML = `
      <button class="ghost-btn" id="optRouteBtn">✨ 2-Opt Uncross Routes</button>
      <button class="ghost-btn" id="shareTripCodeBtn">🔗 Share RLXT Code</button>
      <button class="ghost-btn" id="addSpotToTripBtn">+ Add Spot</button>
      <button class="ghost-btn" id="attachTicketBtn">📎 Attach Pass/PDF</button>
      <button class="ghost-btn" id="addExpenseBtn">💳 + Expense</button>
    `;
    body.appendChild(bar);

    bar.querySelector("#optRouteBtn").onclick = async () => {
      const spotMap = new Map(state.spots.map((s) => [s.id, s]));
      activeTrip.days = (activeTrip.days || []).map((d) => {
        const spots = (d.stops || []).map((st) => spotMap.get(st.spotId)).filter(Boolean);
        const opt = optimize2Opt(spots);
        return {
          ...d,
          stops: opt.map((sp, i) => ({
            spotId: sp.id,
            startTime: `${9 + i * 2}:00 AM`,
            durationMinutes: sp.defaultDurationMinutes || 75
          }))
        };
      });
      await persist();
      refreshAll();
      showToast("Optimized walking routes with 2-Opt!");
    };

    bar.querySelector("#shareTripCodeBtn").onclick = async () => {
      const tripSpotIds = new Set(
        (activeTrip.days || []).flatMap((d) => (d.stops || []).map((st) => st.spotId))
      );
      const bundle = {
        version: 1,
        sharedBy: state.profile.displayName || "Relax Windows",
        trip: { ...activeTrip, attachments: [] },
        spots: state.spots.filter((s) => tripSpotIds.has(s.id))
      };
      const code = await window.relaxDesktop.encodeShareBundle("RLXT-", bundle);
      await navigator.clipboard.writeText(code);
      showToast("Copied Android/PC RLXT- share code to clipboard!");
    };

    bar.querySelector("#addSpotToTripBtn").onclick = () => openAddSpotModal(activeTrip);
    bar.querySelector("#attachTicketBtn").onclick = async () => {
      const att = await window.relaxDesktop.attachTripFile();
      if (att) {
        activeTrip.attachments = [
          { id: uid("att"), title: att.title, kind: att.kind, localUriString: att.localPath },
          ...(activeTrip.attachments || [])
        ];
        await persist();
        refreshAll();
        showToast(`Attached ${att.title}`);
      }
    };
    bar.querySelector("#addExpenseBtn").onclick = () => openExpenseModal(activeTrip);

    // Budget & Passes Card
    const bpCard = document.createElement("div");
    bpCard.className = "card";
    bpCard.innerHTML = `
      <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:6px;">
        <strong>Budget &amp; Boarding Passes</strong>
        <span class="badge-pill">${cur}${totalSpent.toFixed(2)}${activeTrip.budgetLimit > 0 ? ` / ${cur}${activeTrip.budgetLimit}` : ""}</span>
      </div>
      <div style="font-size:0.8rem;color:var(--sub);margin-bottom:8px;">
        ${(activeTrip.expenses || []).length} expense(s) · ${(activeTrip.attachments || []).length} pass/PDF ticket(s)
      </div>
      <div id="ticketList" style="display:flex;flex-direction:column;gap:6px;"></div>
    `;
    const tList = bpCard.querySelector("#ticketList");
    (activeTrip.attachments || []).forEach((att) => {
      const row = document.createElement("div");
      row.className = "ghost-btn";
      row.style.justifyContent = "space-between";
      row.innerHTML = `<span>📄 ${att.title}</span><small>Open</small>`;
      row.onclick = () => window.relaxDesktop.openLocalAttachment(att.localUriString);
      tList.appendChild(row);
    });
    body.appendChild(bpCard);

    // Days & Stops
    const spotMap = new Map(state.spots.map((s) => [s.id, s]));
    (activeTrip.days || []).forEach((day) => {
      const dCard = document.createElement("div");
      dCard.className = "card";
      dCard.innerHTML = `<div style="font-weight:800;margin-bottom:8px;">Day ${day.dayNumber} · ${day.areaTitle || activeTrip.destination}</div>`;
      (day.stops || []).forEach((st, idx) => {
        const sp = spotMap.get(st.spotId);
        if (!sp) return;
        const item = document.createElement("div");
        item.style.cssText = "display:flex;justify-content:space-between;align-items:center;padding:8px 0;border-top:1px solid var(--border);";
        item.innerHTML = `
          <div>
            <div style="font-weight:700;font-size:0.9rem;">${idx + 1}. ${sp.name}</div>
            <div style="font-size:0.76rem;color:var(--sub);">${sp.city} · ${st.startTime || "9:00 AM"}</div>
          </div>
        `;
        dCard.appendChild(item);
      });
      body.appendChild(dCard);
    });
    return;
  }

  titleEl.textContent = "Your Trips";
  actionEl.innerHTML = `<button class="primary-action-btn" id="newTripBtn" style="padding:8px 14px;font-size:0.82rem;">+ New Trip</button>`;
  document.getElementById("newTripBtn").onclick = () => openCreateTripModal();

  if (state.trips.length === 0) {
    body.innerHTML = `
      <div class="card" style="text-align:center;padding:28px;">
        <h3 style="margin-bottom:6px;">Plan your first trip</h3>
        <p style="font-size:0.86rem;color:var(--sub);margin-bottom:14px;">Create a multi-day itinerary, import a TikTok/Instagram/YouTube link, or paste an Android RLXT- share code.</p>
      </div>
    `;
    return;
  }

  state.trips.forEach((trip) => {
    const cd = computeCountdown(trip);
    const card = document.createElement("div");
    card.className = "card clickable";
    card.innerHTML = `
      <div style="display:flex;justify-content:space-between;align-items:center;">
        <div>
          <div style="font-weight:800;font-size:1.05rem;">${trip.title}</div>
          <div style="font-size:0.82rem;color:var(--sub);margin-top:2px;">${trip.destination}, ${trip.country} · ${(trip.days || []).length} days</div>
        </div>
        <span class="badge-pill">${cd.departText} · ${cd.homeText} home</span>
      </div>
    `;
    card.onclick = () => {
      activeTripId = trip.id;
      refreshAll();
    };
    body.appendChild(card);
  });
}

function renderSpotsPanel() {
  document.getElementById("panelTitle").textContent = `Saved Spots (${state.spots.length})`;
  document.getElementById("panelHeaderAction").innerHTML = `<button class="ghost-btn" id="searchSpotBtn">+ Search Worldwide</button>`;
  document.getElementById("searchSpotBtn").onclick = () => openAddSpotModal(null);

  const body = document.getElementById("panelBody");
  body.innerHTML = "";
  state.spots.forEach((sp) => {
    const card = document.createElement("div");
    card.className = "card clickable";
    card.innerHTML = `
      <div style="display:flex;justify-content:space-between;align-items:flex-start;">
        <div>
          <div style="font-weight:750;">${sp.name}</div>
          <div style="font-size:0.8rem;color:var(--sub);">${sp.city}, ${sp.country}</div>
        </div>
        <span class="badge-pill">${sp.sourceType || "SAVED"}</span>
      </div>
    `;
    card.onclick = () => map && map.flyTo({ center: [sp.lng, sp.lat], zoom: 14 });
    body.appendChild(card);
  });
}

function renderVaultPanel() {
  document.getElementById("panelTitle").textContent = `Your Trip Vault (${(state.savedInputs || []).length})`;
  document.getElementById("panelHeaderAction").innerHTML = `<button class="ghost-btn" id="vaultAddBtn">+ Save Link/Note</button>`;
  document.getElementById("vaultAddBtn").onclick = () => openImportModal();

  const body = document.getElementById("panelBody");
  body.innerHTML = "";
  if (!(state.savedInputs || []).length) {
    body.innerHTML = `<div class="card"><p style="font-size:0.86rem;color:var(--sub);">Every TikTok, Instagram Reel, YouTube video, Google Maps link, and note you save appears here in your private Vault.</p></div>`;
    return;
  }

  state.savedInputs.forEach((item) => {
    const logo = SOCIAL_LOGOS[item.sourceType] || "🔗";
    const card = document.createElement("div");
    card.className = "card";
    card.innerHTML = `
      <div style="display:flex;align-items:center;gap:8px;margin-bottom:6px;">
        ${logo}
        <strong style="font-size:0.92rem;">${item.title}</strong>
      </div>
      <div style="font-size:0.8rem;color:var(--sub);white-space:pre-line;max-height:72px;overflow:hidden;">${item.captionOrBody || ""}</div>
      ${item.originalUrl ? `<button class="ghost-btn open-ext" style="margin-top:10px;font-size:0.76rem;">Open Original Link ↗</button>` : ""}
    `;
    const btn = card.querySelector(".open-ext");
    if (btn) btn.onclick = () => window.relaxDesktop.openExternalUrl(item.originalUrl);
    body.appendChild(card);
  });
}

function renderPassportPanel() {
  document.getElementById("panelTitle").textContent = "Passport & Themes";
  document.getElementById("panelHeaderAction").innerHTML = `<button class="ghost-btn" id="signOutBtn">Sign Out</button>`;
  document.getElementById("signOutBtn").onclick = async () => {
    state.profile.isLoggedIn = false;
    await persist();
    refreshAll();
  };

  const body = document.getElementById("panelBody");
  body.innerHTML = "";

  // Themes & Matching App Icon Card
  const themeCard = document.createElement("div");
  themeCard.className = "card";
  themeCard.innerHTML = `<div style="font-weight:800;margin-bottom:4px;">7 Themes &amp; Matching Windows Icon</div><div style="font-size:0.78rem;color:var(--sub);margin-bottom:10px;">Switching themes updates Relax and your Windows taskbar/window icon live.</div>`;
  Object.entries(THEMES).forEach(([key, t]) => {
    const row = document.createElement("div");
    const active = state.profile.themePreset === key;
    row.style.cssText = `display:flex;align-items:center;justify-content:space-between;padding:9px 11px;border-radius:14px;margin-top:6px;cursor:pointer;border:1.5px solid ${active ? t.primary : "var(--border)"};background:${active ? "var(--primary-soft)" : "var(--elevated)"};`;
    row.innerHTML = `
      <div style="display:flex;align-items:center;gap:10px;">
        <img src="../assets/icon_${t.slug}.png" style="width:28px;height:28px;border-radius:8px;" />
        <strong style="font-size:0.88rem;">${t.name}</strong>
      </div>
      ${active ? `<span style="color:var(--primary);font-weight:800;">✓</span>` : ""}
    `;
    row.onclick = async () => {
      state.profile.themePreset = key;
      applyTheme(key);
      await persist();
      refreshAll();
      showToast(`Theme & Windows icon: ${t.name}`);
    };
    themeCard.appendChild(row);
  });
  body.appendChild(themeCard);

  // Stamped Countries Quick Picker
  const countries = ["JP", "IT", "FR", "ES", "GB", "US", "PT", "IS", "GR", "CH", "AU", "KR", "TH", "CA"];
  const stampCard = document.createElement("div");
  stampCard.className = "card";
  stampCard.innerHTML = `<div style="font-weight:800;margin-bottom:8px;">Visited Country Stamps (${(state.profile.visitedCountryCodes || []).length})</div><div id="stampWrap" style="display:flex;flex-wrap:wrap;gap:6px;"></div>`;
  const wrap = stampCard.querySelector("#stampWrap");
  countries.forEach((cc) => {
    const stamped = (state.profile.visitedCountryCodes || []).includes(cc);
    const b = document.createElement("button");
    b.className = "ghost-btn";
    if (stamped) {
      b.style.background = "var(--primary)";
      b.style.color = "#FFF";
    }
    b.textContent = cc;
    b.onclick = async () => {
      const set = new Set(state.profile.visitedCountryCodes || []);
      if (set.has(cc)) set.delete(cc);
      else set.add(cc);
      state.profile.visitedCountryCodes = [...set];
      await persist();
      refreshAll();
    };
    wrap.appendChild(b);
  });
  body.appendChild(stampCard);
}

// ---- Modals (Social Importer with Logos, Create Trip, Add Spot, Expenses) ----
function closeModal() {
  document.getElementById("modalBackdrop").classList.add("hidden");
}

function openModal(html) {
  const bd = document.getElementById("modalBackdrop");
  const mc = document.getElementById("modalContent");
  mc.innerHTML = html;
  bd.classList.remove("hidden");
  bd.onclick = (e) => {
    if (e.target === bd) closeModal();
  };
  return mc;
}

function openImportModal() {
  const mc = openModal(`
    <div style="display:flex;justify-content:space-between;align-items:center;">
      <h3>Import Social Video, Maps Link or Notes</h3>
      <button class="ghost-btn" id="closeMod">✕</button>
    </div>
    <div class="social-brand-strip">
      <div class="social-pill" id="pill_TIKTOK">${SOCIAL_LOGOS.TIKTOK} TikTok</div>
      <div class="social-pill" id="pill_INSTAGRAM">${SOCIAL_LOGOS.INSTAGRAM} Instagram</div>
      <div class="social-pill" id="pill_YOUTUBE">${SOCIAL_LOGOS.YOUTUBE} YouTube</div>
      <div class="social-pill" id="pill_GOOGLE_MAPS">${SOCIAL_LOGOS.GOOGLE_MAPS} Maps</div>
    </div>
    <textarea id="importRawInput" rows="4" class="field" placeholder="Paste a TikTok, Instagram Reel, YouTube Short, Google Maps URL, or bulleted place notes..."></textarea>
    <button id="runExtractBtn" class="primary-action-btn">Extract Real Places &amp; Save to Vault</button>
  `);
  mc.querySelector("#closeMod").onclick = closeModal;

  const ta = mc.querySelector("#importRawInput");
  ta.oninput = () => {
    const v = ta.value.toLowerCase();
    ["TIKTOK", "INSTAGRAM", "YOUTUBE", "GOOGLE_MAPS"].forEach((k) =>
      mc.querySelector(`#pill_${k}`).classList.remove("active")
    );
    if (v.includes("tiktok")) mc.querySelector("#pill_TIKTOK").classList.add("active");
    else if (v.includes("instagram")) mc.querySelector("#pill_INSTAGRAM").classList.add("active");
    else if (v.includes("youtube") || v.includes("youtu.be")) mc.querySelector("#pill_YOUTUBE").classList.add("active");
    else if (v.includes("maps") || v.includes("goo.gl")) mc.querySelector("#pill_GOOGLE_MAPS").classList.add("active");
  };

  mc.querySelector("#runExtractBtn").onclick = async () => {
    const raw = ta.value.trim();
    if (!raw) return;
    mc.querySelector("#runExtractBtn").textContent = "Scanning captions & geocoding...";
    let analysis = raw;
    let title = "Saved Note";
    let sourceType = "NOTES";
    let resolvedUrl = "";

    if (/https?:\/\//i.test(raw)) {
      const meta = await window.relaxDesktop.extractSocialUrl(raw);
      title = meta.title;
      sourceType = meta.sourceType;
      resolvedUrl = meta.resolvedUrl;
      analysis = meta.description || meta.title;
    }

    const lines = analysis
      .replace(/(?:📍|📌|•|✦)/g, "\n📍 ")
      .split(/\n+/)
      .map((l) => l.replace(/^(?:📍|📌|\d+[.)]|[-*])\s*/, "").replace(/#\S+/g, "").trim())
      .filter((l) => l.length >= 3 && l.length <= 55 && !/^(follow|save this|tiktok|instagram|youtube)/i.test(l));

    const addedIds = [];
    for (const candidate of lines.slice(0, 6)) {
      const hits = await searchPlacesWorldwide(candidate);
      if (hits[0]) {
        const sp = { ...hits[0], sourceType, sourceTitle: title, sourceUrl: resolvedUrl };
        state.spots.unshift(sp);
        addedIds.push(sp.id);
      }
    }

    state.savedInputs = [
      {
        id: uid("vault"),
        kind: sourceType === "NOTES" ? "NOTE" : "VIDEO",
        sourceType,
        title,
        captionOrBody: analysis,
        originalUrl: resolvedUrl,
        spotIds: addedIds,
        createdAt: Date.now()
      },
      ...(state.savedInputs || [])
    ];

    await persist();
    closeModal();
    refreshAll();
    showToast(`Saved to Vault & matched ${addedIds.length} place(s)!`);
  };
}

function openCreateTripModal() {
  const today = new Date();
  const startDef = new Date(today.getTime() + 14 * 86400000).toISOString().slice(0, 10);
  const endDef = new Date(today.getTime() + 18 * 86400000).toISOString().slice(0, 10);

  const mc = openModal(`
    <h3>Plan a New Trip</h3>
    <input id="tTitle" class="field" placeholder="Trip Title (e.g. Kyoto Autumn Escape)" />
    <input id="tCity" class="field" placeholder="Destination City (e.g. Kyoto)" />
    <div style="display:flex;gap:8px;">
      <input id="tStart" type="date" class="field" value="${startDef}" />
      <input id="tEnd" type="date" class="field" value="${endDef}" />
    </div>
    <button id="createTripConfirm" class="primary-action-btn">Create Trip</button>
  `);

  mc.querySelector("#createTripConfirm").onclick = async () => {
    const city = mc.querySelector("#tCity").value.trim() || "Tokyo";
    const title = mc.querySelector("#tTitle").value.trim() || `${city} Getaway`;
    const startDateIso = mc.querySelector("#tStart").value;
    const endDateIso = mc.querySelector("#tEnd").value;
    const geo = (await searchPlacesWorldwide(city))[0];
    const dayCount = Math.max(1, Math.min(14, Math.round((new Date(endDateIso) - new Date(startDateIso)) / 86400000) + 1 || 3));

    const newTrip = {
      id: uid("trip"),
      title,
      destination: city,
      country: geo ? geo.country : "",
      countryCode: geo ? geo.countryCode : "",
      centerLat: geo ? geo.lat : 35.6762,
      centerLng: geo ? geo.lng : 139.6503,
      startDateIso,
      endDateIso,
      budgetLimit: 0,
      budgetCurrency: "$",
      expenses: [],
      attachments: [],
      days: Array.from({ length: dayCount }, (_, i) => ({
        dayNumber: i + 1,
        areaTitle: city,
        stops: []
      }))
    };
    state.trips.unshift(newTrip);
    activeTripId = newTrip.id;
    await persist();
    closeModal();
    refreshAll();
    showToast(`Created ${title}!`);
  };
}

function openAddSpotModal(targetTrip) {
  const mc = openModal(`
    <h3>Search Any Place on Earth</h3>
    <input id="qSpot" class="field" placeholder="Search café, restaurant, hotel, landmark, village..." />
    <div id="spotResults" style="display:flex;flex-direction:column;gap:8px;"></div>
  `);
  const inp = mc.querySelector("#qSpot");
  const resBox = mc.querySelector("#spotResults");
  let timer = null;
  inp.oninput = () => {
    clearTimeout(timer);
    timer = setTimeout(async () => {
      if (inp.value.trim().length < 2) return;
      const hits = await searchPlacesWorldwide(inp.value.trim());
      resBox.innerHTML = "";
      hits.forEach((sp) => {
        const row = document.createElement("div");
        row.className = "card clickable";
        row.style.padding = "10px 14px";
        row.innerHTML = `<strong>${sp.name}</strong><div style="font-size:0.78rem;color:var(--sub);">${sp.city}, ${sp.country}</div>`;
        row.onclick = async () => {
          state.spots.unshift(sp);
          if (targetTrip && targetTrip.days && targetTrip.days[0]) {
            targetTrip.days[0].stops.push({ spotId: sp.id, startTime: "10:00 AM", durationMinutes: 75 });
          }
          await persist();
          closeModal();
          refreshAll();
          showToast(`Added ${sp.name}`);
        };
        resBox.appendChild(row);
      });
    }, 260);
  };
}

function openExpenseModal(trip) {
  const mc = openModal(`
    <h3>Trip Budget &amp; Expense</h3>
    <input id="bLimit" type="number" class="field" placeholder="Optional Total Trip Budget (e.g. 1500)" value="${trip.budgetLimit || ""}" />
    <input id="eTitle" class="field" placeholder="Expense item (e.g. Rail Pass, Dinner)" />
    <input id="eAmt" type="number" step="0.01" class="field" placeholder="Expense amount (e.g. 48.50)" />
    <button id="saveExpBtn" class="primary-action-btn">Save</button>
  `);
  mc.querySelector("#saveExpBtn").onclick = async () => {
    const lim = parseFloat(mc.querySelector("#bLimit").value);
    if (!isNaN(lim) && lim >= 0) trip.budgetLimit = lim;
    const t = mc.querySelector("#eTitle").value.trim();
    const a = parseFloat(mc.querySelector("#eAmt").value);
    if (t && !isNaN(a) && a > 0) {
      trip.expenses = [{ id: uid("exp"), title: t, amount: a, category: "FOOD" }, ...(trip.expenses || [])];
    }
    await persist();
    closeModal();
    refreshAll();
    showToast("Saved trip budget & expense");
  };
}

// ---- 3D Passport Globe ----
const COUNTRY_COORDS = {
  JP: [36, 138], IT: [42, 12.5], FR: [46.5, 2.2], ES: [40, -3.7],
  GB: [54, -2], US: [39, -98], PT: [39.5, -8], IS: [64.9, -19],
  GR: [39, 22], CH: [46.8, 8.2], AU: [-25, 133], KR: [36.5, 127.8],
  TH: [15, 101], CA: [56, -106]
};

function startGlobeLoop() {
  if (globeAnimId) return;
  const canvas = document.getElementById("desktopGlobeCanvas");
  const ctx = canvas.getContext("2d");

  function draw() {
    globeRotLon = (globeRotLon + 0.18) % 360;
    const w = canvas.width, h = canvas.height;
    const cx = w / 2, cy = h / 2, r = Math.min(w, h) * 0.36;
    ctx.clearRect(0, 0, w, h);

    const grad = ctx.createRadialGradient(cx - r * 0.3, cy - r * 0.3, r * 0.1, cx, cy, r);
    grad.addColorStop(0, "#1E3A5F");
    grad.addColorStop(1, "#09111E");
    ctx.beginPath();
    ctx.arc(cx, cy, r, 0, Math.PI * 2);
    ctx.fillStyle = grad;
    ctx.fill();

    const project = (latD, lonD) => {
      const lat = (latD * Math.PI) / 180, lon = (lonD * Math.PI) / 180;
      const lat0 = (globeRotLat * Math.PI) / 180, lon0 = (globeRotLon * Math.PI) / 180;
      const dLon = lon - lon0;
      const z = Math.sin(lat0) * Math.sin(lat) + Math.cos(lat0) * Math.cos(lat) * Math.cos(dLon);
      return {
        x: cx + r * Math.cos(lat) * Math.sin(dLon),
        y: cy - r * (Math.cos(lat0) * Math.sin(lat) - Math.sin(lat0) * Math.cos(lat) * Math.cos(dLon)),
        visible: z > 0
      };
    };

    ctx.strokeStyle = "rgba(125,211,252,0.16)";
    ctx.lineWidth = 1;
    for (let lon = -180; lon < 180; lon += 30) {
      ctx.beginPath();
      let s = false;
      for (let lat = -80; lat <= 80; lat += 6) {
        const p = project(lat, lon);
        if (p.visible) { s ? ctx.lineTo(p.x, p.y) : ctx.moveTo(p.x, p.y); s = true; } else s = false;
      }
      ctx.stroke();
    }

    const pri = (THEMES[state.profile.themePreset] || THEMES.RELAX_SKY).primary;
    (state.profile.visitedCountryCodes || []).forEach((cc) => {
      const coords = COUNTRY_COORDS[cc];
      if (!coords) return;
      const p = project(coords[0], coords[1]);
      if (!p.visible) return;
      ctx.beginPath();
      ctx.arc(p.x, p.y, 7, 0, Math.PI * 2);
      ctx.fillStyle = pri;
      ctx.fill();
      ctx.strokeStyle = "#FFF";
      ctx.lineWidth = 2;
      ctx.stroke();
      ctx.fillStyle = "#FFF";
      ctx.font = "bold 12px sans-serif";
      ctx.fillText(cc, p.x + 10, p.y + 4);
    });

    globeAnimId = requestAnimationFrame(draw);
  }
  globeAnimId = requestAnimationFrame(draw);
}

function stopGlobeLoop() {
  if (globeAnimId) {
    cancelAnimationFrame(globeAnimId);
    globeAnimId = null;
  }
}

// ---- Boot & Event Wiring ----
window.addEventListener("DOMContentLoaded", async () => {
  const loaded = window.relaxDesktop
    ? await window.relaxDesktop.loadState()
    : JSON.parse(localStorage.getItem("relax_desktop_state") || "null");
  if (loaded && loaded.profile) {
    state = { ...state, ...loaded };
  }

  initMap();
  applyTheme(state.profile.themePreset || "RELAX_SKY");

  // Auth Switchers
  document.getElementById("tabEmailCode").onclick = () => {
    document.getElementById("emailAuthPane").style.display = "flex";
    document.getElementById("localAuthPane").style.display = "none";
  };
  document.getElementById("tabQuickLocal").onclick = () => {
    document.getElementById("emailAuthPane").style.display = "none";
    document.getElementById("localAuthPane").style.display = "flex";
  };

  document.getElementById("googleSignInBtn").onclick = () => {
    window.relaxDesktop.openExternalUrl("https://accounts.google.com/signin");
    const mc = openModal(`
      <h3>Complete Google Account Sign-In</h3>
      <p style="font-size:0.85rem;color:var(--sub);">Your browser opened Google Accounts. Enter your Google email below to link your local Relax workspace:</p>
      <input id="gEmailPrompt" type="email" class="field" placeholder="yourname@gmail.com" />
      <button id="gConfirmBtn" class="primary-action-btn">Continue with Google</button>
    `);
    mc.querySelector("#gConfirmBtn").onclick = async () => {
      const em = mc.querySelector("#gEmailPrompt").value.trim();
      if (!em.includes("@")) return;
      const base = em.split("@")[0].replace(/[._-]+/g, " ");
      state.profile.email = em;
      state.profile.authProvider = "GOOGLE";
      state.profile.displayName = base.replace(/\b\w/g, (c) => c.toUpperCase());
      state.profile.handle = `@${em.split("@")[0].replace(/[^a-z0-9]/gi, "")}`;
      state.profile.isLoggedIn = true;
      state.profile.joinedAtEpochMillis = state.profile.joinedAtEpochMillis || Date.now();
      await persist();
      closeModal();
      refreshAll();
    };
  };

  document.getElementById("sendOtpBtn").onclick = async () => {
    const email = document.getElementById("authEmailInput").value.trim();
    if (!email.includes("@")) {
      showToast("Enter a valid email address");
      return;
    }
    const res = await window.relaxDesktop.sendEmailOtp(email);
    document.getElementById("otpVerifyBox").style.display = "flex";
    document.getElementById("otpHintBanner").textContent = res.previewCode
      ? `Verification Code: ${res.previewCode} (also in Windows Notifications)`
      : `6-digit code sent to ${email}`;
  };

  document.getElementById("verifyOtpBtn").onclick = async () => {
    const email = document.getElementById("authEmailInput").value.trim();
    const code = document.getElementById("authOtpDigits").value.trim();
    const ok = await window.relaxDesktop.verifyEmailOtp(email, code);
    if (!ok) {
      showToast("Invalid or expired 6-digit code");
      return;
    }
    const nm = document.getElementById("authEmailName").value.trim() || email.split("@")[0];
    state.profile.displayName = nm;
    state.profile.email = email;
    state.profile.authProvider = "EMAIL";
    state.profile.isLoggedIn = true;
    state.profile.joinedAtEpochMillis = state.profile.joinedAtEpochMillis || Date.now();
    await persist();
    refreshAll();
  };

  document.getElementById("localLoginBtn").onclick = async () => {
    const nm = document.getElementById("localNameInput").value.trim();
    if (!nm) return;
    state.profile.displayName = nm;
    state.profile.homeCity = document.getElementById("localCityInput").value.trim();
    state.profile.isLoggedIn = true;
    state.profile.joinedAtEpochMillis = state.profile.joinedAtEpochMillis || Date.now();
    await persist();
    refreshAll();
  };

  const handleImportBackup = async () => {
    const raw = await window.relaxDesktop.importJsonBackup();
    if (!raw) return;
    try {
      const parsed = JSON.parse(raw);
      state = { ...state, ...parsed, profile: { ...state.profile, ...(parsed.profile || {}), isLoggedIn: true } };
      await persist();
      refreshAll();
      showToast("Restored full Relax JSON backup!");
    } catch {
      showToast("Invalid Relax backup JSON");
    }
  };
  document.getElementById("restoreBackupAuthBtn").onclick = handleImportBackup;

  document.getElementById("exportQuickBtn").onclick = async () => {
    const ok = await window.relaxDesktop.exportJsonBackup(JSON.stringify(state, null, 2));
    if (ok) showToast("Exported Relax .json backup!");
  };

  document.getElementById("joinCodeQuickBtn").onclick = () => {
    const mc = openModal(`
      <h3>Join Android or Windows Share Code</h3>
      <input id="shareCodeInp" class="field" placeholder="Paste RLXT-... or RLXL-... share code" />
      <button id="joinConfirmBtn" class="primary-action-btn">Import Shared Bundle</button>
    `);
    mc.querySelector("#joinConfirmBtn").onclick = async () => {
      const decoded = await window.relaxDesktop.decodeShareCode(mc.querySelector("#shareCodeInp").value);
      if (!decoded) {
        showToast("Invalid Relax share code");
        return;
      }
      if (decoded.kind === "trip" && decoded.bundle.trip) {
        state.spots = [...(decoded.bundle.spots || []), ...state.spots];
        state.trips.unshift(decoded.bundle.trip);
        activeTripId = decoded.bundle.trip.id;
        activeTab = "trips";
      } else if (decoded.kind === "list") {
        state.spots = [...(decoded.bundle.spots || []), ...state.spots];
        activeTab = "spots";
      }
      await persist();
      closeModal();
      refreshAll();
      showToast("Imported shared Relax bundle!");
    };
  };

  document.getElementById("openImportModalBtn").onclick = openImportModal;

  document.querySelectorAll(".nav-btn").forEach((btn) => {
    btn.onclick = () => {
      document.querySelectorAll(".nav-btn").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      activeTab = btn.dataset.tab;
      activeTripId = null;
      refreshAll();
    };
  });

  document.querySelectorAll(".layer-chip").forEach((chip) => {
    chip.onclick = () => {
      document.querySelectorAll(".layer-chip").forEach((c) => c.classList.remove("active"));
      chip.classList.add("active");
      if (map) map.setStyle(MAP_STYLES[chip.dataset.style] || MAP_STYLES.liberty);
    };
  });

  refreshAll();
});
