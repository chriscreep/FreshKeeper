package com.example.freshkeeper_app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun compara_versiones_semanticas_correctamente() {
        assertTrue(AppUpdater.compareSemanticVersions("v2.0.0", "1.0") > 0)
        assertTrue(AppUpdater.compareSemanticVersions("2.1.0", "2.0.5") > 0)
        assertEquals(0, AppUpdater.compareSemanticVersions("v2.0.0", "2.0.0"))
        assertTrue(AppUpdater.compareSemanticVersions("v1.9.9", "2.0.0") < 0)
    }

    @Test
    fun prioriza_versionCode_cuando_existe_en_body() {
        val body = "Mejoras generales\nversionCode: 3\nMás estable"
        assertEquals(3L, AppUpdater.extractVersionCodeFromBody(body))
        assertTrue(AppUpdater.isRemoteVersionNewer("v2.0.0", 3L, "2.0.0", 2L))
        assertFalse(AppUpdater.isRemoteVersionNewer("v2.0.0", 2L, "1.0", 2L))
    }

    @Test
    fun usa_tag_name_si_no_hay_versionCode_en_body() {
        assertNull(AppUpdater.extractVersionCodeFromBody("Sin metadatos de código"))
        assertTrue(AppUpdater.isRemoteVersionNewer("v2.0.0", null, "1.0", 1L))
        assertFalse(AppUpdater.isRemoteVersionNewer("v2.0.0", null, "2.0.0", 2L))
    }

    @Test
    fun extrae_sha256_de_digest_y_body() {
        val hash = "a".repeat(64)
        assertEquals(hash, AppUpdater.extractSha256FromDigest("sha256:$hash"))
        assertNull(AppUpdater.extractSha256FromDigest("md5:123456"))

        val body = "Novedades v2.0.0\nSHA-256: $hash"
        assertEquals(hash, AppUpdater.extractSha256FromBody(body))
    }
}
