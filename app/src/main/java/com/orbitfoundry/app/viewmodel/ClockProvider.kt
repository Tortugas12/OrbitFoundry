package com.orbitfoundry.app.viewmodel

interface ClockProvider {
    fun nowEpochSeconds(): Long
}

class SystemClockProvider : ClockProvider {
    override fun nowEpochSeconds(): Long = System.currentTimeMillis() / MILLIS_PER_SECOND

    companion object {
        private const val MILLIS_PER_SECOND = 1000L
    }
}
