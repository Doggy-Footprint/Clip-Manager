package com.doggy.clip_manager.ui

import androidx.arch.core.executor.ArchTaskExecutor
import androidx.arch.core.executor.DefaultTaskExecutor
import androidx.arch.core.executor.TaskExecutor
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import org.junit.rules.ExternalResource

class HeldDiskIo : ExternalResource() {
    private val gate = CountDownLatch(1)
    private val threads = Executors.newCachedThreadPool()
    private val main = DefaultTaskExecutor()

    fun hold() = ArchTaskExecutor.getInstance().setDelegate(object : TaskExecutor() {
        override fun executeOnDiskIO(runnable: Runnable) = threads.execute { gate.await(); runnable.run() }
        override fun postToMainThread(runnable: Runnable) = main.postToMainThread(runnable)
        override fun isMainThread(): Boolean = main.isMainThread
    })

    fun release() = gate.countDown()

    override fun after() {
        release()
        ArchTaskExecutor.getInstance().setDelegate(null)
        threads.shutdown()
    }
}
