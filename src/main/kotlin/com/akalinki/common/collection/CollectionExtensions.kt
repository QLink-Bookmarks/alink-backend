package com.akalinki.common.collection

fun <T> Collection<T>.isDistinct(): Boolean = size == toSet().size
