package yoglow.yogaassistant.core.common

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

interface AppClock {
    fun epochMs(): Long
    fun monotonicUs(): Long
    fun elapsedRealtimeMs(): Long
}

class SystemAppClock : AppClock {
    override fun epochMs(): Long = System.currentTimeMillis()
    override fun monotonicUs(): Long = System.nanoTime() / 1_000L
    override fun elapsedRealtimeMs(): Long = android.os.SystemClock.elapsedRealtime()
}

interface DispatcherProvider {
    val main: CoroutineDispatcher
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
}

class DefaultDispatcherProvider : DispatcherProvider {
    override val main: CoroutineDispatcher = Dispatchers.Main
    override val io: CoroutineDispatcher = Dispatchers.IO
    override val default: CoroutineDispatcher = Dispatchers.Default
}
