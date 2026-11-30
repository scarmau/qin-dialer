package com.example.data

enum class PhoneType {
    MOBILE,
    HOME,
    WORK,
    OTHER,
}

data class Contact(
    val id: String,
    val contactId: Long,
    val displayName: String,
    val phoneNumber: String,
    val normalizedNumber: String,
    val phoneType: PhoneType,
    val initials: String,
    val isStarred: Boolean = false,
) {
    val favoriteOrderKey: String
        get() = if (contactId > 0L) "$contactId|$normalizedNumber" else id
}

data class ContactMatch(
    val contact: Contact,
    val nameMatchIndices: Set<Int> = emptySet(),
    val numberMatchRange: IntRange? = null,
    val score: Int = 0,
)

enum class CallDirection {
    INCOMING,
    OUTGOING,
    MISSED,
    REJECTED,
}

data class RecentCall(
    val id: String,
    val displayName: String,
    val phoneNumber: String,
    val normalizedNumber: String,
    val direction: CallDirection,
    val timestampMillis: Long,
    val durationSeconds: Long,
)
