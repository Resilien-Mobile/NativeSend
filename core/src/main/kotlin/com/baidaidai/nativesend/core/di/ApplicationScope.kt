package com.baidaidai.nativesend.core.di

import javax.inject.Qualifier

/** 为进程级监听器和后台协作任务标记共享协程作用域。 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
