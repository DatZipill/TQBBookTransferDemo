package hn.hust.library.transfer.infrastructure.time

import hn.hust.library.transfer.application.port.TimeProvider
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicLong

class DemoTimeProvider : TimeProvider {
    private val offsetMinutes = AtomicLong(0L)

    override fun now(): LocalDateTime =
        LocalDateTime.now().plusMinutes(offsetMinutes.get())

    fun advanceMinutes(minutes: Long) {
        offsetMinutes.addAndGet(minutes)
    }

    fun getOffsetMinutes(): Long = offsetMinutes.get()

    fun resetOffset() {
        offsetMinutes.set(0L)
    }
}
