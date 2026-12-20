package com.akalinki.bookmarkimport.domain

class ImportPlanFailure(
    val title: String,
    val url: String,
    val reason: ImportFailureReason,
)
