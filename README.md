# FitPulse 🏃‍♂️💙

An all-in-one fitness app for Android with Google Pixel–style **Material You** design.
Made by **Aryan Arun Sawant**.

## ✨ Features

**🚶 Step counter**
- Counts steps all day in the background using the phone's step sensor (falls back to the accelerometer)
- Keeps counting after a reboot
- Live notification with progress bar
- Milestone alerts every N steps (default 1,000): flashlight blink, vibration, notification and a screen celebration — all customisable

**❤️ Health**
- 6 guided workouts with timers and step-by-step "how to" instructions
- Heart-rate estimate using the camera + flashlight (finger on lens)
- Breathing exercises (box, 4-7-8, easy)
- Water tracker with reminders
- BMI, BMR and ideal weight
- Live readings from all phone sensors
- Touch-speed tap test
- Personalised suggestions, 30-day history and streaks
- Move reminders when you sit too long

**🗺️ Activity**
- GPS tracking of walks and runs on an OpenStreetMap map
- Live speed, top speed, distance, pace and time
- Saved workout history

**🎵 Media**
- Control music playing in other apps (play/pause, next, previous, volume)
- Built-in player for songs stored on the phone
- Pixel-style camera: photo & video, 0.5x–5x zoom, flash, timer, grid, tap to focus
- Built-in gallery with pinch-zoom and sharing

**🎨 Customisation**
- Wallpaper colours (Material You) or 8 accent colours
- Light / dark / pure-black theme
- Smooth animations and haptic touch feedback (both can be turned off)
- Goals, milestones, vibration strength, blink count, units (km/mi), body details

## 🆕 New in 2.0

**🩺 Health & tracking**: sleep log with 7-night chart, food & calorie log (with Indian quick-adds), weight log with trend line, daily reminders (medicine, workout, water, sleep), 15 achievement badges, XP levels and an avatar that evolves 🥚→🐉

**⚡ Smart extras**: Home Screen step widget, Quick Settings tile, voice coach (milestones, km splits, workout cues), a new daily challenge every day, CSV export of all your data

**🎉 Social & fun**: share a step card image, friends leaderboard by swapping QR codes, jump game using the motion sensor

**🎵 Media**: 8 live camera filters, QR scanner mode, inline video player in the gallery, music equaliser + bass boost, favourites playlist, shuffle/repeat, search, auto workout music

## 🛠️ Tech
Kotlin · Jetpack Compose · Material 3 · CameraX · Coil · osmdroid · ZXing
Min Android 8.0 (API 26) · Target Android 15 (API 35)

## 🏗️ Build

```bash
git clone <this repo>
cd FitPulse
./gradlew assembleDebug        # debug APK → app/build/outputs/apk/debug/
```

For a signed release build, create your own keystore and copy
`keystore.properties.example` to `keystore.properties` with your details, then:

```bash
./gradlew assembleRelease
```

## 📁 Structure

```
app/src/main/java/com/asawant/fitpulse/
├── Core.kt          # settings, step storage, app class
├── Services.kt      # background step service, GPS tracking, alerts
├── MainActivity.kt  # navigation, onboarding, celebration overlay
└── ui/
    ├── Theme.kt          # Material You theme + shared components
    ├── TodayScreen.kt    # step ring, stats, weekly chart, tips, history
    ├── ActivityScreen.kt # GPS map tracking
    ├── HealthScreen.kt   # workouts, BMI, water, breathing, sensors, tap test
    ├── CameraScreen.kt   # Pixel-style camera + heart-rate measurement
    ├── MediaScreen.kt    # music controller, music library, gallery
    └── SettingsScreen.kt # all customisation options
```

## ⚠️ Note
Heart-rate and calorie values are estimates — not medical advice.
