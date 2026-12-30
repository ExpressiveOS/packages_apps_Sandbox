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

import android.app.AxSandboxManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader

data class BackupImportResult(
    val succeeded: Int,
    val failed: Int,
    val skipped: Int,
) {
    val isSuccess: Boolean
        get() = failed == 0 || succeeded > 0
}

class BackupManager(private val context: Context) {
    private val TAG = "BackupManager"
    private val VERSION = 1

    private val sandboxManager = context.getSystemService(AxSandboxManager::class.java)

    companion object {
        val SPOOF_KEYS = listOf(
            "adb_enabled",
            "development_settings_enabled",
            "adb_wifi_enabled",
            "package_verifier_user_consent",
            "verify_apps_over_usb",
            "accessibility_enabled",
            "enabled_accessibility_services",
            "accessibility_display_inversion_enabled"
        )
    }

    private fun resolveActiveUserIds(): List<Int> {
        val myUserId = UserHandle.myUserId()
        return try {
            val userManager = context.getSystemService(UserManager::class.java)
            val profiles = userManager?.userProfiles?.map { it.identifier }?.distinct().orEmpty()
            if (profiles.isNotEmpty()) profiles else listOf(myUserId)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enumerate user profiles; falling back to user $myUserId", e)
            listOf(myUserId)
        }
    }

    private fun isPackageInstalledForUser(pm: PackageManager, packageName: String, userId: Int): Boolean {
        return try {
            pm.getPackageInfoAsUser(packageName, 0, userId)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        } catch (e: SecurityException) {
            if (userId == UserHandle.myUserId()) {
                try {
                    pm.getPackageInfo(packageName, 0)
                    true
                } catch (_: Exception) {
                    false
                }
            } else {
                Log.w(TAG, "No permission to inspect $packageName for user $userId", e)
                false
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed checking package $packageName for user $userId", e)
            false
        }
    }

    suspend fun exportConfig(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        if (sandboxManager == null) return@withContext false

        try {
            val root = JSONObject()
            root.put("version", VERSION)
            root.put("timestamp", System.currentTimeMillis())

            val appsArray = JSONArray()
            val userIds = resolveActiveUserIds()
            for (userId in userIds) {
                val lockablePackages = sandboxManager.getLockablePackages(userId) ?: emptyList()
                val hiddenPackages = sandboxManager.getHiddenPackages(userId) ?: emptyList()
                val allPackages = (lockablePackages + hiddenPackages).toSet()

                for (packageName in allPackages) {
                    val appObj = JSONObject()
                    appObj.put("packageName", packageName)
                    appObj.put("userId", userId)

                    val isLocked = try {
                        sandboxManager.getAppLockState(packageName, userId).hasAppLock()
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed reading lock state for $packageName (u$userId)", e)
                        false
                    }
                    val isHidden = try {
                        sandboxManager.isPackageHidden(packageName, userId)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed reading hidden state for $packageName (u$userId)", e)
                        false
                    }
                    val isSandboxed = try {
                        sandboxManager.isPackageSandboxed(packageName, userId)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed reading sandbox state for $packageName (u$userId)", e)
                        false
                    }
                    val isDetached = try {
                        sandboxManager.isPackageDetached(packageName, userId)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed reading detach state for $packageName (u$userId)", e)
                        false
                    }

                    appObj.put("isLocked", isLocked)
                    appObj.put("isHidden", isHidden)
                    appObj.put("isSandboxed", isSandboxed)
                    appObj.put("isDetached", isDetached)

                    if (isSandboxed) {
                        val gids = sandboxManager.getRestrictedGids(packageName, userId)
                        if (gids != null && gids.isNotEmpty()) {
                            val gidsArray = JSONArray()
                            gids.forEach { gidsArray.put(it) }
                            appObj.put("restrictedGids", gidsArray)
                        }

                        val isolation = sandboxManager.isSandboxDataIsolationEnabled(packageName, userId)
                        appObj.put("dataIsolation", isolation)

                        val spoofObj = JSONObject()
                        for (key in SPOOF_KEYS) {
                            if (sandboxManager.isSpoofSettingEnabled(packageName, key, userId)) {
                                spoofObj.put(key, true)
                            }
                        }
                        if (spoofObj.length() > 0) {
                            appObj.put("spoofSettings", spoofObj)
                        }
                    }
                    appsArray.put(appObj)
                }
            }

            root.put("apps", appsArray)

            context.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(root.toString(2).toByteArray())
            } ?: return@withContext false

            true
        } catch (e: Exception) {
            Log.e(TAG, "Error exporting config", e)
            false
        }
    }

    suspend fun importConfig(uri: Uri): Boolean {
        val result = importConfigDetailed(uri) ?: return false
        return result.isSuccess
    }

    suspend fun importConfigDetailed(uri: Uri): BackupImportResult? = withContext(Dispatchers.IO) {
        if (sandboxManager == null) return@withContext null

        try {
            val content = StringBuilder()
            context.contentResolver.openInputStream(uri)?.use { isStream ->
                BufferedReader(InputStreamReader(isStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        content.append(line)
                    }
                }
            } ?: return@withContext null

            val root = JSONObject(content.toString())
            val appsArray = root.optJSONArray("apps") ?: return@withContext null

            val pm = context.packageManager
            val validUsers = resolveActiveUserIds().toSet()
            var succeeded = 0
            var failed = 0
            var skipped = 0

            for (i in 0 until appsArray.length()) {
                try {
                    val appObj = appsArray.getJSONObject(i)
                    val packageName = appObj.getString("packageName")
                    val userId = appObj.optInt("userId", UserHandle.myUserId())

                    if (!validUsers.contains(userId) || !isPackageInstalledForUser(pm, packageName, userId)) {
                        Log.w(TAG, "Skipping config for uninstalled/unavailable package: $packageName (u$userId)")
                        skipped++
                        continue
                    }

                    val isLocked = appObj.optBoolean("isLocked", false)
                    val isHidden = appObj.optBoolean("isHidden", false)
                    val isSandboxed = appObj.optBoolean("isSandboxed", false)
                    val isDetached = appObj.optBoolean("isDetached", false)

                    if (isLocked) {
                        sandboxManager.addLockedApp(packageName, userId)
                    } else {
                        sandboxManager.removeLockedApp(packageName, userId)
                    }

                    sandboxManager.setPackageHidden(packageName, isHidden, userId)
                    sandboxManager.setPackageDetached(packageName, isDetached, userId)

                    if (isSandboxed) {
                        sandboxManager.addSandboxedPackage(packageName, userId)

                        val gidsArray = appObj.optJSONArray("restrictedGids")
                        if (gidsArray != null) {
                            val gids = IntArray(gidsArray.length())
                            for (j in 0 until gidsArray.length()) {
                                gids[j] = gidsArray.getInt(j)
                            }
                            sandboxManager.setRestrictedGids(packageName, gids, userId)
                        } else {
                            sandboxManager.setRestrictedGids(packageName, intArrayOf(), userId)
                        }

                        val isolation = appObj.optBoolean("dataIsolation", false)
                        sandboxManager.setSandboxDataIsolationEnabled(packageName, isolation, userId)

                        val spoofObj = appObj.optJSONObject("spoofSettings")
                        for (key in SPOOF_KEYS) {
                            val enabled = spoofObj?.optBoolean(key, false) ?: false
                            sandboxManager.setSpoofSettingEnabled(packageName, key, enabled, userId)
                        }
                    } else {
                        sandboxManager.removeSandboxedPackage(packageName, userId)
                    }
                    succeeded++
                } catch (e: Throwable) {
                    Log.e(TAG, "Error importing config for an app entry", e)
                    failed++
                }
            }

            if (appsArray.length() > 0 && succeeded == 0 && skipped == appsArray.length()) {
                Log.w(TAG, "No matching installed packages found during import ($skipped skipped)")
            }
            BackupImportResult(succeeded = succeeded, failed = failed, skipped = skipped)
        } catch (e: Exception) {
            Log.e(TAG, "Error importing config", e)
            null
        }
    }
}
