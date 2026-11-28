// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.andashi

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.Process
import android.util.Log
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

abstract class KeyboardConfigProvider : ContentProvider() {
    final override fun onCreate() = true

    protected fun shellContext(): Context {
        val caller = Binder.getCallingUid()
        if (caller != Process.SHELL_UID && caller != Process.ROOT_UID) {
            throw SecurityException("Keyboard appearance is restricted to shell")
        }
        return requireNotNull(context)
    }

    override fun getType(uri: Uri): String? = null
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? =
        throw UnsupportedOperationException()

    final override fun insert(uri: Uri, values: ContentValues?) = throw UnsupportedOperationException()
    final override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) =
        throw UnsupportedOperationException()

    final override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) =
        throw UnsupportedOperationException()
}

class KeyboardConfigIngestProvider : KeyboardConfigProvider() {
    private val closeHandler by lazy { Handler(HandlerThread("keyboard-config").apply { start() }.looper) }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val context = shellContext()
        if (mode != "w" && mode != "wt") throw SecurityException("Keyboard config ingest is write-only")
        if (uri.path != "/launcher.json" || uri.query != null || uri.fragment != null) {
            throw FileNotFoundException("Unknown keyboard config path")
        }
        val stagingDir = File(context.cacheDir, "appearance-uploads")
        if (!stagingDir.isDirectory && !stagingDir.mkdirs() && !stagingDir.isDirectory) {
            throw IOException("Could not create upload directory")
        }
        val upload = File.createTempFile("upload.", ".tmp", stagingDir)
        return try {
            ParcelFileDescriptor.open(upload, ParcelFileDescriptor.MODE_WRITE_ONLY, closeHandler) { error ->
                try {
                    if (error == null && upload.length() <= MaxUploadBytes) {
                        val store = KeyboardLookStore.forUser(context)
                        val previous = store.read().look
                        if (store.apply(upload.readBytes()) && store.read().look != previous) {
                            context.contentResolver.notifyChange(KeyboardLookStore.configUri(context), null)
                        }
                    }
                } catch (_: IOException) {
                    Log.w(Tag, "Could not persist keyboard appearance")
                } finally {
                    upload.delete()
                }
            }
        } catch (e: IOException) {
            upload.delete()
            throw e
        }
    }

    private companion object {
        const val MaxUploadBytes = 1024L * 1024L
        const val Tag = "AndashiKeyboard"
    }
}

class KeyboardConfigStateProvider : KeyboardConfigProvider() {
    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): MatrixCursor {
        val state = KeyboardLookStore.forUser(shellContext()).read()
        val value = when (uri.path) {
            "/config" -> state.config()
            "/diagnostics" -> state.diagnostics()
            else -> throw IllegalArgumentException("Unknown keyboard state path")
        }
        return MatrixCursor(arrayOf("json"), 1).apply { addRow(arrayOf(value.toString())) }
    }
}
