package com.example.data

import android.Manifest
import android.content.ContentProviderOperation
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.i18n.AppLanguage
import com.example.i18n.AppLanguageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class GoogleAccountInfo(
    val name: String,
    val type: String = GOOGLE_ACCOUNT_TYPE,
) {
    companion object {
        const val GOOGLE_ACCOUNT_TYPE = "com.google"
    }
}

data class ContactSaveTarget(
    val id: String,
    val label: String,
    val accountName: String?,
    val accountType: String?,
    val isGoogle: Boolean = false,
    val isSim: Boolean = false,
) {
    companion object {
        const val DEVICE_TARGET_ID = "device_local"

        fun device(): ContactSaveTarget = ContactSaveTarget(
            id = DEVICE_TARGET_ID,
            label = "Dispositivo",
            accountName = null,
            accountType = null,
            isGoogle = false,
            isSim = false,
        )

        fun google(accountName: String): ContactSaveTarget = ContactSaveTarget(
            id = "${GoogleAccountInfo.GOOGLE_ACCOUNT_TYPE}|$accountName",
            label = "Google · $accountName",
            accountName = accountName,
            accountType = GoogleAccountInfo.GOOGLE_ACCOUNT_TYPE,
            isGoogle = true,
            isSim = false,
        )
    }
}

sealed interface SaveContactResult {
    data class SavedToGoogle(val accountName: String) : SaveContactResult
    data class SavedToAccount(val accountLabel: String) : SaveContactResult
    data object SavedToDevice : SaveContactResult
    data object NeedsSystemInsertFallback : SaveContactResult
    data object PermissionDenied : SaveContactResult
    data object Failed : SaveContactResult
}

data class StructuredContactDetails(
    val contactId: Long,
    val rawContactId: Long,
    val firstName: String,
    val lastName: String,
    val phoneNumber: String,
    val nameDataId: Long?,
    val phoneDataId: Long?,
    val isStarred: Boolean = false,
)

sealed interface UpdateContactResult {
    data object Updated : UpdateContactResult
    data object PermissionDenied : UpdateContactResult
    data object Failed : UpdateContactResult
}

sealed interface DeleteContactResult {
    data object Deleted : DeleteContactResult
    data object PermissionDenied : DeleteContactResult
    data object Failed : DeleteContactResult
}

sealed interface DeleteContactsResult {
    data class Deleted(val count: Int) : DeleteContactsResult
    data object PermissionDenied : DeleteContactsResult
    data object Failed : DeleteContactsResult
}

sealed interface DeleteRecentsResult {
    data class Deleted(val count: Int) : DeleteRecentsResult
    data object PermissionDenied : DeleteRecentsResult
    data object Failed : DeleteRecentsResult
}

class ContactsRepository(private val context: Context) {

    private val favoritePrefs by lazy {
        context.getSharedPreferences(FAVORITES_PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun loadFavoriteOrder(): List<String> {
        return try {
            val raw = favoritePrefs.getString(KEY_FAVORITE_ORDER, null).orEmpty()
            if (raw.isBlank()) emptyList() else raw.split('\n').filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveFavoriteOrder(orderKeys: List<String>) {
        try {
            val encoded = orderKeys.filter { it.isNotBlank() }.joinToString("\n")
            favoritePrefs.edit().putString(KEY_FAVORITE_ORDER, encoded).apply()
        } catch (_: Exception) {
            // Ignore preference storage errors
        }
    }

    fun loadSelectedLanguage(): AppLanguage {
        return AppLanguageManager.loadSelectedLanguage(context)
    }

    fun saveSelectedLanguage(language: AppLanguage) {
        AppLanguageManager.saveSelectedLanguage(context, language)
    }

    suspend fun loadContacts(): List<Contact> = withContext(Dispatchers.IO) {
        if (!PhoneCallHelper.hasContactsPermission(context)) {
            return@withContext emptyList()
        }

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.STARRED,
        )

        val sortOrder =
            "${ContactsContract.CommonDataKinds.Phone.STARRED} DESC, ${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC"
        val results = ArrayList<Contact>()
        val seenKeys = HashSet<String>()

        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
                val contactIdCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numberCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val starredCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)

                while (cursor.moveToNext()) {
                    val rawNumber = if (numberCol >= 0) cursor.getString(numberCol)?.trim().orEmpty() else ""
                    if (rawNumber.isBlank()) continue

                    val normalized = T9Matcher.normalizePhoneNumber(rawNumber)
                    if (normalized.isBlank()) continue

                    val contactId = if (contactIdCol >= 0) cursor.getLong(contactIdCol) else 0L
                    val dedupeKey = "$contactId|$normalized"
                    if (!seenKeys.add(dedupeKey)) continue

                    val rowId = if (idCol >= 0) cursor.getString(idCol).orEmpty() else dedupeKey
                    val rawName = if (nameCol >= 0) cursor.getString(nameCol)?.trim().orEmpty() else ""
                    val displayName = rawName.ifBlank { rawNumber }
                    val rawType = if (typeCol >= 0) cursor.getInt(typeCol) else ContactsContract.CommonDataKinds.Phone.TYPE_OTHER
                    val isStarred = if (starredCol >= 0) cursor.getInt(starredCol) != 0 else false

                    val phoneType = when (rawType) {
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> PhoneType.MOBILE
                        ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> PhoneType.HOME
                        ContactsContract.CommonDataKinds.Phone.TYPE_WORK,
                        ContactsContract.CommonDataKinds.Phone.TYPE_WORK_MOBILE -> PhoneType.WORK
                        else -> PhoneType.OTHER
                    }

                    results.add(
                        Contact(
                            id = rowId,
                            contactId = contactId,
                            displayName = displayName,
                            phoneNumber = rawNumber,
                            normalizedNumber = normalized,
                            phoneType = phoneType,
                            initials = T9Matcher.computeInitials(displayName),
                            isStarred = isStarred,
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }

        results
    }

    /**
     * Detects the user's primary Google Contacts account from existing RawContacts
     * (requires only READ_CONTACTS, no GET_ACCOUNTS permission needed).
     */
    suspend fun findDefaultGoogleAccount(): GoogleAccountInfo? = withContext(Dispatchers.IO) {
        if (!PhoneCallHelper.hasContactsPermission(context)) return@withContext null

        val counts = HashMap<String, Int>()
        try {
            context.contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.RawContacts.ACCOUNT_NAME,
                    ContactsContract.RawContacts.ACCOUNT_TYPE,
                ),
                "${ContactsContract.RawContacts.ACCOUNT_TYPE} = ? AND ${ContactsContract.RawContacts.DELETED} = 0",
                arrayOf(GoogleAccountInfo.GOOGLE_ACCOUNT_TYPE),
                null,
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                while (cursor.moveToNext()) {
                    val accountName = if (nameCol >= 0) cursor.getString(nameCol)?.trim().orEmpty() else ""
                    if (accountName.isNotEmpty()) {
                        counts[accountName] = (counts[accountName] ?: 0) + 1
                    }
                }
            }
        } catch (_: SecurityException) {
            return@withContext null
        } catch (_: Exception) {
            return@withContext null
        }

        val bestAccount = counts.maxByOrNull { it.value }?.key
        bestAccount?.let { GoogleAccountInfo(name = it, type = GoogleAccountInfo.GOOGLE_ACCOUNT_TYPE) }
    }

    /**
     * Discovers writable contact storage destinations (Google accounts first, then SIM/other
     * contact accounts, plus Local Device). Requires only READ_CONTACTS.
     */
    suspend fun loadSaveTargets(): List<ContactSaveTarget> = withContext(Dispatchers.IO) {
        if (!PhoneCallHelper.hasContactsPermission(context)) {
            return@withContext listOf(ContactSaveTarget.device())
        }

        val counts = LinkedHashMap<Pair<String, String>, Int>()
        try {
            context.contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.RawContacts.ACCOUNT_NAME,
                    ContactsContract.RawContacts.ACCOUNT_TYPE,
                ),
                "${ContactsContract.RawContacts.DELETED} = 0",
                null,
                null,
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                val typeCol = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                while (cursor.moveToNext()) {
                    val accountName = if (nameCol >= 0) cursor.getString(nameCol)?.trim().orEmpty() else ""
                    val accountType = if (typeCol >= 0) cursor.getString(typeCol)?.trim().orEmpty() else ""
                    if (accountName.isEmpty() || accountType.isEmpty()) continue
                    if (isReadOnlyThirdPartyAccountType(accountType)) continue
                    val key = accountType to accountName
                    counts[key] = (counts[key] ?: 0) + 1
                }
            }
        } catch (_: SecurityException) {
            return@withContext listOf(ContactSaveTarget.device())
        } catch (_: Exception) {
            return@withContext listOf(ContactSaveTarget.device())
        }

        val googleTargets = counts.entries
            .filter { (key, _) -> key.first == GoogleAccountInfo.GOOGLE_ACCOUNT_TYPE }
            .sortedByDescending { it.value }
            .map { (key, _) -> ContactSaveTarget.google(key.second) }

        val otherTargets = counts.entries
            .filter { (key, _) ->
                key.first != GoogleAccountInfo.GOOGLE_ACCOUNT_TYPE &&
                    !isLocalDeviceAccountType(key.first)
            }
            .sortedByDescending { it.value }
            .map { (key, _) ->
                val typeLower = key.first.lowercase()
                val isSim = typeLower.contains("sim") || typeLower.contains("usim") || typeLower.contains("icc")
                val label = when {
                    isSim -> "SIM · ${key.second}"
                    else -> key.second
                }
                ContactSaveTarget(
                    id = "${key.first}|${key.second}",
                    label = label,
                    accountName = key.second,
                    accountType = key.first,
                    isGoogle = false,
                    isSim = isSim,
                )
            }

        buildList {
            addAll(googleTargets)
            addAll(otherTargets)
            add(ContactSaveTarget.device())
        }
    }

    /**
     * Inserts a new contact into the chosen [saveTarget] (defaults to the user's primary Google account).
     */
    suspend fun saveContactToGoogle(
        displayName: String,
        phoneNumber: String,
        firstName: String? = null,
        lastName: String? = null,
        isStarred: Boolean = false,
        saveTarget: ContactSaveTarget? = null,
    ): SaveContactResult =
        withContext(Dispatchers.IO) {
            if (!PhoneCallHelper.hasWriteContactsPermission(context)) {
                return@withContext SaveContactResult.PermissionDenied
            }

            val cleanFirst = firstName?.trim().orEmpty()
            val cleanLast = lastName?.trim().orEmpty()
            val cleanName = displayName.trim().ifEmpty {
                listOf(cleanFirst, cleanLast).filter { it.isNotEmpty() }.joinToString(" ")
            }
            val cleanNumber = phoneNumber.trim()
            if (cleanName.isEmpty() || cleanNumber.isEmpty()) {
                return@withContext SaveContactResult.Failed
            }

            val resolvedTarget = saveTarget ?: findDefaultGoogleAccount()?.let {
                ContactSaveTarget.google(it.name)
            } ?: ContactSaveTarget.device()

            val ops = ArrayList<ContentProviderOperation>()

            val rawContactBuilder = ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.STARRED, if (isStarred) 1 else 0)
            if (resolvedTarget.accountType != null && resolvedTarget.accountName != null) {
                rawContactBuilder
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, resolvedTarget.accountType)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, resolvedTarget.accountName)
            } else {
                rawContactBuilder
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
            }
            ops.add(rawContactBuilder.build())

            val nameOp = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
                )
                .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, cleanName)
            if (cleanFirst.isNotEmpty()) {
                nameOp.withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, cleanFirst)
            }
            if (cleanLast.isNotEmpty()) {
                nameOp.withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, cleanLast)
            }
            ops.add(nameOp.build())

            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
                    )
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, cleanNumber)
                    .withValue(
                        ContactsContract.CommonDataKinds.Phone.TYPE,
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
                    )
                    .build()
            )

            return@withContext try {
                context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
                when {
                    resolvedTarget.isGoogle && resolvedTarget.accountName != null ->
                        SaveContactResult.SavedToGoogle(resolvedTarget.accountName)
                    resolvedTarget.accountType != null ->
                        SaveContactResult.SavedToAccount(resolvedTarget.label)
                    else ->
                        SaveContactResult.SavedToDevice
                }
            } catch (_: SecurityException) {
                SaveContactResult.PermissionDenied
            } catch (_: Exception) {
                SaveContactResult.Failed
            }
        }

    private fun isReadOnlyThirdPartyAccountType(accountType: String): Boolean {
        val lower = accountType.lowercase()
        return lower.contains("whatsapp") ||
            lower.contains("telegram") ||
            lower.contains("viber") ||
            lower.contains("facebook") ||
            lower.contains("messenger") ||
            lower.contains("instagram") ||
            lower.contains("snapchat") ||
            lower.contains("skype") ||
            lower.contains("discord") ||
            lower.contains("linkedin") ||
            lower.contains("tachyon") ||
            lower.contains("duo") ||
            lower.contains("signal") ||
            lower.contains("thoughtcrime") ||
            lower.contains("wechat") ||
            lower.contains("tencent")
    }

    private fun isLocalDeviceAccountType(accountType: String): Boolean {
        val lower = accountType.lowercase()
        return lower == "local" ||
            lower == "device" ||
            lower.contains("localphone") ||
            lower.contains("local_phone") ||
            lower.contains("vnd.sec.contact.phone")
    }

    /**
     * Loads structured first name, last name, and phone row IDs for editing an existing contact.
     */
    suspend fun loadContactDetails(contact: Contact): StructuredContactDetails = withContext(Dispatchers.IO) {
        val fallbackSplit = splitDisplayName(contact.displayName)
        if (!PhoneCallHelper.hasContactsPermission(context) || contact.contactId <= 0L) {
            return@withContext StructuredContactDetails(
                contactId = contact.contactId,
                rawContactId = -1L,
                firstName = if (contact.contactId > 0L) fallbackSplit.first else "",
                lastName = if (contact.contactId > 0L) fallbackSplit.second else "",
                phoneNumber = contact.phoneNumber,
                nameDataId = null,
                phoneDataId = null,
                isStarred = contact.isStarred,
            )
        }

        var rawContactId = -1L
        var nameDataId: Long? = null
        var givenName = ""
        var familyName = ""
        var phoneDataId: Long? = null
        var phoneNumber = contact.phoneNumber
        var isStarred = contact.isStarred
        val targetPhoneRowId = contact.id.toLongOrNull()

        try {
            val projection = arrayOf(
                ContactsContract.Data._ID,
                ContactsContract.Data.RAW_CONTACT_ID,
                ContactsContract.Data.MIMETYPE,
                ContactsContract.Data.DATA1,
                ContactsContract.Data.DATA2,
                ContactsContract.Data.DATA3,
                ContactsContract.Data.STARRED,
            )
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                "${ContactsContract.Data.CONTACT_ID} = ? AND (${ContactsContract.Data.MIMETYPE} = ? OR ${ContactsContract.Data.MIMETYPE} = ?)",
                arrayOf(
                    contact.contactId.toString(),
                    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
                ),
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.Data._ID)
                val rawCol = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)
                val mimeCol = cursor.getColumnIndex(ContactsContract.Data.MIMETYPE)
                val d1Col = cursor.getColumnIndex(ContactsContract.Data.DATA1)
                val d2Col = cursor.getColumnIndex(ContactsContract.Data.DATA2)
                val d3Col = cursor.getColumnIndex(ContactsContract.Data.DATA3)
                val starredCol = cursor.getColumnIndex(ContactsContract.Data.STARRED)

                while (cursor.moveToNext()) {
                    val dataId = if (idCol >= 0) cursor.getLong(idCol) else -1L
                    val rawId = if (rawCol >= 0) cursor.getLong(rawCol) else -1L
                    if (rawContactId <= 0L && rawId > 0L) {
                        rawContactId = rawId
                    }
                    if (starredCol >= 0) {
                        isStarred = cursor.getInt(starredCol) != 0
                    }
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    when (mime) {
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> {
                            if (nameDataId == null) {
                                nameDataId = dataId
                                givenName = if (d2Col >= 0) cursor.getString(d2Col)?.trim().orEmpty() else ""
                                familyName = if (d3Col >= 0) cursor.getString(d3Col)?.trim().orEmpty() else ""
                                if (givenName.isEmpty() && familyName.isEmpty()) {
                                    val display = if (d1Col >= 0) cursor.getString(d1Col)?.trim().orEmpty() else ""
                                    val parts = splitDisplayName(display)
                                    givenName = parts.first
                                    familyName = parts.second
                                }
                            }
                        }
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                            val num = if (d1Col >= 0) cursor.getString(d1Col)?.trim().orEmpty() else ""
                            val isExactRow = targetPhoneRowId != null && dataId == targetPhoneRowId
                            val isMatchingNum = T9Matcher.normalizePhoneNumber(num) == contact.normalizedNumber
                            if (isExactRow || (phoneDataId == null && (isMatchingNum || num.isNotEmpty()))) {
                                phoneDataId = dataId
                                if (num.isNotEmpty()) phoneNumber = num
                                if (rawId > 0L) rawContactId = rawId
                            }
                        }
                    }
                }
            }
        } catch (_: SecurityException) {
            // Fall back to displayName split
        } catch (_: Exception) {
            // Fall back to displayName split
        }

        val finalFirst = if (givenName.isEmpty() && familyName.isEmpty()) fallbackSplit.first else givenName
        val finalLast = if (givenName.isEmpty() && familyName.isEmpty()) fallbackSplit.second else familyName

        StructuredContactDetails(
            contactId = contact.contactId,
            rawContactId = rawContactId,
            firstName = finalFirst,
            lastName = finalLast,
            phoneNumber = phoneNumber,
            nameDataId = nameDataId,
            phoneDataId = phoneDataId,
            isStarred = isStarred,
        )
    }

    /**
     * Updates an existing contact's first name, last name, phone number, and favorite (starred) state.
     */
    suspend fun updateContact(
        details: StructuredContactDetails,
        firstName: String,
        lastName: String,
        phoneNumber: String,
        isStarred: Boolean = details.isStarred,
    ): UpdateContactResult = withContext(Dispatchers.IO) {
        if (!PhoneCallHelper.hasWriteContactsPermission(context)) {
            return@withContext UpdateContactResult.PermissionDenied
        }

        val cleanFirst = firstName.trim()
        val cleanLast = lastName.trim()
        val cleanDisplay = listOf(cleanFirst, cleanLast).filter { it.isNotEmpty() }.joinToString(" ")
        val cleanNumber = phoneNumber.trim()
        if (cleanDisplay.isEmpty() || cleanNumber.isEmpty()) {
            return@withContext UpdateContactResult.Failed
        }

        val ops = ArrayList<ContentProviderOperation>()

        if (details.nameDataId != null) {
            ops.add(
                ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                    .withSelection("${ContactsContract.Data._ID} = ?", arrayOf(details.nameDataId.toString()))
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, cleanFirst)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, cleanLast)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, cleanDisplay)
                    .build()
            )
        } else if (details.rawContactId > 0L) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, details.rawContactId)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
                    )
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, cleanFirst)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, cleanLast)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, cleanDisplay)
                    .build()
            )
        }

        if (details.phoneDataId != null) {
            ops.add(
                ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                    .withSelection("${ContactsContract.Data._ID} = ?", arrayOf(details.phoneDataId.toString()))
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, cleanNumber)
                    .build()
            )
        } else if (details.rawContactId > 0L) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, details.rawContactId)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
                    )
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, cleanNumber)
                    .withValue(
                        ContactsContract.CommonDataKinds.Phone.TYPE,
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
                    )
                    .build()
            )
        }

        val starredValue = if (isStarred) 1 else 0
        if (details.contactId > 0L) {
            ops.add(
                ContentProviderOperation.newUpdate(ContactsContract.Contacts.CONTENT_URI)
                    .withSelection("${ContactsContract.Contacts._ID} = ?", arrayOf(details.contactId.toString()))
                    .withValue(ContactsContract.Contacts.STARRED, starredValue)
                    .build()
            )
        } else if (details.rawContactId > 0L) {
            ops.add(
                ContentProviderOperation.newUpdate(ContactsContract.RawContacts.CONTENT_URI)
                    .withSelection("${ContactsContract.RawContacts._ID} = ?", arrayOf(details.rawContactId.toString()))
                    .withValue(ContactsContract.RawContacts.STARRED, starredValue)
                    .build()
            )
        }

        if (ops.isEmpty()) {
            return@withContext UpdateContactResult.Failed
        }

        return@withContext try {
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            UpdateContactResult.Updated
        } catch (_: SecurityException) {
            UpdateContactResult.PermissionDenied
        } catch (_: Exception) {
            UpdateContactResult.Failed
        }
    }

    /**
     * Deletes a contact from the ContactsProvider (propagates to Google Contacts sync).
     */
    suspend fun deleteContact(contactId: Long): DeleteContactResult = withContext(Dispatchers.IO) {
        if (!PhoneCallHelper.hasWriteContactsPermission(context)) {
            return@withContext DeleteContactResult.PermissionDenied
        }
        if (contactId <= 0L) {
            return@withContext DeleteContactResult.Failed
        }
        return@withContext try {
            val deleted = context.contentResolver.delete(
                ContactsContract.RawContacts.CONTENT_URI,
                "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                arrayOf(contactId.toString()),
            )
            if (deleted > 0) DeleteContactResult.Deleted else DeleteContactResult.Failed
        } catch (_: SecurityException) {
            DeleteContactResult.PermissionDenied
        } catch (_: Exception) {
            DeleteContactResult.Failed
        }
    }

    /**
     * Deletes one or more contacts by their ContactsContract.Contacts._ID values
     * (propagates to Google Contacts sync).
     */
    suspend fun deleteContacts(contactIds: Set<Long>): DeleteContactsResult = withContext(Dispatchers.IO) {
        if (!PhoneCallHelper.hasWriteContactsPermission(context)) {
            return@withContext DeleteContactsResult.PermissionDenied
        }
        val validIds = contactIds.filter { it > 0L }
        if (validIds.isEmpty()) {
            return@withContext DeleteContactsResult.Failed
        }
        return@withContext try {
            var deletedContactsCount = 0
            for (contactId in validIds) {
                val rows = context.contentResolver.delete(
                    ContactsContract.RawContacts.CONTENT_URI,
                    "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                    arrayOf(contactId.toString()),
                )
                if (rows > 0) {
                    deletedContactsCount += 1
                }
            }
            if (deletedContactsCount > 0) {
                DeleteContactsResult.Deleted(deletedContactsCount)
            } else {
                DeleteContactsResult.Failed
            }
        } catch (_: SecurityException) {
            DeleteContactsResult.PermissionDenied
        } catch (_: Exception) {
            DeleteContactsResult.Failed
        }
    }

    suspend fun loadRecentCalls(
        knownContacts: List<Contact> = emptyList(),
        hasContactsPermission: Boolean = false,
        limit: Int = 80,
    ): List<RecentCall> =
        withContext(Dispatchers.IO) {
            if (!PhoneCallHelper.hasCallLogPermission(context)) {
                return@withContext emptyList()
            }

            val projection = arrayOf(
                CallLog.Calls._ID,
                CallLog.Calls.CACHED_NAME,
                CallLog.Calls.NUMBER,
                CallLog.Calls.TYPE,
                CallLog.Calls.DATE,
                CallLog.Calls.DURATION,
            )

            val sortOrder = "${CallLog.Calls.DATE} DESC"
            val results = ArrayList<RecentCall>()

            try {
                context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    projection,
                    null,
                    null,
                    sortOrder,
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndex(CallLog.Calls._ID)
                    val nameCol = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                    val numberCol = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                    val typeCol = cursor.getColumnIndex(CallLog.Calls.TYPE)
                    val dateCol = cursor.getColumnIndex(CallLog.Calls.DATE)
                    val durationCol = cursor.getColumnIndex(CallLog.Calls.DURATION)

                    while (cursor.moveToNext() && results.size < limit) {
                        val rawNumber = if (numberCol >= 0) cursor.getString(numberCol)?.trim().orEmpty() else ""
                        val normalized = T9Matcher.normalizePhoneNumber(rawNumber)
                        val cachedName = if (nameCol >= 0) cursor.getString(nameCol)?.trim().orEmpty() else ""
                        val liveContact = PhoneCallHelper.findContactByNumber(knownContacts, rawNumber)
                        val resolvedName = when {
                            liveContact != null -> liveContact.displayName
                            hasContactsPermission -> rawNumber
                            cachedName.isNotBlank() -> cachedName
                            else -> rawNumber
                        }

                        val rowId = if (idCol >= 0) cursor.getString(idCol).orEmpty() else results.size.toString()
                        val rawType = if (typeCol >= 0) cursor.getInt(typeCol) else CallLog.Calls.INCOMING_TYPE
                        val dateMillis = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                        val duration = if (durationCol >= 0) cursor.getLong(durationCol) else 0L

                        val direction = when (rawType) {
                            CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
                            CallLog.Calls.MISSED_TYPE -> CallDirection.MISSED
                            CallLog.Calls.REJECTED_TYPE,
                            CallLog.Calls.BLOCKED_TYPE -> CallDirection.REJECTED
                            else -> CallDirection.INCOMING
                        }

                        results.add(
                            RecentCall(
                                id = rowId,
                                displayName = resolvedName,
                                phoneNumber = rawNumber,
                                normalizedNumber = normalized,
                                direction = direction,
                                timestampMillis = dateMillis,
                                durationSeconds = duration,
                            )
                        )
                    }
                }
            } catch (_: SecurityException) {
                return@withContext emptyList()
            }

            results
        }

    /**
     * Deletes one or more call log entries by their CallLog.Calls._ID values.
     */
    suspend fun deleteRecentCalls(ids: Set<String>): DeleteRecentsResult = withContext(Dispatchers.IO) {
        if (!PhoneCallHelper.hasWriteCallLogPermission(context)) {
            return@withContext DeleteRecentsResult.PermissionDenied
        }
        val cleanIds = ids.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanIds.isEmpty()) {
            return@withContext DeleteRecentsResult.Failed
        }

        return@withContext try {
            var totalDeleted = 0
            cleanIds.chunked(50).forEach { batch ->
                val placeholders = batch.joinToString(",") { "?" }
                val where = "${CallLog.Calls._ID} IN ($placeholders)"
                totalDeleted += context.contentResolver.delete(
                    CallLog.Calls.CONTENT_URI,
                    where,
                    batch.toTypedArray(),
                )
            }
            if (totalDeleted > 0) {
                DeleteRecentsResult.Deleted(totalDeleted)
            } else {
                DeleteRecentsResult.Failed
            }
        } catch (_: SecurityException) {
            DeleteRecentsResult.PermissionDenied
        } catch (_: Exception) {
            DeleteRecentsResult.Failed
        }
    }

    companion object {
        private const val FAVORITES_PREFS_NAME = "qin_dialer_favorites_prefs"
        private const val KEY_FAVORITE_ORDER = "favorite_order_keys"

        fun splitDisplayName(displayName: String): Pair<String, String> {
            val trimmed = displayName.trim()
            if (trimmed.isEmpty()) return "" to ""
            val spaceIdx = trimmed.indexOf(' ')
            return if (spaceIdx > 0) {
                trimmed.substring(0, spaceIdx).trim() to trimmed.substring(spaceIdx + 1).trim()
            } else {
                trimmed to ""
            }
        }
    }
}

object PhoneCallHelper {

    fun hasCallPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasWriteContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasCallLogPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasWriteCallLogPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CALL_LOG,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isDefaultDialer(context: Context): Boolean {
        return try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(android.app.role.RoleManager::class.java)
                roleManager?.isRoleHeld(android.app.role.RoleManager.ROLE_DIALER) == true
            } else {
                val telecomManager = context.getSystemService(android.telecom.TelecomManager::class.java)
                telecomManager?.defaultDialerPackage == context.packageName
            }
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    fun createRequestDefaultDialerIntent(context: Context): Intent? {
        return try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(android.app.role.RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(android.app.role.RoleManager.ROLE_DIALER)) {
                    roleManager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_DIALER)
                } else {
                    null
                }
            } else {
                Intent(android.telecom.TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                    putExtra(
                        android.telecom.TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME,
                        context.packageName,
                    )
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun placeCall(context: Context, rawNumber: String, allowDialFallback: Boolean = true): Boolean {
        val cleaned = T9Matcher.normalizePhoneNumber(rawNumber).ifBlank { rawNumber.trim() }
        if (cleaned.isBlank()) return false

        val telUri = Uri.fromParts("tel", cleaned, null)

        if (hasCallPermission(context)) {
            try {
                val telecomManager = context.getSystemService(android.telecom.TelecomManager::class.java)
                if (telecomManager != null) {
                    telecomManager.placeCall(telUri, android.os.Bundle())
                    return true
                }
            } catch (_: SecurityException) {
                // Fall through to ACTION_CALL
            } catch (_: Exception) {
                // Fall through to ACTION_CALL
            }

            val callIntent = Intent(Intent.ACTION_CALL, telUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return try {
                context.startActivity(callIntent)
                true
            } catch (_: SecurityException) {
                if (allowDialFallback) openSystemDialer(context, telUri) else false
            } catch (_: Exception) {
                false
            }
        }

        return if (allowDialFallback) {
            openSystemDialer(context, telUri)
        } else {
            false
        }
    }

    private fun openSystemDialer(context: Context, telUri: Uri): Boolean {
        return try {
            val dialIntent = Intent(Intent.ACTION_DIAL, telUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openSms(context: Context, rawNumber: String): Boolean {
        val cleaned = T9Matcher.normalizePhoneNumber(rawNumber).ifBlank { rawNumber.trim() }
        if (cleaned.isBlank()) return false
        return try {
            val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(cleaned)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(smsIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun findContactByNumber(contacts: List<Contact>, rawNumber: String): Contact? {
        val cleaned = T9Matcher.normalizePhoneNumber(rawNumber)
        if (cleaned.isBlank()) return null
        val digitsOnly = cleaned.filter { it.isDigit() }
        val suffix = if (digitsOnly.length >= 9) digitsOnly.takeLast(9) else digitsOnly

        return contacts.firstOrNull { contact ->
            if (contact.normalizedNumber == cleaned) return@firstOrNull true
            val contactDigits = contact.normalizedNumber.filter { it.isDigit() }
            if (contactDigits.isEmpty()) return@firstOrNull false
            contactDigits == digitsOnly ||
                (suffix.length >= 9 && contactDigits.length >= 9 && contactDigits.takeLast(9) == suffix)
        }
    }

    fun isNumberSaved(contacts: List<Contact>, rawNumber: String): Boolean {
        return findContactByNumber(contacts, rawNumber) != null
    }
}
