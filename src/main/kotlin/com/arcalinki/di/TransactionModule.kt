package com.arcalinki.di

import com.arcalinki.common.transaction.ServiceTransactionRunner
import com.arcalinki.common.transaction.TransactionRunner
import org.koin.dsl.module

fun transactionModule() =
    module {
        single<TransactionRunner> {
            ServiceTransactionRunner(get())
        }
    }
