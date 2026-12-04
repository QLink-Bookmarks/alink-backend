package com.qlink.link.repository.table

import com.qlink.user.repository.table.Users
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.Table

object LinkVersions : Table("link_versions") {
    val userId = reference("user_id", Users.id, onDelete = ReferenceOption.CASCADE)
    val version = long("version").default(0)

    override val primaryKey = PrimaryKey(userId)
}
