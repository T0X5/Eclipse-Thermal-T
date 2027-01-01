package com.t0x5.thermal.fusion;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.util.Log;
import com.t0x5.thermal.FusionIpc;
import java.lang.ref.WeakReference;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Binder client used inside com.milink.service:ui.
 * It never opens its own BLE connection; it talks to the app's CoolerBridgeService,
 * so the app remains the single owner of the B8X GATT session.
 */
public final class FusionBridgeClient {
    private static final String TAG = "ThermalFusion";
    private static final long POLL_INTERVAL_MS = 800L;
    private static final long DIALOG_POLL_INTERVAL_MS = 320L;
    private static final long AFTER_COMMAND_POLL_MS = 60L;

    public interface Listener {
        void onStateChanged(FusionState state);
    }

    private static volatile FusionBridgeClient instance;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final CopyOnWriteArraySet<Listener> listeners = new CopyOnWriteArraySet<>();
    private volatile FusionState state = new FusionState();
    private volatile IBinder binder;
    private WeakReference<Context> appContextRef;
    private boolean bound = false;
    private boolean uiVisible = false;
    private boolean dialogVisible = false;
    private boolean bindAttempted = false;
    private volatile boolean forceNextPublish = false;

    private final Runnable pollRunnable = new Runnable() {
        @Override
        public void run() {
            if (binder == null) return;
            pollNow();
            if (uiVisible || dialogVisible) {
                main.postDelayed(this, dialogVisible ? DIALOG_POLL_INTERVAL_MS : POLL_INTERVAL_MS);
            }
        }
    };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            binder = service;
            bound = true;
            bindAttempted = false;
            sendCommand(FusionIpc.CMD_ENSURE_CONNECTED, 0, 0, 0);
            pollNow();
            startPolling();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            binder = null;
            bound = false;
            publish(new FusionState());
        }
    };

    private FusionBridgeClient() {
    }

    public static FusionBridgeClient get() {
        if (instance == null) {
            synchronized (FusionBridgeClient.class) {
                if (instance == null) instance = new FusionBridgeClient();
            }
        }
        return instance;
    }

    public void addListener(Listener listener) {
        if (listener != null) listeners.add(listener);
    }

    public void removeListener(Listener listener) {
        if (listener != null) listeners.remove(listener);
    }

    public FusionState getStateSnapshot() {
        return state;
    }

    private Context getAppContext() {
        return appContextRef != null ? appContextRef.get() : null;
    }

    private void rememberContext(Context context) {
        if (context != null) {
            Context app = context.getApplicationContext();
            appContextRef = new WeakReference<>(app != null ? app : context);
        }
    }

    private void bind(Context context) {
        rememberContext(context);
        if (bound || bindAttempted) return;
        Context ctx = getAppContext();
        if (ctx == null) return;
        bindAttempted = true;
        try {
            Intent intent = new Intent();
            intent.setClassName(FusionIpc.SERVICE_PKG, FusionIpc.SERVICE_CLASS);
            boolean ok = ctx.bindService(intent, connection, Context.BIND_AUTO_CREATE);
            if (!ok) {
                bindAttempted = false;
                Log.w(TAG, "bindService returned false");
            }
        } catch (Throwable t) {
            bindAttempted = false;
            Log.w(TAG, "bindService failed: " + t);
        }
    }

    private void unbind() {
        if (!bound) return;
        Context ctx = getAppContext();
        try {
            if (ctx != null) ctx.unbindService(connection);
        } catch (Throwable ignored) {
        }
        bound = false;
        binder = null;
        bindAttempted = false;
    }

    private void startPolling() {
        main.removeCallbacks(pollRunnable);
        if (uiVisible || dialogVisible) main.post(pollRunnable);
    }

    private void stopPolling() {
        main.removeCallbacks(pollRunnable);
    }

    public void onUiVisible(Context context) {
        rememberContext(context);
        uiVisible = true;
        bind(context);
        startPolling();
        sendCommand(FusionIpc.CMD_ENSURE_CONNECTED, 0, 0, 0);
    }

    public void onUiHidden() {
        uiVisible = false;
        if (!dialogVisible) {
            stopPolling();
            unbind();
        }
    }

    public void setDialogVisible(boolean visible, Context context) {
        rememberContext(context);
        dialogVisible = visible;
        if (visible) {
            bind(context);
            startPolling();
            sendCommand(FusionIpc.CMD_ENSURE_CONNECTED, 0, 0, 0);
        } else if (!uiVisible) {
            stopPolling();
            unbind();
        }
    }

    public void ensureConnected(Context context) {
        rememberContext(context);
        bind(context);
        sendCommand(FusionIpc.CMD_ENSURE_CONNECTED, 0, 0, 0);
    }

    public void disconnectImmediately() {
        sendCommand(FusionIpc.CMD_DISCONNECT, 0, 0, 0);
    }

    /** Card toggle: B8X has no 2-byte cooling on/off, so this toggles OC/freeze. */
    public void toggleCooling(Context context) {
        toggleFreeze();
    }

    public void toggleFreeze() {
        sendCommand(FusionIpc.CMD_TOGGLE_FREEZE, 0, 0, 0);
    }

    public void setFreeze(boolean on) {
        sendCommand(FusionIpc.CMD_SET_FREEZE, on ? 1 : 0, 0, 0);
    }

    public void applySmart(int index) {
        sendCommand(FusionIpc.CMD_APPLY_SMART, index, 0, 0);
    }

    public void applyFixed(int index) {
        sendCommand(FusionIpc.CMD_APPLY_FIXED, index, 0, 0);
    }

    public void applyExpert(int target, int windMax) {
        sendCommand(FusionIpc.CMD_APPLY_EXPERT, target, windMax, 0);
    }

    public void setLedPower(boolean on) {
        sendCommand(FusionIpc.CMD_SET_LED_POWER, on ? 1 : 0, 0, 0);
    }

    public void setLedEffect(int effect, int brightness) {
        sendCommand(FusionIpc.CMD_SET_LED_EFFECT, effect, brightness, 0);
    }

    public void setTimedShutdown(boolean repeat, boolean enable, int minutes) {
        sendCommand(FusionIpc.CMD_SET_TIMER, repeat ? 1 : 0, enable ? 1 : 0, minutes);
    }

    public void cycleMode() {
        sendCommand(FusionIpc.CMD_CYCLE_MODE, 0, 0, 0);
    }

    private void sendCommand(int cmd, int a, int b, int c) {
        IBinder bnd = binder;
        if (bnd == null) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInt(cmd);
            data.writeInt(a);
            data.writeInt(b);
            data.writeInt(c);
            bnd.transact(FusionIpc.CODE_COMMAND, data, reply, 0);
            reply.readInt();
            forceNextPublish = true;
            if (uiVisible || dialogVisible) {
                main.removeCallbacks(pollRunnable);
                main.postDelayed(pollRunnable, AFTER_COMMAND_POLL_MS);
            }
        } catch (Throwable t) {
            Log.w(TAG, "sendCommand(" + cmd + ") failed: " + t);
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private void pollNow() {
        IBinder bnd = binder;
        if (bnd == null) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            bnd.transact(FusionIpc.CODE_GET_STATE, data, reply, 0);
            Bundle bundle = reply.readBundle(FusionState.class.getClassLoader());
            if (bundle == null) return;
            FusionState next = readState(bundle);
            if (forceNextPublish || !sameState(state, next)) {
                forceNextPublish = false;
                publish(next);
            }
        } catch (Throwable t) {
            Log.w(TAG, "pollState failed: " + t);
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private static boolean sameState(FusionState a, FusionState b) {
        return a.connState == b.connState
                && a.hasTelemetry == b.hasTelemetry
                && a.freezeMode == b.freezeMode
                && a.runMode == b.runMode
                && a.smartPreset == b.smartPreset
                && a.fixedPreset == b.fixedPreset
                && a.rpm == b.rpm
                && a.coldOutput == b.coldOutput
                && a.windDuty == b.windDuty
                && a.coldLevel == b.coldLevel
                && a.windLevel == b.windLevel
                && a.targetTemp == b.targetTemp
                && a.ledEnabled == b.ledEnabled
                && a.ledMode == b.ledMode
                && a.timedOn == b.timedOn
                && a.timedRepeat == b.timedRepeat
                && a.countdown == b.countdown
                && Math.abs(a.coldTempC - b.coldTempC) < 0.001f
                && a.hotTempC == b.hotTempC
                && (a.displayName == null ? b.displayName == null : a.displayName.equals(b.displayName));
    }

    private void publish(FusionState next) {
        state = next;
        for (Listener l : listeners) {
            try {
                l.onStateChanged(next);
            } catch (Throwable t) {
                Log.w(TAG, "listener failed: " + t);
            }
        }
    }

    private static FusionState readState(Bundle b) {
        FusionState s = new FusionState();
        int ord = b.getInt(FusionIpc.K_CONN_STATE, 0);
        FusionState.ConnState[] vals = FusionState.ConnState.values();
        if (ord < 0 || ord >= vals.length) ord = 0;
        s.connState = vals[ord];
        String display = b.getString(FusionIpc.K_DISPLAY_NAME);
        if (display != null && !display.isEmpty()) s.displayName = display;
        String device = b.getString(FusionIpc.K_DEVICE_NAME);
        if (device != null) s.deviceName = device;
        String mac = b.getString(FusionIpc.K_MAC);
        if (mac != null) s.macAddress = mac;
        s.hasTelemetry = b.getBoolean(FusionIpc.K_HAS_TELEMETRY, false);
        s.coldTempC = b.getFloat(FusionIpc.K_COLD_TEMP, 0.0f);
        s.hotTempC = b.getInt(FusionIpc.K_HOT_TEMP, 0);
        s.runMode = b.getInt(FusionIpc.K_RUN_MODE, 0);
        s.smartPreset = b.getInt(FusionIpc.K_SMART_PRESET, 0);
        s.fixedPreset = b.getInt(FusionIpc.K_FIXED_PRESET, 0);
        s.freezeMode = b.getBoolean(FusionIpc.K_FREEZE, false);
        s.powerTier = b.getInt(FusionIpc.K_POWER_TIER, 0);
        s.coldLevel = b.getInt(FusionIpc.K_COLD_LEVEL, 0);
        s.coldRunLevel = b.getInt(FusionIpc.K_COLD_RUN, 0);
        s.windLevel = b.getInt(FusionIpc.K_WIND_LEVEL, 0);
        s.windRunLevel = b.getInt(FusionIpc.K_WIND_RUN, 0);
        s.coldOutput = b.getInt(FusionIpc.K_COLD_OUTPUT, 0);
        s.windDuty = b.getInt(FusionIpc.K_WIND_DUTY, 0);
        s.rpm = b.getInt(FusionIpc.K_RPM, 0);
        s.targetTemp = b.getInt(FusionIpc.K_TARGET_TEMP, 0);
        s.quickSwitch = b.getInt(FusionIpc.K_QUICK_SWITCH, 0);
        s.ledEnabled = b.getBoolean(FusionIpc.K_LED_ENABLED, false);
        s.ledMode = b.getInt(FusionIpc.K_LED_MODE, 0);
        s.protectionFlags = b.getInt(FusionIpc.K_FLAGS, 0);
        s.timedOn = b.getBoolean(FusionIpc.K_TIMED_ON, false);
        s.timedRepeat = b.getBoolean(FusionIpc.K_TIMED_REPEAT, false);
        s.countdown = b.getInt(FusionIpc.K_COUNTDOWN, 0);
        s.lastUpdateMs = b.getLong(FusionIpc.K_LAST_UPDATE, 0L);
        return s;
    }
}
