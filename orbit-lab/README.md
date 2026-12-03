# ORBIT Mobile Lab

Standalone Android field-diagnostics app, isolated from the BOZER module.

## Build

From the repository root:

```bash
gradle -p orbit-lab :app:assembleDebug --no-daemon
```

APK output:

`orbit-lab/app/build/outputs/apk/debug/app-debug.apk`

## Included

- Live device, Android, battery, temperature, storage and memory snapshot
- Active network transport and installed hardware sensor inventory
- Live accelerometer readings
- Full-screen colour/pixel inspection
- Touchscreen coverage grid
- Vibration and speaker tone checks
- Shareable plain-text diagnostic report

The app works locally and does not upload device data. Physical checks require a person to inspect the result. It does not claim to repair hardware or remotely control another phone.
