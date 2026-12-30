package com.baidaidai.nativesend.core.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** 提供后台 IO 调度器与拥有独立子任务失败边界的进程级协程作用域。 */
@Module
@InstallIn(SingletonComponent::class)
object ProvideCoroutineModule {

    /**
     * 提供文件、网络适配操作使用的 IO 调度器。
     *
     * @return Kotlin 协程共享的 IO 调度器，供后台文件和网络工作切换执行环境。
     */
    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    /**
     * 为持续监听、通知和运行策略提供进程级 SupervisorJob 作用域。
     *
     * @param ioDispatcher 作用域默认使用的 IO 调度器，让进程级监听及适配工作不占用主线程。
     * @return 带独立 SupervisorJob 的共享作用域，单个子任务失败不会取消其他监听任务。
     */
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): CoroutineScope = CoroutineScope(context = SupervisorJob() + ioDispatcher)

}
