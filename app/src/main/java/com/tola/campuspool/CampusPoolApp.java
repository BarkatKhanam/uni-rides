package com.tola.campuspool;

import android.app.Application;
import com.tola.campuspool.util.ThemePrefs;

public class CampusPoolApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ThemePrefs.applySavedTheme(this);
    }
}