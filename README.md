# Dumbphone: The intentional Android launcher

A 100% free, open-source, and native Android launcher designed to reduce screen time, eliminate distractions, and promote digital wellbeing. Dumbphone transforms your smartphone into an intentional tool by removing visual stimuli and adding cognitive friction before opening addictive apps.

![License](https://img.shields.io/badge/license-MIT-blue.svg)
![Android API](https://img.shields.io/badge/API-26%2B-brightgreen.svg)

## Philosophy
Modern smartphones are engineered to hijack the limbic system. Notifications, colorful icons, and endless feeds are designed to maximize time-on-device. 

Dumbphone is built on the principles of **Cognitive Behavioral Therapy (CBT)** and **System 2 Thinking**. Instead of simply blocking apps, it interrupts automatic habits by forcing you to pause and explicitly state your intention before accessing distracting content.

## Features
- **Pure Text Interface**: No app icons, no colors, no widgets. Just a clean, text-based list.
- **Mindful Delay (Interception)**: Long-press any app to mark it as "Blocked". Opening a blocked app triggers a 5-second breathing exercise followed by an explicit confirmation prompt.
- **Intentional Goals**: Set your top 3 daily goals directly on the home screen to remind you of your priorities every time you unlock your phone.
- **Usage Metrics**: Track your daily unlocks and screen time (optional permission required) directly below your goals.
- **Swipe Gestures**: Fluid, edge-to-edge UI with intuitive swipe-to-home navigation.
- **Theme Toggle**: Tap the clock to instantly cycle between System, Dark, and Light modes.

## Technical Stack
- **Language**: Kotlin
- **UI Framework**: Jetpack Compose (100% declarative UI)
- **Architecture**: MVI (Model-View-Intent) / Clean Architecture
- **Dependency Injection**: Dagger Hilt
- **Local Storage**: Jetpack DataStore (Preferences)
- **Minimum SDK**: API 26 (Android 8.0)
- **Target SDK**: API 35 (Android 15)

## Installation
Currently, Dumbphone is in active development. You can build it from source:

1. Clone the repository:
   ```bash
   git clone https://github.com/nxtbhz/dumbphone.git
   ```
2. Open the project in **Android Studio**.
3. Build and deploy the APK to your device.
4. Go to your Android Settings > Apps > Default Apps > Home App, and select **Dumbphone**.

## Contributing
We welcome contributions! Please check the **Issues** tab for known bugs, technical debt, and feature requests. See the "Known Issues & Roadmap" section below for immediate priorities.

## Known Issues & Roadmap (To-Do)
The following are known gaps and vulnerabilities that need to be addressed (Great first issues!):

1. **Accessibility Service Interception**: Currently, apps are only intercepted when launched from the Home Screen. If a blocked app is opened via a Notification or the Recent Apps switcher, the mindful delay is bypassed. An `AccessibilityService` is required for global interception.
2. **UsageStats Accuracy**: The "Screen Time" calculation currently aggregates all foreground services, including system UI and the launcher itself, which may artificially inflate the tracked time.
3. **AppDrawer Gesture Sensitivity**: The `detectHorizontalDragGestures` for swipe-to-close can sometimes be overly sensitive when scrolling vertically through the app list.
4. **AGP Warning for API 35**: The project currently uses Android Gradle Plugin 8.3.2 which yields a warning for `compileSdk = 35`. AGP needs to be bumped to 8.5+.

## License
This project is licensed under the MIT License - see the LICENSE file for details.
