package com.philkes.notallyx.feature.migration.backup

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.util.Log
import com.philkes.notallyx.core.common.extensions.log
import com.philkes.notallyx.core.common.extensions.openTruncatingOutputStream
import com.philkes.notallyx.core.preference.NotallyXPreferences
import java.io.IOException

private const val TAG = "PreferenceBackupExtensions"

fun Context.exportPreferences(preferences: NotallyXPreferences, uri: Uri): Boolean {
    try {
        contentResolver.openTruncatingOutputStream(uri).use {
            it.write(preferences.toJsonString().toByteArray())
            it.flush()
        }
        return true
    } catch (e: IOException) {
        if (this is ContextWrapper) {
            log(TAG, throwable = e)
        } else {
            Log.e(TAG, "Export preferences failed", e)
        }
        return false
    }
}
