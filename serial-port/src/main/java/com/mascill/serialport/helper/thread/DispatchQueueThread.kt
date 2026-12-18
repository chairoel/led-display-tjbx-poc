package com.mascill.serialport.helper.thread

import java.util.concurrent.BlockingQueue
import java.util.concurrent.LinkedBlockingQueue
import java.lang.Object

/**
 * Display queue thread that runs independently of an Activity.
 * Enqueue data with [addQueue], wake the thread with [setResume], and stop it with [stopRunning].
 *
 * @param onData callback for each packet taken from the queue
 * @param perItemSleepMs short pause between items (default 5 ms) so the UI stays responsive
 */
class DispatchQueueThread(
    private val onData: (ByteArray) -> Unit,
    private val perItemSleepMs: Long = 5L
) : Thread("DispatchQueue") {

    private val queueList: BlockingQueue<ByteArray> = LinkedBlockingQueue()
    @Volatile private var running: Boolean = true

    override fun run() {
        while (!isInterrupted) {
            if (!running) break

            while (queueList.isNotEmpty()) {
                if (!running) break
                val comData = queueList.poll()
                if (comData != null) {
                    onData(comData)
                }
                try {
                    sleep(perItemSleepMs)
                } catch (_: InterruptedException) {
                    // ignore
                }
            }

            synchronized(this) {
                try {
                    (this as Object).wait()
                } catch (_: InterruptedException) {
                    // ignore
                }
            }
        }
    }

    @Synchronized
    fun addQueue(data: ByteArray) {
        queueList.add(data)
    }

    @Synchronized
    fun setResume() {
        (this as Object).notify()
    }

    /** Stop the loop and wake the thread if it is waiting. */
    fun stopRunning() {
        running = false
        setResume()
        interrupt()
    }
}