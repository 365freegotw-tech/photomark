package com.photomark.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.MediaStore

/** Permissionless, single-image selection, ordered by platform support. */
internal object PhotoPicker {
    fun candidates(sdk: Int): List<Intent> = buildList {
        if (sdk >= 33) add(Intent(MediaStore.ACTION_PICK_IMAGES).apply { type = "image/*" })
        add(Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
            setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,"image/*")
        })
        add(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "image/*"; addCategory(Intent.CATEGORY_OPENABLE) })
    }.onEach { it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }

    // Launch directly: package visibility must not hide otherwise usable system activities.
    fun launch(sdk: Int, start: (Intent) -> Unit): Boolean {
        for (intent in candidates(sdk)) {
            try { start(intent); return true }
            catch (_: ActivityNotFoundException) { /* Try the next system handler. */ }
            catch (_: SecurityException) { /* An OEM handler may be unavailable to this app. */ }
        }
        return false
    }
}
