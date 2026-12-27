package pt.umaia.beachday

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import pt.umaia.beachday.data.conta.CopiaNuvem
import pt.umaia.beachday.data.conta.alteracaoFavorita
import pt.umaia.beachday.data.conta.enviar
import pt.umaia.beachday.data.conta.lerCopia
import pt.umaia.beachday.data.conta.paraDocumento

/** Usa o Firestore verdadeiro, mas sem rede e num projeto inventado: nada sai do telemóvel. */
@RunWith(AndroidJUnit4::class)
class EnvioNuvemTest {
    @Test
    fun cadaEnvioSoMexeNoSeuItemMesmoSemRede() = runBlocking {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        val app = FirebaseApp.initializeApp(
            contexto,
            FirebaseOptions.Builder().setProjectId("teste-local")
                .setApplicationId("1:1:android:1").setApiKey("teste").build(),
            "teste_" + System.nanoTime()
        )
        val firestore = FirebaseFirestore.getInstance(app)
        try {
            withTimeout(30_000) {
                firestore.disableNetwork().await()
                val documento = firestore.document("utilizadores/teste/dados/copia")
                documento.set(CopiaNuvem(favoritas = setOf(1, 2)).paraDocumento())

                enviar(documento, alteracaoFavorita(3, true))
                enviar(documento, alteracaoFavorita(1, false))

                val dados = documento.get(Source.CACHE).await().data!!
                assertEquals(setOf(2, 3), lerCopia(dados).favoritas)
                assertEquals(2L, dados["versao"])
            }
        } finally {
            firestore.terminate().await()
            firestore.clearPersistence().await()
            app.delete()
        }
    }
}
