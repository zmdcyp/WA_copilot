package com.zanda.copilot.di

import android.content.Context
import androidx.room.Room
import com.zanda.copilot.data.local.TemplateDao
import com.zanda.copilot.data.local.TemplateDatabase
import com.zanda.copilot.data.repository.CustomerRepositoryImpl
import com.zanda.copilot.data.repository.TemplateRepositoryImpl
import com.zanda.copilot.domain.repository.CustomerRepository
import com.zanda.copilot.domain.repository.TemplateRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): TemplateDatabase {
        return Room.databaseBuilder(
            context,
            TemplateDatabase::class.java,
            "copilot_templates.db"
        )
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    fun provideTemplateDao(db: TemplateDatabase): TemplateDao = db.templateDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindTemplateRepository(impl: TemplateRepositoryImpl): TemplateRepository

    @Binds
    @Singleton
    abstract fun bindCustomerRepository(impl: CustomerRepositoryImpl): CustomerRepository
}
