package com.sappa.sable.model

/**
 * Identifies one launchable activity for one user profile. [user] is the profile's serial number,
 * which stays the same across restarts, unlike a UserHandle.
 */
data class AppKey(val packageName: String, val className: String, val user: Long) {

    override fun toString(): String = "$packageName/$className#$user"

    companion object {
        fun parse(text: String): AppKey? {
            val slash = text.indexOf('/')
            val hash = text.lastIndexOf('#')
            if (slash <= 0 || hash <= slash + 1) return null
            val user = text.substring(hash + 1).toLongOrNull() ?: return null
            return AppKey(text.substring(0, slash), text.substring(slash + 1, hash), user)
        }
    }
}

/** A launch count that fades: it halves every week, so old habits drop away. */
data class Usage(val score: Float, val lastUsed: Long) {

    fun decayed(now: Long): Float {
        val weeks = (now - lastUsed).coerceAtLeast(0L) / WEEK_MS
        return (score * Math.pow(0.5, weeks)).toFloat()
    }

    fun launchedAt(now: Long) = Usage(decayed(now) + 1f, now)

    private companion object {
        const val WEEK_MS = 7 * 24 * 60 * 60 * 1000.0
    }
}
