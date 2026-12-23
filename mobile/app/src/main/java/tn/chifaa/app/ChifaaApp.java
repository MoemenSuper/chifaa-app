package tn.chifaa.app;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import tn.chifaa.app.data.Api;
import tn.chifaa.app.data.ApiClient;
import tn.chifaa.app.data.OfflineCache;
import tn.chifaa.app.data.Session;

/** Holds the three objects shared by every screen, and knows when the app goes to the background. */
public class ChifaaApp extends Application implements Application.ActivityLifecycleCallbacks {
    public Session session;
    public OfflineCache cache;
    public Api api;
    /** Becomes false each time the app leaves the screen, so the lock asks again. */
    public boolean unlocked;
    private int visibleActivities;

    public static ChifaaApp of(Context context) {
        return (ChifaaApp) context.getApplicationContext();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        session = new Session(this);
        cache = new OfflineCache(this);
        api = ApiClient.create(session);
        registerActivityLifecycleCallbacks(this);
    }

    @Override
    public void onActivityStarted(@NonNull Activity activity) {
        visibleActivities++;
    }

    @Override
    public void onActivityStopped(@NonNull Activity activity) {
        visibleActivities--;
        if (visibleActivities == 0 && !activity.isChangingConfigurations()) {
            unlocked = false;
        }
    }

    @Override
    public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle state) {
    }

    @Override
    public void onActivityResumed(@NonNull Activity activity) {
    }

    @Override
    public void onActivityPaused(@NonNull Activity activity) {
    }

    @Override
    public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle state) {
    }

    @Override
    public void onActivityDestroyed(@NonNull Activity activity) {
    }
}
