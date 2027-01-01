package com.pulsehrv.app.mobile.fitify

import android.content.ComponentName
import android.content.Context

/** The GitHub version can import from Fitify; the Play version is built without the service that reads it. */
fun fitifyImportAvailable(context: Context): Boolean = runCatching {
    context.packageManager.getServiceInfo(ComponentName(context, FitifyImportService::class.java), 0)
}.isSuccess