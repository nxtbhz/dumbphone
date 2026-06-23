package com.dumbphone.launcher.core.architecture

import com.dumbphone.launcher.data.device.DeviceAppRepository
import com.dumbphone.launcher.domain.AppRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    @Binds
    @Singleton
    abstract fun bindAppRepository(
        deviceAppRepository: DeviceAppRepository
    ): AppRepository
}
