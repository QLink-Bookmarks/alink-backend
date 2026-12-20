package com.arcalinki.bookmarkimport.domain

class ImportPlanFailure(
    val title: String,
    val url: String,
    val reason: ImportFailureReason,
)
