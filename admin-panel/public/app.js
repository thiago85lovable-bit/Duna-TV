let csrfToken = "";
const $ = (id) => document.getElementById(id);
async function api(url, options = {}) {
  const headers = { ...(options.headers || {}) };
  if (csrfToken && options.method && options.method !== "GET") headers["x-csrf-token"] = csrfToken;
  const response = await fetch(url, { credentials: "same-origin", ...options, headers });
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(data.error || "Não foi possível concluir a operação.");
  return data;
}
async function init() {
  try {
    const state = await api("/api/admin/csrf");
    csrfToken = state.csrfToken;
    show(state.authenticated);
    if (state.authenticated) await loadReleases();
  } catch (error) { show(false); }
}
function show(authenticated) {
  $("loginView").classList.toggle("hidden", authenticated);
  $("adminView").classList.toggle("hidden", !authenticated);
}
$("loginForm").addEventListener("submit", async (event) => {
  event.preventDefault(); $("loginError").textContent = "";
  const form = new FormData(event.currentTarget);
  try {
    const result = await api("/api/admin/login", { method:"POST", headers:{"Content-Type":"application/json"}, body:JSON.stringify({username:form.get("username"),password:form.get("password")}) });
    csrfToken = result.csrfToken; show(true); await loadReleases();
  } catch (error) { $("loginError").textContent = error.message; }
});
$("apkFile").addEventListener("change", (event) => {
  const file = event.target.files[0];
  $("fileTitle").textContent = file ? file.name : "Selecionar arquivo APK";
  $("fileHint").textContent = file ? (file.size / 1024 / 1024).toFixed(1) + " MB · pronto para envio" : "Toque para escolher a nova versão · até 500 MB";
});
$("releaseForm").addEventListener("submit", async (event) => {
  event.preventDefault();
  $("publishError").textContent = ""; $("publishSuccess").textContent = "";
  const button = $("publishButton"); button.disabled = true; button.textContent = "Enviando APK...";
  try {
    const form = new FormData(event.currentTarget);
    form.set("mandatory", event.currentTarget.elements.mandatory.checked ? "true" : "false");
    const response = await fetch("/api/admin/releases", { method:"POST", credentials:"same-origin", headers:{"x-csrf-token":csrfToken}, body:form });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Falha ao publicar.");
    $("publishSuccess").textContent = "Versão " + data.release.versionName + " publicada com sucesso.";
    event.currentTarget.reset(); $("fileTitle").textContent = "Selecionar arquivo APK"; $("fileHint").textContent = "Toque para escolher a nova versão · até 500 MB";
    await loadReleases();
  } catch (error) { $("publishError").textContent = error.message; }
  finally { button.disabled = false; button.innerHTML = 'Publicar atualização <span>→</span>'; }
});
$("refreshButton").addEventListener("click", loadReleases);
async function loadReleases() {
  try {
    const data = await api("/api/admin/releases");
    const releases = data.releases || [];
    $("releaseCount").textContent = releases.length;
    $("currentVersion").textContent = releases.length ? releases[0].versionName : "—";
    $("publishedAt").textContent = releases.length ? "Publicada em " + new Date(releases[0].publishedAt).toLocaleString("pt-BR") : "Nenhuma versão ainda";
    $("historyList").innerHTML = "";
    if (!releases.length) { $("historyList").innerHTML = '<div class="empty">Nenhuma versão publicada. Envie a primeira APK acima.</div>'; return; }
    for (const release of releases) {
      const row = document.createElement("div"); row.className = "release";
      const main = document.createElement("div"); main.className = "release-main";
      const icon = document.createElement("div"); icon.className = "release-icon"; icon.textContent = "⇧";
      const info = document.createElement("div"); const title = document.createElement("strong"); title.textContent = "Versão " + release.versionName;
      const detail = document.createElement("small"); detail.textContent = "Código " + release.versionCode + " · " + (release.size / 1024 / 1024).toFixed(1) + " MB · " + new Date(release.publishedAt).toLocaleString("pt-BR");
      info.append(title, detail); main.append(icon, info);
      const status = document.createElement("span"); status.className = "pill" + (release.active ? "" : " old"); status.textContent = release.active ? "PUBLICADA" : "HISTÓRICO";
      row.append(main, status); $("historyList").append(row);
    }
  } catch (error) { $("historyList").textContent = error.message; }
}
init();
