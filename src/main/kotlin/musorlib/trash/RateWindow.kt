package musorlib.trash

import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe sliding-window rate counter per key [K].
 *
 * Replaces ad-hoc `Window` / `spent` / `used` per-second counters.
 */
class RateWindow<K : Any>(
    val windowMillis: Long = 1000L,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    init {
        require(windowMillis > 0) { "windowMillis must be positive" }
    }

    private data class Entry(val timestamp: Long, val amount: Int)

    private class Bucket {
        val entries = ArrayDeque<Entry>()
        var total: Int = 0
    }

    private val buckets = ConcurrentHashMap<K, Bucket>()

    /**
     * Attempts to consume [cost] units for [key] within the current window without exceeding [limit].
     *
     * @return `true` if acquired, `false` if doing so would exceed [limit].
     */
    fun tryAcquire(key: K, limit: Int, cost: Int = 1): Boolean {
        require(limit >= 0) { "limit must be non-negative" }
        require(cost >= 0) { "cost must be non-negative" }
        val now = clock()
        val bucket = buckets.computeIfAbsent(key) { Bucket() }
        synchronized(bucket) {
            pruneBucket(bucket, now)
            if (bucket.total + cost > limit) {
                return false
            }
            if (cost > 0) {
                bucket.entries.addLast(Entry(now, cost))
                bucket.total += cost
            }
            return true
        }
    }

    /**
     * Unconditionally records [amount] units for [key] and returns the updated window count.
     */
    fun record(key: K, amount: Int = 1): Int {
        require(amount >= 0) { "amount must be non-negative" }
        val now = clock()
        val bucket = buckets.computeIfAbsent(key) { Bucket() }
        synchronized(bucket) {
            pruneBucket(bucket, now)
            if (amount > 0) {
                bucket.entries.addLast(Entry(now, amount))
                bucket.total += amount
            }
            return bucket.total
        }
    }

    /**
     * Returns the current count for [key] inside the active window.
     */
    fun count(key: K): Int {
        val bucket = buckets[key] ?: return 0
        val now = clock()
        synchronized(bucket) {
            pruneBucket(bucket, now)
            return bucket.total
        }
    }

    /**
     * Returns how many units remain under [limit] for [key].
     */
    fun remaining(key: K, limit: Int): Int =
        (limit - count(key)).coerceAtLeast(0)

    /**
     * Clears the counter for [key].
     */
    fun reset(key: K) {
        buckets.remove(key)
    }

    /**
     * Clears all tracked keys.
     */
    fun clear() {
        buckets.clear()
    }

    /**
     * Removes expired entries and empty buckets to free memory.
     */
    fun prune() {
        val now = clock()
        val iter = buckets.entries.iterator()
        while (iter.hasNext()) {
            val (key, bucket) = iter.next()
            synchronized(bucket) {
                pruneBucket(bucket, now)
                if (bucket.entries.isEmpty()) {
                    buckets.remove(key, bucket)
                }
            }
        }
    }

    private fun pruneBucket(bucket: Bucket, now: Long) {
        val cutoff = now - windowMillis
        while (bucket.entries.isNotEmpty() && bucket.entries.first().timestamp <= cutoff) {
            val removed = bucket.entries.removeFirst()
            bucket.total = (bucket.total - removed.amount).coerceAtLeast(0)
        }
    }
}
