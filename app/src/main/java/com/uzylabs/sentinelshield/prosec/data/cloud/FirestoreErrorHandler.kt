package com.uzylabs.sentinelshield.prosec.data.cloud

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val firestoreError = generateSequence(exception) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()

    // Document paths and exception messages can contain user identifiers.
    val segments = path?.split("/") ?: emptyList()
    val collection = if (segments.size >= 3 && segments[0] == "users") {
        "users/" + segments[2]
    } else if (segments.firstOrNull() == "users") {
        "users"
    } else {
        "unknown"
    }
    val code = firestoreError?.code?.name ?: exception.javaClass.simpleName
    val jsonString = JSONObject().apply {
        put("error", code)
        put("operationType", operationType.value)
        put("path", collection)
    }.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}
