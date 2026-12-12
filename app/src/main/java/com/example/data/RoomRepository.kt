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
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class RoomRepository(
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

    private fun isVerifiedOwnerUser(): Boolean {
        val u = auth.currentUser ?: return false
        return u.email.equals(VERIFIED_OWNER_EMAIL, ignoreCase = true) && u.isEmailVerified
    }

    fun observeActiveRooms(): Flow<List<ChatRoom>> = flow {
        val uid = requireUserId()
        val path = "rooms"
        emitAll(
            db.collection(path)
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.memberCount }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeRoom(roomId: String): Flow<ChatRoom?> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId"
        emitAll(
            db.collection("rooms").document(roomId)
                .snapshots()
                .map { it.toObject(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeRoomMessages(roomId: String): Flow<List<RoomMessage>> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId/messages"
        emitAll(
            db.collection("rooms").document(roomId).collection("messages")
                .whereEqualTo("roomId", roomId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RoomMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    fun observeRoomMembers(roomId: String): Flow<List<RoomMember>> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId/members"
        emitAll(
            db.collection("rooms").document(roomId).collection("members")
                .whereEqualTo("roomId", roomId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RoomMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.joinedAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeMicSeats(roomId: String): Flow<List<MicSeat>> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId/mic_seats"
        emitAll(
            db.collection("rooms").document(roomId).collection("mic_seats")
                .whereEqualTo("roomId", roomId)
                .snapshots()
                .map { snap ->
                    val byIndex = snap.toObjects(MicSeat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .associateBy { it.seatIndex }
                    (0..3).map { idx ->
                        byIndex[idx] ?: MicSeat(id = idx.toString(), roomId = roomId, seatIndex = idx)
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeRoomRoulette(roomId: String): Flow<RoomRouletteState> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId/roulette/current"
        emitAll(
            db.collection("rooms").document(roomId).collection("roulette").document("current")
                .snapshots()
                .map { snap ->
                    snap.toObject(RoomRouletteState::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: RoomRouletteState(roomId = roomId)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeGlobalGiftEvents(): Flow<List<GlobalGiftEvent>> = flow {
        val uid = requireUserId()
        val path = "global_gift_events"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(GlobalGiftEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                        .take(5)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeIncomingSignals(roomId: String, myUid: String): Flow<List<WebRtcSignal>> = flow {
        val path = "rooms/$roomId/webrtc_signals"
        emitAll(
            db.collection("rooms").document(roomId).collection("webrtc_signals")
                .whereEqualTo("toUid", myUid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WebRtcSignal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun createRoom(
        name: String,
        description: String,
        coverKey: String,
        coverUrl: String,
        creatorAccount: UserAccount
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanName = name.trim().take(60)
        val cleanDesc = description.trim().take(240)
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("اسم الغرفة يجب أن يكون حرفين على الأقل"))
        }
        val roomRef = db.collection("rooms").document()
        val userRef = db.collection("users").document(uid)
        val isVerifiedOwner = isVerifiedOwnerUser()
        val generatedRoomCode = if (isVerifiedOwner) OWNER_REFERRAL_CODE else Random.nextInt(1000, 9999).toString()

        return try {
            db.runTransaction { tx ->
                val account = tx.get(userRef).toObject(UserAccount::class.java)
                    ?: throw IllegalStateException("تعذر التحقق من الحساب")
                if (account.banned) throw IllegalStateException("الحساب محظور")

                if (!isVerifiedOwner) {
                    if (account.gems < 50_000L) {
                        throw IllegalStateException("رصيدك غير كافٍ. يتطلب إنشاء الغرفة 50,000 جوهرة.")
                    }
                    tx.update(
                        userRef,
                        mapOf(
                            "gems" to account.gems - 50_000L,
                            "totalGemsSpent" to account.totalGemsSpent + 50_000L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        userRef.collection("transactions").document(),
                        mapOf(
                            "userId" to uid,
                            "txType" to "ROOM_CREATED",
                            "amount" to -50_000L,
                            "currency" to GiftCurrency.GEMS.name,
                            "title" to "إنشاء غرفة: $cleanName (كود $generatedRoomCode)",
                            "relatedRoomId" to roomRef.id,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val roomData = buildMap<String, Any> {
                    put("roomCode", generatedRoomCode)
                    put("name", cleanName)
                    put("description", cleanDesc)
                    put("coverKey", coverKey)
                    if (coverUrl.isNotBlank()) put("coverUrl", coverUrl.take(179_000))
                    put("creatorId", uid)
                    put("creatorName", creatorAccount.displayName.ifBlank { "عضو" }.take(50))
                    put("active", true)
                    put("locked", false)
                    put("micsLocked", false)
                    put("memberCount", 0L)
                    put("moderatorIds", listOf(uid))
                    put("bannedUserIds", emptyList<String>())
                    put("mutedUserIds", emptyList<String>())
                    put("roomOwnerEarnings", 0L)
                    put("appOwnerProfit", 0L)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                tx.set(roomRef, roomData)
            }.await()

            val setupBatch = db.batch()
            for (idx in 0..3) {
                setupBatch.set(
                    roomRef.collection("mic_seats").document(idx.toString()),
                    mapOf(
                        "roomId" to roomRef.id,
                        "seatIndex" to idx,
                        "occupantUid" to "",
                        "occupantName" to "",
                        "occupantAvatarKey" to AvatarPreset.CROWN_GOLD.key,
                        "occupantAvatarUrl" to "",
                        "occupantFrameKey" to AvatarFramePreset.PURPLE_ROSES.key,
                        "occupantNameColorKey" to NameColorPreset.PINK.key,
                        "micMuted" to false,
                        "adminMuted" to false,
                        "speaking" to false,
                        "locked" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            setupBatch.set(
                roomRef.collection("roulette").document("current"),
                mapOf(
                    "roomId" to roomRef.id,
                    "roundId" to 1L,
                    "status" to "WAITING",
                    "entryPoints" to 1000L,
                    "winnerPrizePoints" to 3600L,
                    "participants" to emptyList<Map<String, Any>>(),
                    "winnerUid" to "",
                    "winnerName" to "",
                    "winnerPrizeClaimed" to false,
                    "updatedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            setupBatch.commit().await()
            Result.success(roomRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, roomRef.path)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(roomId: String, account: UserAccount): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val roomRef = db.collection("rooms").document(roomId)
        val memberRef = roomRef.collection("members").document(uid)
        return try {
            db.runTransaction { tx ->
                val room = tx.get(roomRef).toObject(ChatRoom::class.java)
                    ?: throw IllegalStateException("الغرفة غير موجودة")
                if (!room.active) throw IllegalStateException("هذه الغرفة مغلقة حالياً")
                val isOwner = account.parsedRole == UserRole.OWNER
                if (!isOwner && uid in room.bannedUserIds) {
                    throw IllegalStateException("تم حظرك من دخول هذه الغرفة فقط")
                }
                if (!isOwner && room.locked && room.creatorId != uid && uid !in room.moderatorIds) {
                    throw IllegalStateException("الغرفة مقفلة حالياً من قبل الإدارة")
                }
                val existingMember = tx.get(memberRef).exists()
                val rRole = when {
                    room.creatorId == uid -> RoomRole.OWNER.name
                    uid in room.moderatorIds -> RoomRole.MOD.name
                    else -> RoomRole.MEMBER.name
                }
                tx.set(
                    memberRef,
                    mapOf(
                        "roomId" to roomId,
                        "userId" to uid,
                        "displayName" to account.displayName.ifBlank { "عضو" }.take(50),
                        "referralCode" to account.referralCode.take(16),
                        "avatarKey" to account.avatarKey,
                        "avatarUrl" to account.avatarUrl.take(119_000),
                        "avatarFrameKey" to account.avatarFrameKey,
                        "nameColorKey" to account.nameColorKey,
                        "role" to account.role,
                        "roomRole" to rRole,
                        "muted" to (!isOwner && uid in room.mutedUserIds),
                        "hideProfileInfo" to account.hideProfileInfo,
                        "disableFriendRequests" to account.disableFriendRequests,
                        "joinedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (!existingMember) {
                    tx.update(
                        roomRef,
                        mapOf(
                            "memberCount" to room.memberCount + 1L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, memberRef.path)
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(roomId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val roomRef = db.collection("rooms").document(roomId)
        val memberRef = roomRef.collection("members").document(uid)
        return try {
            val seatsSnap = roomRef.collection("mic_seats")
                .whereEqualTo("roomId", roomId)
                .get()
                .await()
            db.runTransaction { tx ->
                val room = tx.get(roomRef).toObject(ChatRoom::class.java)
                val memberExists = tx.get(memberRef).exists()
                if (memberExists) {
                    tx.delete(memberRef)
                    if (room != null && room.memberCount > 0L) {
                        tx.update(
                            roomRef,
                            mapOf(
                                "memberCount" to (room.memberCount - 1L).coerceAtLeast(0L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                seatsSnap.documents.forEach { doc ->
                    val seat = doc.toObject(MicSeat::class.java)
                    if (seat != null && seat.occupantUid == uid) {
                        tx.update(
                            doc.reference,
                            mapOf(
                                "occupantUid" to "",
                                "occupantName" to "",
                                "occupantAvatarUrl" to "",
                                "micMuted" to false,
                                "adminMuted" to false,
                                "speaking" to false,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, memberRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(roomId: String, account: UserAccount, text: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanText = text.trim().take(800)
        if (cleanText.isEmpty()) return Result.failure(IllegalArgumentException("الرسالة فارغة"))
        val msgRef = db.collection("rooms").document(roomId).collection("messages").document()
        return try {
            msgRef.set(
                mapOf(
                    "roomId" to roomId,
                    "senderId" to uid,
                    "senderName" to account.displayName.ifBlank { "عضو" }.take(50),
                    "senderAvatarKey" to account.avatarKey,
                    "senderRole" to account.role,
                    "senderNameColorKey" to account.nameColorKey,
                    "msgType" to "TEXT",
                    "text" to cleanText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(roomId: String, messageId: String): Result<Unit> {
        val ref = db.collection("rooms").document(roomId).collection("messages").document(messageId)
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

    suspend fun clearAllRoomMessages(roomId: String): Result<Unit> {
        val coll = db.collection("rooms").document(roomId).collection("messages")
        return try {
            val snap = coll.limit(200).get().await()
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, coll.path)
            Result.failure(e)
        }
    }

    suspend fun pinMessage(roomId: String, senderName: String, text: String): Result<Unit> {
        val ref = db.collection("rooms").document(roomId)
        return try {
            ref.update(
                mapOf(
                    "pinnedMessageText" to text.take(500),
                    "pinnedMessageSender" to senderName.take(50),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun sendGiftInRoom(
        room: ChatRoom,
        sender: UserAccount,
        recipientUid: String,
        recipientName: String,
        gift: GiftCatalogItem
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (recipientUid.isBlank()) return Result.failure(IllegalArgumentException("يرجى اختيار المستلم"))

        val roomRef = db.collection("rooms").document(room.id)
        val senderRef = db.collection("users").document(uid)
        val senderTxRef = senderRef.collection("transactions").document()
        val recipientGiftRef = db.collection("users").document(recipientUid).collection("received_gifts").document()
        val recipientPublicRef = db.collection("public_profiles").document(recipientUid)
        val roomMsgRef = roomRef.collection("messages").document()
        val recipientNotifRef = db.collection("users").document(recipientUid).collection("notifications").document()
        val globalEventRef = db.collection("global_gift_events").document()

        return try {
            db.runTransaction { tx ->
                val freshSender = tx.get(senderRef).toObject(UserAccount::class.java)
                    ?: throw IllegalStateException("تعذر التحقق من رصيد المرسل")
                val freshRoom = tx.get(roomRef).toObject(ChatRoom::class.java)
                    ?: throw IllegalStateException("الغرفة غير موجودة")
                val recipientPublicSnap = tx.get(recipientPublicRef)

                val isPoints = gift.currency == GiftCurrency.POINTS
                if (isPoints) {
                    if (freshSender.points < gift.price) {
                        throw IllegalStateException("رصيد النقاط غير كافٍ لإرسال ${gift.arabicName}")
                    }
                    tx.update(
                        senderRef,
                        mapOf(
                            "points" to freshSender.points - gift.price,
                            "totalPointsSpent" to freshSender.totalPointsSpent + gift.price,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    if (freshSender.gems < gift.price) {
                        throw IllegalStateException("رصيد الجواهر غير كافٍ لإرسال ${gift.arabicName}")
                    }
                    tx.update(
                        senderRef,
                        mapOf(
                            "gems" to freshSender.gems - gift.price,
                            "totalGemsSpent" to freshSender.totalGemsSpent + gift.price,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // 10% room creator support + 40% app owner profit
                val creatorShare10 = (gift.price * 10L) / 100L
                val ownerShare40 = (gift.price * 40L) / 100L
                tx.update(
                    roomRef,
                    mapOf(
                        "roomOwnerEarnings" to freshRoom.roomOwnerEarnings + creatorShare10,
                        "appOwnerProfit" to freshRoom.appOwnerProfit + ownerShare40,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    senderTxRef,
                    mapOf(
                        "userId" to uid,
                        "txType" to "GIFT_SENT",
                        "amount" to -gift.price,
                        "currency" to gift.currency.name,
                        "title" to "إرسال ${gift.emoji} ${gift.arabicName} إلى $recipientName",
                        "relatedUserId" to recipientUid,
                        "relatedRoomId" to room.id,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    recipientGiftRef,
                    mapOf(
                        "recipientId" to recipientUid,
                        "senderId" to uid,
                        "senderName" to freshSender.displayName.ifBlank { "عضو" }.take(50),
                        "roomId" to room.id,
                        "roomName" to room.name.take(80),
                        "giftKey" to gift.key,
                        "giftName" to gift.arabicName,
                        "cost" to gift.price,
                        "currency" to gift.currency.name,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                if (recipientPublicSnap.exists()) {
                    val currentGifts = recipientPublicSnap.getLong("giftsReceivedCount") ?: 0L
                    tx.update(
                        recipientPublicRef,
                        mapOf("giftsReceivedCount" to currentGifts + 1L, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
                val unitLabel = if (isPoints) "نقطة" else "جوهرة"
                tx.set(
                    roomMsgRef,
                    mapOf(
                        "roomId" to room.id,
                        "senderId" to uid,
                        "senderName" to freshSender.displayName.ifBlank { "عضو" }.take(50),
                        "senderAvatarKey" to freshSender.avatarKey,
                        "senderRole" to freshSender.role,
                        "senderNameColorKey" to freshSender.nameColorKey,
                        "msgType" to "GIFT",
                        "text" to "أرسل ${gift.emoji} ${gift.arabicName} (${gift.price} $unitLabel) إلى $recipientName",
                        "giftKey" to gift.key,
                        "recipientName" to recipientName.take(50),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    recipientNotifRef,
                    mapOf(
                        "userId" to recipientUid,
                        "notifType" to "GIFT",
                        "title" to "وصلتك هدية ${gift.emoji} ${gift.arabicName}",
                        "body" to "أرسلها لك ${freshSender.displayName} في غرفة ${room.name}",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                if (gift.isGlobalBroadcast) {
                    tx.set(
                        globalEventRef,
                        mapOf(
                            "senderId" to uid,
                            "senderName" to freshSender.displayName.ifBlank { "عضو" }.take(50),
                            "recipientName" to recipientName.take(50),
                            "roomId" to room.id,
                            "roomName" to room.name.take(80),
                            "giftKey" to gift.key,
                            "giftName" to gift.arabicName,
                            "cost" to gift.price,
                            "currency" to gift.currency.name,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, senderRef.path)
            Result.failure(e)
        }
    }

    // ---- 4-Player Room Roulette ----

    suspend fun configureRoomRoulette(
        roomId: String,
        entryPoints: Long,
        winnerPrizePoints: Long
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val rouletteRef = db.collection("rooms").document(roomId).collection("roulette").document("current")
        return try {
            rouletteRef.set(
                mapOf(
                    "roomId" to roomId,
                    "roundId" to System.currentTimeMillis() / 1000L,
                    "status" to "WAITING",
                    "entryPoints" to entryPoints.coerceIn(100L, 1_000_000L),
                    "winnerPrizePoints" to winnerPrizePoints.coerceIn(100L, 5_000_000L),
                    "participants" to emptyList<Map<String, Any>>(),
                    "winnerUid" to "",
                    "winnerName" to "",
                    "winnerPrizeClaimed" to false,
                    "updatedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, rouletteRef.path)
            Result.failure(e)
        }
    }

    suspend fun joinRoomRoulette(roomId: String, account: UserAccount): Result<RoomRouletteState> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val roomRef = db.collection("rooms").document(roomId)
        val rouletteRef = roomRef.collection("roulette").document("current")
        val userRef = db.collection("users").document(uid)

        return try {
            val resultState = db.runTransaction { tx ->
                val freshRoom = tx.get(roomRef).toObject(ChatRoom::class.java)
                    ?: throw IllegalStateException("الغرفة غير موجودة")
                val freshUser = tx.get(userRef).toObject(UserAccount::class.java)
                    ?: throw IllegalStateException("تعذر التحقق من حسابك")
                val stateSnap = tx.get(rouletteRef)
                val state = stateSnap.toObject(RoomRouletteState::class.java)
                    ?: RoomRouletteState(roomId = roomId)

                if (state.status == "FINISHED") {
                    throw IllegalStateException("انتهت هذه الجولة، اضغط جولة جديدة للبدء")
                }
                val currentEntries = state.parsedParticipants()
                if (currentEntries.any { it.uid == uid }) {
                    throw IllegalStateException("أنت مشارك بالفعل في هذه الجولة!")
                }
                if (currentEntries.size >= 4) {
                    throw IllegalStateException("الجولة مكتملة (4 لاعبين)")
                }
                if (freshUser.points < state.entryPoints) {
                    throw IllegalStateException("رصيد النقاط غير كافٍ للدخول (${state.entryPoints} نقطة مطلوبة)")
                }

                // Deduct entry points from participant
                tx.update(
                    userRef,
                    mapOf(
                        "points" to freshUser.points - state.entryPoints,
                        "totalPointsSpent" to freshUser.totalPointsSpent + state.entryPoints,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    userRef.collection("transactions").document(),
                    mapOf(
                        "userId" to uid,
                        "txType" to "ROULETTE_JOIN",
                        "amount" to -state.entryPoints,
                        "currency" to GiftCurrency.POINTS.name,
                        "title" to "مشاركة في روليت غرفة ${freshRoom.name}",
                        "relatedRoomId" to roomId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val updatedList = currentEntries + RouletteSlotEntry(
                    uid = uid,
                    displayName = freshUser.displayName.ifBlank { "لاعب" }.take(40),
                    avatarKey = freshUser.avatarKey,
                    referralCode = freshUser.referralCode
                )
                val serialized = updatedList.map {
                    mapOf(
                        "uid" to it.uid,
                        "displayName" to it.displayName,
                        "avatarKey" to it.avatarKey,
                        "referralCode" to it.referralCode
                    )
                }

                val isFull = updatedList.size == 4
                val chosenWinner = if (isFull) updatedList.random() else null

                if (isFull && chosenWinner != null) {
                    val pool = state.entryPoints * 4L
                    val creatorShare10 = (pool * 10L) / 100L
                    val ownerShare40 = (pool * 40L) / 100L
                    tx.update(
                        roomRef,
                        mapOf(
                            "roomOwnerEarnings" to freshRoom.roomOwnerEarnings + creatorShare10,
                            "appOwnerProfit" to freshRoom.appOwnerProfit + ownerShare40,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        roomRef.collection("messages").document(),
                        mapOf(
                            "roomId" to roomId,
                            "senderId" to uid,
                            "senderName" to chosenWinner.displayName.take(50),
                            "senderAvatarKey" to chosenWinner.avatarKey,
                            "senderRole" to account.role,
                            "msgType" to "ROULETTE",
                            "text" to "🎡 فاز ${chosenWinner.displayName} بجولة الروليت وحصل على ${state.winnerPrizePoints} نقطة!",
                            "recipientName" to chosenWinner.displayName,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val nextStatus = if (isFull) "FINISHED" else "WAITING"
                val nextWinnerUid = chosenWinner?.uid ?: ""
                val nextWinnerName = chosenWinner?.displayName ?: ""

                tx.set(
                    rouletteRef,
                    mapOf(
                        "roomId" to roomId,
                        "roundId" to state.roundId.coerceAtLeast(1L),
                        "status" to nextStatus,
                        "entryPoints" to state.entryPoints,
                        "winnerPrizePoints" to state.winnerPrizePoints,
                        "participants" to serialized,
                        "winnerUid" to nextWinnerUid,
                        "winnerName" to nextWinnerName,
                        "winnerPrizeClaimed" to false,
                        "updatedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                state.copy(
                    status = nextStatus,
                    participants = serialized,
                    winnerUid = nextWinnerUid,
                    winnerName = nextWinnerName,
                    winnerPrizeClaimed = false
                )
            }.await()
            Result.success(resultState)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, rouletteRef.path)
            Result.failure(e)
        }
    }

    suspend fun claimRouletteWin(roomId: String): Result<Long> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val rouletteRef = db.collection("rooms").document(roomId).collection("roulette").document("current")
        val userRef = db.collection("users").document(uid)
        return try {
            val prize = db.runTransaction { tx ->
                val state = tx.get(rouletteRef).toObject(RoomRouletteState::class.java)
                    ?: throw IllegalStateException("جولة الروليت غير موجودة")
                val user = tx.get(userRef).toObject(UserAccount::class.java)
                    ?: throw IllegalStateException("الحساب غير موجود")
                if (state.status != "FINISHED" || state.winnerUid != uid) {
                    throw IllegalStateException("هذه الجائزة مخصصة للفائز بالجولة فقط")
                }
                if (state.winnerPrizeClaimed) {
                    return@runTransaction 0L
                }
                tx.update(rouletteRef, mapOf("winnerPrizeClaimed" to true, "updatedAt" to FieldValue.serverTimestamp()))
                tx.update(
                    userRef,
                    mapOf(
                        "points" to user.points + state.winnerPrizePoints,
                        "totalPointsEarned" to user.totalPointsEarned + state.winnerPrizePoints,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    userRef.collection("transactions").document(),
                    mapOf(
                        "userId" to uid,
                        "txType" to "ROULETTE_WIN",
                        "amount" to state.winnerPrizePoints,
                        "currency" to GiftCurrency.POINTS.name,
                        "title" to "فوز في روليت الغرفة 🎡 (+${state.winnerPrizePoints} نقطة)",
                        "relatedRoomId" to roomId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                state.winnerPrizePoints
            }.await()
            Result.success(prize)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, rouletteRef.path)
            Result.failure(e)
        }
    }

    suspend fun claimRoomOwnerEarnings(roomId: String): Result<Long> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val roomRef = db.collection("rooms").document(roomId)
        val userRef = db.collection("users").document(uid)
        return try {
            val claimed = db.runTransaction { tx ->
                val room = tx.get(roomRef).toObject(ChatRoom::class.java)
                    ?: throw IllegalStateException("الغرفة غير موجودة")
                val user = tx.get(userRef).toObject(UserAccount::class.java)
                    ?: throw IllegalStateException("الحساب غير موجود")
                if (room.creatorId != uid && !isVerifiedOwnerUser()) {
                    throw IllegalStateException("فقط صاحب الغرفة يمكنه سحب نسبة 10%")
                }
                val amount = room.roomOwnerEarnings
                if (amount <= 0L) throw IllegalStateException("لا توجد أرباح متاحة للسحب حالياً")
                tx.update(roomRef, mapOf("roomOwnerEarnings" to 0L, "updatedAt" to FieldValue.serverTimestamp()))
                tx.update(
                    userRef,
                    mapOf(
                        "points" to user.points + amount,
                        "totalPointsEarned" to user.totalPointsEarned + amount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    userRef.collection("transactions").document(),
                    mapOf(
                        "userId" to uid,
                        "txType" to "ROOM_EARNINGS_CLAIM",
                        "amount" to amount,
                        "currency" to GiftCurrency.POINTS.name,
                        "title" to "أرباح صاحب الغرفة 10% (${room.name})",
                        "relatedRoomId" to roomId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                amount
            }.await()
            Result.success(claimed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, roomRef.path)
            Result.failure(e)
        }
    }

    suspend fun claimAppOwnerProfit(roomId: String): Result<Long> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isVerifiedOwnerUser()) {
            return Result.failure(IllegalStateException("فقط المالك يمكنه سحب نسبة 40%"))
        }
        val roomRef = db.collection("rooms").document(roomId)
        val userRef = db.collection("users").document(uid)
        return try {
            val claimed = db.runTransaction { tx ->
                val room = tx.get(roomRef).toObject(ChatRoom::class.java)
                    ?: throw IllegalStateException("الغرفة غير موجودة")
                val user = tx.get(userRef).toObject(UserAccount::class.java)
                    ?: throw IllegalStateException("الحساب غير موجود")
                val amount = room.appOwnerProfit
                if (amount <= 0L) throw IllegalStateException("لا توجد أرباح متاحة حالياً")
                tx.update(roomRef, mapOf("appOwnerProfit" to 0L, "updatedAt" to FieldValue.serverTimestamp()))
                tx.update(
                    userRef,
                    mapOf(
                        "points" to user.points + amount,
                        "totalPointsEarned" to user.totalPointsEarned + amount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    userRef.collection("transactions").document(),
                    mapOf(
                        "userId" to uid,
                        "txType" to "OWNER_PROFIT_CLAIM",
                        "amount" to amount,
                        "currency" to GiftCurrency.POINTS.name,
                        "title" to "حصة المالك 40% من غرفة ${room.name}",
                        "relatedRoomId" to roomId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                amount
            }.await()
            Result.success(claimed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, roomRef.path)
            Result.failure(e)
        }
    }

    // ---- Mic Seat Controls (4 Mics) ----

    suspend fun takeMicSeat(roomId: String, seatIndex: Int, account: UserAccount): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (seatIndex !in 0..3) {
            return Result.failure(IllegalArgumentException("رقم المايك غير صالح"))
        }
        val roomRef = db.collection("rooms").document(roomId)
        val seatRef = roomRef.collection("mic_seats").document(seatIndex.toString())
        val isOwner = account.parsedRole == UserRole.OWNER
        return try {
            db.runTransaction { tx ->
                val room = tx.get(roomRef).toObject(ChatRoom::class.java)
                    ?: throw IllegalStateException("الغرفة غير موجودة")
                val isMod = isOwner || room.creatorId == uid || uid in room.moderatorIds
                if (!isMod && room.micsLocked) {
                    throw IllegalStateException("المايكات مقفلة مؤقتاً من قبل المشرف")
                }

                val targetSeat = tx.get(seatRef).toObject(MicSeat::class.java)
                if (targetSeat != null) {
                    if (targetSeat.locked && !isMod) {
                        throw IllegalStateException("هذا المايك مقفل من قبل المشرف")
                    }
                    if (targetSeat.occupantUid.isNotBlank() && targetSeat.occupantUid != uid) {
                        throw IllegalStateException("هذا المايك مشغول حالياً، اختر مقعداً فارغاً")
                    }
                }

                val otherSnaps = (0..3).filter { it != seatIndex }.map { idx ->
                    roomRef.collection("mic_seats").document(idx.toString()).let { ref -> ref to tx.get(ref) }
                }
                otherSnaps.forEach { (otherRef, otherSnap) ->
                    val s = otherSnap.toObject(MicSeat::class.java)
                    if (s != null && s.occupantUid == uid) {
                        tx.update(
                            otherRef,
                            mapOf(
                                "occupantUid" to "",
                                "occupantName" to "",
                                "occupantAvatarUrl" to "",
                                "micMuted" to false,
                                "adminMuted" to false,
                                "speaking" to false,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                tx.set(
                    seatRef,
                    mapOf(
                        "roomId" to roomId,
                        "seatIndex" to seatIndex,
                        "occupantUid" to uid,
                        "occupantName" to account.displayName.ifBlank { "عضو" }.take(50),
                        "occupantAvatarKey" to account.avatarKey,
                        "occupantAvatarUrl" to account.avatarUrl.take(119_000),
                        "occupantFrameKey" to account.avatarFrameKey,
                        "occupantNameColorKey" to account.nameColorKey,
                        "micMuted" to false,
                        "adminMuted" to false,
                        "speaking" to true,
                        "locked" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, seatRef.path)
            Result.failure(e)
        }
    }

    suspend fun leaveMicSeat(roomId: String, seatIndex: Int): Result<Unit> {
        val seatRef = db.collection("rooms").document(roomId).collection("mic_seats").document(seatIndex.toString())
        return try {
            seatRef.update(
                mapOf(
                    "occupantUid" to "",
                    "occupantName" to "",
                    "occupantAvatarUrl" to "",
                    "micMuted" to false,
                    "adminMuted" to false,
                    "speaking" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, seatRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleSelfMicMute(roomId: String, seat: MicSeat): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (seat.occupantUid != uid) return Result.failure(IllegalStateException("هذا المايك ليس لك"))
        if (seat.adminMuted) return Result.failure(IllegalStateException("تم كتمك من قبل المشرف"))
        val seatRef = db.collection("rooms").document(roomId).collection("mic_seats").document(seat.seatIndex.toString())
        val nextMuted = !seat.micMuted
        return try {
            seatRef.update(
                mapOf("micMuted" to nextMuted, "speaking" to !nextMuted, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, seatRef.path)
            Result.failure(e)
        }
    }

    suspend fun modAdminMuteSeat(roomId: String, seat: MicSeat, mute: Boolean): Result<Unit> {
        val seatRef = db.collection("rooms").document(roomId).collection("mic_seats").document(seat.seatIndex.toString())
        return try {
            seatRef.update(
                mapOf("adminMuted" to mute, "micMuted" to mute, "speaking" to !mute, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, seatRef.path)
            Result.failure(e)
        }
    }

    suspend fun modToggleSeatLock(roomId: String, seat: MicSeat): Result<Unit> {
        val seatRef = db.collection("rooms").document(roomId).collection("mic_seats").document(seat.seatIndex.toString())
        val nextLocked = !seat.locked
        return try {
            seatRef.set(
                mapOf(
                    "roomId" to roomId,
                    "seatIndex" to seat.seatIndex,
                    "occupantUid" to if (nextLocked) "" else seat.occupantUid,
                    "occupantName" to if (nextLocked) "" else seat.occupantName,
                    "occupantAvatarKey" to seat.occupantAvatarKey,
                    "occupantAvatarUrl" to if (nextLocked) "" else seat.occupantAvatarUrl,
                    "occupantFrameKey" to seat.occupantFrameKey,
                    "occupantNameColorKey" to seat.occupantNameColorKey,
                    "micMuted" to false,
                    "adminMuted" to false,
                    "speaking" to false,
                    "locked" to nextLocked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, seatRef.path)
            Result.failure(e)
        }
    }

    // ---- Room Moderation & Settings ----

    suspend fun updateRoomDetails(
        roomId: String,
        name: String,
        description: String,
        coverKey: String,
        coverUrl: String,
        micsLocked: Boolean,
        locked: Boolean
    ): Result<Unit> {
        val roomRef = db.collection("rooms").document(roomId)
        return try {
            roomRef.update(
                mapOf(
                    "name" to name.trim().take(60),
                    "description" to description.trim().take(240),
                    "coverKey" to coverKey,
                    "coverUrl" to coverUrl.take(179_000),
                    "micsLocked" to micsLocked,
                    "locked" to locked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, roomRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateRoomAnnouncement(roomId: String, announcement: String, authorName: String): Result<Unit> {
        val roomRef = db.collection("rooms").document(roomId)
        val cleanAnnouncement = announcement.trim().take(500)
        return try {
            roomRef.update(
                mapOf(
                    "roomAnnouncement" to cleanAnnouncement,
                    "roomAnnouncementAuthor" to if (cleanAnnouncement.isBlank()) "" else authorName.ifBlank { "صاحب الغرفة" }.take(50),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, roomRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateRoomMusicState(roomId: String, title: String, playing: Boolean, starterName: String): Result<Unit> {
        val roomRef = db.collection("rooms").document(roomId)
        return try {
            roomRef.update(
                mapOf(
                    "musicTitle" to title.trim().take(120),
                    "musicPlaying" to playing,
                    "musicStarterName" to if (title.isBlank()) "" else starterName.ifBlank { "عضو" }.take(50),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, roomRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleMicsLocked(room: ChatRoom): Result<Unit> {
        val roomRef = db.collection("rooms").document(room.id)
        return try {
            roomRef.update(mapOf("micsLocked" to !room.micsLocked, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, roomRef.path)
            Result.failure(e)
        }
    }

    suspend fun kickMemberFromRoom(room: ChatRoom, target: RoomMember): Result<Unit> {
        if (target.role == UserRole.OWNER.name) {
            return Result.failure(IllegalStateException("لا يمكن طرد المالك من الغرفة"))
        }
        val roomRef = db.collection("rooms").document(room.id)
        val memberRef = roomRef.collection("members").document(target.userId)
        return try {
            memberRef.delete().await()
            if (room.memberCount > 0L) {
                roomRef.update(
                    mapOf("memberCount" to (room.memberCount - 1L).coerceAtLeast(0L), "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, memberRef.path)
            Result.failure(e)
        }
    }

    suspend fun banMemberInRoom(room: ChatRoom, target: RoomMember): Result<Unit> {
        if (target.role == UserRole.OWNER.name) {
            return Result.failure(IllegalStateException("لا يمكن حظر المالك"))
        }
        val roomRef = db.collection("rooms").document(room.id)
        val memberRef = roomRef.collection("members").document(target.userId)
        val nextBanned = (room.bannedUserIds + target.userId).distinct().take(200)
        return try {
            val batch = db.batch()
            batch.update(
                roomRef,
                mapOf(
                    "bannedUserIds" to nextBanned,
                    "memberCount" to (room.memberCount - 1L).coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.delete(memberRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, roomRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleMuteMemberInRoom(room: ChatRoom, target: RoomMember): Result<Unit> {
        if (target.role == UserRole.OWNER.name) {
            return Result.failure(IllegalStateException("لا يمكن كتم المالك إدارياً"))
        }
        val roomRef = db.collection("rooms").document(room.id)
        val memberRef = roomRef.collection("members").document(target.userId)
        val isMutedNow = target.userId in room.mutedUserIds
        val nextMuted = if (isMutedNow) room.mutedUserIds - target.userId else (room.mutedUserIds + target.userId).distinct().take(200)
        return try {
            val batch = db.batch()
            batch.update(roomRef, mapOf("mutedUserIds" to nextMuted, "updatedAt" to FieldValue.serverTimestamp()))
            batch.update(memberRef, mapOf("muted" to !isMutedNow))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, roomRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleRoomModerator(room: ChatRoom, target: RoomMember): Result<Unit> {
        val roomRef = db.collection("rooms").document(room.id)
        val isModNow = target.userId in room.moderatorIds
        val nextMods = if (isModNow) room.moderatorIds - target.userId else (room.moderatorIds + target.userId).distinct().take(25)
        return try {
            roomRef.update(mapOf("moderatorIds" to nextMods, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, roomRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteOrCloseRoom(roomId: String, deletePermanently: Boolean): Result<Unit> {
        val roomRef = db.collection("rooms").document(roomId)
        return try {
            if (deletePermanently) roomRef.delete().await()
            else roomRef.update(mapOf("active" to false, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, roomRef.path)
            Result.failure(e)
        }
    }

    // ---- WebRTC Signaling ----

    suspend fun sendSignal(
        roomId: String,
        toUid: String,
        signalType: String,
        sdpOrCandidate: String,
        sdpMid: String = "",
        sdpMLineIndex: Int = 0
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection("rooms").document(roomId).collection("webrtc_signals").document()
        return try {
            ref.set(
                mapOf(
                    "roomId" to roomId,
                    "fromUid" to uid,
                    "toUid" to toUid,
                    "signalType" to signalType,
                    "sdpOrCandidate" to sdpOrCandidate.take(24_000),
                    "sdpMid" to sdpMid.take(64),
                    "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32),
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

    suspend fun consumeSignal(roomId: String, signalId: String) {
        try {
            db.collection("rooms").document(roomId).collection("webrtc_signals").document(signalId).delete().await()
        } catch (_: Exception) {
        }
    }
}
