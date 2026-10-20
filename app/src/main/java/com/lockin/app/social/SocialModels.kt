package com.lockin.app.social

class UserProfile(
    val uid: String,
    val username: String,
    val displayName: String,
    val bio: String,
    /** Tiny JPEG (about 96 px), or null. */
    val avatar: ByteArray?,
)

enum class FriendKind { Friend, Incoming, Outgoing }

class FriendEntry(val profile: UserProfile, val kind: FriendKind)

class CategorySlice(val name: String, val color: Int, val ms: Long)

class LeaderRow(
    val profile: UserProfile,
    val totalMs: Long,
    val slices: List<CategorySlice>,
    val isMe: Boolean,
)

/** A friend's finished session: stats and a small thumbnail, never the video. */
class RemoteSession(
    val owner: UserProfile,
    val id: String,
    val category: String,
    val startedAt: Long,
    val durationMs: Long,
    val goalMs: Long,
    val caption: String,
    val thumb: ByteArray?,
) {
    val key: String get() = "${owner.uid}/$id"
}

sealed interface ClaimResult {
    data object Ok : ClaimResult
    data object Invalid : ClaimResult
    data object Taken : ClaimResult
}
