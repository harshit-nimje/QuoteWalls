package com.mood.wall

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Accounts and sync, in one place.
 *
 * Everything here is optional. The app is local-first: walls live in SharedPreferences and keep
 * working with no network, no account and no Firebase project at all. When credentials are present
 * and someone signs in, the same walls are pushed to Firestore and anything already on the account
 * is pulled back and merged.
 *
 * A wall is stored as its Spec (text, author, mood, pattern, texture, seed) rather than a PNG: the
 * renderer is deterministic, so the spec reproduces the picture exactly and costs a few hundred
 * bytes instead of ten megabytes.
 */
object Cloud {
    private var started = false

    /** True once Firebase initialised. False means the build carries no credentials. */
    var configured: Boolean = false
        private set

    fun start(ctx: Context) {
        if (started) return
        started = true
        if (BuildConfig.FB_API_KEY.isBlank() || BuildConfig.FB_APP_ID.isBlank() || BuildConfig.FB_PROJECT_ID.isBlank()) return
        runCatching {
            if (FirebaseApp.getApps(ctx).isEmpty()) {
                val b = FirebaseOptions.Builder()
                    .setApiKey(BuildConfig.FB_API_KEY)
                    .setApplicationId(BuildConfig.FB_APP_ID)
                    .setProjectId(BuildConfig.FB_PROJECT_ID)
                if (BuildConfig.FB_BUCKET.isNotBlank()) b.setStorageBucket(BuildConfig.FB_BUCKET)
                FirebaseApp.initializeApp(ctx, b.build())
            }
        }.onSuccess { configured = true }
    }

    private val fa: FirebaseAuth? get() = if (configured) runCatching { FirebaseAuth.getInstance() }.getOrNull() else null
    private val db: FirebaseFirestore? get() = if (configured) runCatching { FirebaseFirestore.getInstance() }.getOrNull() else null

    val auth: FirebaseAuth? get() = fa
    val user: FirebaseUser? get() = fa?.currentUser

    /** Subscribe to sign-in state. Returns the unsubscribe. */
    fun listen(onChange: (FirebaseUser?) -> Unit): () -> Unit {
        val a = fa ?: return {}
        val l = FirebaseAuth.AuthStateListener { onChange(it.currentUser) }
        a.addAuthStateListener(l)
        return { a.removeAuthStateListener(l) }
    }

    /** Google, through the system credential sheet. Needs an Activity context. */
    suspend fun google(activity: Context): Result<Unit> = runCatching {
        val client = BuildConfig.GOOGLE_WEB_CLIENT_ID
        check(client.isNotBlank()) { "Google sign-in needs google.webClientId in local.properties" }
        val a = fa ?: error("Firebase is not configured in this build")
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(client)
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val response = CredentialManager.create(activity).getCredential(activity, request)
        val token = GoogleIdTokenCredential.createFrom(response.credential.data).idToken
        a.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        Unit
    }

    suspend fun signIn(email: String, pass: String): Result<Unit> = runCatching {
        val a = fa ?: error("Firebase is not configured in this build")
        a.signInWithEmailAndPassword(email.trim(), pass).await()
        Unit
    }

    suspend fun register(email: String, pass: String, name: String): Result<Unit> = runCatching {
        val a = fa ?: error("Firebase is not configured in this build")
        a.createUserWithEmailAndPassword(email.trim(), pass).await()
        if (name.isNotBlank()) {
            a.currentUser?.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build())?.await()
        }
        Unit
    }

    /** A reset link, sent by Firebase. The one thing a password flow cannot do without. */
    suspend fun resetPassword(email: String): Result<Unit> = runCatching {
        val a = fa ?: error("Firebase is not configured in this build")
        a.sendPasswordResetEmail(email.trim()).await()
        Unit
    }

    /**
     * 1.16.0 — delete the account, and everything on it.
     *
     * Play requires an account an app can create to also be an account it can delete, in the app, without
     * writing to support. The walls go first: a deleted account that leaves its library in Firestore has not
     * been deleted. Firebase refuses this if the sign-in is old — that comes back as "Sign in again", not as a
     * failure nobody can act on.
     */
    suspend fun deleteAccount(): Result<Unit> = runCatching {
        val u = user ?: error("Not signed in")
        val store = db
        runCatching {
            val doc = store?.collection("users")?.document(u.uid)
            listOf("saved", "creations").forEach { kind ->
                doc?.collection(kind)?.get()?.await()?.documents?.forEach { it.reference.delete().await() }
            }
            doc?.delete()?.await()
        }
        u.delete().await()
        Unit
    }

    fun signOut() {
        runCatching { fa?.signOut() }
    }

    /**
     * 1.16.0 — Firebase's errors are written for a developer with a console open. These are the six a person
     * actually hits, said in a sentence they can act on; anything else falls through as itself.
     */
    fun errorLine(e: Throwable?): String {
        val m = e?.message.orEmpty()
        fun has(vararg keys: String) = keys.any { m.contains(it, true) }
        return when {
            has("Firebase is not configured", "Not signed in") -> m
            has("password is invalid", "INVALID_LOGIN_CREDENTIALS", "credential is incorrect", "wrong-password") ->
                "That email and password do not match."
            has("no user record", "user-not-found") -> "No account with that email."
            has("already in use", "email-already-in-use") -> "That email already has an account \u2014 sign in instead."
            has("at least 6 characters", "weak-password") -> "A password needs six characters or more."
            has("badly formatted", "invalid-email") -> "That does not look like an email address."
            has("too many", "TOO_MANY_ATTEMPTS") -> "Too many attempts. Wait a minute."
            has("network", "timeout", "unavailable", "UNAVAILABLE") -> "No connection. Try again in a moment."
            has("operation-not-allowed", "not enabled") -> "That sign-in method is off in the Firebase console."
            has("requires-recent-login", "recent authentication", "recent login") ->
                "Sign in again, then delete the account."
            else -> m.ifBlank { "Something went wrong. Try again." }
        }
    }

    /** "saved" or "creations". Batched, so a large library still syncs. */
    suspend fun push(kind: String, specs: List<Spec>): Result<Unit> = runCatching {
        val uid = user?.uid ?: error("Not signed in")
        val store = db ?: error("Firestore is unavailable")
        val col = store.collection("users").document(uid).collection(kind)
        specs.distinctBy { it.encode() }.chunked(400).forEach { chunk ->
            val batch = store.batch()
            chunk.forEach { s ->
                batch.set(col.document(id(s)), mapOf("spec" to s.encode(), "at" to System.currentTimeMillis()))
            }
            batch.commit().await()
        }
        Unit
    }

    suspend fun pull(kind: String): Result<List<Spec>> = runCatching {
        val uid = user?.uid ?: error("Not signed in")
        val store = db ?: error("Firestore is unavailable")
        store.collection("users").document(uid).collection(kind).get().await()
            .documents.mapNotNull { it.getString("spec")?.let(::decode) }
    }

    /** Stable document id per wall, so pushing twice is an update rather than a duplicate. */
    private fun id(s: Spec) = UUID.nameUUIDFromBytes(s.encode().toByteArray()).toString()
}
