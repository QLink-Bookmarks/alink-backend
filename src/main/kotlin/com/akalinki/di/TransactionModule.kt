package com.akalinki.di

import com.akalinki.common.transaction.ServiceTransactionRunner
import com.akalinki.common.transaction.TransactionRunner
import org.koin.dsl.module

fun transactionModule() =
    module {
        single<TransactionRunner> {
            ServiceTransactionRunner(get())
        }
    }
