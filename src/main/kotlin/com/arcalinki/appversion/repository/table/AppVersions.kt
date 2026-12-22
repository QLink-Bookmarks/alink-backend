package com.arcalinki.appversion.repository.table

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.domain.AppVersion
import com.arcalinki.appversion.domain.VersionRange
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.Instant
import kotlin.time.toJavaInstant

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

fun ResultRow.toAppVersionDomain(): AppVersion =
    AppVersion(
        platform = this[AppVersions.platform],
        versions =
            VersionRange(
                latestVersion = this[AppVersions.latestVersion],
                minimumVersion = this[AppVersions.minimumVersion],
            ),
        storeUrl = this[AppVersions.storeUrl],
    )

fun UpdateBuilder<*>.fromDomain(
    appVersion: AppVersion,
    now: Instant,
) {
    this[AppVersions.latestVersion] = appVersion.versions.latestVersion
    this[AppVersions.minimumVersion] = appVersion.versions.minimumVersion
    this[AppVersions.storeUrl] = appVersion.storeUrl
    this[AppVersions.updatedAt] = now.toJavaInstant()
}

fun UpdateBuilder<*>.fromDomainForInsert(
    appVersion: AppVersion,
    now: Instant,
) {
    fromDomain(appVersion = appVersion, now = now)
    this[AppVersions.platform] = appVersion.platform
    this[AppVersions.createdAt] = now.toJavaInstant()
}
