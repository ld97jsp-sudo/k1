package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class FirebaseRepository(private val context: Context) {

    private fun initializeFirebaseIfNeeded() {
        if (FirebaseApp.getApps(context).isEmpty()) {
            val options = FirebaseOptions.Builder()
                .setApiKey("AIzaSyBmUJGFkIPMyN2tOVk3LFe4u7ZLky6CKkQ")
                .setApplicationId("1:725987052105:android:0b0f98bbccb6c874bdcd98")
                .setProjectId("loop-7e3d9")
                .setDatabaseUrl("https://loop-7e3d9-default-rtdb.firebaseio.com")
                .build()
            FirebaseApp.initializeApp(context, options)
            Log.d("FirebaseRepository", "Dynamic FirebaseApp initialized for project: loop-7e3d9 with RTDB url")
        }
    }

    private val db: FirebaseFirestore by lazy {
        initializeFirebaseIfNeeded()
        FirebaseFirestore.getInstance()
    }

    private val rtdb: FirebaseDatabase by lazy {
        initializeFirebaseIfNeeded()
        FirebaseDatabase.getInstance("https://loop-7e3d9-default-rtdb.firebaseio.com")
    }

    suspend fun getChannels(): List<SupabaseChannel> = suspendCancellableCoroutine { continuation ->
        try {
            val ref = rtdb.getReference("main_channels")
            ref.addListenerForSingleValueEvent(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    try {
                        val channelsList = mutableListOf<SupabaseChannel>()
                        for (child in snapshot.children) {
                            try {
                                val idVal = child.child("id").value
                                val id = when (idVal) {
                                    is Number -> idVal.toInt()
                                    is String -> idVal.toIntOrNull() ?: child.key?.hashCode() ?: 0
                                    else -> child.key?.hashCode() ?: 0
                                }
                                val name = child.child("name").value?.toString() ?: ""
                                val logoUrl = (child.child("logo_url").value ?: child.child("logoUrl").value)?.toString() ?: ""
                                val userAgent = (child.child("user_agent").value ?: child.child("userAgent").value)?.toString()
                                val mainStreamUrl = (child.child("main_stream_url").value ?: child.child("mainStreamUrl").value)?.toString() ?: ""
                                
                                val qualitiesList = mutableListOf<ChannelQuality>()
                                val qualitiesSnap = child.child("qualities")
                                if (qualitiesSnap.exists()) {
                                    for (qSnap in qualitiesSnap.children) {
                                        val qName = qSnap.child("name").value?.toString() ?: ""
                                        val qUrl = qSnap.child("url").value?.toString() ?: ""
                                        qualitiesList.add(ChannelQuality(qName, qUrl))
                                    }
                                }
                                
                                channelsList.add(
                                    SupabaseChannel(
                                        id = id,
                                        name = name,
                                        logoUrl = logoUrl,
                                        userAgent = userAgent,
                                        mainStreamUrl = mainStreamUrl,
                                        qualities = if (qualitiesList.isEmpty()) null else qualitiesList
                                    )
                                )
                            } catch (ex: Exception) {
                                Log.e("FirebaseRepository", "Error parsing channel from RTDB: ${ex.message}")
                            }
                        }
                        if (continuation.isActive) {
                            continuation.resume(channelsList)
                        }
                    } catch (e: Exception) {
                        Log.e("FirebaseRepository", "Exception in onDataChange: ${e.message}", e)
                        if (continuation.isActive) {
                            continuation.resume(emptyList())
                        }
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(error.toException())
                    }
                }
            })
        } catch (e: Exception) {
            if (continuation.isActive) {
                continuation.resumeWithException(e)
            }
        }
    }

    suspend fun insertChannel(channel: SupabaseChannel): Unit = suspendCancellableCoroutine { continuation ->
        try {
            val ref = rtdb.getReference("main_channels")
            val newChannelRef = ref.push()
            
            val channelMap = hashMapOf<String, Any?>(
                "id" to (channel.id ?: System.currentTimeMillis().toInt()),
                "name" to channel.name,
                "logo_url" to channel.logoUrl,
                "user_agent" to channel.userAgent,
                "main_stream_url" to channel.mainStreamUrl
            )
            
            if (channel.qualities != null) {
                val qualitiesMapList = channel.qualities.map {
                    hashMapOf(
                        "name" to it.name,
                        "url" to it.url
                    )
                }
                channelMap["qualities"] = qualitiesMapList
            }
            
            newChannelRef.setValue(channelMap)
                .addOnSuccessListener {
                    if (continuation.isActive) {
                        continuation.resume(Unit)
                    }
                }
                .addOnFailureListener { exception ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(exception)
                    }
                }
        } catch (e: Exception) {
            if (continuation.isActive) {
                continuation.resumeWithException(e)
            }
        }
    }

    suspend fun fetchCredentials(code: String): Triple<String, String, String>? = suspendCancellableCoroutine { continuation ->
        try {
            db.collection("activation_codes").document(code).get()
                .addOnSuccessListener { document ->
                    if (continuation.isActive) {
                        if (document != null && document.exists()) {
                            val host = document.getString("host") ?: ""
                            val username = document.getString("username") ?: ""
                            val password = document.getString("password") ?: ""
                            
                            Log.d("FirebaseRepository", "Found credentials for code: $code")
                            if (host.isNotEmpty() && username.isNotEmpty() && password.isNotEmpty()) {
                                continuation.resume(Triple(host, username, password))
                            } else {
                                continuation.resume(null)
                            }
                        } else {
                            Log.w("FirebaseRepository", "No collection document matches code: $code")
                            continuation.resume(null)
                        }
                    }
                }
                .addOnFailureListener { exception ->
                    if (continuation.isActive) {
                        Log.e("FirebaseRepository", "FirebaseFirestore retrieval error: ${exception.message}", exception)
                        continuation.resume(null)
                    }
                }
        } catch (e: Exception) {
            if (continuation.isActive) {
                Log.e("FirebaseRepository", "Fatal exception in FirebaseRepository: ${e.message}", e)
                continuation.resume(null)
            }
        }
    }
}
