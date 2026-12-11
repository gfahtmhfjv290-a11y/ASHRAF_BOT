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
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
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
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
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
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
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
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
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
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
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
                    if (auth.currentUser?.uid == myUid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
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
        val isVerifiedOwner = auth.currentUser?.email.equals(VERIFIED_OWNER_EMAIL, ignoreCase = true) &&
            auth.currentUser?.isEmailVerified == true
        return try {
            db.runTransaction { tx ->
                val snap = tx.get(userRef)
                val account = snap.toObject(UserAccount::class.java)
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
                    val txDoc = userRef.collection("transactions").document()
                    tx.set(
                        txDoc,
                        mapOf(
                            "userId" to uid,
                            "txType" to "ROOM_CREATED",
                            "amount" to -50_000L,
                            "title" to "إنشاء غرفة: $cleanName",
                            "relatedRoomId" to roomRef.id,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val roomData = buildMap<String, Any> {
                    put("name", cleanName)
                    put("description", cleanDesc)
                    put("coverKey", coverKey)
                    if (coverUrl.isNotBlank()) put("coverUrl", coverUrl.take(580))
                    put("creatorId", uid)
                    put("creatorName", creatorAccount.displayName.ifBlank { "مستخدم" }.take(50))
                    put("active", true)
                    put("locked", false)
                    put("micsLocked", false)
                    put("memberCount", 0L)
                    put("moderatorIds", listOf(uid))
                    put("bannedUserIds", emptyList<String>())
                    put("mutedUserIds", emptyList<String>())
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                tx.set(roomRef, roomData)
            }.await()

            // Initialize 4 voice mic seats after room commit
            val seatBatch = db.batch()
            for (idx in 0..3) {
                val seatRef = roomRef.collection("mic_seats").document(idx.toString())
                seatBatch.set(
                    seatRef,
                    mapOf(
                        "roomId" to roomRef.id,
                        "seatIndex" to idx,
                        "occupantUid" to "",
                        "occupantName" to "",
                        "occupantAvatarKey" to AvatarPreset.CROWN_GOLD.key,
                        "micMuted" to false,
                        "adminMuted" to false,
                        "speaking" to false,
                        "locked" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            seatBatch.commit().await()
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
                val roomSnap = tx.get(roomRef)
                val room = roomSnap.toObject(ChatRoom::class.java)
                    ?: throw IllegalStateException("الغرفة غير موجودة")
                if (!room.active) throw IllegalStateException("هذه الغرفة مغلقة حالياً")
                val isOwner = account.parsedRole == UserRole.OWNER
                if (!isOwner && uid in room.bannedUserIds) {
                    throw IllegalStateException("تم حظرك من دخول هذه الغرفة")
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
                        "avatarKey" to account.avatarKey,
                        "role" to account.role,
                        "roomRole" to rRole,
                        "muted" to (!isOwner && uid in room.mutedUserIds),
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
                val roomSnap = tx.get(roomRef)
                val room = roomSnap.toObject(ChatRoom::class.java)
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
        val senderRef = db.collection("users").document(uid)
        val senderTxRef = senderRef.collection("transactions").document()
        val recipientGiftRef = db.collection("users").document(recipientUid).collection("received_gifts").document()
        val recipientPublicRef = db.collection("public_profiles").document(recipientUid)
        val roomMsgRef = db.collection("rooms").document(room.id).collection("messages").document()
        val recipientNotifRef = db.collection("users").document(recipientUid).collection("notifications").document()

        return try {
            db.runTransaction { tx ->
                val senderSnap = tx.get(senderRef)
                val freshSender = senderSnap.toObject(UserAccount::class.java)
                    ?: throw IllegalStateException("تعذر التحقق من رصيد المرسل")
                if (freshSender.gems < gift.priceGems) {
                    throw IllegalStateException("رصيد الجواهر غير كافٍ لإرسال ${gift.arabicName}")
                }
                val recipientPublicSnap = tx.get(recipientPublicRef)

                tx.update(
                    senderRef,
                    mapOf(
                        "gems" to freshSender.gems - gift.priceGems,
                        "totalGemsSpent" to freshSender.totalGemsSpent + gift.priceGems,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    senderTxRef,
                    mapOf(
                        "userId" to uid,
                        "txType" to "GIFT_SENT",
                        "amount" to -gift.priceGems,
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
                        "cost" to gift.priceGems,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                if (recipientPublicSnap.exists()) {
                    val currentGifts = recipientPublicSnap.getLong("giftsReceivedCount") ?: 0L
                    tx.update(
                        recipientPublicRef,
                        mapOf(
                            "giftsReceivedCount" to currentGifts + 1L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                tx.set(
                    roomMsgRef,
                    mapOf(
                        "roomId" to room.id,
                        "senderId" to uid,
                        "senderName" to freshSender.displayName.ifBlank { "عضو" }.take(50),
                        "senderAvatarKey" to freshSender.avatarKey,
                        "senderRole" to freshSender.role,
                        "msgType" to "GIFT",
                        "text" to "أرسل ${gift.emoji} ${gift.arabicName} (${gift.priceGems} جوهرة) إلى $recipientName",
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
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, senderRef.path)
            Result.failure(e)
        }
    }

    // ---- Mic Seat Controls ----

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

                val targetSnap = tx.get(seatRef)
                val targetSeat = targetSnap.toObject(MicSeat::class.java)
                if (targetSeat != null) {
                    if (targetSeat.locked && !isMod) {
                        throw IllegalStateException("هذا المايك مقفل من قبل المشرف")
                    }
                    if (targetSeat.occupantUid.isNotBlank() && targetSeat.occupantUid != uid) {
                        throw IllegalStateException("هذا المايك مشغول حالياً، اختر مقعداً فارغاً")
                    }
                }

                // Read and vacate any other mic seat (0..3) currently occupied by this user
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
                mapOf(
                    "micMuted" to nextMuted,
                    "speaking" to !nextMuted,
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

    suspend fun modAdminMuteSeat(roomId: String, seat: MicSeat, mute: Boolean): Result<Unit> {
        val seatRef = db.collection("rooms").document(roomId).collection("mic_seats").document(seat.seatIndex.toString())
        return try {
            seatRef.update(
                mapOf(
                    "adminMuted" to mute,
                    "micMuted" to mute,
                    "speaking" to !mute,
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

    suspend fun updateRoomAnnouncement(
        roomId: String,
        announcement: String,
        authorName: String
    ): Result<Unit> {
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

    suspend fun updateRoomMusicState(
        roomId: String,
        title: String,
        playing: Boolean,
        starterName: String
    ): Result<Unit> {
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
            roomRef.update(
                mapOf(
                    "micsLocked" to !room.micsLocked,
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
                    mapOf(
                        "memberCount" to (room.memberCount - 1L).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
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
        val nextMuted = if (isMutedNow) {
            room.mutedUserIds - target.userId
        } else {
            (room.mutedUserIds + target.userId).distinct().take(200)
        }
        return try {
            val batch = db.batch()
            batch.update(
                roomRef,
                mapOf("mutedUserIds" to nextMuted, "updatedAt" to FieldValue.serverTimestamp())
            )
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
        val nextMods = if (isModNow) {
            room.moderatorIds - target.userId
        } else {
            (room.moderatorIds + target.userId).distinct().take(25)
        }
        return try {
            roomRef.update(
                mapOf("moderatorIds" to nextMods, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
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
            if (deletePermanently) {
                roomRef.delete().await()
            } else {
                roomRef.update(mapOf("active" to false, "updatedAt" to FieldValue.serverTimestamp())).await()
            }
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
            db.collection("rooms").document(roomId)
                .collection("webrtc_signals").document(signalId)
                .delete()
                .await()
        } catch (_: Exception) {
        }
    }
}
