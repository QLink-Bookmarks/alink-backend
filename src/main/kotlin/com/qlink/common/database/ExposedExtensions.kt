package com.qlink.common.database

import org.jetbrains.exposed.v1.core.ColumnSet
import org.jetbrains.exposed.v1.core.CustomFunction
import org.jetbrains.exposed.v1.core.DecimalColumnType
import org.jetbrains.exposed.v1.core.Expression
import org.jetbrains.exposed.v1.core.ExpressionWithColumnType
import org.jetbrains.exposed.v1.core.LongColumnType
import org.jetbrains.exposed.v1.core.QueryBuilder
import org.jetbrains.exposed.v1.core.longLiteral
import org.jetbrains.exposed.v1.jdbc.Query
import org.jetbrains.exposed.v1.jdbc.select
import java.math.BigDecimal
import java.time.Instant

private val countAllExpression =
    object : ExpressionWithColumnType<Long>() {
        override val columnType = LongColumnType()

        override fun toQueryBuilder(queryBuilder: QueryBuilder) {
            queryBuilder.append("COUNT(*)")
        }
    }

fun countAll(): ExpressionWithColumnType<Long> = countAllExpression

fun select(
    vararg fields: Expression<*>,
    from: ColumnSet,
): Query = from.select(fields.asList())

fun Expression<Instant>.epochMicros(): ExpressionWithColumnType<Long> =
    object : ExpressionWithColumnType<Long>() {
        override val columnType = LongColumnType()

        override fun toQueryBuilder(queryBuilder: QueryBuilder) {
            queryBuilder.append("(EXTRACT(EPOCH FROM ").append(this@epochMicros).append(") * 1000000)::bigint")
        }
    }

fun Expression<Long>.coalesceLong(): ExpressionWithColumnType<Long> =
    CustomFunction(
        functionName = "COALESCE",
        columnType = LongColumnType(),
        this,
        longLiteral(0),
    )

fun Expression<Long>.sumOrZero(): ExpressionWithColumnType<BigDecimal> {
    val columnType = DecimalColumnType(38, 0)
    val sum = CustomFunction(functionName = "SUM", columnType = columnType, this)
    return CustomFunction(
        functionName = "COALESCE",
        columnType = columnType,
        sum,
        longLiteral(0),
    )
}
