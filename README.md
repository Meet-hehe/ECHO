# ECHO

ECHO is a location-based social platform that lets users leave "Echoes" of their moments at specific geographical points. Every story has a soundtrack, and every place has a memory.

## Key Features

- **Location-Based Discovery**: Explore an interactive map with satellite imagery to find Echoes left by others nearby.
- **Dynamic Echoes**: Create multi-media posts (Images and Videos) tagged to your current location.
- **Music Integration**: Attach song clips to your Echoes from a global catalog or your own local files.
- **Real-Time Messaging**: Connect with other users through a robust, real-time chat system.
- **Social Core**: Follow creators, like Echoes, and join conversations through comments.
- **Privacy & Security**: Robust Row-Level Security (RLS), private account support, and user blocking systems.
- **Official Branding**: Custom ECHO brand identity with an adaptive icon and consistent visual accent.

## Screenshots

*(Placeholder for app screenshots)*

## Tech Stack

- **Kotlin**: Core programming language.
- **Jetpack Compose**: Modern declarative UI framework.
- **Supabase**: Backend-as-a-Service for Authentication, Database (PostgreSQL), Real-time, and Storage.
- **Firebase Cloud Messaging (FCM)**: Push notification delivery.
- **osmdroid & Esri**: Map rendering and high-quality satellite tiles.
- **Android Media3 (ExoPlayer)**: High-performance video and audio playback.
- **Ktor**: Asynchronous network client for API interactions.
- **Coil**: Image loading library for Compose.

## Architecture

ECHO follows a clean, repository-based architecture to separate concerns between the UI, data persistence, and remote cloud services.
- **UI Layer**: Compose-based screens and components.
- **Repository Layer**: Centralized data management and local/remote synchronization logic.
- **Cloud Layer**: Supabase integration for server-side logic and storage.

## Setup

1. **Clone the repository**:
   ```bash
   git clone https://github.com/yourusername/echo.git
   ```

2. **Configure Supabase**:
   - Create a new project on [Supabase](https://supabase.com/).
   - Run the provided `.sql` migration files in the Supabase SQL Editor to set up the schema.
   - Configure Storage buckets: `avatars` and `echo-media`.

3. **Configure Firebase**:
   - Add a new Android project in the [Firebase Console](https://console.firebase.google.com/).
   - Download `google-services.json` and place it in the `app/` directory.

4. **Local Configuration**:
   Create a `local.properties` file in the project root with the following:
   ```properties
   SUPABASE_URL=YOUR_SUPABASE_PROJECT_URL
   SUPABASE_ANON_KEY=YOUR_SUPABASE_ANON_KEY
   ```

## Build

To build the debug APK:
```bash
./gradlew :app:assembleDebug
```

To build a release-ready APK (requires signing configuration):
```bash
./gradlew :app:assembleRelease
```

## Project Status

ECHO is currently a **College/Portfolio Project**. It is feature-complete and ready for demonstration on physical devices.

---
*Developed as part of a final evaluation project.*
