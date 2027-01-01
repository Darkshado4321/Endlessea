package dev.endlesssea.app.di

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * §compilation-statique (chantier A) — garde contre la divergence
 * schéma frais / schéma migré.
 *
 * Room compare, après migration, le schéma trouvé au schéma attendu,
 * **valeurs `DEFAULT` comprises**. Les migrations 4→5, 6→7, 9→10 et
 * 14→15 ont créé des colonnes avec des défauts que les entités ne
 * déclarent pas : sans la canonicalisation de la migration 15→16
 * (recréation des tables concernées avec copie intégrale), un appareil
 * migré depuis une vieille version aurait refusé d'ouvrir la base.
 *
 * Ce test lit les sources (même principe que StringsParityTest) et
 * échoue si quelqu'un retire la canonicalisation, casse la chaîne de
 * migrations, ou oublie le `@ColumnInfo` des `profileId`.
 */
class RoomMigrationGuardTest {

    private fun source(vararg candidates: String): String {
        val file = candidates.map(::File).firstOrNull { it.exists() }
            ?: error("source introuvable parmi ${candidates.toList()} (cwd=${File(".").absolutePath})")
        return file.readText()
    }

    private fun appModule(): String = source(
        "src/main/java/dev/endlesssea/app/di/AppModule.kt",
        "app/src/main/java/dev/endlesssea/app/di/AppModule.kt",
    )

    @Test
    fun `migration chain is complete from 1 to 16 and fully registered`() {
        val module = appModule()
        for (from in 1 until 16) {
            val name = "MIGRATION_${from}_${from + 1}"
            assertTrue("$name manquante", module.contains("val $name"))
            assertTrue("$name non enregistrée dans addMigrations", module.contains("addMigrations(") &&
                module.substringAfter("addMigrations(").substringBefore(")").contains(name))
        }
    }

    @Test
    fun `migration 15 to 16 canonicalises every table with undeclared defaults`() {
        val migration = appModule().substringAfter("MIGRATION_15_16")
        // Tables dont une migration ancienne a créé des DEFAULT non
        // déclarés dans les entités, plus les segments (enfant FK de
        // download_tasks, recopiés avant suppression du parent).
        for (table in listOf(
            "download_tasks", "download_segments", "skip_cache",
            "skip_buttons", "tracker_accounts", "tracker_links",
        )) {
            assertTrue(
                "$table n'est pas recréée en 15→16",
                migration.contains("CREATE TABLE IF NOT EXISTS `${table}_new`"),
            )
            assertTrue(
                "$table n'est pas recopiée en 15→16",
                migration.contains("INSERT INTO `${table}_new`") &&
                    migration.contains("FROM `$table`"),
            )
            assertTrue(
                "$table n'est pas renommée en 15→16",
                migration.contains("ALTER TABLE `${table}_new` RENAME TO `$table`"),
            )
        }
        // Les tâches existantes appartiennent au profil par défaut.
        assertTrue(migration.contains("'default', `createdAt`"))
        // Le seul défaut conservé hors profileId est celui déclaré
        // dans l'entité TrackerLinkEntity.
        assertTrue(migration.contains("`autoMatchEpisodes` INTEGER NOT NULL DEFAULT 0"))
    }

    @Test
    fun `profileId sql defaults are declared on both entities`() {
        val entities = source(
            "../data/src/main/java/dev/endlesssea/data/db/Entities.kt",
            "data/src/main/java/dev/endlesssea/data/db/Entities.kt",
        )
        val skipEntities = source(
            "../data/src/main/java/dev/endlesssea/data/db/SkipEntities.kt",
            "data/src/main/java/dev/endlesssea/data/db/SkipEntities.kt",
        )
        val declared = "@androidx.room.ColumnInfo(defaultValue = \"'default'\")"
        assertTrue("DownloadTaskEntity.profileId sans défaut déclaré", entities.contains(declared))
        assertTrue("SkipButtonEntity.profileId sans défaut déclaré", skipEntities.contains(declared))
    }
}
