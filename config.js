// Auto-detect API backend URL
// Local: uses localhost:8080
// Render: uses same origin (Java serves both HTML + API)
const API_BASE = (
  window.location.hostname === "localhost" ||
  window.location.hostname === "127.0.0.1"
) ? "http://localhost:8080" : window.location.origin;
