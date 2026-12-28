package pt.umaia.beachday.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import pt.umaia.beachday.domain.Posicao

private val VALIDADE_POSICAO = 30.minutes
private val ESPERA_POSICAO = 8.seconds

fun podeLocalizar(context: Context): Boolean = ContextCompat.checkSelfPermission(
    context, Manifest.permission.ACCESS_COARSE_LOCATION
) == PackageManager.PERMISSION_GRANTED

/**
 * Localização aproximada do telemóvel. Não é guardada nem sai do telemóvel.
 * Devolve null sem autorização, com a localização desligada ou se demorar demais.
 */
suspend fun posicaoAtual(context: Context): Posicao? {
    if (!podeLocalizar(context)) return null

    return try {
        obterPosicao(context.getSystemService(LocationManager::class.java))
    } catch (_: SecurityException) {
        // A autorização foi retirada a meio
        null
    }
}

@RequiresPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
private suspend fun obterPosicao(gestor: LocationManager): Posicao? {
    if (!LocationManagerCompat.isLocationEnabled(gestor)) return null

    // O GPS é o mais lento, por isso fica para o fim
    val fornecedores = gestor.getProviders(true)
        .filter { it != LocationManager.PASSIVE_PROVIDER }
        .sortedBy { it == LocationManager.GPS_PROVIDER }

    val ultima = fornecedores
        .mapNotNull { gestor.getLastKnownLocation(it) }
        .maxByOrNull { it.elapsedRealtimeNanos }
    if (ultima != null) {
        val idade = SystemClock.elapsedRealtimeNanos() - ultima.elapsedRealtimeNanos
        if (idade < VALIDADE_POSICAO.inWholeNanoseconds) return ultima.posicao()
    }

    return fornecedores.firstNotNullOfOrNull { fornecedor ->
        withTimeoutOrNull(ESPERA_POSICAO) { pedirPosicao(gestor, fornecedor) }
    }?.posicao()
}

@RequiresPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
private suspend fun pedirPosicao(gestor: LocationManager, fornecedor: String): Location? =
    suspendCancellableCoroutine { continuacao ->
        val cancelar = CancellationSignal()
        continuacao.invokeOnCancellation { cancelar.cancel() }
        LocationManagerCompat.getCurrentLocation(gestor, fornecedor, cancelar, Runnable::run) {
            if (continuacao.isActive) continuacao.resume(it)
        }
    }

private fun Location.posicao() = Posicao(latitude, longitude)
