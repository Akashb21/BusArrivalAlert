# Bus Arrival Alert
Android passenger-side journey alert prototype. Default destination: Dhaggi, Kamareddy; default alert threshold: 20 minutes.

## Build
GitHub Actions builds a debug APK on pushes to main and manual dispatch. Download the artifact named BusArrivalAlert-debug-apk from the workflow run.

## Accuracy limitation
The app reads GPS and requests a generic driving-route duration from public OSRM. It is NOT bus-specific and does NOT include live traffic. This is an approximate route-duration trigger, not a guaranteed bus arrival prediction. Public Nominatim/OSRM demo services have usage policies, rate limits, and no uptime guarantee. Test before relying on it.

## Phone setup
Install APK, grant location and notification permissions, confirm destination and threshold, tap START JOURNEY. On iQOO, set battery usage to Unrestricted if background tracking is stopped. Tap STOP TRACKING when finished.


Build trigger: Android APK workflow is configured in `.github/workflows/build-apk.yml`.
