package com.example.bridge

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.webkit.JavascriptInterface
import androidx.core.content.ContextCompat
import com.example.model.ContactInfo
import com.example.model.ContactQueryResult
import com.example.model.ToolExecutionResult
import java.util.Locale

class AppActionController(private val context: Context) {

    /**
     * Opens WhatsApp or fallback web URL.
     */
    fun openWhatsApp(targetNumber: String? = null, message: String? = null): ToolExecutionResult {
        return try {
            val pm = context.packageManager
            val whatsappIntent = pm.getLaunchIntentForPackage("com.whatsapp")
            
            if (whatsappIntent != null && targetNumber.isNullOrBlank()) {
                whatsappIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(whatsappIntent)
                ToolExecutionResult(
                    toolName = "openWhatsApp",
                    summary = "WhatsApp application opened successfully.",
                    isSuccess = true
                )
            } else if (!targetNumber.isNullOrBlank()) {
                val cleanNumber = targetNumber.replace(Regex("[^0-9+]"), "")
                val uri = Uri.parse("https://api.whatsapp.com/send?phone=$cleanNumber" + 
                    if (!message.isNullOrBlank()) "&text=${Uri.encode(message)}" else "")
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    setPackage("com.whatsapp")
                }
                if (intent.resolveActivity(pm) != null) {
                    context.startActivity(intent)
                    ToolExecutionResult(
                        toolName = "openWhatsApp",
                        summary = "Opened WhatsApp chat with $cleanNumber.",
                        isSuccess = true
                    )
                } else {
                    val browserIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(browserIntent)
                    ToolExecutionResult(
                        toolName = "openWhatsApp",
                        summary = "Opened WhatsApp web interface for $cleanNumber.",
                        isSuccess = true
                    )
                }
            } else {
                // Fallback to Play Store or Web
                val webUri = Uri.parse("https://web.whatsapp.com")
                val fallbackIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallbackIntent)
                ToolExecutionResult(
                    toolName = "openWhatsApp",
                    summary = "WhatsApp app is not installed, opened WhatsApp web fallback.",
                    isSuccess = true
                )
            }
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = "openWhatsApp",
                summary = "Failed to open WhatsApp: ${e.localizedMessage}",
                isSuccess = false,
                details = e.message
            )
        }
    }

    /**
     * Opens an app by name or launches suitable intent.
     */
    fun openApp(appName: String): ToolExecutionResult {
        val normalized = appName.trim().lowercase(Locale.ROOT)
        return try {
            when {
                normalized.contains("whatsapp") -> openWhatsApp()
                normalized.contains("setting") -> openSettings()
                normalized.contains("youtube") -> openSpecificApp("com.google.android.youtube", "https://youtube.com", "YouTube")
                normalized.contains("instagram") -> openSpecificApp("com.instagram.android", "https://instagram.com", "Instagram")
                normalized.contains("chrome") || normalized.contains("browser") -> openBrowser("https://google.com")
                normalized.contains("camera") -> openCamera()
                normalized.contains("map") -> openMaps()
                normalized.contains("spotify") || normalized.contains("music") -> openSpecificApp("com.spotify.music", "https://open.spotify.com", "Spotify")
                normalized.contains("calculator") -> openCalculator()
                normalized.contains("clock") || normalized.contains("alarm") -> openClock()
                normalized.contains("gmail") || normalized.contains("mail") -> openSpecificApp("com.google.android.gm", "https://mail.google.com", "Gmail")
                normalized.contains("play store") || normalized.contains("playstore") -> openSpecificApp("com.android.vending", "https://play.google.com", "Google Play Store")
                else -> searchAndLaunchApp(appName)
            }
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = "openApp",
                summary = "Could not open $appName: ${e.localizedMessage}",
                isSuccess = false,
                details = e.message
            )
        }
    }

    private fun openSpecificApp(packageName: String, webFallback: String, appDisplayName: String): ToolExecutionResult {
        val pm = context.packageManager
        val launchIntent = pm.getLaunchIntentForPackage(packageName)
        return if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            ToolExecutionResult(
                toolName = "openApp",
                summary = "$appDisplayName launched successfully.",
                isSuccess = true
            )
        } else {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webFallback)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(webIntent)
            ToolExecutionResult(
                toolName = "openApp",
                summary = "$appDisplayName is not installed locally; opened $appDisplayName web page.",
                isSuccess = true
            )
        }
    }

    private fun openCamera(): ToolExecutionResult {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            ToolExecutionResult(toolName = "openApp", summary = "Opened Camera.", isSuccess = true)
        } else {
            ToolExecutionResult(toolName = "openApp", summary = "No camera application found.", isSuccess = false)
        }
    }

    private fun openMaps(): ToolExecutionResult {
        val uri = Uri.parse("geo:0,0?q=")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            ToolExecutionResult(toolName = "openApp", summary = "Opened Maps.", isSuccess = true)
        } else {
            openBrowser("https://maps.google.com")
        }
    }

    private fun openCalculator(): ToolExecutionResult {
        val intent = Intent().apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_APP_CALCULATOR)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            ToolExecutionResult(toolName = "openApp", summary = "Opened Calculator.", isSuccess = true)
        } else {
            searchAndLaunchApp("Calculator")
        }
    }

    private fun openClock(): ToolExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            ToolExecutionResult(toolName = "openApp", summary = "Opened Clock / Alarms.", isSuccess = true)
        } else {
            searchAndLaunchApp("Clock")
        }
    }

    private fun openBrowser(url: String): ToolExecutionResult {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ToolExecutionResult(toolName = "openUrl", summary = "Opened browser at $url", isSuccess = true)
    }

    private fun searchAndLaunchApp(query: String): ToolExecutionResult {
        val pm = context.packageManager
        val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val queryLower = query.lowercase(Locale.ROOT).trim()

        var bestMatchPkg: String? = null
        var bestMatchLabel: String? = null

        for (appInfo in installedApps) {
            val label = pm.getApplicationLabel(appInfo).toString()
            val labelLower = label.lowercase(Locale.ROOT)
            if (labelLower == queryLower) {
                bestMatchPkg = appInfo.packageName
                bestMatchLabel = label
                break
            } else if (labelLower.contains(queryLower) || queryLower.contains(labelLower)) {
                bestMatchPkg = appInfo.packageName
                bestMatchLabel = label
            }
        }

        return if (bestMatchPkg != null) {
            val launchIntent = pm.getLaunchIntentForPackage(bestMatchPkg)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                ToolExecutionResult(
                    toolName = "openApp",
                    summary = "Opened application '$bestMatchLabel'.",
                    isSuccess = true
                )
            } else {
                ToolExecutionResult(
                    toolName = "openApp",
                    summary = "Application '$bestMatchLabel' does not have a launchable UI.",
                    isSuccess = false
                )
            }
        } else {
            ToolExecutionResult(
                toolName = "openApp",
                summary = "Application '$query' was not found installed on this device.",
                isSuccess = false
            )
        }
    }

    /**
     * Opens Settings page.
     */
    fun openSettings(): ToolExecutionResult {
        return try {
            val intent = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolExecutionResult(
                toolName = "openSettings",
                summary = "Device Settings opened.",
                isSuccess = true
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = "openSettings",
                summary = "Failed to open settings: ${e.localizedMessage}",
                isSuccess = false
            )
        }
    }

    /**
     * Opens a web URL.
     */
    fun openUrl(url: String): ToolExecutionResult {
        return try {
            val formatted = if (!url.startsWith("http://") && !url.startsWith("https://")) {
                "https://$url"
            } else {
                url
            }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(formatted)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolExecutionResult(
                toolName = "openUrl",
                summary = "Opened webpage: $formatted",
                isSuccess = true
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = "openUrl",
                summary = "Failed to open URL $url: ${e.localizedMessage}",
                isSuccess = false
            )
        }
    }

    /**
     * Initiates phone call directly or dials number in phone dialer.
     */
    fun makeCall(phoneNumber: String): ToolExecutionResult {
        val cleanNumber = phoneNumber.replace(Regex("[^0-9+]"), "")
        if (cleanNumber.isBlank()) {
            return ToolExecutionResult(
                toolName = "makeCall",
                summary = "Cannot place call: Invalid phone number '$phoneNumber'.",
                isSuccess = false
            )
        }

        return try {
            val hasCallPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CALL_PHONE
            ) == PackageManager.PERMISSION_GRANTED

            val intent = if (hasCallPermission) {
                Intent(Intent.ACTION_CALL, Uri.parse("tel:$cleanNumber")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleanNumber")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
            ToolExecutionResult(
                toolName = "makeCall",
                summary = if (hasCallPermission) "Calling $cleanNumber directly." else "Dialer opened for $cleanNumber.",
                isSuccess = true
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = "makeCall",
                summary = "Failed to dial $cleanNumber: ${e.localizedMessage}",
                isSuccess = false,
                details = e.message
            )
        }
    }

    /**
     * Searches contacts for the given name and initiates a call or returns options.
     */
    fun callContact(contactName: String): ContactQueryResult {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            return ContactQueryResult.PermissionDenied(
                "Contacts permission is required to search contacts. Please grant Contacts permission in the app."
            )
        }

        val matches = queryContacts(contactName)

        return when {
            matches.isEmpty() -> {
                ContactQueryResult.NoMatch(contactName)
            }
            matches.size == 1 -> {
                val single = matches.first()
                makeCall(single.phoneNumber)
                ContactQueryResult.SingleMatch(single, actionTriggered = true)
            }
            else -> {
                ContactQueryResult.MultipleMatches(matches)
            }
        }
    }

    /**
     * Query device contacts database for matches.
     */
    fun queryContacts(nameQuery: String): List<ContactInfo> {
        val resultList = mutableListOf<ContactInfo>()
        val queryLower = nameQuery.trim().lowercase(Locale.ROOT)
        
        // Expand common Indian & English familial aliases
        val expandedNames = when (queryLower) {
            "mom", "mummy", "mother", "maa", "ammi", "mataji" -> listOf("mom", "mummy", "mother", "maa", "ammi", "mataji")
            "dad", "papa", "father", "pitaji", "abbu" -> listOf("dad", "papa", "father", "pitaji", "abbu")
            "bro", "brother", "bhai", "bhaiya" -> listOf("bro", "brother", "bhai", "bhaiya")
            "sis", "sister", "didi", "behen" -> listOf("sis", "sister", "didi", "behen")
            else -> listOf(queryLower)
        }

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE
        )

        try {
            val cursor = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
            )

            cursor?.use {
                val idIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)

                while (it.moveToNext()) {
                    val id = if (idIdx >= 0) it.getString(idIdx) ?: "" else ""
                    val name = if (nameIdx >= 0) it.getString(nameIdx) ?: "" else ""
                    val number = if (numIdx >= 0) it.getString(numIdx) ?: "" else ""
                    val typeVal = if (typeIdx >= 0) it.getInt(typeIdx) else ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    
                    val typeLabel = when (typeVal) {
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> "Mobile"
                        ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> "Home"
                        ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> "Work"
                        else -> "Other"
                    }

                    val nameLower = name.lowercase(Locale.ROOT)
                    val isMatch = expandedNames.any { alias ->
                        nameLower.contains(alias) || alias.contains(nameLower)
                    }

                    if (isMatch && number.isNotBlank()) {
                        // Avoid duplicates of exact same name + number
                        if (resultList.none { existing -> existing.name == name && existing.phoneNumber == number }) {
                            resultList.add(ContactInfo(id = id, name = name, phoneNumber = number, type = typeLabel))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return resultList
    }

    /**
     * Web-to-Native JavaScript Bridge interface for WebView or Capacitor environments.
     */
    inner class JavaScriptBridge {
        @JavascriptInterface
        fun openApp(appName: String): String {
            val res = this@AppActionController.openApp(appName)
            return res.summary
        }

        @JavascriptInterface
        fun makeCall(phoneNumber: String): String {
            val res = this@AppActionController.makeCall(phoneNumber)
            return res.summary
        }

        @JavascriptInterface
        fun callContact(contactName: String): String {
            return when (val query = this@AppActionController.callContact(contactName)) {
                is ContactQueryResult.SingleMatch -> "Calling ${query.contact.name} (${query.contact.phoneNumber})"
                is ContactQueryResult.MultipleMatches -> "Multiple contacts found: ${query.contacts.joinToString { it.name }}"
                is ContactQueryResult.NoMatch -> "No contact named ${query.searchName} found."
                is ContactQueryResult.PermissionDenied -> query.reason
                is ContactQueryResult.Error -> query.message
            }
        }

        @JavascriptInterface
        fun openWhatsApp(): String {
            val res = this@AppActionController.openWhatsApp()
            return res.summary
        }

        @JavascriptInterface
        fun openUrl(url: String): String {
            val res = this@AppActionController.openUrl(url)
            return res.summary
        }

        @JavascriptInterface
        fun isNativeBridgeAvailable(): Boolean = true
    }
}
