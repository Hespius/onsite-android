# 2. Detect presence with a geofence, not with the office Wi-Fi

Date: 2026-12-16 · Status: accepted

## Context
Options were a geofence around the office, the office Wi-Fi SSID/BSSID, or both.

## Decision
Use the Play Services Geofencing API with *enter* and *exit* transitions, a ~150 m configurable radius and a 3-minute notification responsiveness.

## Consequences
- Works in the background with low battery use and without knowing anything about the corporate network.
- Needs "Allow all the time" location and, on Samsung phones, an unrestricted battery setting; the app has a health screen for both.
- Geofences are dropped on reboot and on app update; a receiver registers them again.
- Wi-Fi confirmation stays possible later as another driving adapter, without touching the domain.
