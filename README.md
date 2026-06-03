# 🌿 Grama Waste Tracker

An Android application designed to help local village (Grama) authorities track, report, and manage waste disposal in their communities. Built with **Kotlin**, **Jetpack Compose**, and **Google Maps SDK**.

![Android](https://img.shields.io/badge/Platform-Android-green?logo=android)
![Kotlin](https://img.shields.io/badge/Language-Kotlin-purple?logo=kotlin)
![API](https://img.shields.io/badge/Min%20SDK-24-blue)
![Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-blue?logo=jetpackcompose)

---

## 📋 Overview

**Grama Waste Tracker** enables village-level waste management by allowing users to:

- 📍 **Report waste** at specific GPS locations using the map or camera
- 🗺️ **Visualize** all waste reports on an interactive Google Map
- 🚛 **Simulate municipal vehicle** routing to pending waste reports
- ✅ **Track status** of each report (Pending / Cleaned)
- 📊 **Dashboard** with real-time statistics of pending and cleaned reports

---

## ✨ Features

| Feature | Description |
|---|---|
| **Interactive Map** | Google Maps integration with markers for each waste report (red = pending, green = cleaned) |
| **Camera Integration** | Capture waste images with automatic GPS tagging |
| **Vehicle Simulation** | Simulated BBMP municipal van that navigates to pending reports using Google Directions API |
| **Local Database** | Offline-first architecture using Room Database |
| **Server Sync** | Automatic sync with backend API via Retrofit |
| **Report Management** | View history, toggle status, delete reports |
| **Audio Alerts** | Audio notification when vehicle tracking is active |

---

## 🛠️ Tech Stack

| Technology | Purpose |
|---|---|
| **Kotlin** | Primary programming language |
| **Jetpack Compose** | Modern declarative UI toolkit |
| **Google Maps SDK** | Map display and interaction |
| **Google Directions API** | Route calculation for vehicle simulation |
| **Room Database** | Local SQLite persistence with Flow-based reactive queries |
| **Retrofit 2** | REST API client for server synchronization |
| **Gson** | JSON serialization/deserialization |
| **Fused Location Provider** | High-accuracy GPS location services |
| **Material Design 3** | UI components and theming |

---

## 🏗️ Architecture

```
com.example.gramawastetracker/
│
├── MainActivity.kt              # Dashboard with Compose UI (stats, actions)
├── MapsActivity.kt              # Google Maps with markers, vehicle simulation
├── ReportListActivity.kt        # Full report history list
│
├── WasteReport.kt               # Room Entity - data model
├── WasteReportDao.kt            # Room DAO - database queries
├── AppDatabase.kt               # Room Database singleton
│
├── RetrofitClient.kt            # Retrofit HTTP client configuration
├── WasteApiService.kt           # REST API interface for waste reports
├── DirectionsApiService.kt      # Google Directions API interface
├── DirectionsResponse.kt        # API response models
│
└── ui/theme/
    ├── Color.kt                 # App color palette
    ├── Theme.kt                 # Material3 theme configuration
    └── Type.kt                  # Typography definitions
```

---

## 🚀 Getting Started

### Prerequisites

- **Android Studio** (Ladybug or later recommended)
- **Android SDK** (API 24+)
- **Google Maps API Key** ([Get one here](https://console.cloud.google.com/apis/credentials))

### Setup

1. **Clone the repository**
   ```bash
   git clone https://github.com/Srinidhiyer/Grama_waste_Tracker.git
   cd Grama_waste_Tracker
   ```

2. **Add your Google Maps API Key**

   Create or edit `local.properties` in the project root:
   ```properties
   MAPS_API_KEY=YOUR_GOOGLE_MAPS_API_KEY_HERE
   ```

3. **Open in Android Studio**
   - File → Open → Select the project directory
   - Wait for Gradle sync to complete

4. **Run the app**
   - Connect an Android device or start an emulator
   - Click ▶️ Run

### Backend (Optional)

The app includes a backend sync feature via Retrofit. To enable it:
1. Start a Node.js server on `http://127.0.0.1:3000/`
2. Run `adb reverse tcp:3000 tcp:3000` for physical device testing
3. The app will automatically sync reports when the server is available

---

## 📱 Screens

### Dashboard
- Shows **Pending** and **Cleaned** report counts
- Quick actions: Add Image, Open Map, View History

### Map View
- Interactive Google Map with color-coded markers
- Double-tap or long-press to report waste
- Vehicle tracking simulation with real-time route display

### Report History
- Full list of all waste reports
- Toggle status between Pending ↔ Cleaned
- Delete individual reports

---

## 📄 License

This project was developed as part of an internship program with **MindMatrix**.

---

## 👤 Author

**Srinidhiyer** — [GitHub Profile](https://github.com/Srinidhiyer)
