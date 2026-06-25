# 🌐 HOLOSENSE Global v2

**Real-time global address verification system** using OpenStreetMap Nominatim API with offline caching, 5G edge simulation, and PDF report export.

---

## 🚀 Features

| Feature | Description |
|---|---|
| 📍 Address Verify | Single address verification with confidence scoring (0–100%) via OSM |
| 📋 Batch Verify | Verify multiple addresses at once via POST API |
| 🗺️ World Map | Verified addresses auto-pinned on Leaflet map with fly-to animation |
| 🧪 5G Edge Sim | Simulated 5G-NR edge node metrics with live latency chart |
| 📊 Export Report | Session verification history as printable/PDF report |
| 🔐 Auth | Session-based login with expiry (1 hour) |
| ⚡ Offline Cache | Normalized cache — no duplicate OSM calls for known addresses |
| 🛡️ Rate Limiting | OSM Nominatim 1 req/sec policy enforced automatically |

---

## 🛠️ Tech Stack

- **Backend:** Java (HttpServer — no external frameworks)
- **Frontend:** HTML5, CSS3, Vanilla JS
- **Map:** Leaflet.js + OpenStreetMap tiles
- **Geocoding:** Nominatim OSM API
- **Charts:** Chart.js

---

## ▶️ How to Run

### Prerequisites
- Java 11+ installed
- Internet connection (for OSM lookups)

### Steps

```bash
# 1. Clone the repo
git clone https://github.com/Sowdeeswarikrishnasamy/HS-AVS-System.git
cd HS-AVS-System/server

# 2. Compile & run
javac HolosenseGlobalServer.java
java HolosenseGlobalServer

# Or just double-click run.bat on Windows
```

```
3. Open web/index.html in your browser
4. Login: admin / holosense123
```

Server runs at `http://localhost:8080`

---

## 🔌 API Endpoints

| Endpoint | Method | Description |
|---|---|---|
| `/verifyGlobal?address=...` | GET | Verify single address |
| `/verifyBatch` | POST | Verify JSON array of addresses |
| `/edgeSim` | GET | Get 5G edge simulation metrics |
| `/exportPdf` | GET | Get verification session report |
| `/history` | GET | Get last 10 verifications |
| `/cacheStats` | GET | Cache and server stats |

### Example

```bash
curl "http://localhost:8080/verifyGlobal?address=Anna+Nagar,Chennai"
```

```json
{
  "address": "Anna Nagar, Chennai",
  "result": "VALID",
  "confidence": 0.95,
  "reason": "FULL_ADDRESS_FOUND",
  "lat": 13.0843,
  "lon": 80.2104
}
```

---

## 📁 Project Structure

```
HS-AVS-System/
├── server/
│   ├── HolosenseGlobalServer.java   # Main backend
│   ├── world_cache.txt              # Offline address cache
│   └── run.bat                      # Windows quick-start
└── web/
    ├── index.html     # Dashboard
    ├── login.html     # Auth
    ├── address.html   # Single + batch verify
    ├── map.html       # World map with pins
    ├── edge.html      # 5G edge simulator
    ├── report.html    # Export report
    └── style.css      # Shared styles
```

---

## 👩‍💻 Developer

**Sowdeeswari Krishnasamy**  
B.E. Electronics & Communication Engineering  
Full Stack Developer Intern @ Codec Technologies
