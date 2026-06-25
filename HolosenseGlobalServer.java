import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public class HolosenseGlobalServer {

    // FIX: ConcurrentHashMap-backed set for thread safety
    static Set<String> cache = ConcurrentHashMap.newKeySet();
    static boolean ONLINE_MODE = true;

    // Verification history (last 50 entries, in-memory)
    static List<Map<String, Object>> history = Collections.synchronizedList(new ArrayList<>());

    // OSM rate limiter: 1 request per 1.1 seconds
    static final Object OSM_LOCK = new Object();
    static long lastOsmCall = 0;

    public static void main(String[] args) throws Exception {
        loadCache();

        // Render sets PORT env variable — read it, fallback to 8080 for local
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        // ── /verifyGlobal ─────────────────────────────────────────
        server.createContext("/verifyGlobal", ex -> {
            addCors(ex);
            if ("OPTIONS".equals(ex.getRequestMethod())) { ex.sendResponseHeaders(204, -1); ex.close(); return; }

            Map<String, String> q = queryToMap(ex.getRequestURI().getQuery());
            String addr = q.getOrDefault("address", "").trim();

            boolean valid = false;
            String reason = "NO_MATCH";
            double confidence = 0.0;
            double lat = 0, lon = 0;

            if (addr.length() < 3) {
                reason = "TOO_SHORT";
            } else if (cache.contains(normalize(addr))) {
                valid = true;
                reason = "OFFLINE_CACHE_MATCH";
                confidence = 0.9;
            } else if (ONLINE_MODE) {
                OSMResult r = checkOSM_STRICT(addr);
                valid = r.valid;
                confidence = r.confidence;
                reason = r.reason;
                lat = r.lat;
                lon = r.lon;
                if (valid) saveToCache(normalize(addr));
            }

            // Save to history
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("address", addr);
            entry.put("result", valid ? "VALID" : "INVALID");
            entry.put("confidence", confidence);
            entry.put("reason", reason);
            entry.put("timestamp", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
            history.add(0, entry);
            if (history.size() > 50) history.remove(history.size() - 1);

            String json = "{"
                    + "\"address\":\"" + escape(addr) + "\","
                    + "\"result\":\"" + (valid ? "VALID" : "INVALID") + "\","
                    + "\"confidence\":" + String.format("%.2f", confidence) + ","
                    + "\"reason\":\"" + reason + "\","
                    + "\"lat\":" + lat + ","
                    + "\"lon\":" + lon + ","
                    + "\"L5\":" + valid + ","
                    + "\"L6\":" + valid + ","
                    + "\"L7\":" + valid + ","
                    + "\"L8\":" + valid + ","
                    + "\"L9\":" + valid + ","
                    + "\"L10\":" + valid
                    + "}";

            sendJson(ex, 200, json);
        });

        // ── /verifyBatch ──────────────────────────────────────────
        server.createContext("/verifyBatch", ex -> {
            addCors(ex);
            if ("OPTIONS".equals(ex.getRequestMethod())) { ex.sendResponseHeaders(204, -1); ex.close(); return; }

            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            // Parse JSON array manually (no external lib dependency)
            List<String> addresses = parseJsonStringArray(body);
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < addresses.size(); i++) {
                String addr = addresses.get(i).trim();
                boolean valid = false;
                String reason = "NO_MATCH";
                double confidence = 0.0;
                double lat = 0, lon = 0;

                if (addr.length() < 3) {
                    reason = "TOO_SHORT";
                } else if (cache.contains(normalize(addr))) {
                    valid = true; reason = "OFFLINE_CACHE_MATCH"; confidence = 0.9;
                } else if (ONLINE_MODE) {
                    OSMResult r = checkOSM_STRICT(addr);
                    valid = r.valid; confidence = r.confidence; reason = r.reason;
                    lat = r.lat; lon = r.lon;
                    if (valid) saveToCache(normalize(addr));
                }

                if (i > 0) sb.append(",");
                sb.append("{\"address\":\"").append(escape(addr))
                  .append("\",\"result\":\"").append(valid ? "VALID" : "INVALID")
                  .append("\",\"confidence\":").append(String.format("%.2f", confidence))
                  .append(",\"reason\":\"").append(reason)
                  .append("\",\"lat\":").append(lat)
                  .append(",\"lon\":").append(lon)
                  .append("}");
            }
            sb.append("]");
            sendJson(ex, 200, sb.toString());
        });

        // ── /edgeSim ──────────────────────────────────────────────
        server.createContext("/edgeSim", ex -> {
            addCors(ex);
            if ("OPTIONS".equals(ex.getRequestMethod())) { ex.sendResponseHeaders(204, -1); ex.close(); return; }

            Random rnd = new Random();
            // Simulate realistic 5G edge metrics
            double latency      = 1.2 + rnd.nextDouble() * 4.8;   // 1.2–6ms
            double bandwidth    = 800 + rnd.nextDouble() * 2200;   // 800–3000 Mbps
            double packetLoss   = rnd.nextDouble() * 0.5;           // 0–0.5%
            int    hops         = 2 + rnd.nextInt(4);               // 2–5 hops
            double jitter       = 0.1 + rnd.nextDouble() * 1.9;    // 0.1–2ms
            String edgeNode     = "EDGE-NODE-" + (rnd.nextInt(8) + 1);
            String region       = randomRegion(rnd);
            String status       = latency < 4.0 ? "OPTIMAL" : "DEGRADED";

            String json = "{"
                    + "\"edgeNode\":\"" + edgeNode + "\","
                    + "\"region\":\"" + region + "\","
                    + "\"status\":\"" + status + "\","
                    + "\"latencyMs\":" + String.format("%.2f", latency) + ","
                    + "\"bandwidthMbps\":" + String.format("%.1f", bandwidth) + ","
                    + "\"packetLossPercent\":" + String.format("%.3f", packetLoss) + ","
                    + "\"jitterMs\":" + String.format("%.2f", jitter) + ","
                    + "\"hopCount\":" + hops + ","
                    + "\"timestamp\":\"" + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + "\","
                    + "\"protocol\":\"5G-NR\","
                    + "\"frequency\":\"mmWave-28GHz\""
                    + "}";
            sendJson(ex, 200, json);
        });

        // ── /exportPdf ────────────────────────────────────────────
        server.createContext("/exportPdf", ex -> {
            addCors(ex);
            if ("OPTIONS".equals(ex.getRequestMethod())) { ex.sendResponseHeaders(204, -1); ex.close(); return; }

            // Generate a plain-text report (no external PDF lib needed)
            // Frontend will use window.print() for real PDF
            StringBuilder report = new StringBuilder();
            report.append("HOLOSENSE GLOBAL v2 — VERIFICATION REPORT\n");
            report.append("==========================================\n");
            report.append("Generated: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date())).append("\n");
            report.append("Total verifications: ").append(history.size()).append("\n\n");

            long valid = history.stream().filter(e -> "VALID".equals(e.get("result"))).count();
            long invalid = history.size() - valid;
            report.append("Summary:\n");
            report.append("  Valid   : ").append(valid).append("\n");
            report.append("  Invalid : ").append(invalid).append("\n\n");
            report.append("---------- DETAIL ----------\n");

            for (Map<String, Object> e : history) {
                report.append("[").append(e.get("timestamp")).append("] ");
                report.append(e.get("result")).append(" | ");
                report.append(String.format("%.0f%%", (double) e.get("confidence") * 100)).append(" | ");
                report.append(e.get("reason")).append(" | ");
                report.append(e.get("address")).append("\n");
            }

            String json = "{\"report\":" + jsonStr(report.toString()) + ","
                    + "\"count\":" + history.size() + ","
                    + "\"valid\":" + valid + ","
                    + "\"invalid\":" + invalid + "}";
            sendJson(ex, 200, json);
        });

        // ── /history ──────────────────────────────────────────────
        server.createContext("/history", ex -> {
            addCors(ex);
            if ("OPTIONS".equals(ex.getRequestMethod())) { ex.sendResponseHeaders(204, -1); ex.close(); return; }

            StringBuilder sb = new StringBuilder("[");
            synchronized (history) {
                for (int i = 0; i < Math.min(history.size(), 10); i++) {
                    Map<String, Object> e = history.get(i);
                    if (i > 0) sb.append(",");
                    sb.append("{\"address\":\"").append(escape(e.get("address").toString()))
                      .append("\",\"result\":\"").append(e.get("result"))
                      .append("\",\"confidence\":").append(String.format("%.2f", e.get("confidence")))
                      .append(",\"timestamp\":\"").append(e.get("timestamp"))
                      .append("\"}");
                }
            }
            sb.append("]");
            sendJson(ex, 200, sb.toString());
        });

        // ── /cacheStats ───────────────────────────────────────────
        server.createContext("/cacheStats", ex -> {
            addCors(ex);
            String json = "{\"cachedAddresses\":" + cache.size()
                    + ",\"historyCount\":" + history.size()
                    + ",\"onlineMode\":" + ONLINE_MODE + "}";
            sendJson(ex, 200, json);
        });

        // ── Static file server (serves HTML/CSS on Render) ────────
        server.createContext("/", ex -> {
            String path = ex.getRequestURI().getPath();
            if (path.equals("/")) path = "/index.html";

            // Only serve known safe static files
            if (!path.matches("/[a-zA-Z0-9_\\-]+\\.(html|css|js|ico|png|jpg|svg)")) {
                ex.sendResponseHeaders(404, -1); ex.close(); return;
            }

            File f = new File("." + path);
            if (!f.exists() || !f.isFile()) {
                ex.sendResponseHeaders(404, -1); ex.close(); return;
            }

            String mime = path.endsWith(".css") ? "text/css"
                        : path.endsWith(".js")  ? "application/javascript"
                        : "text/html";

            byte[] bytes = Files.readAllBytes(f.toPath());
            ex.getResponseHeaders().set("Content-Type", mime + "; charset=utf-8");
            ex.sendResponseHeaders(200, bytes.length);
            ex.getResponseBody().write(bytes);
            ex.close();
        });

        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
        System.out.println("╔══════════════════════════════════════════╗");
        System.out.println("║  HOLOSENSE Global v2 UPGRADED            ║");
        System.out.println("║  PORT: " + port + "                              ║");
        System.out.println("║  Cache loaded: " + cache.size() + " addresses              ║");
        System.out.println("╚══════════════════════════════════════════╝");
    }

    // ─────────── OSM STRICT ───────────────────────────────────────

    static class OSMResult {
        boolean valid; double confidence; String reason; double lat, lon;
        OSMResult(boolean v, double c, String r) { valid=v; confidence=c; reason=r; }
        OSMResult(boolean v, double c, String r, double lat, double lon) {
            valid=v; confidence=c; reason=r; this.lat=lat; this.lon=lon;
        }
    }

    static OSMResult checkOSM_STRICT(String addr) {
        try {
            osmRateLimit(); // FIX: enforce 1 req/sec
            String url1 = "https://nominatim.openstreetmap.org/search"
                    + "?format=json&limit=1&q=" + URLEncoder.encode(addr, "UTF-8");
            String body1 = httpGet(url1);

            if (!body1.trim().equals("[]")) {
                double lat = parseJsonDouble(body1, "\"lat\":\"");
                double lon = parseJsonDouble(body1, "\"lon\":\"");
                return new OSMResult(true, 0.95, "FULL_ADDRESS_FOUND", lat, lon);
            }

            osmRateLimit(); // FIX: rate limit before second call too
            String areaOnly = extractCity(addr);
            String url2 = "https://nominatim.openstreetmap.org/search"
                    + "?format=json&limit=1&q=" + URLEncoder.encode(areaOnly, "UTF-8");
            String body2 = httpGet(url2);

            if (!body2.trim().equals("[]")) {
                double lat = parseJsonDouble(body2, "\"lat\":\"");
                double lon = parseJsonDouble(body2, "\"lon\":\"");
                return new OSMResult(true, 0.75, "AREA_CITY_FOUND", lat, lon);
            }

            return new OSMResult(false, 0.0, "NOT_FOUND_IN_OSM");

        } catch (Exception e) {
            return new OSMResult(false, 0.0, "OSM_ERROR: " + e.getMessage());
        }
    }

    static void osmRateLimit() throws InterruptedException {
        synchronized (OSM_LOCK) {
            long now = System.currentTimeMillis();
            long wait = 1100 - (now - lastOsmCall);
            if (wait > 0) Thread.sleep(wait);
            lastOsmCall = System.currentTimeMillis();
        }
    }

    static String httpGet(String url) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setRequestProperty("User-Agent", "holosense-demo/2.0 (contact@holosense.io)");
        con.setConnectTimeout(8000);
        con.setReadTimeout(8000);
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(con.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            return sb.toString();
        }
    }

    static double parseJsonDouble(String json, String key) {
        try {
            int i = json.indexOf(key);
            if (i < 0) return 0;
            int s = i + key.length();
            int e = json.indexOf("\"", s);
            return Double.parseDouble(json.substring(s, e));
        } catch (Exception e) { return 0; }
    }

    static String extractCity(String addr) {
        String[] parts = addr.split(",");
        if (parts.length >= 2)
            return parts[parts.length - 2].trim() + "," + parts[parts.length - 1].trim();
        return addr;
    }

    static String randomRegion(Random r) {
        String[] regions = {"South Asia", "East Asia", "Europe-West", "North America", "Middle East", "South East Asia"};
        return regions[r.nextInt(regions.length)];
    }

    // ─────────── CACHE ────────────────────────────────────────────

    static void loadCache() throws Exception {
        File f = new File("world_cache.txt");
        if (!f.exists()) return;
        Set<String> seen = new HashSet<>();
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String l;
            while ((l = br.readLine()) != null) {
                String norm = normalize(l.trim());  // FIX: normalize on load
                if (!norm.isEmpty()) seen.add(norm);
            }
        }
        cache.addAll(seen);
        System.out.println("Cache loaded: " + cache.size() + " unique addresses");
    }

    static void saveToCache(String addr) {
        try (FileWriter fw = new FileWriter("world_cache.txt", true)) {
            fw.write(addr + "\n");
        } catch (Exception ignored) {}
    }

    // ─────────── UTILS ────────────────────────────────────────────

    static void sendJson(HttpExchange ex, int code, String json) throws IOException {
        byte[] out = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(code, out.length);
        ex.getResponseBody().write(out);
        ex.close();
    }

    static String normalize(String s) {
        if (s == null) return "";
        return s.toLowerCase().replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
    }

    static Map<String, String> queryToMap(String q) {
        Map<String, String> m = new HashMap<>();
        if (q == null) return m;
        for (String p : q.split("&")) {
            String[] s = p.split("=", 2);
            if (s.length > 1) {
                try { m.put(s[0], URLDecoder.decode(s[1], "UTF-8")); }
                catch (Exception e) { m.put(s[0], s[1]); }
            }
        }
        return m;
    }

    static List<String> parseJsonStringArray(String json) {
        List<String> list = new ArrayList<>();
        json = json.trim();
        if (!json.startsWith("[")) return list;
        json = json.substring(1, json.lastIndexOf("]"));
        for (String part : json.split(",")) {
            part = part.trim().replaceAll("^\"|\"$", "");
            if (!part.isEmpty()) list.add(part);
        }
        return list;
    }

    static void addCors(HttpExchange ex) {
        ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        ex.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
    }

    static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }

    static String jsonStr(String s) {
        return "\"" + escape(s) + "\"";
    }
}
