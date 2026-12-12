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
import kotlin.random.Random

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
            ?: throw IllegalStateException("يجب تسجيل الدخول أولاً.")

    fun currentBaghdadDayIndex(): Long =
        (System.currentTimeMillis() + 10_800_000L) / 86_400_000L

    private fun isVerifiedOwnerUser(): Boolean {
        val u = auth.currentUser ?: return false
        return u.email.equals(VERIFIED_OWNER_EMAIL, ignoreCase = true) && u.isEmailVerified
    }

    suspend fun ensureUserInitialized(): Result<UserAccount> {
        val currentUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))

        val uid = currentUser.uid
        val userRef = db.collection("users").document(uid)
        val publicRef = db.collection("public_profiles").document(uid)

        return try {
            val snap = userRef.get().await()
            val isVerifiedOwner = isVerifiedOwnerUser()

            if (!snap.exists()) {
                val baseName = currentUser.displayName?.takeIf { it.isNotBlank() }
                    ?: if (isVerifiedOwner) "أشرف" else "عضو الديوان"
                val safeDisplayName = baseName.take(45)
                val emailPrefix = currentUser.email
                    ?.substringBefore("@")
                    ?.replace(Regex("[^a-zA-Z0-9_]"), "") ?: ""
                val username = (emailPrefix.ifBlank { "user_${uid.take(6)}" }).take(28)
                val role = if (isVerifiedOwner) UserRole.OWNER.name else UserRole.USER.name
                val avatarUrl = currentUser.photoUrl?.toString()?.take(119_000) ?: ""
                val phone = currentUser.phoneNumber.orEmpty().take(30)
                val initialCode = if (isVerifiedOwner) OWNER_REFERRAL_CODE else ""

                val batch = db.batch()
                val userPayload = mapOf(
                    "userId" to uid,
                    "email" to (currentUser.email ?: ""),
                    "phoneNumber" to phone,
                    "countryCode" to "+964",
                    "referralCode" to initialCode,
                    "referredByCode" to "",
                    "registrationCompleted" to false,
                    "displayName" to safeDisplayName,
                    "username" to username,
                    "bio" to if (isVerifiedOwner) "مؤسس ومالك تطبيق ديوان الأصدقاء" else "عضو في ديوان الأصدقاء",
                    "avatarKey" to AvatarPreset.CROWN_GOLD.key,
                    "avatarUrl" to avatarUrl,
                    "avatarFrameKey" to AvatarFramePreset.PURPLE_ROSES.key,
                    "nameColorKey" to NameColorPreset.PINK.key,
                    "profileBgKey" to ProfileBgPreset.VIOLET_ROSES.key,
                    "profileBgUrl" to "",
                    "fcmToken" to "",
                    "role" to role,
                    "banned" to false,
                    "online" to true,
                    "gems" to 0L,
                    "totalGemsEarned" to 0L,
                    "totalGemsSpent" to 0L,
                    "points" to 0L,
                    "totalPointsEarned" to 0L,
                    "totalPointsSpent" to 0L,
                    "lastClaimDayIndex" to 0L,
                    "disableFriendRequests" to false,
                    "hideProfileInfo" to false,
                    "vibrationEnabled" to false,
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
                    "referralCode" to initialCode,
                    "displayName" to safeDisplayName,
                    "username" to username,
                    "bio" to if (isVerifiedOwner) "مؤسس ومالك تطبيق ديوان الأصدقاء" else "عضو في ديوان الأصدقاء",
                    "avatarKey" to AvatarPreset.CROWN_GOLD.key,
                    "avatarUrl" to avatarUrl,
                    "avatarFrameKey" to AvatarFramePreset.PURPLE_ROSES.key,
                    "nameColorKey" to NameColorPreset.PINK.key,
                    "profileBgKey" to ProfileBgPreset.VIOLET_ROSES.key,
                    "profileBgUrl" to "",
                    "role" to role,
                    "online" to true,
                    "banned" to false,
                    "discoverable" to true,
                    "disableFriendRequests" to false,
                    "hideProfileInfo" to false,
                    "giftsReceivedCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                batch.set(userRef, userPayload)
                batch.set(publicRef, publicPayload)

                if (isVerifiedOwner) {
                    batch.set(
                        db.collection("referral_codes").document(OWNER_REFERRAL_CODE),
                        mapOf(
                            "code" to OWNER_REFERRAL_CODE,
                            "ownerUid" to uid,
                            "displayName" to safeDisplayName,
                            "createdAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    )
                    batch.set(
                        db.collection("app_config").document("settings"),
                        mapOf(
                            "ownerUid" to uid,
                            "roomCreationCost" to 50_000L,
                            "ownerDailyReward" to 100_000L,
                            "userDailyReward" to 20_000L,
                            "maintenanceMode" to false,
                            "publicConfig" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    )
                }

                batch.commit().await()

                val created = userRef.get().await().toObject(
                    UserAccount::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserAccount(userId = uid, displayName = safeDisplayName, username = username, role = role)

                Result.success(created)
            } else {
                val account = snap.toObject(
                    UserAccount::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: return Result.failure(IllegalStateException("تعذر قراءة بيانات الحساب"))

                if (!account.banned) {
                    val batch = db.batch()
                    batch.update(
                        userRef,
                        mapOf("online" to true, "updatedAt" to FieldValue.serverTimestamp())
                    )
                    batch.set(
                        publicRef,
                        mapOf(
                            "userId" to uid,
                            "referralCode" to account.referralCode,
                            "displayName" to account.displayName,
                            "username" to account.username,
                            "bio" to account.bio,
                            "avatarKey" to account.avatarKey,
                            "avatarUrl" to account.avatarUrl,
                            "avatarFrameKey" to account.avatarFrameKey,
                            "nameColorKey" to account.nameColorKey,
                            "profileBgKey" to account.profileBgKey,
                            "profileBgUrl" to account.profileBgUrl,
                            "role" to account.role,
                            "online" to true,
                            "banned" to account.banned,
                            "discoverable" to true,
                            "disableFriendRequests" to account.disableFriendRequests,
                            "hideProfileInfo" to account.hideProfileInfo,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    )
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

    suspend fun completeRegistration(
        displayName: String,
        emailOrPhone: String,
        countryCode: String,
        referredByCode: String,
        newAccountCode: String,
        passwordHash: String
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val isOwner = isVerifiedOwnerUser()
        val finalCode = if (isOwner) OWNER_REFERRAL_CODE else newAccountCode.trim()
        val cleanName = displayName.trim().take(50)
        val cleanContact = emailOrPhone.trim().take(120)
        val cleanInviter = referredByCode.trim().take(16)

        if (cleanName.length < 2) return Result.failure(IllegalArgumentException("الاسم قصير جداً"))
        if (!isOwner && cleanInviter != OWNER_REFERRAL_CODE) {
            return Result.failure(IllegalArgumentException("يجب إدخال رمز إحالة المالك (1) لإتمام التسجيل"))
        }
        if (!isOwner && finalCode == OWNER_REFERRAL_CODE) {
            return Result.failure(IllegalArgumentException("الكود 1 محجوز للمالك فقط"))
        }
        if (passwordHash.isBlank() || passwordHash.length > 160) {
            return Result.failure(IllegalArgumentException("يرجى إدخال كلمة مرور صالحة لحفظ الحساب"))
        }

        val codeRef = db.collection("referral_codes").document(finalCode)
        val userRef = db.collection("users").document(uid)
        val publicRef = db.collection("public_profiles").document(uid)

        val isEmail = cleanContact.contains("@")
        val cleanUsername = ("u_${finalCode}_${uid.take(4)}").replace(Regex("[^a-zA-Z0-9_]"), "").take(28)

        return try {
            db.runTransaction { tx ->
                val codeSnap = tx.get(codeRef)
                if (codeSnap.exists() && codeSnap.getString("ownerUid") != uid) {
                    throw IllegalStateException("هذا الكود ($finalCode) مستخدم بالفعل، اختر كوداً آخر")
                }

                tx.set(
                    codeRef,
                    mapOf(
                        "code" to finalCode,
                        "ownerUid" to uid,
                        "displayName" to cleanName,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val userUpdates = buildMap<String, Any> {
                    put("displayName", cleanName)
                    put("username", cleanUsername)
                    if (isEmail) put("email", cleanContact) else put("phoneNumber", cleanContact)
                    put("countryCode", countryCode.take(10))
                    put("referralCode", finalCode)
                    put("referredByCode", cleanInviter.ifBlank { OWNER_REFERRAL_CODE })
                    put("passwordHash", passwordHash)
                    put("registrationCompleted", true)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                tx.update(userRef, userUpdates)

                tx.set(
                    publicRef,
                    mapOf(
                        "referralCode" to finalCode,
                        "displayName" to cleanName,
                        "username" to cleanUsername,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun updatePasswordHash(passwordHash: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (passwordHash.isBlank() || passwordHash.length > 160) {
            return Result.failure(IllegalArgumentException("كلمة المرور غير صالحة"))
        }
        val userRef = db.collection("users").document(uid)
        return try {
            userRef.update(
                mapOf(
                    "passwordHash" to passwordHash,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun fetchAccountForRecovery(): Result<UserAccount?> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val userRef = db.collection("users").document(uid)
        return try {
            val snap = userRef.get().await()
            if (!snap.exists()) {
                Result.success(null)
            } else {
                val account = snap.toObject(
                    UserAccount::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                Result.success(account)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun setOnlineStatus(isOnline: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("users").document(uid),
                mapOf("online" to isOnline, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("public_profiles").document(uid),
                mapOf("online" to isOnline, "updatedAt" to FieldValue.serverTimestamp())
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
                .map { it.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.GET, path)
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
                    snap.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { !it.banned }
                        .sortedWith(compareByDescending<PublicProfile> { it.online }.thenByDescending { it.giftsReceivedCount })
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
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
                    snap.toObjects(GemTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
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
                    snap.toObjects(ReceivedGift::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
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
                    snap.toObjects(FriendLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeIncomingFriendRequests(uid: String): Flow<List<FriendRequest>> = flow {
        val path = "friend_requests"
        emitAll(
            db.collection(path)
                .whereEqualTo("toUid", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeOutgoingFriendRequests(uid: String): Flow<List<FriendRequest>> = flow {
        val path = "friend_requests"
        emitAll(
            db.collection(path)
                .whereEqualTo("fromUid", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun dmThreadId(uid1: String, uid2: String): String =
        listOf(uid1, uid2).sorted().joinToString("_")

    fun observeDirectMessages(myUid: String, otherUid: String): Flow<List<DirectMessage>> = flow {
        val threadId = dmThreadId(myUid, otherUid)
        val path = "dm_threads/$threadId/messages"
        emitAll(
            db.collection("dm_threads").document(threadId).collection("messages")
                .snapshots()
                .map { snap ->
                    snap.toObjects(DirectMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == myUid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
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
                    snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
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
                    snap.toObjects(Announcement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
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
                    snap.toObject(AppConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: AppConfig()
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeSupportTickets(uid: String, isAdminOrMod: Boolean): Flow<List<SupportTicket>> = flow {
        val path = "support_tickets"
        val query = if (isAdminOrMod) db.collection(path) else db.collection(path).whereEqualTo("userId", uid)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(SupportTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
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
                    snap.toObjects(SupportReply::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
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
                    snap.toObjects(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.points + it.gems }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    // ---- Rewards & Wheel ----

    suspend fun claimDailyReward(): Result<Pair<Long, Long>> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val userRef = db.collection("users").document(uid)
        val todayBaghdad = currentBaghdadDayIndex()

        return try {
            val pair = db.runTransaction { tx ->
                val snap = tx.get(userRef)
                val account = snap.toObject(UserAccount::class.java)
                    ?: throw IllegalStateException("الحساب غير موجود")
                if (account.banned) throw IllegalStateException("الحساب محظور")
                if (account.lastClaimDayIndex >= todayBaghdad) {
                    throw IllegalStateException("تم استلام مكافأة اليوم بالفعل حسب توقيت بغداد")
                }

                val isOwner = isVerifiedOwnerUser()
                val gemsReward = if (isOwner) 100_000L else 20_000L
                val pointsReward = if (isOwner) 100_000L else 20_000L

                tx.update(
                    userRef,
                    mapOf(
                        "gems" to account.gems + gemsReward,
                        "totalGemsEarned" to account.totalGemsEarned + gemsReward,
                        "points" to account.points + pointsReward,
                        "totalPointsEarned" to account.totalPointsEarned + pointsReward,
                        "lastClaimDayIndex" to todayBaghdad,
                        "lastClaimAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val txGems = userRef.collection("transactions").document()
                tx.set(
                    txGems,
                    mapOf(
                        "userId" to uid,
                        "txType" to "DAILY_REWARD",
                        "amount" to gemsReward,
                        "currency" to GiftCurrency.GEMS.name,
                        "title" to "المكافأة اليومية: جواهر (توقيت بغداد)",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                val txPts = userRef.collection("transactions").document()
                tx.set(
                    txPts,
                    mapOf(
                        "userId" to uid,
                        "txType" to "DAILY_REWARD",
                        "amount" to pointsReward,
                        "currency" to GiftCurrency.POINTS.name,
                        "title" to "المكافأة اليومية: نقاط (توقيت بغداد)",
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
                            "title" to "مكافأة ديوان الأصدقاء اليومية 💎✨",
                            "body" to "تمت إضافة $gemsReward جوهرة و $pointsReward نقطة إلى رصيدك!",
                            "read" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                gemsReward to pointsReward
            }.await()
            Result.success(pair)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun claimWheelOfFortunePrize(prizePoints: Long): Result<Long> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val validPrizes = listOf(500L, 1_000L, 2_500L, 5_000L, 10_000L, 20_000L)
        if (prizePoints !in validPrizes) {
            return Result.failure(IllegalArgumentException("قيمة جائزة العجلة غير صالحة"))
        }
        val userRef = db.collection("users").document(uid)
        return try {
            db.runTransaction { tx ->
                val account = tx.get(userRef).toObject(UserAccount::class.java)
                    ?: throw IllegalStateException("الحساب غير موجود")
                if (account.banned) throw IllegalStateException("الحساب محظور")

                tx.update(
                    userRef,
                    mapOf(
                        "points" to account.points + prizePoints,
                        "totalPointsEarned" to account.totalPointsEarned + prizePoints,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    userRef.collection("transactions").document(),
                    mapOf(
                        "userId" to uid,
                        "txType" to "WHEEL_SPIN",
                        "amount" to prizePoints,
                        "currency" to GiftCurrency.POINTS.name,
                        "title" to "ربح من عجلة الحظ 🎡 (+$prizePoints نقطة)",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(prizePoints)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    // ---- Profile & Privacy ----

    suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarKey: String,
        avatarUrl: String,
        avatarFrameKey: String,
        nameColorKey: String,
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
        val safeAvatarUrl = avatarUrl.take(119_000)
        val safeBgKey = ProfileBgPreset.fromKey(profileBgKey).key
        val safeBgUrl = profileBgUrl.take(179_000)
        val safeFrameKey = AvatarFramePreset.fromKey(avatarFrameKey).key
        val safeColorKey = NameColorPreset.fromKey(nameColorKey).key

        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("الاسم مطلوب"))
        if (cleanUser.length < 2) return Result.failure(IllegalArgumentException("اسم المستخدم قصير جداً"))

        val userRef = db.collection("users").document(uid)
        val publicRef = db.collection("public_profiles").document(uid)

        return try {
            db.runTransaction { tx ->
                val current = tx.get(userRef).toObject(UserAccount::class.java)
                    ?: throw IllegalStateException("تعذر قراءة الحساب")
                val nameChanged = cleanName != current.displayName
                if (nameChanged && current.lastNameChangeAt != null) {
                    val elapsedMs = System.currentTimeMillis() - current.lastNameChangeAt.toDate().time
                    val twelveDaysMs = 12L * 86_400_000L
                    if (elapsedMs < twelveDaysMs) {
                        val remainingDays = ((twelveDaysMs - elapsedMs) / 86_400_000L) + 1L
                        throw IllegalStateException(
                            "لا يمكنك تغيير اسمك. انتظر 12 يوماً (المتبقي $remainingDays يوم)"
                        )
                    }
                }

                val userMap = buildMap<String, Any> {
                    put("displayName", cleanName)
                    if (nameChanged) put("lastNameChangeAt", FieldValue.serverTimestamp())
                    put("username", cleanUser)
                    put("bio", cleanBio)
                    put("avatarKey", avatarKey)
                    put("avatarUrl", safeAvatarUrl)
                    put("avatarFrameKey", safeFrameKey)
                    put("nameColorKey", safeColorKey)
                    put("profileBgKey", safeBgKey)
                    put("profileBgUrl", safeBgUrl)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                tx.update(userRef, userMap)

                tx.update(
                    publicRef,
                    mapOf(
                        "displayName" to cleanName,
                        "username" to cleanUser,
                        "bio" to cleanBio,
                        "avatarKey" to avatarKey,
                        "avatarUrl" to safeAvatarUrl,
                        "avatarFrameKey" to safeFrameKey,
                        "nameColorKey" to safeColorKey,
                        "profileBgKey" to safeBgKey,
                        "profileBgUrl" to safeBgUrl,
                        "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun updatePrivacyAndDeviceSettings(
        disableFriendRequests: Boolean,
        hideProfileInfo: Boolean,
        vibrationEnabled: Boolean
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "disableFriendRequests" to disableFriendRequests,
                    "hideProfileInfo" to hideProfileInfo,
                    "vibrationEnabled" to vibrationEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("public_profiles").document(uid),
                mapOf(
                    "disableFriendRequests" to disableFriendRequests,
                    "hideProfileInfo" to hideProfileInfo,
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
                mapOf("fcmToken" to safeToken, "updatedAt" to FieldValue.serverTimestamp())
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

    // ---- Referral Lookup, Friend Requests & Image Chat ----

    suspend fun findUserByReferralCode(code: String): Result<PublicProfile?> {
        val clean = code.trim()
        if (clean.isEmpty()) return Result.success(null)
        return try {
            val codeSnap = db.collection("referral_codes").document(clean).get().await()
            val ownerUid = codeSnap.getString("ownerUid")
            if (!ownerUid.isNullOrBlank()) {
                val profile = db.collection("public_profiles").document(ownerUid).get().await()
                    .toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                return Result.success(profile)
            }
            val querySnap = db.collection("public_profiles")
                .whereEqualTo("referralCode", clean)
                .limit(1)
                .get()
                .await()
            val found = querySnap.documents.firstOrNull()?.toObject(
                PublicProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(found)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendFriendRequest(sender: UserAccount, target: PublicProfile): Result<Boolean> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (target.userId == uid) {
            return Result.failure(IllegalArgumentException("لا يمكنك إرسال طلب صداقة لنفسك"))
        }
        // Disable Friendship privacy: sender receives nothing and no request is delivered
        if (target.disableFriendRequests) {
            return Result.success(false)
        }
        val requestId = "${uid}_${target.userId}"
        val reqRef = db.collection("friend_requests").document(requestId)
        return try {
            val freshTarget = db.collection("public_profiles").document(target.userId).get().await()
                .toObject(PublicProfile::class.java)
            if (freshTarget?.disableFriendRequests == true) {
                return Result.success(false)
            }

            reqRef.set(
                mapOf(
                    "fromUid" to uid,
                    "toUid" to target.userId,
                    "fromName" to sender.displayName.ifBlank { "عضو" }.take(50),
                    "fromUsername" to sender.username.ifBlank { "user" }.take(30),
                    "fromReferralCode" to sender.referralCode.take(16),
                    "fromAvatarKey" to sender.avatarKey,
                    "fromAvatarUrl" to sender.avatarUrl.take(119_000),
                    "status" to "PENDING",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val notifRef = db.collection("users").document(target.userId).collection("notifications").document()
            notifRef.set(
                mapOf(
                    "userId" to target.userId,
                    "notifType" to "FRIEND_REQUEST",
                    "title" to "طلب صداقة جديد 🤝",
                    "body" to "أرسل لك ${sender.displayName} (كود: ${sender.referralCode}) طلب صداقة",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, reqRef.path)
            Result.failure(e)
        }
    }

    suspend fun acceptFriendRequest(request: FriendRequest, myAccount: UserAccount): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val batch = db.batch()
            // Add sender to my friends
            batch.set(
                db.collection("users").document(uid).collection("friends").document(request.fromUid),
                mapOf(
                    "userId" to uid,
                    "friendUid" to request.fromUid,
                    "friendName" to request.fromName.take(50),
                    "friendUsername" to request.fromUsername.take(30),
                    "friendReferralCode" to request.fromReferralCode.take(16),
                    "friendAvatarKey" to request.fromAvatarKey,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            // Add me to sender's friends
            batch.set(
                db.collection("users").document(request.fromUid).collection("friends").document(uid),
                mapOf(
                    "userId" to request.fromUid,
                    "friendUid" to uid,
                    "friendName" to myAccount.displayName.ifBlank { "عضو" }.take(50),
                    "friendUsername" to myAccount.username.ifBlank { "user" }.take(30),
                    "friendReferralCode" to myAccount.referralCode.take(16),
                    "friendAvatarKey" to myAccount.avatarKey,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            // Keep request marked ACCEPTED/CONTACTED so user can also delete it cleanly even after contacting!
            batch.update(
                db.collection("friend_requests").document(request.id),
                mapOf("status" to "CONTACTED")
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "friend_requests/${request.id}")
            Result.failure(e)
        }
    }

    suspend fun deleteFriendRequest(requestId: String): Result<Unit> {
        val ref = db.collection("friend_requests").document(requestId)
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

    suspend fun removeFriend(friendUid: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection("users").document(uid).collection("friends").document(friendUid)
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

    suspend fun sendDirectMessage(
        sender: UserAccount,
        recipientUid: String,
        text: String,
        imageUrl: String = ""
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanText = text.trim().take(1000)
        val cleanImage = imageUrl.take(119_000)
        if (cleanText.isEmpty() && cleanImage.isEmpty()) {
            return Result.failure(IllegalArgumentException("اكتب رسالة أو اختر صورة للإرسال"))
        }
        val threadId = dmThreadId(uid, recipientUid)
        val threadRef = db.collection("dm_threads").document(threadId)
        val msgRef = threadRef.collection("messages").document()
        return try {
            val batch = db.batch()
            batch.set(
                threadRef,
                mapOf(
                    "participantIds" to listOf(uid, recipientUid).sorted(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
            batch.set(
                msgRef,
                mapOf(
                    "threadId" to threadId,
                    "senderId" to uid,
                    "senderName" to sender.displayName.ifBlank { "عضو" }.take(50),
                    "recipientId" to recipientUid,
                    "text" to cleanText,
                    "imageUrl" to cleanImage,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notifId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection("users").document(uid).collection("notifications").document(notifId)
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

    suspend fun createSupportTicket(userName: String, subject: String, description: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanSubject = subject.trim().take(120)
        val cleanDesc = description.trim().take(1500)
        if (cleanSubject.length < 2 || cleanDesc.length < 3) {
            return Result.failure(IllegalArgumentException("يرجى كتابة عنوان ووصف واضحين للمشكلة"))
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
        if (cleanMsg.isEmpty()) return Result.failure(IllegalArgumentException("الرسالة فارغة"))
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
                batch.set(
                    db.collection("users").document(ticket.userId).collection("notifications").document(),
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

    suspend fun ownerGrantBalance(
        target: UserAccount,
        gemsDelta: Long,
        pointsDelta: Long
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (gemsDelta == 0L && pointsDelta == 0L) {
            return Result.failure(IllegalArgumentException("أدخل كمية من الجواهر أو النقاط"))
        }
        val userRef = db.collection("users").document(target.userId)
        return try {
            db.runTransaction { tx ->
                val current = tx.get(userRef).toObject(UserAccount::class.java)
                    ?: throw IllegalStateException("المستخدم غير موجود")

                val nextGems = (current.gems + gemsDelta).coerceAtLeast(0L)
                val nextPoints = (current.points + pointsDelta).coerceAtLeast(0L)
                val gemsEarnedDelta = if (gemsDelta > 0) gemsDelta else 0L
                val gemsSpentDelta = if (gemsDelta < 0) (current.gems - nextGems).coerceAtLeast(0L) else 0L
                val ptsEarnedDelta = if (pointsDelta > 0) pointsDelta else 0L
                val ptsSpentDelta = if (pointsDelta < 0) (current.points - nextPoints).coerceAtLeast(0L) else 0L

                tx.update(
                    userRef,
                    mapOf(
                        "gems" to nextGems,
                        "totalGemsEarned" to current.totalGemsEarned + gemsEarnedDelta,
                        "totalGemsSpent" to current.totalGemsSpent + gemsSpentDelta,
                        "points" to nextPoints,
                        "totalPointsEarned" to current.totalPointsEarned + ptsEarnedDelta,
                        "totalPointsSpent" to current.totalPointsSpent + ptsSpentDelta,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (gemsDelta != 0L) {
                    tx.set(
                        userRef.collection("transactions").document(),
                        mapOf(
                            "userId" to target.userId,
                            "txType" to if (gemsDelta > 0) "OWNER_GRANT" else "OWNER_DEDUCT",
                            "amount" to gemsDelta,
                            "currency" to GiftCurrency.GEMS.name,
                            "title" to if (gemsDelta > 0) "منحة جواهر من المالك" else "تعديل جواهر من المالك",
                            "relatedUserId" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (pointsDelta != 0L) {
                    tx.set(
                        userRef.collection("transactions").document(),
                        mapOf(
                            "userId" to target.userId,
                            "txType" to if (pointsDelta > 0) "OWNER_GRANT" else "OWNER_DEDUCT",
                            "amount" to pointsDelta,
                            "currency" to GiftCurrency.POINTS.name,
                            "title" to if (pointsDelta > 0) "منحة نقاط من المالك" else "تعديل نقاط من المالك",
                            "relatedUserId" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun ownerSetUserBanned(target: UserAccount, banned: Boolean): Result<Unit> {
        if (target.role == UserRole.OWNER.name || target.email.equals(VERIFIED_OWNER_EMAIL, ignoreCase = true)) {
            return Result.failure(IllegalStateException("لا يمكن حظر المالك"))
        }
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("users").document(target.userId),
                mapOf("banned" to banned, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("public_profiles").document(target.userId),
                mapOf("banned" to banned, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${target.userId}")
            Result.failure(e)
        }
    }

    suspend fun ownerSetModeratorRole(target: UserAccount, makeModerator: Boolean): Result<Unit> {
        if (target.role == UserRole.OWNER.name || target.email.equals(VERIFIED_OWNER_EMAIL, ignoreCase = true)) {
            return Result.failure(IllegalStateException("لا يمكن تعديل دور المالك"))
        }
        val nextRole = if (makeModerator) UserRole.MODERATOR.name else UserRole.USER.name
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("users").document(target.userId),
                mapOf("role" to nextRole, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("public_profiles").document(target.userId),
                mapOf("role" to nextRole, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${target.userId}")
            Result.failure(e)
        }
    }

    suspend fun ownerPublishAnnouncement(title: String, body: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanTitle = title.trim().take(120)
        val cleanBody = body.trim().take(1000)
        if (cleanTitle.length < 2 || cleanBody.length < 2) {
            return Result.failure(IllegalArgumentException("يرجى إدخال عنوان ونص الإعلان"))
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
