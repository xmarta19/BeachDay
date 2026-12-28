package pt.umaia.beachday.ui.perfis

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BeachAccess
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.Sailing
import androidx.compose.material.icons.outlined.ScubaDiving
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import pt.umaia.beachday.R
import pt.umaia.beachday.ui.theme.CorAgua
import pt.umaia.beachday.ui.theme.CorEstrela
import pt.umaia.beachday.ui.theme.CorMar
import pt.umaia.beachday.ui.theme.CorTemperatura
import pt.umaia.beachday.ui.theme.CorVento
import pt.umaia.beachday.ui.theme.Destaque

/** Um dos ícones que se podem escolher para um perfil. */
data class IconePerfil(
    val id: String,
    @param:StringRes val nome: Int,
    val icone: ImageVector,
    val cor: Color
)

val ICONES_PERFIL = listOf(
    IconePerfil("ondas", R.string.icone_ondas, Icons.Outlined.Waves, CorMar),
    IconePerfil("sol", R.string.icone_sol, Icons.Outlined.WbSunny, CorEstrela),
    IconePerfil("guardasol", R.string.icone_guarda_sol, Icons.Outlined.BeachAccess, Destaque),
    IconePerfil("barco", R.string.icone_barco, Icons.Outlined.Sailing, CorVento),
    IconePerfil("mergulho", R.string.icone_mergulho, Icons.Outlined.ScubaDiving, CorAgua),
    IconePerfil("familia", R.string.icone_familia, Icons.Outlined.FamilyRestroom, CorTemperatura)
)

/** O ícone com este id (ou o primeiro, se o id não existir). */
fun iconePerfil(id: String): IconePerfil =
    ICONES_PERFIL.find { it.id == id } ?: ICONES_PERFIL.first()
