const { app, BrowserWindow, ipcMain, dialog, shell, nativeImage, Notification } = require("electron");
const path = require("path");
const fs = require("fs");
const zlib = require("zlib");
const crypto = require("crypto");

let mainWindow = null;
const pendingOtps = new Map();

const DESKTOP_UA =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

function getStateFilePath() {
  return path.join(app.getPath("userData"), "relax_desktop_state_v2.json");
}

function getMediaVaultDir() {
  const dir = path.join(app.getPath("userData"), "saved_media");
  fs.mkdirSync(dir, { recursive: true });
  return dir;
}

function createWindow() {
  const defaultIcon = path.join(__dirname, "assets", "icon_sky.png");
  mainWindow = new BrowserWindow({
    width: 1340,
    height: 860,
    minWidth: 980,
    minHeight: 660,
    title: "Relax — Travel & Itinerary Companion",
    icon: defaultIcon,
    backgroundColor: "#FCF8F5",
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, "preload.js"),
      contextIsolation: true,
      nodeIntegration: false
    }
  });

  mainWindow.loadFile(path.join(__dirname, "renderer", "index.html"));
}

app.whenReady().then(() => {
  app.setAppUserModelId("travel.relax.desktop");
  createWindow();
});

app.on("window-all-closed", () => {
  if (process.platform !== "darwin") app.quit();
});

// ---- Persistent Local State ----
ipcMain.handle("relax:loadState", async () => {
  try {
    const file = getStateFilePath();
    if (!fs.existsSync(file)) return null;
    return JSON.parse(fs.readFileSync(file, "utf8"));
  } catch {
    return null;
  }
});

ipcMain.handle("relax:saveState", async (_event, stateObj) => {
  try {
    fs.writeFileSync(getStateFilePath(), JSON.stringify(stateObj, null, 2), "utf8");
    return true;
  } catch {
    return false;
  }
});

// ---- Dynamic Theme-Matched Windows Taskbar & Window Icon ----
ipcMain.handle("relax:setThemeIcon", async (_event, themeSlug) => {
  try {
    const valid = ["sky", "midnight", "amalfi", "matcha", "cobalt", "tokyo", "nordic"];
    const slug = valid.includes(themeSlug) ? themeSlug : "sky";
    const iconPath = path.join(__dirname, "assets", `icon_${slug}.png`);
    if (mainWindow && fs.existsSync(iconPath)) {
      mainWindow.setIcon(nativeImage.createFromPath(iconPath));
    }
    return true;
  } catch {
    return false;
  }
});

// ---- Cross-Platform Share Codes (100% compatible with Android RLXT- & RLXL-) ----
ipcMain.handle("relax:encodeShareBundle", async (_event, prefix, payloadObj) => {
  const raw = Buffer.from(JSON.stringify(payloadObj), "utf8");
  const gz = zlib.gzipSync(raw);
  const b64url = gz
    .toString("base64")
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/g, "");
  return `${prefix}${b64url}`;
});

ipcMain.handle("relax:decodeShareCode", async (_event, rawInput) => {
  try {
    const m = String(rawInput || "").match(/(RLX[TL]-[A-Za-z0-9_-]+)/);
    if (!m) return null;
    const token = m[1];
    const kind = token.startsWith("RLXT-") ? "trip" : "list";
    let b64 = token.slice(5).replace(/-/g, "+").replace(/_/g, "/");
    while (b64.length % 4 !== 0) b64 += "=";
    const unzipped = zlib.gunzipSync(Buffer.from(b64, "base64")).toString("utf8");
    return { kind, bundle: JSON.parse(unzipped) };
  } catch {
    return null;
  }
});

// ---- JSON Backup Export / Import ----
ipcMain.handle("relax:exportJsonBackup", async (_event, jsonStr) => {
  const { canceled, filePath } = await dialog.showSaveDialog(mainWindow, {
    title: "Export Relax Profile Backup",
    defaultPath: `relax_backup_${new Date().toISOString().slice(0, 10)}.json`,
    filters: [{ name: "JSON Backup", extensions: ["json"] }]
  });
  if (canceled || !filePath) return false;
  fs.writeFileSync(filePath, jsonStr, "utf8");
  return true;
});

ipcMain.handle("relax:importJsonBackup", async () => {
  const { canceled, filePaths } = await dialog.showOpenDialog(mainWindow, {
    title: "Import Relax Profile Backup",
    properties: ["openFile"],
    filters: [{ name: "JSON Backup", extensions: ["json"] }]
  });
  if (canceled || !filePaths || !filePaths[0]) return null;
  return fs.readFileSync(filePaths[0], "utf8");
});

// ---- Boarding Pass / PDF / Image Ticket Attachments ----
ipcMain.handle("relax:attachTripFile", async () => {
  const { canceled, filePaths } = await dialog.showOpenDialog(mainWindow, {
    title: "Attach Boarding Pass, Hotel Voucher or Ticket",
    properties: ["openFile"],
    filters: [
      { name: "Tickets, PDFs & Images", extensions: ["pdf", "png", "jpg", "jpeg", "webp"] }
    ]
  });
  if (canceled || !filePaths || !filePaths[0]) return null;
  const src = filePaths[0];
  const ext = path.extname(src).toLowerCase() || ".pdf";
  const baseName = path.basename(src, ext).replace(/_/g, " ");
  const dest = path.join(
    getMediaVaultDir(),
    `doc_${Date.now()}_${crypto.randomBytes(3).toString("hex")}${ext}`
  );
  fs.copyFileSync(src, dest);
  return {
    localPath: dest,
    title: baseName || "Attached Ticket",
    kind: ext === ".pdf" ? "TICKET_PDF" : "IMAGE"
  };
});

ipcMain.handle("relax:openLocalAttachment", async (_event, filePath) => {
  if (!filePath) return false;
  await shell.openPath(filePath);
  return true;
});

ipcMain.handle("relax:openExternalUrl", async (_event, url) => {
  if (url && /^https?:\/\//i.test(url)) {
    await shell.openExternal(url);
    return true;
  }
  return false;
});

// ---- Email 6-Digit Verification Code ----
ipcMain.handle("relax:sendEmailOtp", async (_event, rawEmail) => {
  const email = String(rawEmail || "").trim().toLowerCase();
  const code = String(crypto.randomInt(100000, 999999));
  pendingOtps.set(email, { code, expires: Date.now() + 10 * 60 * 1000 });

  let sentViaRelay = false;
  const apiKey = process.env.RELAX_RESEND_API_KEY || "";
  if (apiKey) {
    try {
      const resp = await fetch("https://api.resend.com/emails", {
        method: "POST",
        headers: {
          Authorization: `Bearer ${apiKey}`,
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          from: process.env.RELAX_EMAIL_FROM || "Relax <onboarding@resend.dev>",
          to: [email],
          subject: `${code} is your Relax verification code`,
          html: `<h2>Your Relax Verification Code</h2><p style="font-size:28px;font-weight:bold;letter-spacing:6px;">${code}</p>`
        })
      });
      sentViaRelay = resp.ok;
    } catch {}
  }

  try {
    if (Notification.isSupported()) {
      new Notification({
        title: `Relax Verification Code: ${code}`,
        body: `Enter ${code} in Relax to sign in as ${email}`
      }).show();
    }
  } catch {}

  return { sentViaRelay, previewCode: sentViaRelay ? null : code };
});

ipcMain.handle("relax:verifyEmailOtp", async (_event, rawEmail, entered) => {
  const email = String(rawEmail || "").trim().toLowerCase();
  const entry = pendingOtps.get(email);
  if (!entry || Date.now() > entry.expires) return false;
  if (entry.code === String(entered || "").trim()) {
    pendingOtps.delete(email);
    return true;
  }
  return false;
});

// ---- CORS-Free Social Media Video & Maps Metadata Extractor ----
function stripHtml(html) {
  return String(html || "")
    .replace(/<br\s*\/?>/gi, "\n")
    .replace(/<[^>]+>/g, " ")
    .replace(/&amp;/g, "&")
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/\s+/g, " ")
    .trim();
}

ipcMain.handle("relax:extractSocialUrl", async (_event, rawInput) => {
  const urlMatch = String(rawInput || "").match(/https?:\/\/[^\s<>"']+/i);
  const cleanUrl = urlMatch ? urlMatch[0] : String(rawInput || "").trim();
  const extraUserText = String(rawInput || "").replace(cleanUrl, "").trim();

  let finalUrl = cleanUrl;
  let html = "";
  try {
    const resp = await fetch(cleanUrl, {
      redirect: "follow",
      headers: {
        "User-Agent": DESKTOP_UA,
        "Accept-Language": "en-US,en;q=0.9",
        Cookie: "CONSENT=YES+1"
      }
    });
    finalUrl = resp.url || cleanUrl;
    const ct = (resp.headers.get("content-type") || "").toLowerCase();
    if (!ct.startsWith("video/")) {
      html = (await resp.text()).slice(0, 650000);
    }
  } catch {}

  const lowerUrl = finalUrl.toLowerCase();
  const sourceType = lowerUrl.includes("tiktok.com")
    ? "TIKTOK"
    : lowerUrl.includes("instagram.com")
    ? "INSTAGRAM"
    : lowerUrl.includes("youtube.com") || lowerUrl.includes("youtu.be")
    ? "YOUTUBE"
    : lowerUrl.includes("maps") || lowerUrl.includes("goo.gl")
    ? "GOOGLE_MAPS"
    : "WEB";

  let title = "";
  let description = "";
  let author = "";
  let thumb = "";
  let poiName = "";
  let poiCity = "";
  let explicitLat = null;
  let explicitLng = null;
  const extraLines = [];

  if (sourceType === "GOOGLE_MAPS") {
    const cm =
      finalUrl.match(/!3d(-?\d+\.\d+)!4d(-?\d+\.\d+)/) ||
      finalUrl.match(/@(-?\d+\.\d+),(-?\d+\.\d+)/);
    if (cm) {
      explicitLat = parseFloat(cm[1]);
      explicitLng = parseFloat(cm[2]);
    }
    const pm = finalUrl.match(/\/maps\/place\/([^/@?]+)/);
    if (pm) {
      title = decodeURIComponent(pm[1].replace(/\+/g, " "));
      poiName = title;
    }
  }

  if (sourceType === "TIKTOK") {
    const canonical = finalUrl.split("?")[0];
    try {
      const oe = await fetch(
        `https://www.tiktok.com/oembed?url=${encodeURIComponent(canonical)}`,
        { headers: { "User-Agent": DESKTOP_UA } }
      );
      if (oe.ok) {
        const j = await oe.json();
        title = j.title || "";
        author = j.author_name || "";
        thumb = j.thumbnail_url || "";
      }
    } catch {}

    try {
      const tw = await fetch(
        `https://www.tikwm.com/api/?url=${encodeURIComponent(finalUrl)}`,
        { headers: { "User-Agent": DESKTOP_UA } }
      );
      if (tw.ok) {
        const j = await tw.json();
        const d = j && j.data;
        if (d) {
          if (d.title) {
            description = d.title;
            if (!title) title = d.title.split("\n")[0].slice(0, 90);
          }
          if (!author && d.author) author = d.author.unique_id || "";
          if (!thumb) thumb = d.origin_cover || d.cover || "";
          const poi = d.poi_info || d.poi;
          if (poi) {
            poiName = poi.poi_name || poi.name || poi.title || "";
            poiCity = poi.city || "";
          }
        }
      }
    } catch {}
  }

  if (sourceType === "INSTAGRAM") {
    const sc = finalUrl.match(/instagram\.com\/(?:[^/]+\/)?(?:reel|reels|p|tv)\/([A-Za-z0-9_-]+)/i);
    if (sc && sc[1]) {
      try {
        const er = await fetch(`https://www.instagram.com/p/${sc[1]}/embed/captioned/`, {
          headers: { "User-Agent": DESKTOP_UA }
        });
        if (er.ok) {
          const eh = await er.text();
          const locM = eh.match(/class=["']Location["'][^>]*>([^<]+)</i);
          if (locM) poiName = stripHtml(locM[1]);
          const capM = eh.match(/class=["']Caption["'][^>]*>([\s\S]*?)<\/div>/i);
          if (capM) {
            description = stripHtml(
              capM[1]
                .replace(/<a[^>]+class=["']CaptionUsername["'][^>]*>[\s\S]*?<\/a>/gi, "")
                .replace(/view all \d+ comments/gi, "")
            );
            if (!title) title = description.split("\n")[0].slice(0, 90);
          }
        }
      } catch {}
    }
  }

  if (sourceType === "YOUTUBE") {
    const ym = finalUrl.match(/(?:youtu\.be\/|youtube\.com\/(?:shorts\/|watch\?v=|embed\/))([A-Za-z0-9_-]{11})/);
    const watchUrl = ym ? `https://www.youtube.com/watch?v=${ym[1]}` : finalUrl;
    if (ym) thumb = `https://i.ytimg.com/vi/${ym[1]}/hqdefault.jpg`;
    try {
      const oe = await fetch(
        `https://www.youtube.com/oembed?url=${encodeURIComponent(watchUrl)}&format=json`
      );
      if (oe.ok) {
        const j = await oe.json();
        title = j.title || "";
        author = j.author_name || "";
      }
    } catch {}
    const sd = html.match(/"shortDescription":"((?:\\.|[^"\\])*)"/);
    if (sd) {
      try {
        description = JSON.parse(`"${sd[1]}"`);
      } catch {}
    }
  }

  if (!title && html) {
    const ogt = html.match(/<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']/i);
    if (ogt) title = stripHtml(ogt[1]);
  }
  if (!description && html) {
    const ogd = html.match(/<meta[^>]+property=["']og:description["'][^>]+content=["']([^"']+)["']/i);
    if (ogd) description = stripHtml(ogd[1]);
  }

  return {
    resolvedUrl: finalUrl,
    sourceType,
    title: title || poiName || "Saved Social Link",
    author: author || sourceType,
    description: [
      poiName ? `📍 ${poiName}${poiCity ? `, ${poiCity}` : ""}` : "",
      title,
      description,
      ...extraLines,
      extraUserText
    ]
      .filter(Boolean)
      .join("\n"),
    thumbnailUrl: thumb,
    poiName,
    poiCity,
    explicitLat,
    explicitLng
  };
});
