const API = "/api";

const $ = (selector) => document.querySelector(selector);
const $$ = (selector) => [...document.querySelectorAll(selector)];

async function get(path) {
  const loading = $("#loading");
  loading.classList.add("show");
  try {
    const response = await fetch(API + path);
    if (!response.ok) {
      const error = await response.json().catch(() => ({ erreur: "Erreur inconnue" }));
      throw new Error(error.erreur || `Erreur HTTP ${response.status}`);
    }
    return await response.json();
  } finally {
    loading.classList.remove("show");
  }
}

function showError(error) {
  const toast = $("#toast");
  toast.textContent = error.message;
  toast.classList.add("show");
  window.setTimeout(() => toast.classList.remove("show"), 4000);
}

function escapeHtml(value) {
  return String(value ?? "").replace(/[&<>"']/g, (char) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#039;"
  })[char]);
}

function card(title, kicker, details) {
  const rows = details.map(([label, value]) =>
    `<div class="detail"><span>${escapeHtml(label)}</span><strong>${escapeHtml(value)}</strong></div>`
  ).join("");
  return `<article class="card"><div class="card-accent"></div><div class="card-body">
    <div class="card-kicker">${escapeHtml(kicker)}</div><h3>${escapeHtml(title)}</h3>${rows}
  </article>`;
}

function empty(container, message = "Aucun résultat.") {
  container.innerHTML = `<div class="empty">${escapeHtml(message)}</div>`;
}

function table(container, rows) {
  if (!rows.length) { empty(container); return; }
  const columns = [...new Set(rows.flatMap(Object.keys))];
  container.innerHTML = `<table><thead><tr>${columns.map((key) => `<th>${escapeHtml(key)}</th>`).join("")}</tr></thead>
    <tbody>${rows.map((row) => `<tr>${columns.map((key) => `<td>${escapeHtml(row[key] ?? "—")}</td>`).join("")}</tr>`).join("")}</tbody></table>`;
}

async function loadSites() {
  const type = $("#site-type").value;
  const inference = $("#site-inference").checked;
  try {
    const rows = await get(`/sites?type=${encodeURIComponent(type)}&inference=${inference}`);
    $("#sites-count").textContent = `${rows.length} lieu${rows.length > 1 ? "x" : ""}`;
    if (!rows.length) { empty($("#sites-results"), "Aucun site ne correspond à cette recherche."); return; }
    $("#sites-results").innerHTML = rows.map((row) => card(
      row.nom,
      row.unesco ? "Patrimoine UNESCO" : type.replace(/([A-Z])/g, " $1").trim(),
      [
        ["Ville", row.ville || "Non renseignée"],
        ["Prix d'entrée", row.prix != null ? `${row.prix} DT` : "Accès libre"],
        ["Année UNESCO", row.unesco || "—"]
      ]
    )).join("");
  } catch (error) { showError(error); }
}

async function loadUnesco() {
  try {
    const year = $("#unesco-year").value;
    const rows = await get(`/sites/unesco?avant=${encodeURIComponent(year)}`);
    table($("#unesco-results"), rows.map((row) => ({ "Site": row.nom, "Année": row.annee, "Identifiant": row.site })));
  } catch (error) { showError(error); }
}

async function loadHebergements() {
  try {
    const price = $("#price-max").value;
    const stars = $("#stars-min").value;
    const rows = await get(`/hebergements?prixMax=${encodeURIComponent(price)}&etoilesMin=${encodeURIComponent(stars)}`);
    if (!rows.length) { empty($("#hebergements-results"), "Aucun hébergement disponible avec ces critères."); return; }
    $("#hebergements-results").innerHTML = rows.map((row) => card(row.nom, "Hébergement", [
      ["Ville", row.ville || "—"], ["Prix / nuit", `${row.prix} DT`], ["Étoiles", row.etoiles ? "★ ".repeat(row.etoiles).trim() : "Non classé"]
    ])).join("");
  } catch (error) { showError(error); }
}

async function loadGuides() {
  try {
    const language = $("#guide-language").value;
    const rows = await get(`/guides?langue=${encodeURIComponent(language)}`);
    if (!rows.length) { empty($("#guides-results"), "Aucun guide ne parle cette langue."); return; }
    $("#guides-results").innerHTML = rows.map((row) => card(row.nom, "Guide", [
      ["Langues", row.langues || "—"], ["Circuit", row.circuit || "À la carte"]
    ])).join("");
  } catch (error) { showError(error); }
}

async function loadGovernorate() {
  try {
    const id = $("#governorate").value;
    const rows = await get(`/gouvernorats/${encodeURIComponent(id)}/lieux`);
    if (!rows.length) { empty($("#governorate-results")); return; }
    $("#governorate-results").innerHTML = rows.map((row) => card(row.nom, "Lieu du gouvernorat", [
      ["Type", row.type || "—"], ["Identifiant", row.lieu || "—"]
    ])).join("");
  } catch (error) { showError(error); }
}

async function loadTourist() {
  try {
    const id = $("#tourist").value;
    const inference = $("#tourist-inference").checked;
    const rows = await get(`/touristes/${encodeURIComponent(id)}/lieux?inference=${inference}`);
    if (!rows.length) { empty($("#tourist-results"), "Aucun lieu enregistré pour ce voyageur."); return; }
    $("#tourist-results").innerHTML = rows.map((row) => card(row.nom, "Lieu fréquenté", [
      ["Voyageur", id], ["Identifiant", row.lieu || "—"]
    ])).join("");
  } catch (error) { showError(error); }
}

async function loadInference() {
  try {
    const [comparison, triples] = await Promise.all([
      get("/inference/comparaison"),
      get("/inference/triplets")
    ]);
    $("#inference-comparison").innerHTML = comparison.map((row) => `
      <article class="comparison-card">
        <strong>${escapeHtml(row.requete)}</strong>
        <div class="comparison-value"><span>Sans</span><b>${escapeHtml(row.sansInference)}</b></div>
        <div class="comparison-value"><span>Avec</span><b>${escapeHtml(row.avecInference)}</b></div>
      </article>
    `).join("");
    table($("#inference-triples"), triples.map((row) => ({ Sujet: row.sujet, Prédicat: row.predicat, Objet: row.objet })));
  } catch (error) { showError(error); }
}

function switchView(id) {
  $$(".view").forEach((view) => view.classList.toggle("active", view.id === id));
  $$(".nav-item").forEach((item) => item.classList.toggle("active", item.dataset.view === id));
  document.body.classList.remove("menu-open");
  window.scrollTo({ top: 0, behavior: "smooth" });
  if (id === "inference") loadInference();
}

$$(".nav-item").forEach((item) => item.addEventListener("click", () => switchView(item.dataset.view)));
$("#menu-button").addEventListener("click", () => document.body.classList.toggle("menu-open"));
$("#search-sites").addEventListener("click", loadSites);
$("#search-unesco").addEventListener("click", loadUnesco);
$("#search-hebergements").addEventListener("click", loadHebergements);
$("#search-guides").addEventListener("click", loadGuides);
$("#search-governorate").addEventListener("click", loadGovernorate);
$("#search-tourist").addEventListener("click", loadTourist);

loadSites();
