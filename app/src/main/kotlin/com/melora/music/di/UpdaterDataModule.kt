package com.melora.music.di

import com.melora.music.core.updater.ApkVerifier
import com.melora.music.core.updater.GitHubReleaseSource
import com.melora.music.core.updater.UpdateInstaller
import com.melora.music.core.updater.UpdateRepository
import com.melora.music.core.updater.UpdateStore
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val updaterDataModule = module {
    factoryOf(::ApkVerifier)
    singleOf(::GitHubReleaseSource)
    singleOf(::UpdateStore)
    singleOf(::UpdateInstaller)
    singleOf(::UpdateRepository)
}
