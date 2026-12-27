package pt.umaia.beachday.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "Praia")
data class Praia(
    @PrimaryKey val id: Int,
    val nome: String,
    val latitude: Double,
    val longitude: Double,
    val regiao: String,
    val tipo: String,
    val idLocalIpma: Int? = null,
    val idLocalTempo: Int? = null,
    val idLocalMar: Int? = null,
    val idAreaAviso: String? = null,
    val nomeLocalTempo: String? = null,
    val nomeLocalMar: String? = null,
    val favorita: Boolean = false
)

/** Só as colunas que dependem do IPMA, para as atualizar sem mexer nas favoritas. */
data class AssociacaoIpma(
    val id: Int,
    val tipo: String,
    val idLocalTempo: Int?,
    val idLocalMar: Int?,
    val idAreaAviso: String?,
    val nomeLocalTempo: String?,
    val nomeLocalMar: String?
)

@Entity(
    tableName = "Visita",
    foreignKeys = [ForeignKey(
        entity = Praia::class,
        parentColumns = ["id"],
        childColumns = ["idPraia"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("idPraia")]
)
data class Visita(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val idPraia: Int,
    val data: Long,
    val nota: Int,
    val comentario: String? = null
)

@Entity(tableName = "CacheTempo", primaryKeys = ["idLocal", "dia"])
data class CacheTempo(
    val idLocal: Int,
    val dia: String,
    val temperaturaMaxima: Double,
    val probabilidadeChuva: Double,
    val classeVento: Int,
    val atualizadoEm: Long,
    val direcaoVento: String? = null
)

@Entity(tableName = "CacheMar", primaryKeys = ["idLocal", "dia"])
data class CacheMar(
    val idLocal: Int,
    val dia: String,
    val alturaMaximaMar: Double,
    val temperaturaMaximaAgua: Double,
    val atualizadoEm: Long
)

@Entity(tableName = "PerfilUtilizador")
data class PerfilUtilizador(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val nome: String,
    val temperaturaMinima: Double = 25.0,
    val chuvaMaxima: Double = 15.0,
    val ventoMaximo: Int = 2,
    // Já não é usado (era o "Quero ondas"). Fica só para não mudar a tabela.
    val marMinimo: Double? = null,
    val marMaximo: Double = 1.5,
    val aguaMinima: Double = 20.0,
    // Pontos que a praia perde quando falha cada condição (0 a 10)
    @ColumnInfo(defaultValue = "3") val pontosTemperatura: Int = 3,
    @ColumnInfo(defaultValue = "3") val pontosChuva: Int = 3,
    @ColumnInfo(defaultValue = "3") val pontosVento: Int = 3,
    @ColumnInfo(defaultValue = "3") val pontosMar: Int = 3,
    @ColumnInfo(defaultValue = "3") val pontosAgua: Int = 3,
    // Que praias entram neste perfil: "todas", "mar" ou "fluvial"
    @ColumnInfo(defaultValue = "'todas'") val tipoPraia: String = "todas",
    // Ícone escolhido para o perfil (ver IconesPerfil.kt)
    @ColumnInfo(defaultValue = "'ondas'") val icone: String = "ondas",
    // Identifica o perfil na nuvem: é igual em todos os telemóveis (o id local não é)
    @ColumnInfo(defaultValue = "''") val idNuvem: String = ""
)
