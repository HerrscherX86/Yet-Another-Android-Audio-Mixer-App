package id.my.f1zz.yaama.backend.adb

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import id.my.f1zz.yaama.MixerApplication

class HandoffProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (Binder.getCallingUid() != Process.SHELL_UID || method != "attach") return null
        val binder = extras?.getBinder("helper") ?: return null
        val app = context?.applicationContext as? MixerApplication ?: return null
        if (!app.adb.offer(binder, Binder.getCallingPid())) return null
        return Bundle().apply { putBoolean("accepted", true) }
    }

    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       args: Array<out String>?, sortOrder: String?) = null
}
