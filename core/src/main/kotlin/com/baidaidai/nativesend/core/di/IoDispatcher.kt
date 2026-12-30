package com.baidaidai.nativesend.core.di

import javax.inject.Qualifier

/** 为文件和网络适配操作标记 IO 调度器。 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher
