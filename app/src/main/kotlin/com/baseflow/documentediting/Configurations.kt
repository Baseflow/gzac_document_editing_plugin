package com.baseflow.documentediting

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Clock
import java.util.UUID

/** A configuration as GZAC pushed it: one Documenten API, its credentials, and how to call GZAC back. */
data class Configuration(
    val id: UUID,
    val pluginId: String,
    val pluginVersion: String,
    val ownerId: String?,
    val title: String?,
    val gzacBaseUrl: String,
    val serviceToken: String,
    val properties: Map<String, Any?>,
    val grantedCapabilities: Set<String>,
)

@Repository
class Configurations(
    private val jdbc: JdbcClient,
    private val objectMapper: ObjectMapper,
    private val clock: Clock,
) {
    fun upsert(configuration: Configuration) {
        jdbc
            .sql(
                """
            insert into configuration (id, plugin_id, plugin_version, owner_id, title, gzac_base_url, service_token,
                                       properties, granted_capabilities, updated_at)
            values (:id, :pluginId, :pluginVersion, :ownerId, :title, :gzacBaseUrl, :serviceToken,
                    cast(:properties as jsonb), :grantedCapabilities, :updatedAt)
            on conflict (id) do update set
                plugin_id = excluded.plugin_id, plugin_version = excluded.plugin_version, owner_id = excluded.owner_id,
                title = excluded.title, gzac_base_url = excluded.gzac_base_url, service_token = excluded.service_token,
                properties = excluded.properties, granted_capabilities = excluded.granted_capabilities,
                updated_at = excluded.updated_at
            """,
            ).param("id", configuration.id)
            .param("pluginId", configuration.pluginId)
            .param("pluginVersion", configuration.pluginVersion)
            .param("ownerId", configuration.ownerId)
            .param("title", configuration.title)
            .param("gzacBaseUrl", configuration.gzacBaseUrl)
            .param("serviceToken", configuration.serviceToken)
            .param("properties", objectMapper.writeValueAsString(configuration.properties))
            .param("grantedCapabilities", configuration.grantedCapabilities.toTypedArray())
            .param("updatedAt", Timestamp.from(clock.instant()))
            .update()
    }

    fun delete(id: UUID): Boolean = jdbc.sql("delete from configuration where id = :id").param("id", id).update() > 0

    fun find(id: UUID): Configuration? =
        jdbc
            .sql("select * from configuration where id = :id")
            .param("id", id)
            .query(::toConfiguration)
            .optional()
            .orElse(null)

    fun all(): List<Configuration> = jdbc.sql("select * from configuration order by id").query(::toConfiguration).list()

    private companion object {
        val PROPERTIES_TYPE = object : TypeReference<Map<String, Any?>>() {}
    }

    private fun toConfiguration(
        rs: ResultSet,
        @Suppress("UNUSED_PARAMETER") row: Int,
    ) = Configuration(
        id = rs.getObject("id", UUID::class.java),
        pluginId = rs.getString("plugin_id"),
        pluginVersion = rs.getString("plugin_version"),
        ownerId = rs.getString("owner_id"),
        title = rs.getString("title"),
        gzacBaseUrl = rs.getString("gzac_base_url"),
        serviceToken = rs.getString("service_token"),
        properties = objectMapper.readValue(rs.getString("properties"), PROPERTIES_TYPE),
        grantedCapabilities = (rs.getArray("granted_capabilities").array as Array<*>).map { it.toString() }.toSet(),
    )
}
