package com.t0x5.thermal;

/** Shared Binder protocol between the app's BLE owner and the milink hook process. */
public final class FusionIpc {
    private FusionIpc() {
    }

    public static final String SERVICE_PKG = "com.t0x5.thermal";
    public static final String SERVICE_CLASS = "com.t0x5.thermal.CoolerBridgeService";

    public static final int CODE_GET_STATE = 1;
    public static final int CODE_COMMAND = 2;

    public static final int CMD_ENSURE_CONNECTED = 1;
    public static final int CMD_DISCONNECT = 2;
    public static final int CMD_APPLY_SMART = 3;
    public static final int CMD_APPLY_FIXED = 4;
    public static final int CMD_APPLY_EXPERT = 5;
    public static final int CMD_TOGGLE_FREEZE = 6;
    public static final int CMD_SET_FREEZE = 7;
    public static final int CMD_SET_LED_POWER = 8;
    public static final int CMD_SET_LED_EFFECT = 9;
    public static final int CMD_SET_TIMER = 10;
    public static final int CMD_CYCLE_MODE = 11;

    public static final String K_CONN_STATE = "connState";
    public static final String K_DISPLAY_NAME = "displayName";
    public static final String K_DEVICE_NAME = "deviceName";
    public static final String K_MAC = "macAddress";
    public static final String K_HAS_TELEMETRY = "hasTelemetry";
    public static final String K_COLD_TEMP = "coldTempC";
    public static final String K_HOT_TEMP = "hotTempC";
    public static final String K_RUN_MODE = "runMode";
    public static final String K_SMART_PRESET = "smartPreset";
    public static final String K_FIXED_PRESET = "fixedPreset";
    public static final String K_FREEZE = "freezeMode";
    public static final String K_POWER_TIER = "powerTier";
    public static final String K_COLD_LEVEL = "coldLevel";
    public static final String K_COLD_RUN = "coldRunLevel";
    public static final String K_WIND_LEVEL = "windLevel";
    public static final String K_WIND_RUN = "windRunLevel";
    public static final String K_COLD_OUTPUT = "coldOutput";
    public static final String K_WIND_DUTY = "windDuty";
    public static final String K_RPM = "rpm";
    public static final String K_TARGET_TEMP = "targetTemp";
    public static final String K_QUICK_SWITCH = "quickSwitch";
    public static final String K_LED_ENABLED = "ledEnabled";
    public static final String K_LED_MODE = "ledMode";
    public static final String K_FLAGS = "protectionFlags";
    public static final String K_TIMED_ON = "timedOn";
    public static final String K_TIMED_REPEAT = "timedRepeat";
    public static final String K_COUNTDOWN = "countdown";
    public static final String K_LAST_UPDATE = "lastUpdateMs";
    public static final String K_ERROR = "error";
}
