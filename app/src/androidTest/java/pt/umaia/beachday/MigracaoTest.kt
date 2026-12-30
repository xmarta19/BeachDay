package pt.umaia.beachday

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import pt.umaia.beachday.data.local.AppDatabase
import pt.umaia.beachday.data.local.AssociacaoIpma
import pt.umaia.beachday.data.local.CacheMar
import pt.umaia.beachday.data.local.CacheTempo
import pt.umaia.beachday.data.local.PerfilUtilizador

/** Quem já tinha a app (Room versão 5) não pode perder nada ao passar para a versão 7. */
@RunWith(AndroidJUnit4::class)
class MigracaoTest {
    @Test
    fun da5Para7MantemOsDadosEDaUmIdACadaPerfil() = runBlocking {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        // Base de dados à parte, para não tocar na da app
        val isolado = object : android.content.ContextWrapper(contexto) {
            override fun getApplicationContext(): Context = this
            override fun getDatabasePath(nome: String): File = File(contexto.cacheDir, "teste_$nome")
        }
        val ficheiro = isolado.getDatabasePath("beachday.db")
        SQLiteDatabase.deleteDatabase(ficheiro)

        SQLiteDatabase.openOrCreateDatabase(ficheiro, null).use { db ->
            listOf(
                "CREATE TABLE `Praia` (`id` INTEGER NOT NULL, `nome` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `regiao` TEXT NOT NULL, `tipo` TEXT NOT NULL, `idLocalIpma` INTEGER, `idLocalTempo` INTEGER, `idLocalMar` INTEGER, `idAreaAviso` TEXT, `nomeLocalTempo` TEXT, `nomeLocalMar` TEXT, `favorita` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                "CREATE TABLE `Visita` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `idPraia` INTEGER NOT NULL, `data` INTEGER NOT NULL, `nota` INTEGER NOT NULL, `comentario` TEXT, FOREIGN KEY(`idPraia`) REFERENCES `Praia`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                "CREATE INDEX `index_Visita_idPraia` ON `Visita` (`idPraia`)",
                "CREATE TABLE `CacheTempo` (`idLocal` INTEGER NOT NULL, `dia` TEXT NOT NULL, `temperaturaMaxima` REAL NOT NULL, `probabilidadeChuva` REAL NOT NULL, `classeVento` INTEGER NOT NULL, `atualizadoEm` INTEGER NOT NULL, `direcaoVento` TEXT, PRIMARY KEY(`idLocal`, `dia`))",
                "CREATE TABLE `CacheMar` (`idLocal` INTEGER NOT NULL, `dia` TEXT NOT NULL, `alturaMaximaMar` REAL NOT NULL, `temperaturaMaximaAgua` REAL NOT NULL, `atualizadoEm` INTEGER NOT NULL, PRIMARY KEY(`idLocal`, `dia`))",
                "CREATE TABLE `PerfilUtilizador` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `nome` TEXT NOT NULL, `temperaturaMinima` REAL NOT NULL, `chuvaMaxima` REAL NOT NULL, `ventoMaximo` INTEGER NOT NULL, `marMinimo` REAL, `marMaximo` REAL NOT NULL, `aguaMinima` REAL NOT NULL, `pontosTemperatura` INTEGER NOT NULL DEFAULT 3, `pontosChuva` INTEGER NOT NULL DEFAULT 3, `pontosVento` INTEGER NOT NULL DEFAULT 3, `pontosMar` INTEGER NOT NULL DEFAULT 3, `pontosAgua` INTEGER NOT NULL DEFAULT 3, `tipoPraia` TEXT NOT NULL DEFAULT 'todas', `icone` TEXT NOT NULL DEFAULT 'ondas')",
                "INSERT INTO Praia VALUES (1, 'Teste', 41.0, -8.6, 'Norte', 'costeira', NULL, 1, 1, 'STM', NULL, NULL, 1)",
                "INSERT INTO Visita VALUES (1, 1, 1000, 5, 'Boa')",
                "INSERT INTO PerfilUtilizador (nome, temperaturaMinima, chuvaMaxima, ventoMaximo, marMaximo, aguaMinima, pontosMar, tipoPraia, icone) VALUES ('Surf', 18, 15, 2, 3, 14, 7, 'mar', 'ondas'), ('Família', 25, 20, 1, 1, 20, 4, 'todas', 'familia')"
            ).forEach { db.execSQL(it) }
            db.version = 5
        }

        val base = AppDatabase.criar(isolado)
        try {
            val perfis = base.perfilDao().lista()
            assertEquals(listOf("Surf", "Família"), perfis.map { it.nome })
            assertEquals(listOf(1, 2), perfis.map { it.id })
            assertEquals(
                PerfilUtilizador(
                    id = 1, nome = "Surf", temperaturaMinima = 18.0, chuvaMaxima = 15.0,
                    ventoMaximo = 2, marMaximo = 3.0, aguaMinima = 14.0, pontosMar = 7,
                    tipoPraia = "mar", icone = "ondas", idNuvem = perfis[0].idNuvem
                ),
                perfis[0]
            )
            assertEquals("familia", perfis[1].icone)
            assertTrue(perfis.all { it.idNuvem.length == 32 })
            assertEquals(2, perfis.map { it.idNuvem }.toSet().size)
            assertEquals(listOf(1), base.praiaDao().idsFavoritas())
            assertEquals("Boa", base.praiaDao().todasVisitas().single().comentario)

            // Associar ao IPMA muda a área de aviso sem mexer na favorita
            base.praiaDao().atualizarAssociacoes(
                listOf(AssociacaoIpma(1, "costeira", 1, 1, "PTO", "Porto", "Leixões"))
            )
            val praia = base.praiaDao().listarTodas().single()
            assertEquals("PTO", praia.idAreaAviso)
            assertTrue(praia.favorita)

            // "Atualizado" mostra a hora dos dados mais antigos do dia
            base.praiaDao().guardarTempo(listOf(CacheTempo(1, "2026-07-10", 25.0, 0.0, 1, 500)))
            base.praiaDao().guardarMar(listOf(CacheMar(1, "2026-07-10", 1.0, 20.0, 200)))
            assertEquals(200L, base.praiaDao().ultimaAtualizacao("2026-07-10").first())
            assertNull(base.praiaDao().ultimaAtualizacao("2026-07-11").first())
        } finally {
            base.close()
            SQLiteDatabase.deleteDatabase(ficheiro)
        }
    }
}
