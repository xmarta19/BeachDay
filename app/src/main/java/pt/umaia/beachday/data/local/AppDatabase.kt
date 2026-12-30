package pt.umaia.beachday.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Praia::class,
        Visita::class,
        CacheTempo::class,
        CacheMar::class,
        PerfilUtilizador::class
    ],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun praiaDao(): PraiaDao
    abstract fun perfilDao(): PerfilDao

    companion object {
        @Volatile
        private var instancia: AppDatabase? = null

        private val MIGRACAO_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `PerfilUtilizador` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `nome` TEXT NOT NULL,
                        `temperaturaMinima` REAL NOT NULL,
                        `chuvaMaxima` REAL NOT NULL,
                        `ventoMaximo` INTEGER NOT NULL,
                        `marMinimo` REAL,
                        `marMaximo` REAL NOT NULL,
                        `aguaMinima` REAL NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        // Versão 4: pontos que cada condição tira nos perfis (todos começam em 3).
        // A versão 3 só existiu em testes, por isso é apagada em vez de migrada.
        private val MIGRACAO_2_4 = object : Migration(2, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf(
                    "pontosTemperatura", "pontosChuva", "pontosVento",
                    "pontosMar", "pontosAgua"
                ).forEach { coluna ->
                    db.execSQL("ALTER TABLE `PerfilUtilizador` ADD COLUMN `$coluna` INTEGER NOT NULL DEFAULT 3")
                }
            }
        }

        // Versão 5: tipo de praia e ícone de cada perfil.
        // Os perfis que pediam ondas passam a ser "só praias de mar".
        private val MIGRACAO_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `PerfilUtilizador` ADD COLUMN `tipoPraia` TEXT NOT NULL DEFAULT 'todas'")
                db.execSQL("ALTER TABLE `PerfilUtilizador` ADD COLUMN `icone` TEXT NOT NULL DEFAULT 'ondas'")
                db.execSQL("UPDATE `PerfilUtilizador` SET `tipoPraia` = 'mar' WHERE `marMinimo` IS NOT NULL")
                db.execSQL("UPDATE `PerfilUtilizador` SET `marMinimo` = NULL")
            }
        }

        // Versão 6: id de cada perfil na nuvem, para sincronizar perfis editados ou com outro nome.
        private val MIGRACAO_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `PerfilUtilizador` ADD COLUMN `idNuvem` TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE `PerfilUtilizador` SET `idNuvem` = lower(hex(randomblob(16)))")
            }
        }

        // Versão 7: sai a coluna marMinimo, que já não era usada. O SQLite dos Android mais
        // antigos não apaga colunas, por isso a tabela é refeita com os mesmos perfis.
        private val MIGRACAO_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE `PerfilNovo` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `nome` TEXT NOT NULL,
                        `temperaturaMinima` REAL NOT NULL,
                        `chuvaMaxima` REAL NOT NULL,
                        `ventoMaximo` INTEGER NOT NULL,
                        `marMaximo` REAL NOT NULL,
                        `aguaMinima` REAL NOT NULL,
                        `pontosTemperatura` INTEGER NOT NULL DEFAULT 3,
                        `pontosChuva` INTEGER NOT NULL DEFAULT 3,
                        `pontosVento` INTEGER NOT NULL DEFAULT 3,
                        `pontosMar` INTEGER NOT NULL DEFAULT 3,
                        `pontosAgua` INTEGER NOT NULL DEFAULT 3,
                        `tipoPraia` TEXT NOT NULL DEFAULT 'todas',
                        `icone` TEXT NOT NULL DEFAULT 'ondas',
                        `idNuvem` TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                val colunas = "id, nome, temperaturaMinima, chuvaMaxima, ventoMaximo, marMaximo, " +
                    "aguaMinima, pontosTemperatura, pontosChuva, pontosVento, pontosMar, " +
                    "pontosAgua, tipoPraia, icone, idNuvem"
                db.execSQL("INSERT INTO `PerfilNovo` ($colunas) SELECT $colunas FROM `PerfilUtilizador`")
                db.execSQL("DROP TABLE `PerfilUtilizador`")
                db.execSQL("ALTER TABLE `PerfilNovo` RENAME TO `PerfilUtilizador`")
            }
        }

        fun obter(context: Context): AppDatabase =
            instancia ?: synchronized(this) {
                instancia ?: criar(context).also { instancia = it }
            }

        internal fun criar(context: Context): AppDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "beachday.db"
            )
                .addMigrations(
                    MIGRACAO_1_2, MIGRACAO_2_4, MIGRACAO_4_5, MIGRACAO_5_6, MIGRACAO_6_7
                )
                .fallbackToDestructiveMigrationFrom(true, 3)
                .build()
    }
}
