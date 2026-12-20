package de.mm20.launcher2.contacts.providers

import android.content.ContentUris
import android.content.Context
import android.content.Intent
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
                if (e is kotlinx.coroutines.CancellationException || e is SecurityException) throw e
                Log.w("AndroidContactProvider", "Contact filter query failed")
            }
            val nameColumns = listOf(
                RawContacts.DISPLAY_NAME_PRIMARY, RawContacts.DISPLAY_NAME_ALTERNATIVE,
                RawContacts.PHONETIC_NAME, RawContacts.SORT_KEY_PRIMARY,
            )
            // Escape SQL LIKE metacharacters in literal contact names.
            val pattern = "%" + query.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%"
            context.contentResolver.query(
                RawContacts.CONTENT_URI, arrayOf(RawContacts.CONTACT_ID), nameColumns.joinToString(" OR ") { "$it LIKE ? ESCAPE '!'" },
                Array(nameColumns.size) { pattern }, null,
            )?.use { while (ids.size < 100 && it.moveToNext()) ids.add(it.getLong(0)) }
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data.CONTACT_ID),
                // Both Organization.COMPANY and Nickname.NAME are stored in DATA1.
                "${ContactsContract.Data.MIMETYPE} IN (?, ?) AND ${ContactsContract.Data.DATA1} LIKE ? ESCAPE '!'",
                arrayOf(ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE,
                    ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE, pattern), null,
            )?.use { while (ids.size < 100 && it.moveToNext()) ids.add(it.getLong(0)) }

            buildList {
                for (id in ids) {
                    get(id)?.let { add(it) }
                    if (size == 16) break
                }
            }
        }

    /**
     * Data.CONTACT_ID joins all linked accounts. Query the aggregate once, including when
     * reloading a saved contact. Android 17 no longer exposes account columns on this view.
     */
    suspend fun get(id: Long): Contact? = withContext(Dispatchers.IO) {
        var firstName: String? = null
        var lastName: String? = null
        var displayName: String? = null
        var companyName: String? = null
        val phoneNumbers = mutableListOf<PhoneNumber>()
        val emailAddresses = mutableListOf<EmailAddress>()
        val postalAddresses = mutableListOf<PostalAddress>()
        val customActions = mutableListOf<CustomContactAction>()

        val selectionArgs = arrayOf(id.toString())
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            null, "${ContactsContract.Data.CONTACT_ID} = ?", selectionArgs, null
        )?.use { dataCursor ->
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
                        val label = dataCursor.getStringOrNull(data3Column) ?: continue
                        val mimeType = dataCursor.getStringOrNull(mimeTypeColumn) ?: continue
                        val uri = ContentUris.withAppendedId(
                            ContactsContract.Data.CONTENT_URI,
                            dataCursor.getLongOrNull(idColumn) ?: continue
                        )
                        // An account type is not necessarily a package. Resolve the same
                        // URI and MIME pair the detail sheet will use when launching.
                        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeType)
                        val handler = context.packageManager.resolveActivity(intent, 0)?.activityInfo
                            ?.takeIf { it.exported } ?: continue
                        customActions += CustomContactAction(label, uri, mimeType, handler.packageName)
                    }
                }
            }
        } ?: return@withContext null

        val lookUpKey = context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts.LOOKUP_KEY),
            "${ContactsContract.Contacts._ID} = ?", selectionArgs, null
        )?.use { if (it.moveToNext()) it.getString(0) else null } ?: return@withContext null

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
}
