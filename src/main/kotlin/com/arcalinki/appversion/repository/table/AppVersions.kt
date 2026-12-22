package com.arcalinki.appversion.repository.table

import com.arcalinki.appversion.domain.AppPlatform
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp

object AppVersions : Table("app_versions") {
    val id = long("id").autoIncrement()
    val platform = enumerationByName<AppPlatform>("platform", 10).uniqueIndex()
    val latestVersion = text("latest_version")
    val minimumVersion = text("minimum_version").nullable()
    val storeUrl = text("store_url")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)
}
