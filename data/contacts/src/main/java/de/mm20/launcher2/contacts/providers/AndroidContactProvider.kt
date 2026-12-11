package de.mm20.launcher2.contacts.providers

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.ContactsContract.RawContacts
import android.telephony.PhoneNumberUtils
import android.util.Log
import androidx.core.database.getLongOrNull
import androidx.core.database.getStringOrNull
import de.mm20.launcher2.ktx.distinctByEquality
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.contact.ContactInfoType
import de.mm20.launcher2.search.contact.CustomContactAction
import de.mm20.launcher2.search.contact.EmailAddress
import de.mm20.launcher2.search.contact.PhoneNumber
import de.mm20.launcher2.search.contact.PostalAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Search returns aggregate contacts. Android stores phone numbers and account-specific actions
 * against raw contact IDs, so a matching name can require data from several linked accounts.
 */
internal class AndroidContactProvider(
    private val context: Context,
) : ContactProvider {
    override suspend fun search(query: String, allowNetwork: Boolean): List<Contact> =
        withContext(Dispatchers.IO) {
            val ids = linkedSetOf<Long>()
            // The system's name index handles diacritics. Give its matches first choice
            // of the limited result slots before adding substring and company matches.
            val filter = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(query))
            try {
                context.contentResolver.query(
                    filter, arrayOf(ContactsContract.Contacts._ID), null, null, null
                )?.use { while (ids.size < 100 && it.moveToNext()) ids.add(it.getLong(0)) }
            } catch (e: Exception) {
                Log.w("AndroidContactProvider", "Contact filter query failed", e)
            }
            val nameColumns = listOf(
                RawContacts.DISPLAY_NAME_PRIMARY, RawContacts.DISPLAY_NAME_ALTERNATIVE,
                RawContacts.PHONETIC_NAME, RawContacts.SORT_KEY_PRIMARY,
            )
            val pattern = "%$query%"
            context.contentResolver.query(
                RawContacts.CONTENT_URI, arrayOf(RawContacts.CONTACT_ID), nameColumns.joinToString(" OR ") { "$it LIKE ?" },
                Array(nameColumns.size) { pattern }, null,
            )?.use { while (it.moveToNext()) ids.add(it.getLong(0)) }
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data.CONTACT_ID),
                "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Organization.COMPANY} LIKE ?",
                arrayOf(ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE, pattern), null,
            )?.use { while (it.moveToNext()) ids.add(it.getLong(0)) }

            buildList {
                // Linked accounts can hold a name and its actions in different raw contacts.
                // Expand whole aggregates in batches and stop once we have 16 displayable results.
                for (batch in ids.asSequence().chunked(16)) {
                    val rawIds = mutableMapOf<Long, MutableSet<Long>>()
                    context.contentResolver.query(
                        RawContacts.CONTENT_URI, arrayOf(RawContacts.CONTACT_ID, RawContacts._ID),
                        "${RawContacts.CONTACT_ID} IN (${batch.joinToString()})", null, null,
                    )?.use {
                        while (it.moveToNext()) rawIds.getOrPut(it.getLong(0)) { mutableSetOf() }.add(it.getLong(1))
                    }
                    val accounts = getAccountTypes(rawIds.values.flatten().toSet())
                    for (id in batch) {
                        val linked = rawIds[id] ?: continue
                        getWithRawIds(id, linked, accounts)?.let { add(it) }
                        if (size == 16) return@buildList
                    }
                }
            }
        }

    /**
     * The account type (and data set) of the given raw contacts, which is the package name of the
     * app for contacts of apps like messengers
     */
    private fun getAccountTypes(rawIds: Set<Long>): Map<Long, String> {
        if (rawIds.isEmpty()) return emptyMap()
        val accountTypes = mutableMapOf<Long, String>()
        try {
            context.contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.RawContacts._ID,
                    ContactsContract.RawContacts.ACCOUNT_TYPE_AND_DATA_SET,
                ),
                "${ContactsContract.RawContacts._ID} IN (${rawIds.joinToString(", ")})",
                null,
                null
            )?.use {
                while (it.moveToNext()) {
                    val type = it.getStringOrNull(1) ?: continue
                    accountTypes[it.getLong(0)] = type
                }
            }
        } catch (e: Exception) {
            Log.w("AndroidContactProvider", "Couldn't read the account types of contacts", e)
        }
        return accountTypes
    }

    /**
     * Combine the given raw contact ids into a single contact.
     */
    private suspend fun getWithRawIds(id: Long, rawIds: Set<Long>, accountTypes: Map<Long, String>): Contact? =
        withContext(Dispatchers.IO) {
            val s = "${ContactsContract.Data.RAW_CONTACT_ID} IN (${rawIds.joinToString(", ")})"
            val dataCursor = context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                null, s, null, null
            ) ?: return@withContext null
            var firstName: String? = null
            var lastName: String? = null
            var displayName: String? = null
            var companyName: String? = null
            val phoneNumbers = mutableListOf<PhoneNumber>()
            val emailAddresses = mutableListOf<EmailAddress>()
            val postalAddresses = mutableListOf<PostalAddress>()
            val customActions = mutableListOf<CustomContactAction>()

            val mimeTypeColumn = dataCursor.getColumnIndex(ContactsContract.Data.MIMETYPE)
            val typeColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.Contactables.TYPE)
            val emailAddressColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
            val numberColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val addressColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS)
            val displayNameColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME)
            val givenNameColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME)
            val familyNameColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME)
            val companyColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.Organization.COMPANY)
            // Android 17 removed the account columns from the data view (for apps targeting it),
            // they're read from the raw contacts instead
            val rawContactIdColumn = dataCursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)

            val data3Column = dataCursor.getColumnIndex(ContactsContract.Data.DATA3)
            val idColumn = dataCursor.getColumnIndex(ContactsContract.Data._ID)
            loop@ while (dataCursor.moveToNext()) {
                when (dataCursor.getStringOrNull(mimeTypeColumn)) {
                    ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE ->
                        dataCursor.getStringOrNull(emailAddressColumn)?.let {
                            emailAddresses += EmailAddress(
                                it,
                                when (dataCursor.getInt(typeColumn)) {
                                    ContactsContract.CommonDataKinds.Email.TYPE_HOME -> ContactInfoType.Home
                                    ContactsContract.CommonDataKinds.Email.TYPE_WORK -> ContactInfoType.Work
                                    ContactsContract.CommonDataKinds.Email.TYPE_MOBILE -> ContactInfoType.Mobile
                                    else -> ContactInfoType.Other
                                }
                            )
                        }

                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE ->
                        dataCursor.getStringOrNull(numberColumn)?.let { phone ->
                            phoneNumbers += PhoneNumber(
                                phone,
                                when (dataCursor.getInt(typeColumn)) {
                                    ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> ContactInfoType.Home
                                    ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> ContactInfoType.Work
                                    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> ContactInfoType.Mobile
                                    else -> ContactInfoType.Other
                                }
                            )
                        }

                    ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE ->
                        dataCursor.getStringOrNull(addressColumn)?.let {
                            postalAddresses += PostalAddress(
                                it,
                                when (dataCursor.getInt(typeColumn)) {
                                    ContactsContract.CommonDataKinds.StructuredPostal.TYPE_HOME -> ContactInfoType.Home
                                    ContactsContract.CommonDataKinds.StructuredPostal.TYPE_WORK -> ContactInfoType.Work
                                    else -> ContactInfoType.Other
                                }
                            )
                        }

                    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> {
                        firstName = dataCursor.getStringOrNull(givenNameColumn)
                        lastName = dataCursor.getStringOrNull(familyNameColumn)
                        displayName = dataCursor.getStringOrNull(displayNameColumn)
                    }

                    ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> {
                        if (companyName == null) {
                            companyName = dataCursor.getStringOrNull(companyColumn)
                                ?.takeIf { it.isNotBlank() }
                        }
                    }

                    else -> {
                        customActions += CustomContactAction(
                            label = dataCursor.getStringOrNull(data3Column) ?: continue,
                            packageName = dataCursor.getLongOrNull(rawContactIdColumn)
                                ?.let { accountTypes[it] } ?: continue,
                            mimeType = dataCursor.getStringOrNull(mimeTypeColumn) ?: continue,
                            uri = ContentUris.withAppendedId(
                                ContactsContract.Data.CONTENT_URI,
                                dataCursor.getLongOrNull(idColumn) ?: continue
                            ),
                        )
                    }
                }
            }
            dataCursor.close()

            val lookupKeyCursor = context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts.LOOKUP_KEY),
                "${ContactsContract.Contacts._ID} = ?",
                arrayOf(id.toString()),
                null
            ) ?: return@withContext null
            var lookUpKey = ""
            if (lookupKeyCursor.moveToNext()) {
                lookUpKey = lookupKeyCursor.getString(0)
            }
            lookupKeyCursor.close()

            val defaultCountryIso = context.resources.configuration.locales[0].country

            return@withContext AndroidContact(
                id = id,
                name = displayName?.takeIf { it.isNotBlank() }
                    ?: listOfNotNull(firstName, lastName).joinToString(" ")
                        .takeIf { it.isNotBlank() }
                    ?: companyName
                    ?: return@withContext null,
                phoneNumbers = phoneNumbers.sortedByDescending {
                    it.number.count { !PhoneNumberUtils.isReallyDialable(it) }
                }.map {
                    val formattedNumber =
                        PhoneNumberUtils.formatNumber(it.number, defaultCountryIso)
                            ?: return@map it
                    it.copy(number = formattedNumber)
                }.distinctByEquality { a, b ->
                    if (Build.VERSION.SDK_INT < 31) {
                        PhoneNumberUtils.compare(context, a.number, b.number)
                    } else {
                        PhoneNumberUtils.areSamePhoneNumber(a.number, b.number, defaultCountryIso)
                    }
                },
                emailAddresses = emailAddresses.distinct(),
                postalAddresses = postalAddresses.distinct(),
                customActions = customActions.distinct(),
                lookupKey = lookUpKey
            )
        }

    /**
     * Get a contact by its id, or null if it doesn't exist.
     */
    suspend fun get(id: Long): Contact? = withContext(Dispatchers.IO) {
        val rawContactsCursor = context.contentResolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID),
            "${ContactsContract.RawContacts.CONTACT_ID} = ?",
            arrayOf(id.toString()),
            null
        )
        if (rawContactsCursor == null) {
            return@withContext null
        }
        val rawContacts = mutableSetOf<Long>()
        while (rawContactsCursor.moveToNext()) {
            rawContacts.add(rawContactsCursor.getLong(0))
        }
        rawContactsCursor.close()
        if (rawContacts.isEmpty()) {
            return@withContext null
        }
        return@withContext getWithRawIds(id, rawContacts, getAccountTypes(rawContacts))
    }
}
