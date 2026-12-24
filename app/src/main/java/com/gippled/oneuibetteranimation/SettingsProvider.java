package com.gippled.oneuibetteranimation;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

public final class SettingsProvider extends ContentProvider {
    static final Uri CONTENT_URI =
            Uri.parse("content://com.gippled.oneuibetteranimation.settings/config");

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        if (!CONTENT_URI.equals(uri)) {
            throw new IllegalArgumentException("Unknown settings URI: " + uri);
        }
        Context context = getContext();
        if (context == null) {
            throw new IllegalStateException("Settings provider is not attached");
        }
        var prefs = Settings.open(context);
        MatrixCursor cursor = new MatrixCursor(new String[] {
                Settings.KEY_STIFFNESS, Settings.KEY_DAMPING, Settings.KEY_BLUR,
                Settings.KEY_TRANSITION_LOGGING, Settings.KEY_CENTER_CARD_TRANSITION,
                Settings.KEY_QS_EXPANSION_ANIMATION
        });
        cursor.addRow(new Object[] {
                Settings.stiffness(prefs), Settings.damping(prefs), Settings.blurDp(prefs),
                Settings.transitionLogging(prefs) ? 1 : 0,
                Settings.centerCardTransition(prefs) ? 1 : 0,
                Settings.qsExpansionAnimation(prefs) ? 1 : 0
        });
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        if (!CONTENT_URI.equals(uri)) {
            throw new IllegalArgumentException("Unknown settings URI: " + uri);
        }
        return "vnd.android.cursor.item/vnd.com.gippled.oneuibetteranimation.settings";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Settings are writable only by the module app");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Settings are writable only by the module app");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Settings are writable only by the module app");
    }
}
