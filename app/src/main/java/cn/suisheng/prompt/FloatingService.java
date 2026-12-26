package cn.suisheng.prompt;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;

public final class FloatingService extends AccessibilityService {
    static FloatingService current;
    ReadingService session;

    static boolean enabled(Context context) {
        ComponentName component = new ComponentName(context, FloatingService.class);
        try {
            String settings = Settings.Secure.getString(context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (settings != null) {
                for (String id : settings.split(":")) {
                    if (component.equals(ComponentName.unflattenFromString(id))) return true;
                }
            }
        } catch (SecurityException ignored) {
            // Some devices restrict direct access to secure settings.
        }
        AccessibilityManager manager = context.getSystemService(AccessibilityManager.class);
        for (AccessibilityServiceInfo service : manager.getEnabledAccessibilityServiceList(
                AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            String id = service.getId();
            if (id != null && component.equals(ComponentName.unflattenFromString(id))) return true;
        }
        return false;
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        current = this;
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {
        if (session != null) session.pause();
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (session != null) session.resize();
    }

    private void disconnect() {
        if (current == this) current = null;
        if (session != null) session.finish();
    }

    @Override public boolean onUnbind(Intent intent) {
        disconnect();
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        disconnect();
        super.onDestroy();
    }
}
