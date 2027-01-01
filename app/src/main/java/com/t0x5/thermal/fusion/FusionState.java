package com.t0x5.thermal.fusion;

/**
 * Snapshot of the B8X cooler used by the HyperOS fusion-center hook.
 * Filled by FusionBridgeClient from the app's CoolerRepository over Binder.
 */
public final class FusionState {

    public enum ConnState {
        DISCONNECTED,
        SCANNING,
        CONNECTING,
        CONNECTED
    }

    public ConnState connState = ConnState.DISCONNECTED;
    public String displayName = "飞智散热器";
    public String deviceName = "";
    public String macAddress = "";
    public boolean hasTelemetry = false;

    public float coldTempC = 0.0f;
    public int hotTempC = 0;
    public int runMode = 0;
    public int smartPreset = 0;
    public int fixedPreset = 0;
    public boolean freezeMode = false;
    public int powerTier = 0;
    public int coldLevel = 0;
    public int coldRunLevel = 0;
    public int windLevel = 0;
    public int windRunLevel = 0;
    public int coldOutput = 0;
    public int windDuty = 0;
    public int rpm = 0;
    public int targetTemp = 0;
    public int quickSwitch = 0;
    public boolean ledEnabled = false;
    public int ledMode = 0;
    public int protectionFlags = 0;
    public boolean timedOn = false;
    public boolean timedRepeat = false;
    public int countdown = 0;
    public long lastUpdateMs = 0L;

    /** Shallow copy used for optimistic UI updates before the next bridge poll confirms. */
    public FusionState copy() {
        FusionState c = new FusionState();
        c.connState = connState;
        c.displayName = displayName;
        c.deviceName = deviceName;
        c.macAddress = macAddress;
        c.hasTelemetry = hasTelemetry;
        c.coldTempC = coldTempC;
        c.hotTempC = hotTempC;
        c.runMode = runMode;
        c.smartPreset = smartPreset;
        c.fixedPreset = fixedPreset;
        c.freezeMode = freezeMode;
        c.powerTier = powerTier;
        c.coldLevel = coldLevel;
        c.coldRunLevel = coldRunLevel;
        c.windLevel = windLevel;
        c.windRunLevel = windRunLevel;
        c.coldOutput = coldOutput;
        c.windDuty = windDuty;
        c.rpm = rpm;
        c.targetTemp = targetTemp;
        c.quickSwitch = quickSwitch;
        c.ledEnabled = ledEnabled;
        c.ledMode = ledMode;
        c.protectionFlags = protectionFlags;
        c.timedOn = timedOn;
        c.timedRepeat = timedRepeat;
        c.countdown = countdown;
        c.lastUpdateMs = lastUpdateMs;
        return c;
    }

    public boolean isConnected() {
        return connState == ConnState.CONNECTED;
    }

    public boolean isConnectingOrScanning() {
        return connState == ConnState.SCANNING || connState == ConnState.CONNECTING;
    }

    public boolean isCoolingOn() {
        return isConnected() && hasTelemetry && (coldOutput > 0 || rpm > 0);
    }

    public boolean isSmartMode() {
        return !freezeMode && runMode == 0;
    }

    public boolean isManualMode() {
        return !freezeMode && (runMode == 1 || runMode == 3);
    }

    public String runModeLabel() {
        if (freezeMode) return "超频模式";
        if (runMode == 0) {
            if (smartPreset == 2) return "智能·极寒";
            if (smartPreset == 1) return "智能·标准";
            return "智能·静音";
        }
        if (runMode == 1) return "固定功率";
        if (runMode == 3) return "专家模式";
        return "未知模式";
    }
}
