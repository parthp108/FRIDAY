# FRIDAY

A personal AI assistant for Android, with a Windows desktop companion. FRIDAY brings tasks, health, nutrition and journaling into one app that you can talk to.

> Personal project under active development. Some features are experimental.

## Features

**Assistant**
- Text and voice chat, with tool calling for alarms, reminders, tasks, meals and more
- Can be set as the Android digital assistant
- Local LLM through MediaPipe, or Gemini in the cloud
- Memory search using embeddings, keywords, importance and recency

**Daily life**
- Tasks, goals, alarms and reminders
- Meal and water logging with a bundled food database
- Journal and mood logging
- Health Connect dashboard (steps, sleep, heart rate and more)
- Proactive nudges and a home screen widget

**Integrations and sync**
- Google Drive sync between phone and desktop, encrypted with AES-GCM
- Spotify control
- Notification access and replies

**Desktop (Windows)**
- Compose Multiplatform app with dashboard, assistant, tasks, journal and nutrition screens
- Local models through Ollama, with Gemini as an option

## Tech stack

| Area | Tools |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose, Compose Multiplatform |
| Storage | Room |
| Background work | WorkManager, foreground services |
| AI | MediaPipe LLM Inference and Text Embedder, Gemini API, Ollama |
| Platform | Health Connect, CameraX, ML Kit text recognition |

## Project structure

```
app/      Android application
desktop/  Windows desktop companion
shared/   Code used by both (models, sync payloads, AI clients)
tools/    Food database tooling
```

## Setup

**Requirements:** a recent Android Studio, JDK 21, and a phone with Android 12 (API 31) or newer.

1. Clone the repository:
   ```bash
   git clone https://github.com/parthp108/FRIDAY.git
   ```
2. Create a Firebase project, add an Android app with package `com.health.friday`, and place its `google-services.json` in `app/`. This file is not included.
3. Build and install:
   ```bash
   ./gradlew :app:installDebug
   ```
4. Run the desktop app:
   ```bash
   ./gradlew :desktop:run
   ```

### Optional configuration
- **Gemini:** add your own API key in Settings.
- **Local model on Android:** provide a compatible MediaPipe `.task` or `.bin` model.
- **Local model on desktop:** install and run [Ollama](https://ollama.com).
- **Google Drive sync:** requires your own Google Cloud OAuth credentials.

## Privacy

FRIDAY can access sensitive data, including health records, notifications and messages, depending on the permissions you grant. When a cloud model such as Gemini is used, the content of your request is sent to that service.

## Author

**Parth Patel**, B.Tech ECE, IIT Guwahati. [GitHub](https://github.com/parthp108)
