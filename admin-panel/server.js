require("dotenv").config();
const express = require("express");
const session = require("express-session");
const helmet = require("helmet");
const rateLimit = require("express-rate-limit");
const multer = require("multer");
const fs = require("fs");
const path = require("path");
const crypto = require("crypto");

const app = express();
const PORT = Number(process.env.PORT || 3180);
const HOST = process.env.HOST || "127.0.0.1";
const ROOT = __dirname;
const DATA_DIR = path.join(ROOT, "data");
const APK_DIR = path.join(ROOT, "storage", "apks");
const DB_FILE = path.join(DATA_DIR, "releases.json");
const MAX_APK_BYTES = Number(process.env.MAX_APK_MB || 500) * 1024 * 1024;

for (const dir of [DATA_DIR, APK_DIR]) fs.mkdirSync(dir, { recursive: true });
if (!process.env.ADMIN_PASSWORD || !process.env.SESSION_SECRET) {
  console.error("Configure ADMIN_PASSWORD e SESSION_SECRET no arquivo .env antes de iniciar.");
  process.exit(1);
}
if (process.env.SESSION_SECRET.length < 32) {
  console.error("SESSION_SECRET precisa ter pelo menos 32 caracteres.");
  process.exit(1);
}

function readReleases() {
  try { return JSON.parse(fs.readFileSync(DB_FILE, "utf8")); }
  catch (error) { if (error.code === "ENOENT") return []; throw error; }
}
function writeReleases(items) {
  const temp = DB_FILE + ".tmp";
  fs.writeFileSync(temp, JSON.stringify(items, null, 2), { mode: 0o600 });
  fs.renameSync(temp, DB_FILE);
}
function safeEqual(a, b) {
  const left = Buffer.from(String(a));
  const right = Buffer.from(String(b));
  return left.length === right.length && crypto.timingSafeEqual(left, right);
}
function hashFile(filePath) {
  return new Promise((resolve, reject) => {
    const hash = crypto.createHash("sha256");
    const stream = fs.createReadStream(filePath);
    stream.on("data", chunk => hash.update(chunk));
    stream.on("error", reject);
    stream.on("end", () => resolve(hash.digest("hex")));
  });
}
function requireAdmin(req, res, next) {
  if (req.session && req.session.admin === true) return next();
  return res.status(401).json({ error: "Não autorizado." });
}
function requireCsrf(req, res, next) {
  if (req.session && req.session.csrf && safeEqual(req.get("x-csrf-token") || "", req.session.csrf)) return next();
  return res.status(403).json({ error: "Sessão expirada. Atualize a página e tente novamente." });
}

app.disable("x-powered-by");
app.use(helmet({ contentSecurityPolicy: {
  directives: {
    defaultSrc: ["'self'"], scriptSrc: ["'self'"], styleSrc: ["'self'"],
    imgSrc: ["'self'", "data:"], connectSrc: ["'self'"], objectSrc: ["'none'"],
    baseUri: ["'self'"], frameAncestors: ["'none'"], formAction: ["'self'"]
  }
} }));
app.use(express.json({ limit: "32kb" }));
app.use(session({
  name: "duna_admin",
  secret: process.env.SESSION_SECRET,
  resave: false,
  saveUninitialized: false,
  cookie: { httpOnly: true, sameSite: "strict", secure: process.env.COOKIE_SECURE === "true", maxAge: 8 * 60 * 60 * 1000 }
}));
app.use(express.static(path.join(ROOT, "public"), { index: "index.html", etag: true }));

const loginLimiter = rateLimit({ windowMs: 15 * 60 * 1000, limit: 8, standardHeaders: true, legacyHeaders: false });
const upload = multer({
  storage: multer.diskStorage({
    destination: (_req, _file, cb) => cb(null, APK_DIR),
    filename: (_req, _file, cb) => cb(null, crypto.randomUUID() + ".apk")
  }),
  limits: { fileSize: MAX_APK_BYTES, files: 1 },
  fileFilter: (_req, file, cb) => {
    if (path.extname(file.originalname).toLowerCase() !== ".apk") return cb(new Error("Envie um arquivo com extensão .apk."));
    cb(null, true);
  }
});

app.get("/api/admin/csrf", (req, res) => {
  if (!req.session.csrf) req.session.csrf = crypto.randomBytes(32).toString("hex");
  res.json({ csrfToken: req.session.csrf, authenticated: req.session.admin === true });
});
app.post("/api/admin/login", loginLimiter, requireCsrf, (req, res) => {
  const username = String(req.body.username || "");
  const password = String(req.body.password || "");
  if (!safeEqual(username, process.env.ADMIN_USER || "admin") || !safeEqual(password, process.env.ADMIN_PASSWORD)) {
    return res.status(401).json({ error: "Usuário ou senha incorretos." });
  }
  req.session.regenerate((err) => {
    if (err) return res.status(500).json({ error: "Não foi possível iniciar a sessão." });
    req.session.admin = true;
    req.session.csrf = crypto.randomBytes(32).toString("hex");
    res.json({ ok: true, csrfToken: req.session.csrf });
  });
});
app.post("/api/admin/logout", requireAdmin, requireCsrf, (req, res) => {
  req.session.destroy(() => res.json({ ok: true }));
});
app.get("/api/admin/releases", requireAdmin, (_req, res) => {
  res.json({ releases: readReleases() });
});
app.post("/api/admin/releases", requireAdmin, requireCsrf, (req, res) => {
  upload.single("apk")(req, res, async (err) => {
    if (err) return res.status(400).json({ error: err.message || "Falha no envio da APK." });
    if (!req.file) return res.status(400).json({ error: "Selecione o arquivo APK." });
    try {
      const versionName = String(req.body.versionName || "").trim();
      const versionCode = Number.parseInt(req.body.versionCode, 10);
      const releaseNotes = String(req.body.releaseNotes || "").trim().slice(0, 4000);
      const mandatory = req.body.mandatory === "true";
      if (!versionName || !Number.isSafeInteger(versionCode) || versionCode < 1) {
        fs.unlinkSync(req.file.path);
        return res.status(400).json({ error: "Informe nome e código de versão válidos." });
      }
      const releases = readReleases();
      const current = releases[0];
      if (current && versionCode <= current.versionCode) {
        fs.unlinkSync(req.file.path);
        return res.status(400).json({ error: "O código da versão precisa ser maior que o da última publicação." });
      }
      const hash = await hashFile(req.file.path);
      const release = {
        id: crypto.randomUUID(), versionName, versionCode, releaseNotes, mandatory,
        fileName: req.file.filename, originalFileName: path.basename(req.file.originalname),
        size: req.file.size, sha256: hash, publishedAt: new Date().toISOString(), active: true
      };
      releases.forEach(item => { item.active = false; });
      releases.unshift(release);
      writeReleases(releases);
      res.status(201).json({ ok: true, release });
    } catch (e) {
      if (req.file && fs.existsSync(req.file.path)) fs.unlinkSync(req.file.path);
      console.error(e);
      res.status(500).json({ error: "Não foi possível publicar a versão." });
    }
  });
});
app.get("/api/update/latest", (_req, res) => {
  const release = readReleases().find(item => item.active);
  if (!release) return res.json({ available: false });
  const base = (process.env.PUBLIC_BASE_URL || "").replace(/\/$/, "");
  res.json({
    available: true, versionName: release.versionName, versionCode: release.versionCode,
    releaseNotes: release.releaseNotes, mandatory: release.mandatory,
    size: release.size, sha256: release.sha256,
    apkUrl: base ? base + "/api/update/download/" + release.id : "/api/update/download/" + release.id,
    publishedAt: release.publishedAt
  });
});
app.get("/api/update/download/:id", (req, res) => {
  const release = readReleases().find(item => item.id === req.params.id);
  if (!release) return res.status(404).send("APK não encontrada.");
  const file = path.join(APK_DIR, path.basename(release.fileName));
  if (!fs.existsSync(file)) return res.status(404).send("Arquivo não encontrado.");
  res.download(file, "Duna-TV-" + release.versionName + ".apk");
});
app.use((err, _req, res, _next) => {
  console.error(err);
  res.status(400).json({ error: err.message || "Solicitação inválida." });
});
app.listen(PORT, HOST, () => console.log("Duna TV Update Admin ativo em http://" + HOST + ":" + PORT));
