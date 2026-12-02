/*
 * Copyright (C) 2025-2026 AxionOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.axion.sandbox.io

import android.content.ClipDescription
import android.content.ContentProvider
import android.content.ContentValues
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.storage.StorageManager
import android.provider.BaseColumns
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.util.Log
import java.io.IOException
import java.util.concurrent.Executors

class VaultFileProvider : ContentProvider() {
    private val ioThread: HandlerThread by lazy {
        HandlerThread("VaultFileProviderIo").apply { start() }
    }
    private val ioHandler: Handler by lazy { Handler(ioThread.looper) }
    private val pipeExecutor by lazy {
        Executors.newCachedThreadPool { runnable ->
            Thread(runnable, "VaultPipeIo").apply { isDaemon = true }
        }
    }

    private fun caller(): String = try {
        "${getCallingPackage() ?: "unknown"}/${Binder.getCallingUid()}"
    } catch (e: SecurityException) {
        "invalid/${Binder.getCallingUid()}"
    }

    private fun getVaultManager(): FileVaultManager? =
        context?.let { FileVaultManager.getInstance(it) }

    override fun onCreate(): Boolean {
        context?.let {
            if (!VaultAccessController.isUnlocked()) FileVaultManager.clearDecryptedCache(it)
        }
        return true
    }

    override fun shutdown() {
        try {
            ioThread.quitSafely()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to quit ioThread", e)
        }
        super.shutdown()
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val fileId = uri.lastPathSegment ?: return null
        if (mode != "r" || !VaultAccessController.isUnlockedForFile(fileId)) {
            Log.w(TAG, "openFile denied caller=${caller()} uri=$uri mode=$mode")
            return null
        }

        val ctx = context ?: return null
        val vaultManager = getVaultManager() ?: return null
        val vaultFile = vaultManager.getFileById(fileId) ?: run {
            Log.w(TAG, "openFile missing id=$fileId caller=${caller()} uri=$uri")
            return null
        }
        Log.i(TAG, "openFile caller=${caller()} id=$fileId mode=$mode mime=${vaultFile.mimeType} size=${vaultFile.size}")

        val storageManager = ctx.getSystemService(StorageManager::class.java)
        if (storageManager != null) {
            try {
                return storageManager.openProxyFileDescriptor(
                    ParcelFileDescriptor.MODE_READ_ONLY,
                    VaultProxyFileDescriptorCallback(vaultManager, vaultFile),
                    ioHandler,
                )
            } catch (e: IOException) {
                Log.w(TAG, "openProxyFileDescriptor failed for id=$fileId; falling back to pipe", e)
            }
        }

        return openViaPipe(vaultManager, vaultFile)
    }

    private fun openViaPipe(
        vaultManager: FileVaultManager,
        vaultFile: VaultFile,
    ): ParcelFileDescriptor? {
        return try {
            val pipe = ParcelFileDescriptor.createPipe()
            val readEnd = pipe[0]
            val writeEnd = pipe[1]
            pipeExecutor.execute {
                try {
                    ParcelFileDescriptor.AutoCloseOutputStream(writeEnd).use { output ->
                        if (VaultAccessController.isUnlockedForFile(vaultFile.id)) {
                            vaultManager.decryptToOutput(vaultFile, output)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Pipe decrypt failed id=${vaultFile.id}", e)
                    try {
                        writeEnd.close()
                    } catch (_: Exception) {
                    }
                }
            }
            readEnd
        } catch (e: IOException) {
            Log.e(TAG, "openViaPipe failed id=${vaultFile.id}", e)
            null
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        val fileId = uri.lastPathSegment ?: return null
        val descriptor = openFile(uri, mode) ?: return null
        val length = descriptor.statSize.takeIf { it >= 0 }
            ?: getVaultManager()?.getFileById(fileId)?.size
            ?: AssetFileDescriptor.UNKNOWN_LENGTH
        Log.i(TAG, "openAssetFile caller=${caller()} uri=$uri mode=$mode length=$length")
        return AssetFileDescriptor(
            descriptor,
            0,
            if (length >= 0) length else AssetFileDescriptor.UNKNOWN_LENGTH
        )
    }

    override fun openTypedAssetFile(uri: Uri, mimeTypeFilter: String, opts: Bundle?): AssetFileDescriptor? {
        val type = getType(uri) ?: return null
        val matches = ClipDescription.compareMimeTypes(type, mimeTypeFilter)
        Log.i(TAG, "openTypedAssetFile caller=${caller()} uri=$uri filter=$mimeTypeFilter type=$type matches=$matches")
        if (!matches) return null
        return openAssetFile(uri, "r")
    }

    override fun getStreamTypes(uri: Uri, mimeTypeFilter: String): Array<String>? {
        val type = getType(uri) ?: return null
        val matches = ClipDescription.compareMimeTypes(type, mimeTypeFilter)
        Log.i(TAG, "getStreamTypes caller=${caller()} uri=$uri filter=$mimeTypeFilter type=$type matches=$matches")
        return if (matches) arrayOf(type) else null
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?
    ): Cursor? {
        val fileId = uri.lastPathSegment ?: return null
        if (!VaultAccessController.isUnlockedForFile(fileId)) {
            Log.w(TAG, "query denied locked caller=${caller()} uri=$uri projection=${projection?.contentToString()}")
            return null
        }

        val vaultManager = getVaultManager() ?: return null
        val vaultFile = vaultManager.getFileById(fileId) ?: run {
            Log.w(TAG, "query missing id=$fileId caller=${caller()} uri=$uri projection=${projection?.contentToString()}")
            return null
        }

        val columnNames = projection ?: arrayOf(
            BaseColumns._ID, OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_MODIFIED
        )

        val cursor = MatrixCursor(columnNames, 1)
        val row = cursor.newRow()
        Log.i(TAG, "query caller=${caller()} id=$fileId projection=${columnNames.contentToString()} mime=${vaultFile.mimeType} size=${vaultFile.size}")

        for (column in columnNames) {
            when (column) {
                BaseColumns._ID -> row.add(1)
                OpenableColumns.DISPLAY_NAME, MediaStore.MediaColumns.DISPLAY_NAME -> row.add(vaultFile.name)
                OpenableColumns.SIZE, MediaStore.MediaColumns.SIZE -> row.add(vaultFile.size)
                MediaStore.MediaColumns.MIME_TYPE -> row.add(vaultFile.mimeType)
                MediaStore.MediaColumns.DATE_MODIFIED -> row.add(System.currentTimeMillis() / 1000)
                else -> row.add(null)
            }
        }
        return cursor
    }

    override fun getType(uri: Uri): String? {
        val fileId = uri.lastPathSegment ?: return null
        if (!VaultAccessController.isUnlockedForFile(fileId)) {
            Log.w(TAG, "getType denied locked caller=${caller()} uri=$uri")
            return null
        }

        val type = getVaultManager()?.getFileById(fileId)?.mimeType
        Log.i(TAG, "getType caller=${caller()} id=$fileId type=$type uri=$uri")
        return type
    }

    private class VaultProxyFileDescriptorCallback(
        private val vaultManager: FileVaultManager,
        private val vaultFile: VaultFile,
    ) : ProxyFileDescriptorCallback() {
        private var decryptedPfd: ParcelFileDescriptor? = null
        private var decryptedSize: Long = vaultFile.size
        private var released = false

        @Synchronized
        private fun ensureDecrypted(): ParcelFileDescriptor {
            if (released) {
                throw ErrnoException("ensureDecrypted", OsConstants.EBADF)
            }
            decryptedPfd?.let { return it }
            if (!VaultAccessController.isUnlockedForFile(vaultFile.id)) {
                throw ErrnoException("ensureDecrypted", OsConstants.EACCES)
            }
            val pfd = vaultManager.openDecryptedFile(vaultFile)
                ?: throw ErrnoException("ensureDecrypted", OsConstants.EIO)
            val statSize = pfd.statSize
            if (statSize >= 0) {
                decryptedSize = statSize
            }
            decryptedPfd = pfd
            return pfd
        }

        override fun onGetSize(): Long = decryptedSize

        override fun onRead(offset: Long, size: Int, data: ByteArray): Int {
            if (offset < 0 || size < 0) {
                throw ErrnoException("onRead", OsConstants.EINVAL)
            }
            if (size == 0) return 0
            val pfd = ensureDecrypted()
            if (offset >= decryptedSize) return 0
            val toRead = minOf(size.toLong(), decryptedSize - offset).toInt()
            var totalRead = 0
            while (totalRead < toRead) {
                val n = Os.pread(
                    pfd.fileDescriptor,
                    data,
                    totalRead,
                    toRead - totalRead,
                    offset + totalRead,
                )
                if (n <= 0) break
                totalRead += n
            }
            return totalRead
        }

        @Synchronized
        override fun onRelease() {
            released = true
            try {
                decryptedPfd?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to close decrypted fd for id=${vaultFile.id}", e)
            } finally {
                decryptedPfd = null
            }
        }
    }

    private companion object {
        private const val TAG = "VaultFileProvider"
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int = 0
}
