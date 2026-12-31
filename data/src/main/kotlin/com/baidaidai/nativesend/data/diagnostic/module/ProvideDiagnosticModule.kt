package com.baidaidai.nativesend.data.diagnostic.module

import com.baidaidai.nativesend.data.diagnostic.repository.InMemoryDiagnosticLogRepository
import com.baidaidai.nativesend.domain.diagnostic.repository.DiagnosticLogRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** 让应用层读取网络组件正在写入的同一个进程级日志仓储。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ProvideDiagnosticModule {

    /**
     * @param inMemoryDiagnosticLogRepository 由 Hilt 在应用进程内复用的内存仓储。
     * @return 仅提供观察与清空操作的领域契约。
     */
    @Binds
    abstract fun provideDiagnosticLogRepository(
        inMemoryDiagnosticLogRepository: InMemoryDiagnosticLogRepository,
    ): DiagnosticLogRepository

}
