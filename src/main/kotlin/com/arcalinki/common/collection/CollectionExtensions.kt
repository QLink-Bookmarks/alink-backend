package com.arcalinki.common.collection

fun <T> Collection<T>.isDistinct(): Boolean = size == toSet().size
