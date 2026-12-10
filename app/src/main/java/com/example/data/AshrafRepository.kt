package com.example.data

import android.content.Context
import com.example.R
import com.example.model.*
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AshrafRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول أولاً عبر Google.")

    fun currentBaghdadDayIndex(): Long =
        (System.currentTimeMillis() + 10_800_000L) / 86_400_000L

    suspend fun ensureUserInitialized(): Result<UserAccount> {
        val currentUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))

        val uid = currentUser.uid
        val userRef = db.collection("users").document(uid)
        val publicRef = db.collection("public_profiles").document(uid)

        return try {
            val snap = userRef.get().await()

            val isVerifiedOwner =
                currentUser.email.equals(VERIFIED_OWNER_EMAIL, ignoreCase = true) &&
                    currentUser.isEmailVerified

            if (!snap.exists()) {
                val baseName = currentUser.displayName?.takeIf { it.isNotBlank() }
                    ?: if (isVerifiedOwner) "أشرف" else "مستخدم أشرف شات"

                val safeDisplayName = baseName.take(45)

                val emailPrefix = currentUser.email
                    ?.substringBefore("@")
                    ?.replace(Regex("[^a-zA-Z0-9_]"), "") ?: ""

                val username =
                    (emailPrefix.ifBlank { "user_${uid.take(6)}" }).take(28)

                val role =
                    if (isVerifiedOwner) UserRole.OWNER.name else UserRole.USER.name

                val avatarUrl = currentUser.photoUrl?.toString()?.take(580) ?: ""

                val batch = db.batch()

                val userPayload = mapOf(
                    "userId" to uid,
                    "email" to (currentUser.email ?: ""),
                    "displayName" to safeDisplayName,
                    "username" to username,
                    "bio" to if (isVerifiedOwner) "مؤسس ومالك تطبيق ASHRAF CHAT" else "عضو في مجتمع ASHRAF CHAT",
                    "avatarKey" to AvatarPreset.CROWN_GOLD.key,
                    "avatarUrl" to avatarUrl,
                    "profileBgKey" to ProfileBgPreset.ROYAL_NAVY_GOLD.key,
                    "profileBgUrl" to "",
                    "fcmToken" to "",
                    "role" to role,
                    "banned" to false,
                    "online" to true,
                    "gems" to 0L,
                    "totalGemsEarned" to 0L,
                    "totalGemsSpent" to 0L,
                    "lastClaimDayIndex" to 0L,
                    "notifyMessages" to true,
                    "notifyGifts" to true,
                    "notifyRewards" to true,
                    "notifySupport" to true,
                    "notifyAnnouncements" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                val publicPayload = mapOf(
                    "userId" to uid,
                    "displayName" to safeDisplayName,
                    "username" to username,
                    "bio" to if (isVerifiedOwner) "مؤسس ومالك تطبيق ASHRAF CHAT" else "عضو في مجتمع ASHRAF CHAT",
                    "avatarKey" to AvatarPreset.CROWN_GOLD.key,
                    "avatarUrl" to avatarUrl,
                    "profileBgKey" to ProfileBgPreset.ROYAL_NAVY_GOLD.key,
                    "profileBgUrl" to "",
                    "role" to role,
                    "online" to true,
                    "banned" to false,
                    "discoverable" to true,
                    "giftsReceivedCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                batch.set(userRef, userPayload)
                batch.set(publicRef, publicPayload)

                if (isVerifiedOwner) {
                    val configRef = db.collection("app_config").document("settings")

                    batch.set(
                        configRef,
                        mapOf(
                            "ownerUid" to uid,
                            "roomCreationCost" to 50_000L,
                            "ownerDailyReward" to 100_000L,
                            "userDailyReward" to 300L,
                            "maintenanceMode" to false,
                            "publicConfig" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                batch.commit().await()

                val created = userRef.get().await().toObject(
                    UserAccount::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserAccount(
                    userId = uid,
                    displayName = safeDisplayName,
                    username = username,
                    role = role
                )

                Result.success(created)
            } else {
                val account = snap.toObject(
                    UserAccount::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: return Result.failure(
                    IllegalStateException("تعذر قراءة بيانات الحساب")
                )

                if (!account.banned) {
                    val batch = db.batch()

                    batch.update(
                        userRef,
                        mapOf(
                            "online" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )

                    // إصلاح: ينشئ public_profiles إذا كان غير موجود،
                    // ويحدّثه دون حذف الحقول الأخرى إذا كان موجوداً.
                    batch.set(
                        publicRef,
                        mapOf(
                            "userId" to uid,
                            "displayName" to account.displayName,
                            "username" to account.username,
                            "bio" to account.bio,
                            "avatarKey" to account.avatarKey,
                            "avatarUrl" to account.avatarUrl,
                            "profileBgKey" to account.profileBgKey,
                            "profileBgUrl" to account.profileBgUrl,
                            "role" to account.role,
                            "online" to true,
                            "banned" to account.banned,
                            "discoverable" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    )

                    if (isVerifiedOwner) {
                        val configRef =
                            db.collection("app_config").document("settings")

                        val configSnap = configRef.get().await()

                        if (!configSnap.exists()) {
                            batch.set(
                                configRef,
                                mapOf(
                                    "ownerUid" to uid,
                                    "roomCreationCost" to 50_000L,
                                    "ownerDailyReward" to 100_000L,
                                    "userDailyReward" to 300L,
                                    "maintenanceMode" to false,
                                    "publicConfig" to true,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }

                    batch.commit().await()
                }

                Result.success(account)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun setOnlineStatus(isOnline: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)

        return try {
            val batch = db.batch()

            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "online" to isOnline,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.update(
                db.collection("public_profiles").document(uid),
                mapOf(
                    "online" to isOnline,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    fun observeUserAccount(uid: String): Flow<UserAccount?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }

        val path = "users/$uid"

        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map {
                    it.toObject(
                        UserAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()

                    if (fsError == null && error is CancellationException) {
                        throw error
                    }

                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(
                            fsError ?: error,
                            OperationType.GET,
                            path
                        )
                    }

                    throw error
                }
        )
    }

    fun observePublicProfiles(): Flow<List<PublicProfile>> = flow {
        val uid = requireUserId()
        val path = "public_profiles"

        emitAll(
            db.collection(path)
                .whereEqualTo("discoverable", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        PublicProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .filter { !it.banned }
                        .sortedWith(
                            compareByDescending<PublicProfile> { it.online }
                                .thenByDescending { it.giftsReceivedCount }
                        )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()

                    if (fsError == null && error is CancellationException) {
                        throw error
                    }

                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(
                            fsError ?: error,
                            OperationType.LIST,
                            path
                        )
                    }

                    throw error
                }
        )
    }

    fun observeTransactions(uid: String): Flow<List<GemTransaction>> = flow {
        val path = "users/$uid/transactions"

        emitAll(
            db.collection("users").document(uid).collection("transactions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        GemTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .sortedByDescending {
                            it.createdAt?.toDate()?.time ?: 0L
                        }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()

                    if (fsError == null && error is CancellationException) {
                        throw error
                    }

                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(
                            fsError ?: error,
                            OperationType.LIST,
                            path
                        )
                    }

                    throw error
                }
        )
    }

    fun observeReceivedGifts(uid: String): Flow<List<ReceivedGift>> = flow {
        val path = "users/$uid/received_gifts"

        emitAll(
            db.collection("users").document(uid).collection("received_gifts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ReceivedGift::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .sortedByDescending {
                            it.createdAt?.toDate()?.time ?: 0L
                        }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()

                    if (fsError == null && error is CancellationException) {
                        throw error
                    }

                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(
                            fsError ?: error,
                            OperationType.LIST,
                            path
                        )
                    }

                    throw error
                }
        )
    }

    fun observeFriends(uid: String): Flow<List<FriendLink>> = flow {
        val path = "users/$uid/friends"

        emitAll(
            db.collection("users").document(uid).collection("friends")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        FriendLink::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .sortedByDescending {
                            it.createdAt?.toDate()?.time ?: 0L
                        }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()

                    if (fsError == null && error is CancellationException) {
                        throw error
                    }

                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(
                            fsError ?: error,
                            OperationType.LIST,
                            path
                        )
                    }

                    throw error
                }
        )
    }

    fun observeNotifications(uid: String): Flow<List<AppNotification>> = flow {
        val path = "users/$uid/notifications"

        emitAll(
            db.collection("users").document(uid).collection("notifications")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        AppNotification::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .sortedByDescending {
                            it.createdAt?.toDate()?.time ?: 0L
                        }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()

                    if (fsError == null && error is CancellationException) {
                        throw error
                    }

                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(
                            fsError ?: error,
                            OperationType.LIST,
                            path
                        )
                    }

                    throw error
                }
        )
    }

    fun observeAnnouncements(): Flow<List<Announcement>> = flow {
        val uid = requireUserId()
        val path = "announcements"

        emitAll(
            db.collection(path)
                .whereEqualTo("published", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        Announcement::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .sortedByDescending {
                            it.createdAt?.toDate()?.time ?: 0L
                        }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()

                    if (fsError == null && error is CancellationException) {
                        throw error
                    }

                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(
                            fsError ?: error,
                            OperationType.LIST,
                            path
                        )
                    }

                    throw error
                }
        )
    }

    fun observeAppConfig(): Flow<AppConfig> = flow {
        val uid = requireUserId()
        val path = "app_config/settings"

        emitAll(
            db.collection("app_config").document("settings")
                .snapshots()
                .map { snap ->
                    snap.toObject(
                        AppConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: AppConfig()
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()

                    if (fsError == null && error is CancellationException) {
                        throw error
                    }

                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(
                            fsError ?: error,
                            OperationType.GET,
                            path
                        )
                    }

                    throw error
                }
        )
    }

    fun observeSupportTickets(
        uid: String,
        isAdminOrMod: Boolean
    ): Flow<List<SupportTicket>> = flow {
        val path = "support_tickets"

        val query = if (isAdminOrMod) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("userId", uid)
        }

        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(
                        SupportTicket::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .sortedByDescending {
                            it.updatedAt?.toDate()?.time ?: 0L
                        }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()

                    if (fsError == null && error is CancellationException) {
                        throw error
                    }

                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(
                            fsError ?: error,
                            OperationType.LIST,
                            path
                        )
                    }

                    throw error
                }
        )
    }

    fun observeSupportReplies(ticketId: String): Flow<List<SupportReply>> = flow {
        val uid = requireUserId()
        val path = "support_tickets/$ticketId/replies"

        emitAll(
            db.collection("support_tickets").document(ticketId).collection("replies")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SupportReply::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .sortedBy {
                            it.createdAt?.toDate()?.time ?: 0L
                        }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()

                    if (fsError == null && error is CancellationException) {
                        throw error
                    }

                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(
                            fsError ?: error,
                            OperationType.LIST,
                            path
                        )
                    }

                    throw error
                }
        )
    }

    fun observeAllUsersForOwner(): Flow<List<UserAccount>> = flow {
        val uid = requireUserId()
        val path = "users"

        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        UserAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .sortedByDescending { it.gems }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()

                    if (fsError == null && error is CancellationException) {
                        throw error
                    }

                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(
                            fsError ?: error,
                            OperationType.LIST,
                            path
                        )
                    }

                    throw error
                }
        )
    }

    // ---- Mutations ----

    suspend fun claimDailyReward(): Result<Long> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val userRef = db.collection("users").document(uid)
        val todayBaghdad = currentBaghdadDayIndex()

        return try {
            val grantedAmount = db.runTransaction { tx ->
                val snap = tx.get(userRef)

                val account = snap.toObject(UserAccount::class.java)
                    ?: throw IllegalStateException("الحساب غير موجود")

                if (account.banned) {
                    throw IllegalStateException("الحساب محظور")
                }

                if (account.lastClaimDayIndex >= todayBaghdad) {
                    throw IllegalStateException(
                        "تم استلام مكافأة اليوم بالفعل حسب توقيت بغداد"
                    )
                }

                val isVerifiedOwner =
                    auth.currentUser?.email.equals(
                        VERIFIED_OWNER_EMAIL,
                        ignoreCase = true
                    ) && auth.currentUser?.isEmailVerified == true

                val reward = if (isVerifiedOwner) 100_000L else 300L

                tx.update(
                    userRef,
                    mapOf(
                        "gems" to account.gems + reward,
                        "totalGemsEarned" to account.totalGemsEarned + reward,
                        "lastClaimDayIndex" to todayBaghdad,
                        "lastClaimAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val txDoc = userRef.collection("transactions").document()

                tx.set(
                    txDoc,
                    mapOf(
                        "userId" to uid,
                        "txType" to "DAILY_REWARD",
                        "amount" to reward,
                        "title" to "المكافأة اليومية (توقيت بغداد)",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                if (account.notifyRewards) {
                    val notifDoc = userRef.collection("notifications").document()

                    tx.set(
                        notifDoc,
                        mapOf(
                            "userId" to uid,
                            "notifType" to "REWARD",
                            "title" to "مكافأة يومية جديدة 💎",
                            "body" to "تمت إضافة $reward جوهرة إلى رصيدك بنجاح.",
                            "read" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                reward
            }.await()

            Result.success(grantedAmount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarKey: String,
        avatarUrl: String,
        profileBgKey: String,
        profileBgUrl: String
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val cleanName = displayName.trim().take(50)
        val cleanUser = username.trim().replace(" ", "_").take(30)
        val cleanBio = bio.trim().take(240)
        val safeBgKey = ProfileBgPreset.fromKey(profileBgKey).key
        val safeBgUrl = profileBgUrl.take(580)

        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("الاسم مطلوب"))
        }

        if (cleanUser.length < 2) {
            return Result.failure(IllegalArgumentException("اسم المستخدم قصير جداً"))
        }

        return try {
            val batch = db.batch()

            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "displayName" to cleanName,
                    "username" to cleanUser,
                    "bio" to cleanBio,
                    "avatarKey" to avatarKey,
                    "avatarUrl" to avatarUrl.take(580),
                    "profileBgKey" to safeBgKey,
                    "profileBgUrl" to safeBgUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.update(
                db.collection("public_profiles").document(uid),
                mapOf(
                    "displayName" to cleanName,
                    "username" to cleanUser,
                    "bio" to cleanBio,
                    "avatarKey" to avatarKey,
                    "avatarUrl" to avatarUrl.take(580),
                    "profileBgKey" to safeBgKey,
                    "profileBgUrl" to safeBgUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateFcmToken(token: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val safeToken = token.trim().take(500)

        if (safeToken.isEmpty()) return Result.success(Unit)

        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "fcmToken" to safeToken,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateNotificationSettings(
        notifyMessages: Boolean,
        notifyGifts: Boolean,
        notifyRewards: Boolean,
        notifySupport: Boolean,
        notifyAnnouncements: Boolean
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "notifyMessages" to notifyMessages,
                    "notifyGifts" to notifyGifts,
                    "notifyRewards" to notifyRewards,
                    "notifySupport" to notifySupport,
                    "notifyAnnouncements" to notifyAnnouncements,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun addFriend(profile: PublicProfile): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        if (profile.userId == uid) {
            return Result.failure(
                IllegalArgumentException("لا يمكنك إضافة نفسك كصديق")
            )
        }

        val ref = db.collection("users").document(uid)
            .collection("friends").document(profile.userId)

        return try {
            ref.set(
                mapOf(
                    "userId" to uid,
                    "friendUid" to profile.userId,
                    "friendName" to profile.displayName.take(50),
                    "friendUsername" to profile.username.take(30),
                    "friendAvatarKey" to profile.avatarKey,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun removeFriend(friendUid: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val ref = db.collection("users").document(uid)
            .collection("friends").document(friendUid)

        return try {
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notifId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val ref = db.collection("users").document(uid)
            .collection("notifications").document(notifId)

        return try {
            ref.update("read", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    // ---- Support Tickets ----

    suspend fun createSupportTicket(
        userName: String,
        subject: String,
        description: String
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val cleanSubject = subject.trim().take(120)
        val cleanDesc = description.trim().take(1500)

        if (cleanSubject.length < 2 || cleanDesc.length < 3) {
            return Result.failure(
                IllegalArgumentException("يرجى كتابة عنوان ووصف واضحين للمشكلة")
            )
        }

        val ticketRef = db.collection("support_tickets").document()

        return try {
            ticketRef.set(
                mapOf(
                    "userId" to uid,
                    "userName" to userName.ifBlank { "مستخدم" }.take(50),
                    "subject" to cleanSubject,
                    "description" to cleanDesc,
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ticketRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendSupportReply(
        ticket: SupportTicket,
        senderName: String,
        message: String,
        fromAdmin: Boolean
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val cleanMsg = message.trim().take(1000)

        if (cleanMsg.isEmpty()) {
            return Result.failure(IllegalArgumentException("الرسالة فارغة"))
        }

        val ticketRef = db.collection("support_tickets").document(ticket.id)
        val replyRef = ticketRef.collection("replies").document()

        return try {
            val batch = db.batch()

            batch.set(
                replyRef,
                mapOf(
                    "ticketId" to ticket.id,
                    "senderId" to uid,
                    "senderName" to senderName.take(50),
                    "fromAdmin" to fromAdmin,
                    "message" to cleanMsg,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.update(
                ticketRef,
                mapOf(
                    "status" to if (fromAdmin) "REPLIED" else "OPEN",
                    "lastReplyText" to cleanMsg.take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (fromAdmin && ticket.userId != uid) {
                val notifRef = db.collection("users").document(ticket.userId)
                    .collection("notifications").document()

                batch.set(
                    notifRef,
                    mapOf(
                        "userId" to ticket.userId,
                        "notifType" to "SUPPORT",
                        "title" to "رد جديد من الدعم الفني",
                        "body" to "${ticket.subject}: ${cleanMsg.take(120)}",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ticketRef.path)
            Result.failure(e)
        }
    }

    // ---- Owner Admin Actions ----

    suspend fun ownerGrantGems(
        target: UserAccount,
        amount: Long
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        if (amount == 0L) {
            return Result.failure(
                IllegalArgumentException("الكمية يجب أن لا تساوي صفراً")
            )
        }

        val userRef = db.collection("users").document(target.userId)

        return try {
            db.runTransaction { tx ->
                val snap = tx.get(userRef)

                val current = snap.toObject(UserAccount::class.java)
                    ?: throw IllegalStateException("المستخدم غير موجود")

                val nextGems = (current.gems + amount).coerceAtLeast(0L)
                val earnedDelta = if (amount > 0) amount else 0L
                val spentDelta =
                    if (amount < 0) (current.gems - nextGems).coerceAtLeast(0L)
                    else 0L

                tx.update(
                    userRef,
                    mapOf(
                        "gems" to nextGems,
                        "totalGemsEarned" to current.totalGemsEarned + earnedDelta,
                        "totalGemsSpent" to current.totalGemsSpent + spentDelta,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val txDoc = userRef.collection("transactions").document()

                tx.set(
                    txDoc,
                    mapOf(
                        "userId" to target.userId,
                        "txType" to if (amount > 0) "OWNER_GRANT" else "OWNER_DEDUCT",
                        "amount" to amount,
                        "title" to if (amount > 0) "منحة جواهر من المالك" else "تعديل رصيد من المالك",
                        "relatedUserId" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun ownerSetUserBanned(
        target: UserAccount,
        banned: Boolean
    ): Result<Unit> {
        if (
            target.role == UserRole.OWNER.name ||
            target.email.equals(VERIFIED_OWNER_EMAIL, ignoreCase = true)
        ) {
            return Result.failure(IllegalStateException("لا يمكن حظر المالك"))
        }

        return try {
            val batch = db.batch()

            batch.update(
                db.collection("users").document(target.userId),
                mapOf(
                    "banned" to banned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.update(
                db.collection("public_profiles").document(target.userId),
                mapOf(
                    "banned" to banned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                OperationType.UPDATE,
                "users/${target.userId}"
            )
            Result.failure(e)
        }
    }

    suspend fun ownerSetModeratorRole(
        target: UserAccount,
        makeModerator: Boolean
    ): Result<Unit> {
        if (
            target.role == UserRole.OWNER.name ||
            target.email.equals(VERIFIED_OWNER_EMAIL, ignoreCase = true)
        ) {
            return Result.failure(
                IllegalStateException("لا يمكن تعديل دور المالك")
            )
        }

        val nextRole =
            if (makeModerator) UserRole.MODERATOR.name else UserRole.USER.name

        return try {
            val batch = db.batch()

            batch.update(
                db.collection("users").document(target.userId),
                mapOf(
                    "role" to nextRole,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.update(
                db.collection("public_profiles").document(target.userId),
                mapOf(
                    "role" to nextRole,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                OperationType.UPDATE,
                "users/${target.userId}"
            )
            Result.failure(e)
        }
    }

    suspend fun ownerPublishAnnouncement(
        title: String,
        body: String
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val cleanTitle = title.trim().take(120)
        val cleanBody = body.trim().take(1000)

        if (cleanTitle.length < 2 || cleanBody.length < 2) {
            return Result.failure(
                IllegalArgumentException("يرجى إدخال عنوان ونص الإعلان")
            )
        }

        val ref = db.collection("announcements").document()

        return try {
            ref.set(
                mapOf(
                    "title" to cleanTitle,
                    "body" to cleanBody,
                    "authorUid" to uid,
                    "published" to true,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun ownerUpdateAppConfig(
        roomCreationCost: Long,
        ownerDailyReward: Long,
        userDailyReward: Long,
        maintenanceMode: Boolean
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val ref = db.collection("app_config").document("settings")

        return try {
            ref.set(
                mapOf(
                    "ownerUid" to uid,
                    "roomCreationCost" to roomCreationCost.coerceIn(0L, 1_000_000L),
                    "ownerDailyReward" to ownerDailyReward.coerceIn(0L, 10_000_000L),
                    "userDailyReward" to userDailyReward.coerceIn(0L, 1_000_000L),
                    "maintenanceMode" to maintenanceMode,
                    "publicConfig" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }
}

